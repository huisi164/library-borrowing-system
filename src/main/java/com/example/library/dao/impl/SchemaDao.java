package com.example.library.dao.impl;

import java.sql.Connection;
import java.sql.SQLException;

/** 启动时只校验所需表和列，不建库、不重跑迁移。 */
public final class SchemaDao {
    private SchemaDao() {}

    public static void verify(Connection conn) throws SQLException {
        try (var check = conn.prepareStatement("""
                SELECT u.role,r.loan_code,r.credit,r.streak,b.cover_jpeg,b.isbn,b.publisher,b.published_on,
                       b.min_score,l.renewals,l.penalized,l.credit_settled,h.expires_at,m.event_key,
                       m.hidden,m.read_at,a.record_id,c.name,p.start_date
                FROM users u,readers r,books b,borrow_records l,pickup_holds h,messages m,
                     borrow_record_archive a,categories c,loan_reports p WHERE 1=0
                """)) {
            check.executeQuery().close();
        }
    }
}
