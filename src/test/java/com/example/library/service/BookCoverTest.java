package com.example.library.service;

import com.example.library.dto.BookForm;
import com.example.library.entity.Role;
import com.example.library.exception.ValidationException;
import com.example.library.support.FakeLibrary;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BookCoverTest {
    private final FakeLibrary.Database db = new FakeLibrary.Database();
    private final BookService service = new BookService(new FakeLibrary.FakeBookDao(db));

    private static byte[] sample(String format, int width, int height) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int type = "png".equals(format) ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        assertTrue(ImageIO.write(new BufferedImage(width, height, type), format, out));
        return out.toByteArray();
    }

    @Test
    void transparentPngBecomesWhiteJpegWithOriginalProportions() throws IOException {
        byte[] bytes = BookCover.normalize(sample("png", 600, 1200));
        assertEquals(0xff, bytes[0] & 255);
        assertEquals(0xd8, bytes[1] & 255);
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
        assertEquals(400, image.getWidth());
        assertEquals(800, image.getHeight());
        assertEquals(0xffffff, image.getRGB(0, 0) & 0xffffff);
    }

    @Test
    void rejectsUnknownEmptyDamagedAndOversizedInput() throws IOException {
        assertNull(BookCover.normalize(null));
        for (byte[] file : new byte[][] {new byte[0], "<svg/>".getBytes(), new byte[BookCover.MAX_BYTES + 1],
                sample("gif", 2, 2), sample("png", 6001, 2),
                java.util.Arrays.copyOf(sample("png", 40, 40), 36)}) {
            assertThrows(ValidationException.class, () -> BookCover.normalize(file));
        }
    }

    @Test
    void editingMetadataPreservesCoverAndStockUntilExplicitReplacementOrRemoval() throws IOException {
        long id = db.nextBookId;
        BookForm form = BookForm.of(id, "山川", "作者", 3);
        form.setCoverUpload(sample("png", 50, 80));
        service.create(form);
        assertTrue(service.requireBook(id).isCoverPresent());
        byte[] first = service.cover(id, Role.READER);
        form.setTitle("山川第二版");
        form.setTotalCopies("99");
        form.setCoverUpload(null);
        service.update(id, form);
        assertArrayEquals(first, service.cover(id, Role.READER));
        form.setCoverUpload(sample("jpg", 18, 21));
        service.update(id, form);
        assertEquals(18, ImageIO.read(new ByteArrayInputStream(service.cover(id, Role.ADMIN))).getWidth());
        form.setRemoveCover(true);
        assertThrows(ValidationException.class, () -> service.update(id, form));
        form.setCoverUpload(null);
        service.update(id, form);
        assertNull(service.cover(id, Role.ADMIN));
        assertFalse(service.requireBook(id).isCoverPresent());
        assertEquals(3, service.requireBook(id).getAvailableCopies());
    }

    @Test
    void invalidUploadDoesNotChangeBookOrCreatePartialRow() throws IOException {
        BookForm form = BookForm.of(1, "覆盖", "测试", 1);
        form.setCoverUpload(new byte[]{1, 2});
        assertThrows(ValidationException.class, () -> service.create(form));
        assertTrue(db.books.isEmpty());
        db.addBook(1, "原书名", "作者", 1, 0).cover = sample("jpg", 2, 3);
        assertThrows(ValidationException.class, () -> service.update(1, form));
        assertEquals("原书名", service.requireBook(1).getTitle());
        assertNotNull(service.cover(1, Role.READER));
        service.deactivate(1);
        assertNull(service.cover(1, Role.READER));
        assertNotNull(service.cover(1, Role.ADMIN));
        service.delete(1);
        assertNull(service.cover(1, Role.ADMIN));
    }
}
