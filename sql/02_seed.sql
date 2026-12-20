SET NAMES utf8mb4;

START TRANSACTION;

-- 仅供本地演示：admin / admin123，reader1 和 reader2 / reader123。
INSERT INTO users (id, username, password_hash, role) VALUES
  (1, 'admin',   'pbkdf2_sha256$600000$3xEXVjCCg42UH8b1nkLD8w==$oYUBFvRMarq9PiPyTUhHS3Ozkg/m2mCVSUXAJ6QMdW4=', 'ADMIN'),
  (2, 'reader1', 'pbkdf2_sha256$600000$qpUoNwbD/vIhPry1PB93gw==$pC82MhP0xR+rIguq0epQ5AXA1ylvaYnm8PjoFoOXq5g=', 'READER'),
  (3, 'reader2', 'pbkdf2_sha256$600000$78S1A9KW56Z06bXPZKt9Kg==$Z0kUqSw/C+8PYmKfX2rObbMEXvOiPoP09FYbJ11Ovsc=', 'READER');

INSERT INTO readers(user_id) SELECT id FROM users WHERE role='READER';
INSERT INTO categories(id,name) VALUES (1,'文学'), (2,'科幻'), (3,'计算机');

-- 前两本分别用于最后一册和重复借阅测试。第三本预借出一册。
INSERT INTO books (id, title, author, total_copies, available_copies, is_active, category_id) VALUES
  (1, '三体', '刘慈欣', 1, 1, TRUE, 2),
  (2, '活着', '余华', 2, 2, TRUE, 1),
  (3, '平凡的世界', '路遥', 3, 2, TRUE, 1);

-- 生成按上海时间计算的演示借阅日期，便于每次空库导入后使用。
SET @demo_borrowed_at = UTC_TIMESTAMP() + INTERVAL 8 HOUR - INTERVAL 1 DAY;
INSERT INTO borrow_records (id, user_id, book_id, borrowed_at, due_date, returned_at) VALUES
  (1, 2, 3, @demo_borrowed_at, DATE_ADD(DATE(@demo_borrowed_at), INTERVAL 14 DAY), NULL);

COMMIT;
