package com.example.library.dao;

import com.example.library.dto.BorrowRecordRow;
import com.example.library.entity.BorrowRecord;
import java.sql.Connection;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public interface BorrowRecordDao {
    /** 仅未还且已逾期的记录能附加或撤销留言。 */
    int setReminder(long recordId, String message, LocalDate today);

    int insert(Connection conn, BorrowRecord record);

    Long findBookId(Connection conn, long recordId);

    int markReturned(Connection conn, long recordId, LocalDateTime now);

    /** 事务内按 ID 读取记录，用于编辑前校验借出日期与归还状态。 */
    BorrowRecord findById(Connection conn, long recordId);

    /** 事务内按 ID 锁定记录行（SELECT ... FOR UPDATE），用于归档删除。 */
    BorrowRecord lockById(Connection conn, long recordId);

    /** 仅更新未归还记录的应还日期；WHERE id=? AND returned_at IS NULL。 */
    int updateDueDate(Connection conn, long recordId, LocalDate dueDate);

    /** 将已归还记录写入归档表，返回影响行数。 */
    int archive(Connection conn, BorrowRecord record, LocalDateTime deletedAt);

    /** 按 ID 和已归还条件删除业务表记录，返回影响行数。 */
    int deleteReturned(Connection conn, long recordId);

    /** 编辑表单展示用的单条关联查询。 */
    BorrowRecordRow findRowById(long recordId);

    long countForReader(long userId, String keyword, String status, LocalDate today);

    List<BorrowRecordRow> findPageForReader(long userId, String keyword, String status, LocalDate today,
                                            long offset, int limit);

    long countForAdmin(String keyword, String status, LocalDate today);

    List<BorrowRecordRow> findPageForAdmin(String keyword, String status, LocalDate today,
                                           long offset, int limit);
}
