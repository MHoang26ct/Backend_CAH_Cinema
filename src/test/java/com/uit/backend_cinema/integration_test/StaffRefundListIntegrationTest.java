package com.uit.backend_cinema.integration_test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.uit.backend_cinema.modules.auth.domain.repository.UserRepository;
import com.uit.backend_cinema.modules.auth.infrastructure.entity.UserJpaEntity;
import com.uit.backend_cinema.modules.auth.infrastructure.repository.JpaUserRepository;
import com.uit.backend_cinema.modules.booking.domain.entity.BookingPaymentMethod;
import com.uit.backend_cinema.modules.booking.domain.entity.BookingStatus;
import com.uit.backend_cinema.modules.booking.infrastructure.entity.BookingJpaEntity;
import com.uit.backend_cinema.modules.booking.infrastructure.repository.JpaBookingRepository;
import com.uit.backend_cinema.modules.notification.domain.repository.OtpStorage;
import com.uit.backend_cinema.modules.payment.domain.entity.PaymentReceiptStatus;
import com.uit.backend_cinema.modules.payment.domain.entity.RefundCause;
import com.uit.backend_cinema.modules.payment.domain.entity.RefundStatus;
import com.uit.backend_cinema.modules.payment.infrastructure.entity.PaymentReceiptJpaEntity;
import com.uit.backend_cinema.modules.payment.infrastructure.entity.RefundJpaEntity;
import com.uit.backend_cinema.modules.payment.infrastructure.repository.JpaPaymentReceiptRepository;
import com.uit.backend_cinema.modules.payment.infrastructure.repository.JpaRefundRepository;
import com.uit.backend_cinema.modules.seat.domain.repository.SeatLockRepository;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GET /api/v1/staff/refunds trên PostgreSQL thật (phân quyền được kiểm ở SecurityRoutePolicyTest). */
@SpringBootTest
class StaffRefundListIntegrationTest extends TestcontainersConfig {

    private static final Set<String> FIELDS = Set.of("refundId", "bookingId", "amount", "status", "cause",
            "customerName", "actorStaffId", "actorStaffName", "claimedAt", "createdAt");

    @Autowired private WebApplicationContext context;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private UserRepository userRepository;
    @Autowired private JpaUserRepository jpaUserRepository;
    @Autowired private JpaBookingRepository jpaBookingRepository;
    @Autowired private JpaPaymentReceiptRepository jpaPaymentReceiptRepository;
    @Autowired private JpaRefundRepository jpaRefundRepository;

    @MockBean private SeatLockRepository seatLockRepository;
    @MockBean private OtpStorage otpStorage;

    private MockMvc mvc;

    @BeforeEach
    @AfterEach
    void clean() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        jdbcTemplate.update("delete from refunds");
        jdbcTemplate.update("delete from payment_receipts");
        jdbcTemplate.update("delete from bookings");
        jdbcTemplate.update("delete from users where email like '%@refund-list.test'");
    }

    @Test
    @DisplayName("STF-29: chỉ khoản CASH đang chờ/đang xử lý, cũ nhất trước, đủ tên khách và nhân viên, một câu SQL")
    void listsOpenCashRefundsOldestFirst() throws Exception {
        Long staff = user("Nhân viên A", "staff@refund-list.test");
        Long formerStaff = user("Nhân viên đã nghỉ", "former@refund-list.test");
        Long member = user("Khách Thành Viên", "member@refund-list.test");
        Long walkIn = userRepository.getOrCreateWalkInUser().getUserId();

        Long contactBooking = booking(member, "Người Liên Hệ");
        Long memberBooking = booking(member, null);
        Long walkInBooking = booking(walkIn, "  ");
        Long deletedBooking = booking(member, "Đơn Đã Xóa");
        long missingBooking = 999_999L;

        // Thứ tự chèn cố ý khác thứ tự thời gian.
        Long processing = refund("CASH", RefundStatus.PROCESSING, contactBooking, staff, "2026-01-02 08:00:00");
        Long oldest = refund("cash", RefundStatus.REQUESTED, memberBooking, null, "2026-01-01 08:00:00");
        Long walkInRefund = refund("CASH", RefundStatus.REQUESTED, walkInBooking, null, "2026-01-04 08:00:00");
        // Cùng createdAt với walkInRefund: xếp theo refundId.
        Long orphan = refund("CASH", RefundStatus.REQUESTED, missingBooking, 888_888L, "2026-01-04 08:00:00");
        Long softDeleted = refund("CASH", RefundStatus.PROCESSING, deletedBooking, formerStaff, "2026-01-05 08:00:00");
        jdbcTemplate.update("update bookings set is_deleted = true where booking_id = ?", deletedBooking);
        jdbcTemplate.update("update users set is_deleted = true where user_id = ?", formerStaff);

        for (RefundStatus excluded : List.of(RefundStatus.SUCCEEDED, RefundStatus.FAILED,
                RefundStatus.UNKNOWN, RefundStatus.REVIEW_REQUIRED)) {
            refund("CASH", excluded, contactBooking, staff, "2025-12-01 08:00:00");
        }
        refund("VNPAY", RefundStatus.REQUESTED, contactBooking, null, "2025-12-01 08:00:00");
        refund("STRIPE", RefundStatus.REQUESTED, contactBooking, null, "2025-12-01 08:00:00");

        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        String body;
        try {
            body = mvc.perform(get("/api/v1/staff/refunds"))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertEquals(1, statistics.getPrepareStatementCount(), "Danh sách phải lấy bằng một câu SQL (không N+1)");
        } finally {
            statistics.setStatisticsEnabled(false);
        }

        List<JsonNode> items = new ArrayList<>();
        objectMapper.readTree(body).get("data").forEach(items::add);
        assertEquals(List.of(oldest, processing, walkInRefund, orphan, softDeleted),
                items.stream().map(item -> item.get("refundId").asLong()).toList());
        for (JsonNode item : items) {
            Set<String> names = new HashSet<>();
            item.fieldNames().forEachRemaining(names::add);
            assertEquals(FIELDS, names);
        }

        JsonNode unclaimed = items.get(0);
        assertEquals(memberBooking.longValue(), unclaimed.get("bookingId").asLong());
        assertEquals(0, new BigDecimal("50000").compareTo(unclaimed.get("amount").decimalValue()));
        assertEquals("REQUESTED", unclaimed.get("status").asText());
        assertEquals("CUSTOMER_CANCELLED", unclaimed.get("cause").asText());
        assertEquals("Khách Thành Viên", unclaimed.get("customerName").asText());
        assertTrue(unclaimed.get("actorStaffId").isNull());
        assertTrue(unclaimed.get("actorStaffName").isNull());
        assertTrue(unclaimed.get("claimedAt").isNull());
        assertEquals("2026-01-01T08:00:00", unclaimed.get("createdAt").asText());

        JsonNode claimed = items.get(1);
        assertEquals("PROCESSING", claimed.get("status").asText());
        assertEquals("Người Liên Hệ", claimed.get("customerName").asText());
        assertEquals(staff.longValue(), claimed.get("actorStaffId").asLong());
        assertEquals("Nhân viên A", claimed.get("actorStaffName").asText());
        assertEquals("2026-01-02T08:00:00", claimed.get("claimedAt").asText());

        assertTrue(items.get(2).get("customerName").isNull(), "Không hiển thị tên tài khoản khách vãng lai");
        assertTrue(items.get(3).get("customerName").isNull());
        assertEquals(888_888L, items.get(3).get("actorStaffId").asLong());
        assertTrue(items.get(3).get("actorStaffName").isNull());
        assertEquals("Đơn Đã Xóa", items.get(4).get("customerName").asText());
        assertEquals("Nhân viên đã nghỉ", items.get(4).get("actorStaffName").asText());
    }

    private Long user(String name, String email) {
        UserJpaEntity user = new UserJpaEntity();
        user.setName(name);
        user.setEmail(email);
        user.setAuthProvider("EMAIL");
        return jpaUserRepository.save(user).getUserId();
    }

    private Long booking(Long userId, String contactName) {
        BookingJpaEntity booking = new BookingJpaEntity();
        booking.setUserId(userId);
        booking.setShowtimeId(1L);
        booking.setPaymentMethod(BookingPaymentMethod.CASH);
        booking.setDiscountAmount(BigDecimal.ZERO);
        booking.setTotalAmount(new BigDecimal("50000"));
        booking.setStatus(BookingStatus.CANCELLED);
        booking.setExpiresAt(LocalDateTime.of(2026, 1, 1, 0, 0));
        booking.setContactName(contactName);
        return jpaBookingRepository.save(booking).getBookingId();
    }

    /** Khoản đã có actorStaffId được coi là claim tại đúng thời điểm createdAt. */
    private Long refund(String gateway, RefundStatus status, Long bookingId, Long staffId, String createdAt) {
        PaymentReceiptJpaEntity receipt = new PaymentReceiptJpaEntity();
        receipt.setBookingId(bookingId);
        receipt.setGateway(gateway);
        receipt.setTransactionReference("ref-" + System.nanoTime());
        receipt.setAmount(new BigDecimal("50000"));
        receipt.setVerifiedAt(LocalDateTime.of(2026, 1, 1, 0, 0));
        receipt.setStatus(PaymentReceiptStatus.RECORDED);

        RefundJpaEntity refund = new RefundJpaEntity();
        refund.setPaymentReceiptId(jpaPaymentReceiptRepository.save(receipt).getPaymentReceiptId());
        refund.setBookingId(bookingId);
        refund.setCause(RefundCause.CUSTOMER_CANCELLED);
        refund.setAmount(new BigDecimal("50000"));
        refund.setStatus(status);
        refund.setRequestReference("refund-" + System.nanoTime());
        refund.setActorStaffId(staffId);
        Long refundId = jpaRefundRepository.save(refund).getRefundId();
        // createdAt do auditing gán nên phải đặt lại bằng SQL.
        jdbcTemplate.update("update refunds set created_at = cast(? as timestamp), "
                        + "claimed_at = case when actor_staff_id is null then null else cast(? as timestamp) end "
                        + "where refund_id = ?", createdAt, createdAt, refundId);
        return refundId;
    }
}
