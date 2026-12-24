package com.uit.backend_cinema.modules.payment.infrastructure.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.uit.backend_cinema.modules.payment.domain.entity.RefundCause;
import com.uit.backend_cinema.modules.payment.domain.entity.RefundStatus;
import com.uit.backend_cinema.modules.payment.infrastructure.dto.OpenCashRefundProjection;
import com.uit.backend_cinema.modules.payment.infrastructure.entity.RefundJpaEntity;
import jakarta.persistence.LockModeType;

@Repository
public interface JpaRefundRepository extends JpaRepository<RefundJpaEntity, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM RefundJpaEntity r WHERE r.refundId = :refundId")
    Optional<RefundJpaEntity> findByIdForUpdate(@Param("refundId") Long refundId);

    Optional<RefundJpaEntity> findByRequestReference(String requestReference);

    Optional<RefundJpaEntity> findByPaymentReceiptIdAndCause(Long paymentReceiptId, RefundCause cause);

    List<RefundJpaEntity> findByBookingId(Long bookingId);

    List<RefundJpaEntity> findByStatus(RefundStatus status);

    // Native SQL: không áp @SQLRestriction, nên đơn/tài khoản đã xóa mềm vẫn hiện tên.
    @Query(value = """
            SELECT r.refund_id        AS refundId,
                   r.booking_id       AS bookingId,
                   r.amount           AS amount,
                   r.status           AS status,
                   r.cause            AS cause,
                   b.contact_name     AS contactName,
                   customer.name      AS accountName,
                   customer.account_type AS accountType,
                   r.actor_staff_id   AS actorStaffId,
                   staff.name         AS actorStaffName,
                   r.claimed_at       AS claimedAt,
                   r.created_at       AS createdAt
            FROM refunds r
            JOIN payment_receipts pr ON pr.payment_receipt_id = r.payment_receipt_id
            LEFT JOIN bookings b     ON b.booking_id = r.booking_id
            LEFT JOIN users customer ON customer.user_id = b.user_id
            LEFT JOIN users staff    ON staff.user_id = r.actor_staff_id
            WHERE UPPER(pr.gateway) = 'CASH'
              AND r.status IN ('REQUESTED', 'PROCESSING')
            ORDER BY r.created_at, r.refund_id
            """,
            nativeQuery = true)
    List<OpenCashRefundProjection> findOpenCashRefunds();

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE RefundJpaEntity r
        SET r.status = :newStatus, r.actorStaffId = :staffId, r.claimedAt = :claimedAt
        WHERE r.refundId = :refundId
          AND (r.status = 'REQUESTED' OR (r.status = 'PROCESSING' AND r.actorStaffId = :staffId))
    """)
    int claimCashRefund(@Param("refundId") Long refundId,
                        @Param("staffId") Long staffId,
                        @Param("claimedAt") LocalDateTime claimedAt,
                        @Param("newStatus") RefundStatus newStatus);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE RefundJpaEntity r
        SET r.status = 'SUCCEEDED', r.processedAt = :processedAt
        WHERE r.refundId = :refundId
          AND r.status = 'PROCESSING'
          AND r.actorStaffId = :staffId
    """)
    int confirmCashPayout(@Param("refundId") Long refundId,
                          @Param("staffId") Long staffId,
                          @Param("processedAt") LocalDateTime processedAt);
}
