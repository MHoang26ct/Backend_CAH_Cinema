-- Dữ liệu thử cho verify, nạp sau seed_background_data.sql. Mật khẩu của mọi tài khoản: verify-123
CREATE EXTENSION IF NOT EXISTS pgcrypto;

INSERT INTO users (name, email, password, auth_provider)
SELECT name, email, crypt('verify-123', gen_salt('bf')), 'EMAIL'
FROM (VALUES ('Khách A', 'khach-a@verify.test'),
             ('Khách B', 'khach-b@verify.test'),
             ('Nhân viên', 'nhan-vien@verify.test'),
             ('Quản trị', 'admin@verify.test')) AS v(name, email);

INSERT INTO user_roles (user_id, role_id)
SELECT u.user_id, r.role_id
FROM users u
JOIN roles r ON r.role_name = CASE u.email WHEN 'nhan-vien@verify.test' THEN 'ROLE_STAFF'
                                           WHEN 'admin@verify.test' THEN 'ROLE_ADMIN'
                                           ELSE 'ROLE_USER' END
WHERE u.email LIKE '%@verify.test';

-- Suất chiếu của seed đã qua hết. Thêm một suất sau 3 ngày: còn trong hạn đặt 7 ngày, hủy được hoàn 100%.
INSERT INTO showtimes (room_id, movie_id, format, start_time, end_time, original_duration_micros, base_price)
SELECT (SELECT min(room_id) FROM rooms), (SELECT min(movie_id) FROM movies), '2D',
       d + TIME '19:00', d + TIME '21:00', 7200000000, 90000
FROM (SELECT current_date + 3 AS d) AS day;
