package BITAmin.BE.global.util;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Optional;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class ImageResizerTest {

    @Test
    void wideImage_isShrunkTo600px_keepingFormatAndRatio() throws Exception {
        byte[] original = noisyImage(2400, 1200, "jpg");

        Optional<ImageResizer.Resized> resized = ImageResizer.shrinkToWidth(original, 600);

        assertThat(resized).isPresent();
        assertThat(resized.get().formatName()).isEqualTo("jpeg");
        BufferedImage out = ImageIO.read(new ByteArrayInputStream(resized.get().bytes()));
        assertThat(out.getWidth()).isEqualTo(600);
        assertThat(out.getHeight()).isEqualTo(300);
        assertThat(resized.get().bytes().length).isLessThan(original.length);
    }

    @Test
    void png_staysPng() throws Exception {
        Optional<ImageResizer.Resized> resized = ImageResizer.shrinkToWidth(noisyImage(1200, 800, "png"), 600);
        assertThat(resized).isPresent();
        assertThat(resized.get().formatName()).isEqualTo("png");
    }

    @Test
    void smallImage_isLeftAlone() throws Exception {
        assertThat(ImageResizer.shrinkToWidth(noisyImage(500, 300, "jpg"), 600)).isEmpty();
    }

    @Test
    void notAnImage_isLeftAlone() throws Exception {
        assertThat(ImageResizer.shrinkToWidth("%PDF-1.4 not an image".getBytes(), 600)).isEmpty();
    }

    private static byte[] noisyImage(int w, int h, String format) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Random r = new Random(1);
        Graphics2D g = img.createGraphics();
        for (int i = 0; i < 400; i++) {
            g.setColor(new Color(r.nextInt(0xFFFFFF)));
            g.fillRect(r.nextInt(w), r.nextInt(h), 40, 40);
        }
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, format, out);
        return out.toByteArray();
    }
}
