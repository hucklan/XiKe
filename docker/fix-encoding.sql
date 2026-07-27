-- ============================================================
-- 修复 tb_subscription_plan 表中文名 UTF-8 双重编码问题
-- 执行方式: docker exec -i xike-mysql mysql -uroot -p${DB_PASSWORD} media_matrix < docker/fix-encoding.sql
-- ============================================================
SET NAMES utf8mb4;
UPDATE tb_subscription_plan SET name = '体验单次包' WHERE id = 1;
UPDATE tb_subscription_plan SET name = '标准月卡'   WHERE id = 2;
UPDATE tb_subscription_plan SET name = '高级专业版' WHERE id = 3;
SELECT id, name FROM tb_subscription_plan;
