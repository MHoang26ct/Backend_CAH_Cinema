# 9. Hồ sơ người dùng

Các endpoint dưới đây yêu cầu JWT hợp lệ.

| Method | Endpoint | Mô tả |
| --- | --- | --- |
| `GET` | `/api/v1/users/me` | Profile người dùng hiện tại và các booking gần đây (`recentInvoices`) |
| `GET` | `/api/v1/users/me/bookings` | Toàn bộ booking của người dùng, có phân trang |
| `PATCH` | `/api/v1/users/me` | Cập nhật một phần profile |

## Cập nhật profile

Các field request đều tùy chọn; chỉ field được gửi mới được cập nhật:

| Field | Ràng buộc |
| --- | --- |
| `name` | 2–100 ký tự nếu có |
| `email` | đúng định dạng email nếu có |
| `phone` | 9–11 ký tự nếu có |
| `avatarUrl` | không có ràng buộc validation ở DTO |

Các endpoint trả `ApiResponse`.

## Hạng thành viên

| Hạng | Tổng chi tiêu (`totalPaid`) | Giảm giá |
| --- | --- | --- |
| `SILVER` | dưới 10.000.000đ | 2% |
| `GOLD` | từ 10.000.000đ | 3% |
| `DIAMOND` | từ 20.000.000đ | 5% |

Thông tin user có `rankLevel`, `nextRankLevel` (hạng kế tiếp) và `nextRankMinTotalPaid` (tổng chi tiêu cần đạt để lên hạng đó). Hai trường sau là `null` khi đã ở `DIAMOND`. Client hiển thị mốc này, không ghi cứng.

**Triển khai:** sau khi chạy backend mới, chạy `migrations/20261225_07_rank_thresholds.sql` một lần để nâng hạng các tài khoản đã đạt mốc.

## Booking gần đây (`recentInvoices`)

Gồm tối đa 5 vé còn hiệu lực (`PAID`, `CHECKED_IN`, `REFUNDED`), 5 booking đã hủy và 5 booking chờ thanh toán hoặc hết hạn (`PENDING`, `EXPIRED`), xếp theo thời điểm đặt, mới nhất trước. Booking `CANCELLED` chỉ có mặt khi đã phát hành vé (tức là đã thanh toán rồi mới hủy).

## Toàn bộ booking (`GET /api/v1/users/me/bookings`)

Query `page` (mặc định `0`) và `size` (mặc định `10`, tối đa `100`). `data` là `Page`: danh sách ở `content`, kèm `totalElements`, `totalPages`, `number`, `size`, `last`. Trả booking ở mọi trạng thái, kể cả booking bị hủy khi chưa thanh toán, mới đặt trước.

## Cấu trúc một booking

Hai danh sách trên dùng chung cấu trúc: booking, suất chiếu, `seats`, `foods`, `foodTotalPrice` và thông tin hoàn tiền.

- Booking chưa phát hành vé (`PENDING`, `EXPIRED`) lấy ghế và đồ ăn từ bản nháp. Bản nháp của booking hết hạn bị xóa sau 30 ngày; khi đó `seats` và `foods` là mảng rỗng.
- `refundAmount`, `refundStatus`: khoản hoàn do khách hủy vé hoặc rạp hủy suất; cả hai là `null` nếu không có tiền phải hoàn. `refundStatus` nhận `REQUESTED`, `PROCESSING`, `UNKNOWN`, `REVIEW_REQUIRED`, `FAILED` (chưa hoàn xong) hoặc `SUCCEEDED` (đã hoàn).
