-- DEF-UI-63: mốc hạng thành viên theo tổng chi tiêu, GOLD từ 10.000.000đ, DIAMOND từ 20.000.000đ
-- (trước đây khoảng 20 triệu và 60 triệu). Nâng hạng cho tài khoản đã đạt mốc mới.
--
-- Chạy sau khi backend mới đã khởi động, để không có giao dịch nào tính lại hạng theo mốc cũ.
-- Chỉ nâng, không hạ hạng ai; chạy lại nhiều lần vẫn an toàn.
BEGIN;

UPDATE users
SET rank_level = 'DIAMOND'
WHERE total_paid >= 20000000
  AND rank_level <> 'DIAMOND'
  AND account_type = 'REGISTERED';

UPDATE users
SET rank_level = 'GOLD'
WHERE total_paid >= 10000000
  AND total_paid < 20000000
  AND rank_level = 'SILVER'
  AND account_type = 'REGISTERED';

COMMIT;
