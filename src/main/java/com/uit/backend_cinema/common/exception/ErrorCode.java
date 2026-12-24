package com.uit.backend_cinema.common.exception;

/**
 * Enum chứa các mã lỗi cụ thể để FE xử lý từng trường hợp.
 * Quy tắc đặt tên: DOMAIN_PROBLEM (SCREAMING_SNAKE_CASE)
 */
public enum ErrorCode {

    // Auth
    EMAIL_ALREADY_EXISTS,       // Email đã được đăng ký
    EMAIL_NOT_REGISTERED,       // Email chưa có tài khoản (quên mật khẩu)
    INVALID_CREDENTIALS,        // Sai email hoặc mật khẩu
    INVALID_GOOGLE_TOKEN,       // Google ID Token không hợp lệ

    // Token
    TOKEN_EXPIRED,              // Refresh token đã hết hạn
    REFRESH_TOKEN_INVALID,      // Refresh token không tồn tại / sai khi gia hạn phiên
    TOKEN_INVALID,              // Token đặt lại mật khẩu sai, hoặc đăng xuất với refresh token sai
    OTP_RATE_LIMITED,           // Gửi lại OTP quá nhanh
    OTP_INVALID,                // OTP không hợp lệ

    ACCESS_TOKEN_EXPIRED,       // Access token (JWT) đã hết hạn (từ filter)
    ACCESS_TOKEN_INVALID,       // Access token bị giả mạo / không hợp lệ

    // Authorization
    UNAUTHORIZED,               // Chưa đăng nhập
    FORBIDDEN,                  // Không có quyền

    PAYMENT_NOT_CONFIRMED,     // Missing or ambiguous funding receipt: reconcile before cancellation

    // Resource
    RESOURCE_NOT_FOUND,         // Tài nguyên không tồn tại
    DUPLICATE_RESOURCE,         // Tài nguyên đã tồn tại
    SEAT_ALREADY_BOOKED,        // Ghế đã được đặt / đang được chọn

    // Booking / Payment
    SHOWTIME_BOOKING_CLOSED,
    SHOWTIME_SCHEDULE_LOCKED,
    DISCOUNT_NOT_COMBINABLE,
    BOOKING_EXPIRED,
    BOOKING_INVALID_STATUS,
    VOUCHER_HOLD_EXPIRED,
    PAYMENT_REF_DUPLICATE,
    PAYMENT_ALREADY_CONFIRMED,
    PAYMENT_METHOD_NOT_SUPPORTED,
    CASH_PAYMENT_REQUIRES_STAFF,
    INVALID_CUSTOMER_TYPE,

    // Outbox / Ticket
    OUTBOX_EVENT_CREATE_FAILED,
    OUTBOX_PAYLOAD_SERIALIZATION_FAILED,
    TICKET_CREATE_FAILED,
    TICKET_ALREADY_USED,
    TICKET_INVALID_QR,

    // Validation
    VALIDATION_FAILED,          // Dữ liệu đầu vào không hợp lệ (@Valid)

    // Comment
    USER_NOT_CHECKED_IN,
    COMMENT_LIMIT_EXCEEDED,

    // Server
    INTERNAL_ERROR,             // Lỗi server không xác định

    // Payment Gateway - MoMo
    MOMO_SIGNATURE_INVALID,     // Chữ ký MoMo không hợp lệ
    MOMO_PAYMENT_CREATION_FAILED, // Gọi MoMo /create thất bại
    MOMO_ORDER_ID_INVALID,      // orderId không parse được bookingId
    // Payment Gateway - VNPay
    VNPAY_SIGNATURE_INVALID,         // Chữ ký VNPay không hợp lệ
    VNPAY_PAYMENT_CREATION_FAILED,   // Build URL thanh toán thất bại
    VNPAY_ORDER_ID_INVALID,          // orderId không parse được bookingId
    GATEWAY_TIMEOUT,                 // Gateway gọi timeout
    GATEWAY_COMMUNICATION_FAILED,    // Lỗi kết nối gateway
    VNPAY_TRANSACTION_FAILED,        // Giao dịch VNPay thất bại

    // Cancellation & Refund
    BOOKING_CANNOT_BE_CANCELLED,
    BOOKING_CANCEL_DEADLINE_EXCEEDED,
    BOOKING_ALREADY_CHECKED_IN,
    REFUND_NOT_FOUND,
    REFUND_INVALID_STATUS,
    REFUND_ALREADY_CLAIMED,
    REFUND_STAFF_MISMATCH,
    REFUND_METHOD_MISMATCH,
    QUOTE_EXPIRED_OR_CHANGED
}
