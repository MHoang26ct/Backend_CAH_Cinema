package com.uit.backend_cinema.modules.payment.domain.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.uit.backend_cinema.modules.auth.domain.entity.AccountType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Read model: khoản hoàn tiền mặt chưa chi, kèm thông tin khách và nhân viên. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OpenCashRefund {
    private Long refundId;
    private Long bookingId;
    private BigDecimal amount;
    private RefundStatus status;
    private RefundCause cause;
    private String contactName;
    private String accountName;
    private AccountType accountType;
    private Long actorStaffId;
    private String actorStaffName;
    private LocalDateTime claimedAt;
    private LocalDateTime createdAt;
}
