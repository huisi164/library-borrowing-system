package com.example.library.dao;

import com.example.library.dto.LoginUser;
import java.util.List;

public interface ReaderDao {
    LoginUser find(long id);
    void create(String username, String passwordHash);
    boolean rename(long id, String username);
    boolean delete(long id);
    long count(String keyword);
    List<LoginUser> page(String keyword, int size, long offset);
}
