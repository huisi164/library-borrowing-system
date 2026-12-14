package com.example.library.dto;

import com.example.library.entity.Role;
import java.io.Serializable;

public final class LoginUser implements Serializable {
    private static final long serialVersionUID = 1L;
    private final long id;
    private final String username;
    private final Role role;

    public LoginUser(long id, String username, Role role) {
        this.id = id;
        this.username = username;
        this.role = role;
    }

    public long getId() { return id; }
    public String getUsername() { return username; }
    public Role getRole() { return role; }
}
