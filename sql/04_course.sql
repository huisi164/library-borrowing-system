-- 只对已应用 03 的四表库执行一次。先备份，确认所有借阅人均为 READER。
SET NAMES utf8mb4;
CREATE TABLE readers (
  user_id BIGINT NOT NULL PRIMARY KEY,
  enrolled_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_reader_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE categories (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(40) NOT NULL UNIQUE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 保存统计区间而非可修改的计数。查看时重新计算。
CREATE TABLE loan_reports (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(40) NOT NULL UNIQUE,
  start_date DATE NOT NULL,
  end_date DATE NOT NULL,
  CONSTRAINT ck_report_dates CHECK (start_date <= end_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO readers(user_id) SELECT id FROM users WHERE role='READER';
INSERT INTO categories(name) VALUES ('文学'),('科幻'),('计算机');
ALTER TABLE books ADD category_id BIGINT NULL,
  ADD CONSTRAINT fk_book_category FOREIGN KEY (category_id) REFERENCES categories(id) ON DELETE RESTRICT;
ALTER TABLE borrow_records ADD reminder VARCHAR(160) NULL,
  DROP FOREIGN KEY fk_borrow_user,
  ADD CONSTRAINT fk_record_reader FOREIGN KEY (user_id) REFERENCES readers(user_id) ON DELETE RESTRICT;
ALTER TABLE borrow_record_archive DROP FOREIGN KEY fk_archive_user,
  ADD CONSTRAINT fk_archive_reader FOREIGN KEY (user_id) REFERENCES readers(user_id) ON DELETE RESTRICT;
