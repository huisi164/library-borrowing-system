package com.example.library.dao;

import com.example.library.entity.User;

public interface UserDao {
    User findByUsername(String username);
}
