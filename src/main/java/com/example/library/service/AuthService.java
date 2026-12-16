package com.example.library.service;

import com.example.library.dao.UserDao;
import com.example.library.dto.LoginUser;
import com.example.library.entity.User;
import com.example.library.util.PasswordUtil;

public final class AuthService {
    private final UserDao users;

    public AuthService(UserDao users) {
        this.users = users;
    }

    public LoginUser authenticate(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isEmpty()) return null;
        String name = username.strip();
        if (name.codePointCount(0, name.length()) > 50) return null;
        User user = users.findByUsername(name);
        if (user == null || !PasswordUtil.verify(password, user.getPasswordHash())) return null;
        return new LoginUser(user.getId(), user.getUsername(), user.getRole());
    }
}
