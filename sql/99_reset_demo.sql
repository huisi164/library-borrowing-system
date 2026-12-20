SET NAMES utf8mb4;

-- 仅在确认演示数据可以丢弃后由管理员执行。随后按顺序导入 01 和 02。
DROP TABLE IF EXISTS library_demo_db.messages;
DROP TABLE IF EXISTS library_demo_db.pickup_holds;
DROP TABLE IF EXISTS library_demo_db.borrow_record_archive;
DROP TABLE IF EXISTS library_demo_db.borrow_records;
DROP TABLE IF EXISTS library_demo_db.books;
DROP TABLE IF EXISTS library_demo_db.categories;
DROP TABLE IF EXISTS library_demo_db.readers;
DROP TABLE IF EXISTS library_demo_db.loan_reports;
DROP TABLE IF EXISTS library_demo_db.users;
