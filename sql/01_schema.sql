SET NAMES utf8mb4;

-- 在选定的空数据库中执行。先建用户和图书，再建立引用它们的借阅记录。
CREATE TABLE users (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(50) NOT NULL,
  password_hash VARCHAR(255) NOT NULL,
  role VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  CONSTRAINT uk_users_username UNIQUE (username),
  CONSTRAINT ck_users_role CHECK (role IN ('ADMIN', 'READER'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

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

CREATE TABLE books (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  category_id BIGINT NULL,
  CONSTRAINT fk_book_category FOREIGN KEY (category_id) REFERENCES categories(id) ON DELETE RESTRICT,
  title VARCHAR(200) NOT NULL,
  author VARCHAR(100) NOT NULL,
  cover_jpeg MEDIUMBLOB NULL,
  total_copies INT NOT NULL,
  available_copies INT NOT NULL,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  CONSTRAINT ck_books_copies CHECK (
    total_copies > 0 AND available_copies BETWEEN 0 AND total_copies
  ),
  CONSTRAINT ck_books_active CHECK (is_active IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE borrow_records (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  book_id BIGINT NOT NULL,
  borrowed_at DATETIME NOT NULL,
  due_date DATE NOT NULL,
  returned_at DATETIME NULL,
  reminder VARCHAR(160) NULL,
  -- 归还后此列为 NULL，读者可以再次借同一本书并保留历史记录。
  active_book_id BIGINT GENERATED ALWAYS AS (
    CASE WHEN returned_at IS NULL THEN book_id ELSE NULL END
  ) STORED,
  CONSTRAINT uk_borrow_active_book UNIQUE (user_id, active_book_id),
  KEY idx_borrow_user_date (user_id, borrowed_at, id),
  KEY idx_borrow_book (book_id),
  CONSTRAINT fk_borrow_user FOREIGN KEY (user_id) REFERENCES readers(user_id)
    ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_borrow_book FOREIGN KEY (book_id) REFERENCES books(id)
    ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 删除已归还记录前先保存快照。保留读者和图书外键，不依赖即将删除的业务行。
CREATE TABLE IF NOT EXISTS borrow_record_archive (
  record_id BIGINT NOT NULL PRIMARY KEY,
  user_id BIGINT NOT NULL,
  book_id BIGINT NOT NULL,
  borrowed_at DATETIME NOT NULL,
  due_date DATE NOT NULL,
  returned_at DATETIME NOT NULL,
  deleted_at DATETIME NOT NULL,
  CONSTRAINT fk_archive_user FOREIGN KEY (user_id) REFERENCES readers(user_id)
    ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_archive_book FOREIGN KEY (book_id) REFERENCES books(id)
    ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
