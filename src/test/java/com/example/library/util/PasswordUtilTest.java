package com.example.library.util;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PasswordUtilTest {
    @Test
    void validatesEveryDemoAccount() throws Exception {
        var rows = Pattern.compile("'(admin|reader1|reader2)'\\s*,\\s*'([^']+)'")
                .matcher(Files.readString(Path.of("sql", "02_seed.sql")));
        int count = 0;
        while (rows.find()) {
            count++;
            String password = rows.group(1).equals("admin") ? "admin123" : "reader123";
            assertTrue(PasswordUtil.verify(password, rows.group(2)));
            assertFalse(PasswordUtil.verify("wrong", rows.group(2)));
        }
        assertEquals(3, count);
    }

    @Test
    void usesRandomSaltAndRejectsMalformedValues() {
        String encoded = PasswordUtil.hash("测试");
        assertTrue(PasswordUtil.verify("测试", encoded));
        assertNotEquals(encoded, PasswordUtil.hash("测试"));
        assertFalse(PasswordUtil.verify("测试", "pbkdf2_sha256$600000$?$?"));
        assertFalse(PasswordUtil.verify("测试", null));
    }
}
