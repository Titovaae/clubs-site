package ru.university.clubs;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;

/**
 * Проверяет загруженную фотографию и приводит её к JPEG не шире 1200 пикселей.
 * Файл перекодируется, поэтому в базу попадает только настоящая картинка.
 */
final class PhotoProcessor {
    static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final int MAX_SIDE = 1200;
    private static final long MAX_PIXELS = 40_000_000L;
    private static final Set<String> FORMATS = Set.of("jpeg", "png", "gif");

    private PhotoProcessor() {}

    /** Возвращает JPEG. Если файл не подходит, бросает IllegalArgumentException с понятным текстом. */
    static byte[] process(byte[] raw) {
        if (raw == null || raw.length == 0) {
            throw new IllegalArgumentException("Файл пустой.");
        }
        if (raw.length > MAX_BYTES) {
            throw new IllegalArgumentException("Файл больше 5 МБ. Выберите фотографию поменьше.");
        }
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(raw))) {
            Iterator<ImageReader> readers = in == null ? null : ImageIO.getImageReaders(in);
            if (readers == null || !readers.hasNext()) {
                throw new IllegalArgumentException("Файл не похож на изображение. Загрузите JPG, PNG или GIF.");
            }
            ImageReader reader = readers.next();
            try {
                if (!FORMATS.contains(reader.getFormatName().toLowerCase(Locale.ROOT))) {
                    throw new IllegalArgumentException("Формат не поддерживается. Загрузите JPG, PNG или GIF.");
                }
                reader.setInput(in, true, true);
                int w = reader.getWidth(0);
                int h = reader.getHeight(0);
                if (w < 1 || h < 1 || (long) w * h > MAX_PIXELS) {
                    throw new IllegalArgumentException("Слишком большое разрешение. Уменьшите фотографию.");
                }
                return toJpeg(reader.read(0));
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof IllegalArgumentException) throw (IllegalArgumentException) e;
            throw new IllegalArgumentException("Не удалось прочитать изображение. Попробуйте другой файл (JPG или PNG).");
        }
    }

    private static byte[] toJpeg(BufferedImage src) throws IOException {
        double scale = Math.min(1.0, (double) MAX_SIDE / Math.max(src.getWidth(), src.getHeight()));
        int w = Math.max(1, (int) Math.round(src.getWidth() * scale));
        int h = Math.max(1, (int) Math.round(src.getHeight() * scale));
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        try {
            g.setColor(Color.WHITE);   // под прозрачными местами PNG и GIF
            g.fillRect(0, 0, w, h);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(src, 0, 0, w, h, null);
        } finally {
            g.dispose();
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        if (!ImageIO.write(out, "jpg", bytes)) {
            throw new IOException("jpg writer not found");
        }
        return bytes.toByteArray();
    }
}
