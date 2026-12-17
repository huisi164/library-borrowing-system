package com.example.library.dto;

import java.util.List;

/** 同一筛选条件下的借阅记录单页结果与分页信息。 */
public final class BorrowRecordPage {
    public static final int SIZE = 10;

    private final List<BorrowRecordView> records;
    private final long total;
    private final long number;
    private final long pages;
    private final String keyword;
    private final String status;

    public BorrowRecordPage(List<BorrowRecordView> records, long total, long number, long pages,
                            String keyword, String status) {
        this.records = records;
        this.total = total;
        this.number = number;
        this.pages = pages;
        this.keyword = keyword;
        this.status = status;
    }

    public static long pageCount(long total) {
        return total == 0 ? 1 : (total - 1) / SIZE + 1;
    }

    public List<BorrowRecordView> getRecords() { return records; }
    public long getTotal() { return total; }
    public long getNumber() { return number; }
    public long getPages() { return pages; }
    public String getKeyword() { return keyword; }
    public String getStatus() { return status; }
}
