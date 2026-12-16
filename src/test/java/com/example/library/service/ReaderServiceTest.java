package com.example.library.service;

import com.example.library.dao.ReaderDao;
import com.example.library.dto.LoginUser;
import com.example.library.entity.Role;
import com.example.library.exception.BusinessException;
import com.example.library.exception.NotFoundException;
import com.example.library.util.PasswordUtil;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ReaderServiceTest {
    private final Stub dao = new Stub();
    private final ReaderService service = new ReaderService(dao);

    @Test
    void storesOnlyHashAndNormalizesUsername() {
        service.register("　小林  ", "八个字的读者密码", "八个字的读者密码");
        assertEquals("小林", dao.name);
        assertTrue(PasswordUtil.verify("八个字的读者密码", dao.hash));
        assertNotEquals("八个字的读者密码", dao.hash);
    }

    @Test
    void rejectsInvalidInputBeforeWriting() {
        for (String invalid : List.of("", "　 ", "名".repeat(51))) {
            assertThrows(BusinessException.class, () -> service.register(invalid, "12345678", "12345678"));
        }
        for (String invalid : List.of("1234567", " ".repeat(10), "a".repeat(65))) {
            assertThrows(BusinessException.class, () -> service.register("名字", invalid, invalid));
        }
        assertThrows(BusinessException.class, () -> service.register("名字", null, null));
        assertThrows(BusinessException.class, () -> service.register("名字", "12345678", "12345679"));
        assertEquals(0, dao.writes);
    }

    @Test
    void protectsAdminsAndMissingAccounts() {
        assertThrows(BusinessException.class, () -> service.delete(1, 1));
        assertThrows(NotFoundException.class, () -> service.delete(1, 2));
        assertThrows(NotFoundException.class, () -> service.rename(1, "覆盖"));
        assertThrows(NotFoundException.class, () -> service.rename(9, "不存在"));
        assertEquals(0, dao.writes);
        service.rename(3, "  新名字 ");
        assertEquals("新名字", dao.name);
        service.delete(3, 1);
        assertEquals(2, dao.writes);
    }

    @Test
    void countAndListUseSameFilterAndBoundedOffset() {
        dao.total = 12;
        ReaderService.Page last = service.search("　!%_　", "9223372036854775807");
        assertEquals(2, last.number());
        assertEquals(2, last.pages());
        assertEquals("!%_", dao.search);
        assertEquals(10, dao.offset);
        dao.total = 0;
        assertEquals(1, service.search(null, null).number());
        assertEquals(0, dao.offset);
    }

    @Test
    void rejectsInvalidPagesIdsAndKeywords() {
        for (String s : List.of("0", "", "-1", "1.2", "+1", "9223372036854775808")) {
            assertThrows(BusinessException.class, () -> service.search(null, s));
            assertThrows(BusinessException.class, () -> ReaderService.positive(s, "ID"));
        }
        assertThrows(BusinessException.class, () -> service.search("测".repeat(101), null));
        assertThrows(BusinessException.class, () -> ReaderService.positive(null, "ID"));
    }

    private static final class Stub implements ReaderDao {
        String name, hash, search;
        long total, offset;
        int writes;

        public LoginUser find(long id) {
            if (id == 1) return new LoginUser(id, "admin", Role.ADMIN);
            if (id == 3) return new LoginUser(id, "reader", Role.READER);
            return null;
        }
        public void create(String name, String hash) { this.name = name; this.hash = hash; writes++; }
        public boolean rename(long id, String name) { this.name = name; writes++; return true; }
        public boolean delete(long id) { writes++; return true; }
        public long count(String q) { search = q; return total; }
        public List<LoginUser> page(String q, int size, long offset) {
            assertEquals(search, q);
            assertEquals(10, size);
            this.offset = offset;
            return List.of();
        }
    }
}
