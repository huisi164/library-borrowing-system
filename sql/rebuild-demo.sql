-- 仅用于可丢弃的 library_demo_db。必须在项目根目录运行 mysql 客户端。
CREATE DATABASE IF NOT EXISTS library_demo_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE library_demo_db;
SOURCE sql/99_reset_demo.sql
SOURCE sql/01_schema.sql
SOURCE sql/02_seed.sql
