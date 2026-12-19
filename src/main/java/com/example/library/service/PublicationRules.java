package com.example.library.service;

import com.example.library.entity.Publication;
import com.example.library.exception.ValidationException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/** 管理表单和 Excel 共用。null 表示旧表单未提交，空文本表示清空选填项。 */
final class PublicationRules {
    private PublicationRules() {}

    static Publication parse(String isbn, String publisher, String date, String score, Publication original) {
        String code = isbn == null ? original.isbn() : isbn(isbn);
        String press = publisher == null ? original.publisher() : publisher.strip();
        if (press != null) {
            if (press.codePointCount(0, press.length()) > 120)
                throw new ValidationException("出版社不能超过 120 字", "publisher");
            if (press.isEmpty()) press = null;
        }
        LocalDate day = original.publishedOn();
        if (date != null) {
            String value = date.strip();
            try {
                day = value.isEmpty() ? null : LocalDate.parse(value);
            } catch (DateTimeParseException e) {
                throw invalidDate();
            }
            if (day != null && (day.getYear() < 1000 || day.getYear() > 9999)) throw invalidDate();
        }
        int min = original.minScore();
        if (score != null) {
            if (!score.strip().matches("[0-5]"))
                throw new ValidationException("最低分须为 0 至 5 的整数", "minScore");
            min = Integer.parseInt(score.strip());
        }
        return new Publication(code, press, day, min);
    }

    private static ValidationException invalidDate() {
        return new ValidationException("出版日期无效，请按 yyyy-MM-dd 填写", "publishedOn");
    }

    static String isbn(String raw) {
        if (raw.isBlank()) return null;
        String code = Publication.compact(raw);
        boolean ten = code.matches("[0-9]{9}[0-9X]");
        if (!ten && !code.matches("97[89][0-9]{10}"))
            throw new ValidationException("请输入 ISBN-10 或以 978、979 开头的 ISBN-13", "isbn");
        // 含校验位的加权和应整除 11（10 位）或 10（13 位）。
        int sum = 0;
        for (int i = 0; i < code.length(); i++) {
            int digit = code.charAt(i) == 'X' ? 10 : code.charAt(i) - '0';
            int weight = ten ? 10 - i : (i % 2 == 0 ? 1 : 3);
            sum += digit * weight;
        }
        if (sum % (ten ? 11 : 10) != 0) throw new ValidationException("ISBN 校验位错误", "isbn");
        return code;
    }
}
