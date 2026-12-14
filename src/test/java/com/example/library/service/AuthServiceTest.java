package com.example.library.service;

import com.example.library.entity.Role;
import com.example.library.entity.User;
import com.example.library.util.PasswordUtil;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AuthServiceTest {
    private final User reader = new User(17L, "reader", PasswordUtil.hash("demo"), Role.READER);
    private final AuthService auth = new AuthService(name -> "reader".equals(name) ? reader : null);

    @Test
    void acceptsMatchingAccount() {
        var login = auth.authenticate(" reader ", "demo");
        assertEquals(17L, login.getId());
        assertEquals("reader", login.getUsername());
        assertEquals(Role.READER, login.getRole());
    }

    @Test
    void rejectsInvalidCredentials() {
        assertNull(auth.authenticate("unknown", "demo"));
        assertNull(auth.authenticate("reader", "wrong"));
        assertNull(auth.authenticate("reader", null));
        assertNull(auth.authenticate(null, "demo"));
        assertNull(auth.authenticate(" ", "demo"));
    }
}
