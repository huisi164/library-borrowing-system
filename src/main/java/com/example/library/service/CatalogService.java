package com.example.library.service;

import com.example.library.dao.impl.JdbcCategoryDao;
import com.example.library.entity.Category;
import com.example.library.exception.ValidationException;
import java.util.List;

/** 分类名称由数据库唯一键兜底，管理页与书目表单共用分类编号校验。 */
public final class CatalogService {
    private final JdbcCategoryDao dao = new JdbcCategoryDao();

    public List<Category> categories() { return dao.all(); }

    public record Page(List<Category> rows, long number, long pages) {}

    public Page list(String page) {
        long requested = BookService.parsePage(page);
        List<Category> all = categories();
        long pages = Math.max(1, (all.size() + 9L) / 10);
        long number = Math.min(requested, pages);
        int offset = (int) ((number - 1) * 10);
        return new Page(all.subList(offset, Math.min(offset + 10, all.size())), number, pages);
    }

    public void change(String action, String id, String name) {
        switch (action == null ? "" : action) {
            case "create" -> dao.create(name(name));
            case "update" -> dao.rename(positive(id, "分类编号"), name(name));
            case "delete" -> dao.delete(positive(id, "分类编号"));
            default -> throw new ValidationException("请选择有效的分类操作", "action");
        }
    }

    static long positive(String raw, String label) {
        if (raw != null && raw.matches("[0-9]{1,19}")) {
            try {
                long n = Long.parseLong(raw);
                if (n > 0) return n;
            } catch (NumberFormatException ignored) {
                // 超出 BIGINT 的输入与非正整数使用相同提示。
            }
        }
        throw new ValidationException(label + "必须是正整数", label);
    }

    static String name(String raw) {
        String value = raw == null ? "" : raw.strip();
        if (value.isEmpty() || value.length() > 40) throw new ValidationException("名称须为 1 至 40 个字符", "name");
        return value;
    }
}
