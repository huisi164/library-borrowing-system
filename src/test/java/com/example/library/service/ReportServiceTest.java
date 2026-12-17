package com.example.library.service;

import com.example.library.exception.ValidationException;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ReportServiceTest {
    @Test
    void rejectsInvalidDatesAndReversedRange() {
        assertEquals(LocalDate.of(2024, 2, 29), ReportService.date("2024-02-29"));
        assertThrows(ValidationException.class, () -> ReportService.date("2025-02-29"));
        assertThrows(ValidationException.class, () -> ReportService.date("0001-01-01"));
        assertThrows(ValidationException.class, () -> new ReportService()
                .change("create", null, "倒序", "2026-03-02", "2026-03-01"));
    }
}
