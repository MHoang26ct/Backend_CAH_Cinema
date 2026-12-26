---
name: verify
description: Dùng khi cần thấy thay đổi chạy đúng trên app thật chứ không chỉ test xanh. Các trường hợp - vừa sửa entity, cah_cinema.sql, application.yml, hoặc luồng ghế, đặt vé, thanh toán, hủy, hoàn tiền, đăng nhập, phân quyền; sắp báo xong một thay đổi như vậy; được yêu cầu chạy app, gọi thử API hay tái hiện lỗi.
---

# Kiểm chứng trên app thật

Script dựng app từ code hiện tại, với Postgres và Redis tạm trong Docker, schema thật `cah_cinema.sql` và dữ liệu thử. Test không thay được việc này: chúng để Hibernate tự tạo bảng, và không test nào khởi động cả app.

Đừng dùng `bootRun` hay `java -jar` ở thư mục gốc: app sẽ nạp `.env` thật (DB, Gmail).

## Lệnh

Mọi lệnh có dạng `bash .claude/skills/verify/verify.sh <lệnh>`:

| Lệnh | Việc |
|---|---|
| `up` | Build, dựng DB và Redis, so cột entity với schema, chạy app ở `http://127.0.0.1:18080` (khoảng 15 giây) |
| `smoke` | Đi hết luồng giành ghế, đặt vé, trả tiền VNPay giả, bán tại quầy, hủy; in ✓/✗ kèm số liệu thật |
| `token khach-a` | Lấy access token. Có `khach-a`, `khach-b`, `nhan-vien`, `admin` |
| `sql "SELECT ..."` | Đọc DB tạm |
| `logs 80` | Xem cuối log của app |
| `down` | Tắt app, xóa DB và Redis tạm |

## Các bước
1. `up`. Dừng ở đây nếu báo thiếu cột hoặc app không khởi động được: đó là lỗi thật.
2. `smoke`, để biết luồng bán vé còn nguyên.
3. Gọi đúng phần vừa sửa, cả trường hợp được phép lẫn bị từ chối, rồi xem dữ liệu đã ghi bằng `sql`:
   ```bash
   T=$(bash .claude/skills/verify/verify.sh token khach-a)
   curl -s -H "Authorization: Bearer $T" http://127.0.0.1:18080/api/v1/users/me
   ```
4. Sửa code thì chạy lại `up`; mỗi lần `up` là DB mới.
5. `down`.

Báo lại: đã gọi gì, kết quả thật nhận được, phần nào chưa kiểm chứng. Có dòng ✗ thì nêu ra, đừng sửa `smoke.py` cho qua; chỉ sửa nó khi hành vi mới là điều người dùng yêu cầu.

## Không kiểm chứng được ở đây
Gửi mail (outbox đang tắt), trang thanh toán và API hoàn tiền thật của VNPay/MoMo, đăng nhập Google, Stripe (đã có skill `cinema-stripe-sandbox`). Migration cũng không được chạy thử: DB tạm luôn tạo từ `cah_cinema.sql`.
