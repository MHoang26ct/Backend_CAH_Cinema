# 4. Lịch chiếu (Showtimes)

## Admin — yêu cầu `ROLE_ADMIN`

| Method | Endpoint | Request / query |
| --- | --- | --- |
| `POST` | `/api/v1/admin/showtime` | `movieId`, `roomId`, `format`, `startTime`, `basePrice` bắt buộc |
| `PUT` | `/api/v1/admin/showtime` | `showtimeId`, `movieId`, `roomId`, `startTime`, `format`, `basePrice`, `status` bắt buộc |
| `DELETE` | `/api/v1/admin/showtime/{showtimeId}` | — |
| `GET` | `/api/v1/admin/showtime/rooms/{roomId}` | query `date` bắt buộc, định dạng `yyyy-MM-dd` |
| `POST` | `/api/v1/admin/showtime/cancel-by-room` | `roomId`, `fromDate`, `toDate` bắt buộc; `reason` tùy chọn |

### Lưu ý thời gian

- `endTime` vẫn được chấp nhận để tương thích request cũ nhưng **không bắt buộc và không được dùng để tính lịch chiếu**.
- Backend tính `endTime` từ `startTime` và snapshot thời lượng của phim.
- Khi cập nhật, thời lượng snapshot của suất chiếu được giữ khi chỉ đổi giờ; nếu đổi phim, backend dùng thời lượng của phim mới.
- `date`, `fromDate`, `toDate` dùng định dạng `yyyy-MM-dd`; `startTime` và `endTime` trong response dùng định dạng date-time.

### Định dạng, hủy và xóa suất

- `format` trong response là `2D`, `3D` hoặc `IMAX`. Request vẫn chấp nhận tên cũ `TYPE_2D`, `TYPE_3D`, `TYPE_IMAX`.
- `PUT` chuyển `status` sang `CANCELLED` sẽ hủy booking `PENDING`/`PAID` của suất và tạo yêu cầu hoàn 100% cho booking đã thanh toán, giống `cancel-by-room`. Lần cập nhật này chỉ đổi trạng thái; các trường khác giữ như cũ. Suất đã kết thúc không hủy được (`409 SHOWTIME_SCHEDULE_LOCKED`). Không ghi được yêu cầu hoàn tiền thì suất giữ nguyên trạng thái cũ.
- Suất đã `CANCELLED` không mở lại được: `409 SHOWTIME_SCHEDULE_LOCKED`.
- `cancel-by-room` hủy mọi suất chưa kết thúc và chưa hủy trong khoảng ngày, gồm `AVAILABLE`, `SOLD_OUT` và `HIDDEN`. Phòng cũ và các phòng thay thế nó (thay sơ đồ ghế) được tính là một phòng.
- `GET /rooms/{roomId}` gồm cả suất của các phòng liên kết do thay sơ đồ ghế, xếp theo `startTime`; mỗi suất giữ `roomId` thật của nó.
- `DELETE` trả `409 SHOWTIME_SCHEDULE_LOCKED` khi suất còn booking `PAID`, `CHECKED_IN` hoặc `PENDING` còn hạn thanh toán, kể cả suất đã chiếu.

## Public

| Method | Endpoint | Query bắt buộc |
| --- | --- | --- |
| `GET` | `/api/v1/public/showtimes/movies/{movieId}` | `date` (`yyyy-MM-dd`) |
| `GET` | `/api/v1/public/showtimes/cinemas/{cinemaId}` | `date` (`yyyy-MM-dd`) |

Các endpoint public chỉ trả suất `AVAILABLE`; suất, phòng, rạp hoặc phim đã xóa không xuất hiện. Endpoint theo phim trả `404 RESOURCE_NOT_FOUND` khi phim không tồn tại hoặc đã xóa; phim chưa có suất vẫn trả `200`. Response được bọc trong `ApiResponse`.
