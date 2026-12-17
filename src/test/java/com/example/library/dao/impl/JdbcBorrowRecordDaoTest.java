package com.example.library.dao.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class JdbcBorrowRecordDaoTest {
    @Test
    void escapeLikeEscapesEscapeCharFirstThenWildcards() {
        assertEquals("!!!%!_", JdbcBorrowRecordDao.escapeLike("!%_"));
        assertEquals("100!%!_!!", JdbcBorrowRecordDao.escapeLike("100%_!"));
        assertEquals("普通书名", JdbcBorrowRecordDao.escapeLike("普通书名"));
    }
}
