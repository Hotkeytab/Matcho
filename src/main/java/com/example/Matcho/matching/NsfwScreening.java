package com.example.Matcho.matching;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.FloatBuffer;
import javax.imageio.ImageIO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Même filtre que l'appli Android (GantMan nsfw_model, MobileNetV2), converti en ONNX et exécuté
 * dans le serveur. Aucune image n'est envoyée à un service externe ni écrite sur disque.
 * Classes : dessin, hentai, neutre, pornographie, suggestif. Voir resources/moderation/NOTICE.txt.
 */
@Component
class NsfwScreening implements PhotoScreening, DisposableBean {
    static final int SIDE = 224;
    private static final Logger log = LoggerFactory.getLogger(NsfwScreening.class);

    private final boolean enabled;
    private final float threshold;
    private final Object lock = new Object();
    private OrtSession session;
    /** Dernier échec de chargement : nouvel essai au plus toutes les 10 minutes. */
    private long failedAt = Long.MIN_VALUE / 2;

    NsfwScreening(@Value("${matcho.moderation.enabled:true}") boolean enabled,
                  @Value("${matcho.moderation.threshold:0.7}") float threshold) {
        this.enabled = enabled;
        this.threshold = threshold;
    }

    /** Même règle que l'appli : hentai + pornographie + suggestif au-dessus du seuil. */
    static Verdict classify(float[] scores, float threshold) {
        if (scores == null || scores.length != 5) return Verdict.UNAVAILABLE;
        float sum = 0;
        for (float s : scores) {
            if (!(s >= 0f && s <= 1f)) return Verdict.UNAVAILABLE;
            sum += s;
        }
        if (sum < .98f || sum > 1.02f) return Verdict.UNAVAILABLE;
        return scores[1] + scores[3] + scores[4] >= threshold ? Verdict.SENSITIVE : Verdict.CLEAR;
    }

    @Override
    public Verdict check(byte[] jpeg) {
        if (!enabled) return Verdict.UNAVAILABLE;
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(jpeg));
            if (image == null) return Verdict.UNAVAILABLE;
            return classify(scores(pixels(image)), threshold);
        } catch (Exception | LinkageError e) {
            log.warn("moderation photo indisponible: {}", e.getClass().getSimpleName());
            return Verdict.UNAVAILABLE;
        }
    }

    /** Image étirée en 224 x 224 avec filtrage bilinéaire (comme Bitmap.createScaledBitmap), RVB 0..1 en NCHW. */
    static float[] pixels(BufferedImage source) {
        BufferedImage small = new BufferedImage(SIDE, SIDE, BufferedImage.TYPE_INT_RGB);
        var g = small.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(source, 0, 0, SIDE, SIDE, null);
        } finally {
            g.dispose();
        }
        float[] input = new float[3 * SIDE * SIDE];
        int plane = SIDE * SIDE;
        for (int y = 0; y < SIDE; y++) {
            for (int x = 0; x < SIDE; x++) {
                int rgb = small.getRGB(x, y);
                int i = y * SIDE + x;
                input[i] = ((rgb >> 16) & 0xFF) / 255f;
                input[plane + i] = ((rgb >> 8) & 0xFF) / 255f;
                input[2 * plane + i] = (rgb & 0xFF) / 255f;
            }
        }
        return input;
    }

    /** Scores bruts pour une entrée NCHW déjà préparée. Null si le modèle ne peut pas être chargé. */
    float[] scores(float[] nchw) throws Exception {
        OrtSession model = session();
        if (model == null) return null;
        var env = OrtEnvironment.getEnvironment();
        try (var tensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(nchw), new long[]{1, 3, SIDE, SIDE});
             var result = model.run(java.util.Map.of("input", tensor))) {
            return ((float[][]) result.get(0).getValue())[0];
        }
    }

    private OrtSession session() {
        synchronized (lock) {
            if (session != null || System.currentTimeMillis() - failedAt < 600_000) return session;
            try (var in = NsfwScreening.class.getResourceAsStream("/moderation/safety.onnx")) {
                if (in == null) throw new IllegalStateException("safety.onnx absent");
                var options = new OrtSession.SessionOptions();
                options.setIntraOpNumThreads(2);
                session = OrtEnvironment.getEnvironment().createSession(in.readAllBytes(), options);
            } catch (Exception | LinkageError e) {
                // En attendant le prochain essai, les photos restent en vérification.
                failedAt = System.currentTimeMillis();
                log.error("modele de moderation non charge: {}", e.toString());
            }
            return session;
        }
    }

    @Override
    public void destroy() throws Exception {
        synchronized (lock) {
            if (session != null) session.close();
            session = null;
        }
    }
}
