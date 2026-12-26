# Backend Cinema

API đặt vé cho hệ thống rạp CAH Cinema. Spring Boot 3.2, Java 17, PostgreSQL, Redis. Quy tắc nghiệp vụ ở `SRS.md`, mô tả API ở `docs/api/`.

## Lệnh
- `scripts/check.sh quick`: biên dịch và unit test, khoảng 10 giây, không cần Docker (hook tự chạy khi Claude dừng)
- `scripts/check.sh full`: mọi test và build, khoảng 30 giây, cần Docker (giống CI)
- Xem thay đổi chạy trên app thật: dùng skill `verify`

## Cách làm việc
- Báo "xong" thì kèm lệnh đã chạy và kết quả thật. Chưa kiểm tra được phần nào thì nói rõ.
- Sửa bug: viết test tái hiện lỗi trước, sửa nguyên nhân gốc, rồi thêm một dòng vào `LESSONS.md`.
- Giữ thay đổi nhỏ, một mục đích. Không sửa lan sang code không liên quan.
- Chỉ review khi nhánh đã xong và `check.sh full` đã qua. Chọn mức theo bảng rủi ro trong `REVIEW.md`.
- Tối đa 2 vòng review; vòng 2 chỉ xem phần vừa sửa. Vẫn còn lỗi nghiêm trọng thì dừng và xem lại thiết kế cùng người dùng.

## Quy ước riêng
- Đừng chạy app ở thư mục gốc (`bootRun`, `java -jar`): nó tự nạp `.env` thật, gồm cả DB và Gmail. Skill `verify` chạy app với DB tạm và giá trị giả.
- Đổi entity thì sửa cả `cah_cinema.sql` (cho DB mới) và thêm một file vào `migrations/` (cho DB đang chạy). Test để Hibernate tự tạo bảng nên vẫn xanh khi hai bên lệch nhau.
- Đổi endpoint thì sửa `docs/api/` trong cùng thay đổi.
- Giá vé, hoàn tiền, phân quyền mà `SRS.md` không nói rõ thì hỏi, đừng tự chọn.
- Push và merge được, không cần hỏi. Deploy chỉ xảy ra khi người dùng tự chạy `deploy.sh`. Workflow CD trên GitHub chưa có secret nên luôn đỏ sau khi merge vào `main`; đó không phải lỗi do thay đổi của bạn.
