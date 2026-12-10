package BITAmin.BE.global.util;

import net.coobird.thumbnailator.Thumbnails;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Optional;

/**
 * 목록 썸네일용으로 큰 이미지를 줄입니다.
 * 원본 형식(jpeg, png 등)을 유지하고, 읽을 수 없는 형식이거나 이미 작으면 빈 값을 돌려줍니다.
 */
public final class ImageResizer {

    public static final int THUMBNAIL_MAX_WIDTH = 600;
    /** 멤버 소개 화면 프로필은 80px 원형 → 3배 화면까지 선명하게 240px. */
    public static final int PROFILE_MAX_WIDTH = 240;

    private ImageResizer() {
    }

    public record Resized(byte[] bytes, String formatName) {
    }

    public static Optional<Resized> shrinkToWidth(byte[] original, int maxWidth) throws IOException {
        String format;
        BufferedImage image;
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(original))) {
            if (in == null) {
                return Optional.empty();
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                return Optional.empty();
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in);
                format = reader.getFormatName().toLowerCase();
                image = reader.read(0);
            } finally {
                reader.dispose();
            }
        }
        if (image == null || image.getWidth() <= maxWidth) {
            return Optional.empty();
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Thumbnails.of(image)
                .width(maxWidth)
                .outputFormat(format)
                .toOutputStream(out);
        byte[] resized = out.toByteArray();
        if (resized.length >= original.length) {
            return Optional.empty();
        }
        return Optional.of(new Resized(resized, format));
    }
}
