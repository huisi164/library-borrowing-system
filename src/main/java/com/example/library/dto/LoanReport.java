package com.example.library.dto;

import java.time.LocalDate;

/** 按借出日期选取记录，统计这批借阅截至查询日的状态。 */
public record LoanReport(long id, String name, LocalDate start, LocalDate end,
                         long total, long readers, long active, long overdue) {
    public long getId() { return id; }
    public String getName() { return name; }
    public LocalDate getStart() { return start; }
    public LocalDate getEnd() { return end; }
    public long getTotal() { return total; }
    public long getReaders() { return readers; }
    public long getActive() { return active; }
    public long getReturned() { return total - active; }
    public long getOverdue() { return overdue; }
}
