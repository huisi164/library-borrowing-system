-- 已有七表且含 cover_jpeg 时只执行一次。先备份，勿运行重置脚本。
SET NAMES utf8mb4;
-- 旧的已归还记录不参与新规则的加分，避免追溯历史。
ALTER TABLE books
  ADD isbn VARCHAR(13) NULL,
  ADD publisher VARCHAR(120) NULL,
  ADD published_on DATE NULL,
  ADD min_score TINYINT NOT NULL DEFAULT 1,
  ADD CONSTRAINT ck_min_score CHECK (min_score BETWEEN 0 AND 5),
  ADD UNIQUE KEY uk_isbn (isbn);
ALTER TABLE readers
  ADD credit TINYINT NOT NULL DEFAULT 3,
  ADD streak TINYINT NOT NULL DEFAULT 0,
  ADD loan_code CHAR(10) CHARACTER SET ascii COLLATE ascii_bin NULL,
  ADD UNIQUE KEY uk_code (loan_code),
  ADD CHECK (credit BETWEEN 1 AND 5),
  ADD CHECK (streak BETWEEN 0 AND 4);
ALTER TABLE borrow_records
  ADD renewals TINYINT NOT NULL DEFAULT 0,
  ADD penalized BOOLEAN NOT NULL DEFAULT FALSE,
  ADD credit_settled BOOLEAN NOT NULL DEFAULT FALSE,
  ADD CHECK (renewals BETWEEN 0 AND 2),
  ADD INDEX idx_due (returned_at,due_date);
UPDATE borrow_records SET credit_settled=1 WHERE returned_at IS NOT NULL;
CREATE TABLE pickup_holds (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  book_id BIGINT NOT NULL,
  created_at DATETIME NOT NULL,
  expires_at DATETIME NOT NULL,
  UNIQUE KEY uk_hold(user_id,book_id),
  INDEX idx_expiry(expires_at),
  FOREIGN KEY(user_id) REFERENCES readers(user_id) ON DELETE RESTRICT,
  FOREIGN KEY(book_id) REFERENCES books(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE messages (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  recipient BIGINT NOT NULL,
  sender BIGINT NULL,
  body VARCHAR(800) NOT NULL,
  event_key VARCHAR(96) CHARACTER SET ascii COLLATE ascii_bin NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  read_at DATETIME NULL,
  hidden BOOLEAN NOT NULL DEFAULT FALSE,
  UNIQUE KEY uk_delivery(recipient,event_key),
  INDEX idx_sent(sender,id),
  INDEX idx_inbox(recipient,hidden,id),
  FOREIGN KEY (recipient) REFERENCES users(id) ON DELETE CASCADE,
  FOREIGN KEY (sender) REFERENCES users(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
