package com.example.library.service;

import com.example.library.exception.ValidationException;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;

/** 根据实际文件内容识别格式，先检查宽高再解码，只保存重新生成的 JPEG。 */
public final class BookCover {
    public static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final int MAX_EDGE = 6000;
    private static final long MAX_PIXELS = 12_000_000;
    private static final int OUTPUT_EDGE = 800;

    private BookCover() {}

    static byte[] normalize(byte[] upload) {
        if (upload == null) return null;
        if (upload.length > MAX_BYTES) throw new ValidationException("封面不能超过 2 MB", "cover");
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(upload))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw invalid();
            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName();
                if (!"JPEG".equalsIgnoreCase(format) && !"PNG".equalsIgnoreCase(format)) throw invalid();
                reader.setInput(input, true, true);
                int w = reader.getWidth(0);
                int h = reader.getHeight(0);
                if (w <= 0 || h <= 0 || w > MAX_EDGE || h > MAX_EDGE || (long) w * h > MAX_PIXELS) {
                    throw new ValidationException("封面每边最多 6000 像素，总像素不能超过 1200 万", "cover");
                }
                double scale = Math.min(1.0, (double) OUTPUT_EDGE / Math.max(w, h));
                BufferedImage target = new BufferedImage(Math.max(1, (int) Math.round(w * scale)),
                        Math.max(1, (int) Math.round(h * scale)), BufferedImage.TYPE_INT_RGB);
                Graphics2D graphics = target.createGraphics();
                try {
                    graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                    graphics.drawImage(reader.read(0), 0, 0, target.getWidth(), target.getHeight(), Color.WHITE, null);
                } finally {
                    graphics.dispose();
                }
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                if (!ImageIO.write(target, "jpeg", output)) throw invalid();
                return output.toByteArray();
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException e) {
            throw invalid();
        }
    }

    private static ValidationException invalid() {
        return new ValidationException("无法读取封面，请选择完整的 JPG 或 PNG 图片", "cover");
    }
}
