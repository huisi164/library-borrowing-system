package com.example.library.service;

import com.example.library.dao.ReaderDao;
import com.example.library.dto.LoginUser;
import com.example.library.entity.Role;
import com.example.library.exception.BusinessException;
import com.example.library.exception.NotFoundException;
import com.example.library.util.PasswordUtil;
import java.util.List;

public final class ReaderService {
    private static final int SIZE = 10;
    private final ReaderDao readers;

    public ReaderService(ReaderDao readers) {
        this.readers = readers;
    }

    private static String username(String raw) {
        String name = raw == null ? "" : raw.strip();
        if (name.isEmpty() || name.codePointCount(0, name.length()) > 50) {
            throw new BusinessException("用户名须为 1 至 50 个字符，不能只填空格。");
        }
        return name;
    }

    public void register(String raw, String password, String confirm) {
        String name = username(raw);
        int length = password == null ? 0 : password.codePointCount(0, password.length());
        if (length < 8 || length > 64 || password.isBlank()) {
            throw new BusinessException("密码须为 8 至 64 个字符，不能只填空格。");
        }
        if (!password.equals(confirm)) throw new BusinessException("两次输入的密码不一致，请重新输入。");
        readers.create(name, PasswordUtil.hash(password));
    }

    public LoginUser requireReader(long id) {
        LoginUser reader = readers.find(id);
        if (reader == null || reader.getRole() != Role.READER) throw new NotFoundException("找不到该读者");
        return reader;
    }

    public void rename(long id, String raw) {
        requireReader(id);
        if (!readers.rename(id, username(raw))) throw new NotFoundException("找不到该读者");
    }

    public void delete(long id, long operatorId) {
        if (id == operatorId) throw new BusinessException("不能删除当前登录账号。");
        requireReader(id);
        if (!readers.delete(id)) throw new NotFoundException("找不到该读者");
    }

    public static long positive(String value, String field) {
        if (value != null && value.matches("[0-9]+")) {
            try {
                long n = Long.parseLong(value);
                if (n > 0) return n;
            } catch (NumberFormatException ignored) {
                // 超出 long 范围同样是无效输入。
            }
        }
        throw new BusinessException(field + "必须是有效的正整数。");
    }

    public record Page(List<LoginUser> items, String keyword, long total, long number, long pages) {}

    public Page search(String raw, String page) {
        String keyword = raw == null ? "" : raw.strip();
        if (keyword.codePointCount(0, keyword.length()) > 100) throw new BusinessException("搜索词不能超过 100 个字符。");
        long requested = page == null ? 1 : positive(page, "页码");
        long total = readers.count(keyword);
        long pages = total == 0 ? 1 : (total - 1) / SIZE + 1;
        long number = Math.min(requested, pages);
        return new Page(readers.page(keyword, SIZE, (number - 1) * SIZE), keyword, total, number, pages);
    }
}
