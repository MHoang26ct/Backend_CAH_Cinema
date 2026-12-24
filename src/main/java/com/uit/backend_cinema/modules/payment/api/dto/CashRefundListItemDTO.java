package com.uit.backend_cinema.modules.payment.api.dto;

import com.uit.backend_cinema.modules.payment.domain.entity.RefundCause;
import com.uit.backend_cinema.modules.payment.domain.entity.RefundStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CashRefundListItemDTO {
    private Long refundId;
    private Long bookingId;
    private BigDecimal amount;
    private RefundStatus status;
    private RefundCause cause;
    private String customerName;
    private Long actorStaffId;
    private String actorStaffName;
    private LocalDateTime claimedAt;
    private LocalDateTime createdAt;
}
