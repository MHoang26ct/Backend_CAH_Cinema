package com.uit.backend_cinema.modules.payment.infrastructure.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public interface OpenCashRefundProjection {
    Long getRefundId();
    Long getBookingId();
    BigDecimal getAmount();
    String getStatus();
    String getCause();
    String getContactName();
    String getAccountName();
    String getAccountType();
    Long getActorStaffId();
    String getActorStaffName();
    LocalDateTime getClaimedAt();
    LocalDateTime getCreatedAt();
}
