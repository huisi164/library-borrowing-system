package com.example.library.dao;

import com.example.library.dto.BorrowRecordRow;
import com.example.library.entity.BorrowRecord;
import java.sql.Connection;
import java.time.LocalDateTime;
import java.util.List;

public interface BorrowRecordDao {
    int insert(Connection conn, BorrowRecord record);

    Long findBookId(Connection conn, long recordId);

    int markReturned(Connection conn, long recordId, LocalDateTime now);

    List<BorrowRecordRow> findByUser(long userId);

    List<BorrowRecordRow> findAll();
}
