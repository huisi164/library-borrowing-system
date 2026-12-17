package com.example.library.service;

import com.example.library.dao.impl.JdbcReportDao;
import com.example.library.dto.LoanReport;
import com.example.library.exception.ValidationException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

/** 管理员可维护统计区间，不能通过报表修改借还事实。 */
public final class ReportService {
    private final JdbcReportDao dao = new JdbcReportDao();
    public record Summary(LoanReport overview, List<LoanReport> rows, long number, long pages) {}

    public Summary list(String page) {
        long requested = BookService.parsePage(page);
        long pages = Math.max(1, (dao.count() + 9) / 10);
        long number = Math.min(requested, pages);
        LocalDate today = LocalDate.now(BorrowRecordService.BUSINESS_ZONE);
        return new Summary(dao.overview(today), dao.page(today, 10, (number - 1) * 10), number, pages);
    }

    public void change(String action, String id, String name, String from, String to) {
        if ("delete".equals(action)) {
            dao.delete(CatalogService.positive(id, "报表编号"));
            return;
        }
        if (!"create".equals(action) && !"update".equals(action)) {
            throw new ValidationException("请选择有效的报表操作", "action");
        }
        Long key = "create".equals(action) ? null : CatalogService.positive(id, "报表编号");
        LocalDate start = date(from);
        LocalDate end = date(to);
        if (start.isAfter(end)) throw new ValidationException("起始日不能晚于结束日", "start");
        dao.save(key, CatalogService.name(name), start, end);
    }

    static LocalDate date(String raw) {
        try {
            LocalDate date = LocalDate.parse(raw == null ? "" : raw);
            if (date.getYear() >= 1000 && date.getYear() <= 9999) return date;
        } catch (DateTimeParseException ignored) {
            // 所有非法日期都给出同一格式提示。
        }
        throw new ValidationException("请填写有效日期，格式为年-月-日", "date");
    }
}
