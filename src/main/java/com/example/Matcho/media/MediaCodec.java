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
                var bytes=new ByteArrayOutputStream();
                ImageIO.write(rgb,"jpeg",bytes);
                return new Content("image/jpeg",bytes.toByteArray());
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
