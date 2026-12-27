package com.example.Matcho.media;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.*;
import javax.imageio.*;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/** Décode le contenu réel avant stockage, sans réutiliser le nom ni le type annoncés par le client. */
@Component
public class MediaCodec {
    /** Type vérifié et octets destinés au stockage. */
    public record Content(String mime,byte[] bytes) {}

    /**
     * Limite les fichiers à 6 Mio et refuse les données non décodables.
     *
     * @param file pièce multipart de six Mio au maximum
     * @param voice vrai pour un fichier WAV, faux pour une image
     * @return contenu validé ou réencodé
     */
    public Content decode(MultipartFile file,boolean voice) {
        if (file.isEmpty()) throw new ResponseStatusException(BAD_REQUEST);
        if (file.getSize()>6L*1024*1024) throw new ResponseStatusException(PAYLOAD_TOO_LARGE);
        try {
            return voice ? voice(file.getBytes()) : photo(file.getInputStream());
        } catch (IOException | IllegalArgumentException e) {
            throw new ResponseStatusException(UNSUPPORTED_MEDIA_TYPE);
        }
    }

    /**
     * GIF animé conservé tel quel après décodage complet de chaque image : 6 Mio, 1024 px de côté,
     * 300 images et 120 millions de pixels cumulés au maximum (protection contre les bombes de décompression).
     *
     * @param file pièce multipart de six Mio au maximum
     * @return octets d’origine typés image/gif
     */
    public Content gif(MultipartFile file) {
        if (file.isEmpty()) throw new ResponseStatusException(BAD_REQUEST);
        if (file.getSize()>6L*1024*1024) throw new ResponseStatusException(PAYLOAD_TOO_LARGE);
        try {
            byte[] bytes=file.getBytes();
            String magic=new String(bytes,0,Math.min(6,bytes.length),java.nio.charset.StandardCharsets.US_ASCII);
            if (!magic.equals("GIF87a") && !magic.equals("GIF89a")) throw new ResponseStatusException(UNSUPPORTED_MEDIA_TYPE);
            try (var input=new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
                var readers=ImageIO.getImageReadersByFormatName("gif");
                if (!readers.hasNext()) throw new ResponseStatusException(UNSUPPORTED_MEDIA_TYPE);
                var reader=readers.next();
                try {
                    reader.setInput(input,false,true);
                    long pixels=0;
                    int frames=0;
                    while (true) {
                        int w, h;
                        try {
                            w=reader.getWidth(frames);
                            h=reader.getHeight(frames);
                        } catch (IndexOutOfBoundsException end) { break; }
                        if (w<1 || h<1 || Math.max(w,h)>1024) throw new ResponseStatusException(PAYLOAD_TOO_LARGE);
                        pixels+=(long)w*h;
                        if (++frames>300 || pixels>120_000_000L) throw new ResponseStatusException(PAYLOAD_TOO_LARGE);
                        reader.read(frames-1);
                    }
                    if (frames==0) throw new ResponseStatusException(UNSUPPORTED_MEDIA_TYPE);
                } finally { reader.dispose(); }
            }
            return new Content("image/gif",bytes);
        } catch (IOException | IllegalArgumentException | IllegalStateException e) {
            throw new ResponseStatusException(UNSUPPORTED_MEDIA_TYPE);
        }
    }

    private Content photo(InputStream source) throws IOException {
        try (source; var input=new MemoryCacheImageInputStream(source)) {
            var readers=ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new ResponseStatusException(UNSUPPORTED_MEDIA_TYPE);
            var reader=readers.next();
            try {
                String format=reader.getFormatName();
                if (!format.equalsIgnoreCase("jpeg") && !format.equalsIgnoreCase("png"))
                    throw new ResponseStatusException(UNSUPPORTED_MEDIA_TYPE);
                reader.setInput(input,true,true);
                int w=reader.getWidth(0), h=reader.getHeight(0);
                if (w<1 || h<1 || (long)w*h>16000000 || Math.max(w,h)>8192)
                    throw new ResponseStatusException(PAYLOAD_TOO_LARGE);
                var params=reader.getDefaultReadParam();
                int step=Math.max(1,Math.max(w,h)/1600);
                params.setSourceSubsampling(step,step,0,0);
                var image=reader.read(0,params);
                double scale=Math.min(1.0,1600.0/Math.max(w,h));
                var rgb=new BufferedImage(Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)),BufferedImage.TYPE_INT_RGB);
                Graphics2D g=rgb.createGraphics();
                try {
                    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    g.drawImage(image,0,0,rgb.getWidth(),rgb.getHeight(),Color.WHITE,null);
                } finally { g.dispose(); }
                for (int attempt=0;attempt<6;attempt++) {
                    var bytes=new ByteArrayOutputStream();
                    ImageIO.write(rgb,"jpeg",bytes);
                    if (bytes.size()<=300000) return new Content("image/jpeg",bytes.toByteArray());
                    var smaller=new BufferedImage(Math.max(1,rgb.getWidth()*3/4),Math.max(1,rgb.getHeight()*3/4),BufferedImage.TYPE_INT_RGB);
                    var draw=smaller.createGraphics();
                    try {
                        draw.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                        draw.drawImage(rgb,0,0,smaller.getWidth(),smaller.getHeight(),null);
                    } finally { draw.dispose(); }
                    rgb=smaller;
                }
                throw new ResponseStatusException(PAYLOAD_TOO_LARGE);
            } finally { reader.dispose(); }
        }
    }

    /** Format WAV PCM mono 16 bits, en-tête canonique sans métadonnées, durée maximale de 60 s. */
    private Content voice(byte[] bytes) {
        if (bytes.length<=44 || bytes.length%2!=0) throw new ResponseStatusException(UNSUPPORTED_MEDIA_TYPE);
        var b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        int rate=b.getInt(24);
        if (b.getInt(0)!=0x46464952 || b.getInt(4)!=bytes.length-8 || b.getInt(8)!=0x45564157 ||
                b.getInt(12)!=0x20746d66 || b.getInt(16)!=16 || b.getShort(20)!=1 || b.getShort(22)!=1 ||
                rate<8000 || rate>48000 || b.getInt(28)!=rate*2 || b.getShort(32)!=2 || b.getShort(34)!=16 ||
                b.getInt(36)!=0x61746164 || b.getInt(40)!=bytes.length-44)
            throw new ResponseStatusException(UNSUPPORTED_MEDIA_TYPE);
        if (bytes.length-44>120*rate) throw new ResponseStatusException(PAYLOAD_TOO_LARGE);
        return new Content("audio/wav",bytes);
    }
}
