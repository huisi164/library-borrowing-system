package com.example.library.dto;

import com.example.library.entity.Publication;
import java.io.Serializable;
import java.util.List;

/** 预览和确认共用服务端记录，客户端只提交一次性预览编号。 */
public record BookImport(List<Line> lines) implements Serializable {
    public BookImport {
        lines = List.copyOf(lines);
    }

    public enum Status { ADD, SKIP, ERROR }

    public record Input(int number, String title, String author, String category, String copies,
                        String error, String isbn, String publisher, String publishedOn, String minScore) {
        public Input(int number, String title, String author, String category, String copies, String error) {
            this(number, title, author, category, copies, error, "", "", "", "");
        }
    }

    public record Line(int number, String title, String author, String category, Long categoryId,
                       String copies, Status status, String message, Publication data) implements Serializable {
        // 用户确认时必须使用预览当时的资料，不能被外部的 Setter 修改。
        public Line { data = new Publication(data); }
        @Override public Publication data() { return new Publication(data); }

        public boolean add() { return status == Status.ADD; }
        public boolean error() { return status == Status.ERROR; }
        public int quantity() { return Integer.parseInt(copies); }
    }

    public long additions() { return lines.stream().filter(Line::add).count(); }
    public long errors() { return lines.stream().filter(Line::error).count(); }
    public long skipped() { return lines.size() - additions() - errors(); }
    public long copies() { return lines.stream().filter(Line::add).mapToLong(Line::quantity).sum(); }
    public boolean ready() { return errors() == 0 && additions() > 0; }
}
