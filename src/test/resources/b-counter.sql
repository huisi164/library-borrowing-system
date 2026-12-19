-- 仅在独立空库执行 01、02 后一次性导入。用固定主键防止重复叠加，遇错立即停止。
START TRANSACTION;
SET @now_b = UTC_TIMESTAMP() + INTERVAL 8 HOUR;
INSERT INTO books(id,title,author,total_copies,available_copies,category_id,min_score,is_active) VALUES
 (101,'书单样例01','甲',1,1,3,1,1),
 (102,'书单样例02','甲',1,1,3,1,1),
 (103,'书单样例03','甲',1,1,3,1,1),
 (104,'书单样例04','甲',1,1,3,1,1),
 (105,'书单样例05','甲',1,1,3,5,1),
 (106,'书单样例06','甲',1,1,3,0,1),
 (107,'书单样例07','乙',1,0,3,1,1),
 (108,'书单样例08','乙',2,1,3,1,1),
 (109,'书单样例09','乙',1,1,3,1,1),
 (110,'书单样例10','乙',1,0,3,1,1),
 (111,'书单样例11','乙',1,0,3,1,1),
 (112,'书单样例12','乙',1,1,3,1,0);
UPDATE books SET publisher='青禾出版社',published_on='2024-02-29' WHERE id BETWEEN 101 AND 112;
UPDATE books SET title=CONCAT(title,REPEAT('数据库原理与应用',12)) WHERE id=104;
INSERT INTO borrow_records(user_id,book_id,borrowed_at,due_date,returned_at) VALUES
 (2,111,@now_b,DATE(@now_b)+INTERVAL 14 DAY,NULL),
 (2,109,@now_b-INTERVAL 2 DAY,DATE(@now_b)+INTERVAL 12 DAY,@now_b),
 (3,107,@now_b,DATE(@now_b)+INTERVAL 14 DAY,NULL);
-- 108 模拟已过期但清理尚未执行，仍占一册。书单读取不释放库存。
INSERT INTO pickup_holds(user_id,book_id,created_at,expires_at) VALUES
 (2,110,@now_b,@now_b+INTERVAL 48 HOUR),
 (2,108,@now_b-INTERVAL 49 HOUR,@now_b-INTERVAL 1 HOUR);
INSERT INTO borrow_record_archive(record_id,user_id,book_id,borrowed_at,due_date,returned_at,deleted_at)
 VALUES(10001,3,103,@now_b-INTERVAL 2 DAY,DATE(@now_b),@now_b,@now_b);
INSERT INTO messages(recipient,body) VALUES(2,'书单演示');
COMMIT;
