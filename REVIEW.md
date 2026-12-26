# Hướng dẫn review

Thất bại ở dự án này nghĩa là: tính sai tiền vé hoặc tiền hoàn, bán một ghế hai lần, khách trả tiền mà không có vé, lộ dữ liệu khách.

## Mức rủi ro (theo thay đổi, không theo người viết; phân vân thì chọn mức cao hơn)

| Mức | Ví dụ | Cách review |
|---|---|---|
| Thấp | Docs, nội dung chữ, CSS | CI xanh, tự lướt diff |
| Vừa | Tính năng, sửa bug thông thường | Thêm một lượt `/code-review medium` |
| Cao | `modules/{payment,booking,seat,voucher,auth}`, `common/sercurity`, `migrations/`, `cah_cinema.sql`, `deploy.sh`, `.github/workflows/`, và chính bộ kiểm tra (`scripts/check.sh`, `.claude/`) | `/code-review high`, `/security-review`, kết quả skill `verify`, và người đọc từng dòng |

## Báo cáo
- Mở đầu bằng số lỗi tìm được. Không có thì nói thẳng là không có.
- Mỗi lỗi cần: file và dòng, tình huống cụ thể gây lỗi, hậu quả. Không đoán từ tên hàm.
- Xếp theo mức nghiêm trọng. Lỗi có sẵn từ trước thì ghi rõ là có sẵn.
- Cùng một loại lỗi thì gộp lại và liệt kê mọi chỗ bị.
- Tối đa 3 góp ý nhỏ. Bỏ qua style mà linter đã lo.
- Review lại thì chỉ xem phần vừa sửa, không nhắc lại lỗi đã báo.

## Bỏ qua
Lockfile, file sinh tự động, `dist/`, `build/`, `target/`, `coverage/`, ảnh và snapshot.
