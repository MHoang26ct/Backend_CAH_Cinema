package com.uit.backend_cinema.modules.booking.infrastructure.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.uit.backend_cinema.modules.auth.infrastructure.projection.BookingInvoiceRow;
import com.uit.backend_cinema.modules.booking.domain.entity.BookingStatus;
import com.uit.backend_cinema.modules.booking.infrastructure.entity.BookingJpaEntity;

public interface JpaBookingRepository extends JpaRepository<BookingJpaEntity, Long> {

    /** Thanh toán về trong reconciliation_deadline vẫn được nhận, nên booking chờ thanh toán chặn đến hết mốc đó. */
    @Query(value = """
            select exists(select 1 from bookings
              where showtime_id = :showtimeId and is_deleted = false
                and (status in ('PAID', 'CHECKED_IN')
                  or (status = 'PENDING' and coalesce(reconciliation_deadline, expires_at) > :now)))
            """, nativeQuery = true)
    boolean hasScheduleBlockingBookings(@Param("showtimeId") Long showtimeId, @Param("now") LocalDateTime now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from BookingJpaEntity b where b.bookingId = :bookingId")
    Optional<BookingJpaEntity> findByIdForUpdate(@Param("bookingId") Long bookingId);

    List<BookingJpaEntity> findByStatusAndExpiresAtLessThanEqual(BookingStatus status, LocalDateTime threshold);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            update bookings
            set status = 'EXPIRED', updated_at = :now, version = version + 1
            where booking_id = :bookingId
              and status = 'PENDING'
              and expires_at <= :now
              and is_deleted = false
            """, nativeQuery = true)
    int markExpiredIfPendingAndExpired(@Param("bookingId") Long bookingId, @Param("now") LocalDateTime now);

    /** Tìm booking PAID hoặc PENDING của 1 showtime (dùng khi hủy showtime để refund) */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM BookingJpaEntity b WHERE b.showtimeId = :showtimeId AND b.status IN ('PAID', 'PENDING') AND b.isDeleted = false ORDER BY b.bookingId")
    List<BookingJpaEntity> findActiveByShowtimeId(@Param("showtimeId") Long showtimeId);

    /**
     * Booking gần đây của user cho khối "Hóa đơn gần đây", mỗi nhóm tối đa 5, đếm riêng để
     * nhóm này không đẩy nhóm kia khỏi danh sách:
     * vé còn hiệu lực (PAID / CHECKED_IN / REFUNDED), vé đã hủy, booking chờ thanh toán hoặc hết hạn.
     *
     * Booking hủy khi chưa thanh toán không có vé nên không được tính.
     */
    @Query(value = """
            SELECT recent.booking_id FROM (
                (SELECT booking_id, created_at FROM bookings
                 WHERE user_id    = :userId
                   AND status     IN ('PAID', 'CHECKED_IN', 'REFUNDED')
                   AND is_deleted = FALSE
                 ORDER BY created_at DESC, booking_id DESC
                 LIMIT 5)
                UNION ALL
                (SELECT booking_id, created_at FROM bookings cancelled
                 WHERE user_id    = :userId
                   AND status     = 'CANCELLED'
                   AND is_deleted = FALSE
                   AND EXISTS (SELECT 1 FROM tickets t WHERE t.booking_id = cancelled.booking_id)
                 ORDER BY created_at DESC, booking_id DESC
                 LIMIT 5)
                UNION ALL
                (SELECT booking_id, created_at FROM bookings
                 WHERE user_id    = :userId
                   AND status     IN ('PENDING', 'EXPIRED')
                   AND is_deleted = FALSE
                 ORDER BY created_at DESC, booking_id DESC
                 LIMIT 5)
            ) recent
            ORDER BY recent.created_at DESC, recent.booking_id DESC
            """, nativeQuery = true)
    List<Long> findRecentBookingIdsByUserId(@Param("userId") Long userId);

    /** Toàn bộ booking của user, mọi trạng thái, mới đặt trước. */
    @Query("""
            SELECT b.bookingId FROM BookingJpaEntity b
            WHERE b.userId = :userId AND b.isDeleted = false
            ORDER BY b.createdAt DESC, b.bookingId DESC
            """)
    Page<Long> findBookingIdsByUserId(@Param("userId") Long userId, Pageable pageable);

    /**
     * Thông tin hóa đơn đầy đủ (showtime, movie, cinema, room, ghế, thức ăn, hoàn tiền) của các booking.
     *
     * Ghế và thức ăn lấy từ vé / đơn đồ ăn đã phát hành; booking chưa phát hành (PENDING, EXPIRED)
     * lấy từ bản nháp, kể cả bản nháp đã xóa mềm khi hết hạn. Bản nháp bị dọn hẳn sau 30 ngày,
     * khi đó booking vẫn hiện nhưng không còn ghế.
     *
     * Mỗi row = 1 ghế × 1 food item (null khi không có).
     * UseCase sẽ group + assemble thành List&lt;FullInvoiceDTO&gt;.
     */
    @Query(value = """
            SELECT
                b.booking_id            AS bookingId,
                b.status                AS bookingStatus,
                b.payment_method        AS paymentMethod,
                b.discount_amount       AS discountAmount,
                b.total_price           AS totalPrice,
                b.created_at            AS bookingCreatedAt,

                v.code                  AS voucherCode,

                rf.amount               AS refundAmount,
                rf.status               AS refundStatus,

                st.showtime_id          AS showtimeId,
                st.format               AS movieFormat,
                st.start_time           AS startTime,
                st.end_time             AS endTime,

                m.movie_id              AS movieId,
                m.title                 AS movieTitle,
                m.poster_url            AS moviePosterUrl,

                ci.name                 AS cinemaName,
                r.room_name             AS roomName,

                s.seat_id               AS seatId,
                s.seat_row              AS seatRow,
                s.seat_col              AS seatCol,
                sty.type_name           AS seatType,
                bs.price                AS ticketPrice,

                fi.food_id              AS foodId,
                fi.name                 AS foodName,
                fi.image_url            AS foodImageUrl,
                fi.category             AS foodCategory,
                bf.quantity             AS foodQuantity,
                bf.price                AS foodUnitPrice,
                bf.total_price          AS foodTotalPrice

            FROM bookings b
            LEFT JOIN vouchers        v   ON v.voucher_id    = b.voucher_id
            LEFT JOIN LATERAL (
                SELECT rfd.amount, rfd.status FROM refunds rfd
                WHERE rfd.booking_id = b.booking_id
                  AND rfd.cause IN ('CUSTOMER_CANCELLED', 'SHOWTIME_CANCELLED')
                ORDER BY rfd.refund_id DESC
                LIMIT 1
            ) rf ON TRUE
            JOIN  showtimes           st  ON st.showtime_id  = b.showtime_id
            JOIN  movies              m   ON m.movie_id      = st.movie_id
            JOIN  rooms               r   ON r.room_id       = st.room_id
            JOIN  cinemas             ci  ON ci.cinema_id    = r.cinema_id
            LEFT JOIN (
                SELECT t.booking_id, t.seat_id, t.price
                FROM tickets t
                WHERE t.booking_id IN (:bookingIds)
                UNION ALL
                SELECT pt.booking_id, pt.seat_id, pt.unit_price
                FROM pending_ticket_items pt
                WHERE pt.booking_id IN (:bookingIds)
                  AND NOT EXISTS (SELECT 1 FROM tickets t WHERE t.booking_id = pt.booking_id)
            ) bs ON bs.booking_id = b.booking_id
            LEFT JOIN seats           s   ON s.seat_id       = bs.seat_id
            LEFT JOIN seat_types      sty ON sty.seat_type_id = s.seat_type_id
            LEFT JOIN (
                SELECT fo.booking_id, foi.food_id, foi.quantity, foi.price, fo.total_price
                FROM food_orders fo
                LEFT JOIN food_order_items foi ON foi.food_order_id = fo.food_order_id
                WHERE fo.booking_id IN (:bookingIds)
                UNION ALL
                SELECT fd.booking_id, fd.food_id, fd.quantity, fd.unit_price,
                       SUM(fd.quantity * fd.unit_price) OVER (PARTITION BY fd.booking_id)
                FROM booking_food_draft_items fd
                WHERE fd.booking_id IN (:bookingIds)
                  AND NOT EXISTS (SELECT 1 FROM food_orders fo WHERE fo.booking_id = fd.booking_id)
            ) bf ON bf.booking_id = b.booking_id
            LEFT JOIN foods           fi  ON fi.food_id      = bf.food_id

            WHERE b.booking_id IN (:bookingIds)
            ORDER BY b.created_at DESC, b.booking_id DESC, s.seat_row, s.seat_col, fi.food_id
            """, nativeQuery = true)
    List<BookingInvoiceRow> findInvoiceRowsByBookingIds(@Param("bookingIds") Collection<Long> bookingIds);
}
