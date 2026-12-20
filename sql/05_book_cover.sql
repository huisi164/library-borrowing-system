-- 仅用于已有七表、books 尚无 cover_jpeg 列的库。先备份并核对 SELECT DATABASE()。
-- 使用新版 01 建表时已包含本列，无需再执行。
ALTER TABLE books ADD COLUMN cover_jpeg MEDIUMBLOB NULL AFTER author;
