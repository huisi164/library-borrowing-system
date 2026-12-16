-- 仅供已有三表的库升级。先备份并核对 SELECT DATABASE()，不重复导入种子。
SET NAMES utf8mb4;

-- 删除已归还记录前先保存快照。保留读者和图书外键，不依赖即将删除的业务行。
CREATE TABLE IF NOT EXISTS borrow_record_archive (
  record_id BIGINT NOT NULL PRIMARY KEY,
  user_id BIGINT NOT NULL,
  book_id BIGINT NOT NULL,
  borrowed_at DATETIME NOT NULL,
  due_date DATE NOT NULL,
  returned_at DATETIME NOT NULL,
  deleted_at DATETIME NOT NULL,
  CONSTRAINT fk_archive_user FOREIGN KEY (user_id) REFERENCES users(id)
    ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_archive_book FOREIGN KEY (book_id) REFERENCES books(id)
    ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
