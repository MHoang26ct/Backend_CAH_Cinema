package com.uit.backend_cinema.integration_test;

import com.uit.backend_cinema.modules.auth.application.UserUseCase;
import com.uit.backend_cinema.modules.auth.infrastructure.entity.UserJpaEntity;
import com.uit.backend_cinema.modules.auth.infrastructure.repository.JpaUserRepository;
import com.uit.backend_cinema.modules.booking.domain.entity.BookingPaymentMethod;
import com.uit.backend_cinema.modules.booking.domain.entity.BookingStatus;
import com.uit.backend_cinema.modules.booking.infrastructure.entity.BookingJpaEntity;
import com.uit.backend_cinema.modules.booking.infrastructure.repository.JpaBookingRepository;
import com.uit.backend_cinema.modules.cinema.infrastructure.entity.CinemaJpaEntity;
import com.uit.backend_cinema.modules.cinema.infrastructure.entity.RoomJpaEntity;
import com.uit.backend_cinema.modules.cinema.infrastructure.repository.JpaCinemaRepository;
import com.uit.backend_cinema.modules.cinema.infrastructure.repository.JpaRoomRepository;
import com.uit.backend_cinema.modules.movies.infrastructure.entity.MovieJpaEntity;
import com.uit.backend_cinema.modules.movies.infrastructure.repository.JpaMovieRepository;
import com.uit.backend_cinema.modules.notification.domain.repository.OtpStorage;
import com.uit.backend_cinema.modules.seat.domain.entity.SeatStatus;
import com.uit.backend_cinema.modules.seat.domain.repository.SeatLockRepository;
import com.uit.backend_cinema.modules.seat.infrastructure.entity.SeatJpaEntity;
import com.uit.backend_cinema.modules.seat.infrastructure.entity.SeatTypeJpaEntity;
import com.uit.backend_cinema.modules.seat.infrastructure.repository.JpaSeatRepository;
import com.uit.backend_cinema.modules.seat.infrastructure.repository.JpaSeatTypeRepository;
import com.uit.backend_cinema.modules.price_config.domain.helper.MovieFormat;
import com.uit.backend_cinema.modules.showtime.domain.entity.ShowtimeStatus;
import com.uit.backend_cinema.modules.showtime.infrastructure.entity.ShowtimeJpaEntity;
import com.uit.backend_cinema.modules.showtime.infrastructure.repository.JpaShowtimeRepository;
import com.uit.backend_cinema.modules.ticket.infrastructure.entity.TicketJpaEntity;
import com.uit.backend_cinema.modules.ticket.infrastructure.repository.JpaTicketRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Danh sách booking gần nhất trong GET /api/v1/users/me, trên PostgreSQL thật. */
@SpringBootTest
class RecentInvoicesIntegrationTest extends TestcontainersConfig {

    private static final LocalDateTime BASE = LocalDateTime.of(2026, 1, 1, 8, 0);

    @Autowired private UserUseCase userUseCase;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private TransactionTemplate transactions;
    @Autowired private JpaUserRepository jpaUserRepository;
    @Autowired private JpaBookingRepository jpaBookingRepository;
    @Autowired private JpaCinemaRepository jpaCinemaRepository;
    @Autowired private JpaRoomRepository jpaRoomRepository;
    @Autowired private JpaMovieRepository jpaMovieRepository;
    @Autowired private JpaSeatRepository jpaSeatRepository;
    @Autowired private JpaSeatTypeRepository jpaSeatTypeRepository;
    @Autowired private JpaShowtimeRepository jpaShowtimeRepository;
    @Autowired private JpaTicketRepository jpaTicketRepository;

    @MockBean private SeatLockRepository seatLockRepository;
    @MockBean private OtpStorage otpStorage;

    private Long userId;
    private Long seatId;
    private Long showtimeId;

    @BeforeEach
    void seed() {
        clean();

        UserJpaEntity user = new UserJpaEntity();
        user.setName("Khách");
        user.setEmail("khach@recent-invoices.test");
        user.setPassword("x");
        user.setRankLevel("SILVER");
        user.setTotalPaid(BigDecimal.ZERO);
        user.setTotalPoint(0);
        user.setAuthProvider("EMAIL");
        user.setIsDeleted(false);
        userId = jpaUserRepository.save(user).getUserId();

        CinemaJpaEntity cinema = new CinemaJpaEntity();
        cinema.setName("Rạp thử");
        cinema.setAddress("Địa chỉ");
        RoomJpaEntity room = new RoomJpaEntity();
        room.setCinemaId(jpaCinemaRepository.save(cinema).getCinemaId());
        room.setRoomName("Phòng 1");
        room.setDeleted(false);
        Long roomId = jpaRoomRepository.save(room).getRoomId();

        SeatTypeJpaEntity seatType = new SeatTypeJpaEntity();
        seatType.setTypeName("RECENT_INVOICES");
        seatType.setPriceMultiplier(BigDecimal.ONE);
        SeatJpaEntity seat = new SeatJpaEntity();
        seat.setRoomId(roomId);
        seat.setSeatRow(BigDecimal.ONE);
        seat.setSeatCol(BigDecimal.ONE);
        seat.setSeatType(jpaSeatTypeRepository.save(seatType));
        seat.setStatus(SeatStatus.ACTIVE);
        seat.setIsDeleted(false);
        seatId = jpaSeatRepository.save(seat).getSeatId();

        MovieJpaEntity movie = new MovieJpaEntity();
        movie.setTitle("Phim thử");
        movie.setDuration(120);
        movie.setAgeRating("P");
        ShowtimeJpaEntity showtime = new ShowtimeJpaEntity();
        showtime.setRoomId(roomId);
        showtime.setMovieId(jpaMovieRepository.save(movie).getMovieId());
        showtime.setFormat(MovieFormat.TYPE_2D);
        showtime.setStatus(ShowtimeStatus.AVAILABLE);
        showtime.setStartTime(BASE.plusYears(1));
        showtime.setEndTime(BASE.plusYears(1).plusHours(2));
        showtime.setOriginalDurationMicros(7_200_000_000L);
        showtime.setBasePrice(new BigDecimal("100000"));
        showtime.setIsDeleted(false);
        showtimeId = jpaShowtimeRepository.save(showtime).getShowtimeId();
    }

    @AfterEach
    void clean() {
        for (String table : List.of("refunds", "payment_receipts", "tickets", "pending_ticket_items",
                "booking_food_draft_items", "foods", "bookings", "seats", "seat_types", "showtimes", "rooms", "movies", "cinemas")) {
            jdbcTemplate.update("delete from " + table);
        }
        jdbcTemplate.update("delete from users where email like '%@recent-invoices.test'");
    }

    @Test
    @DisplayName("TIX-09: booking khách đã hủy vẫn có trong danh sách, kèm ghế, đúng thứ tự thời gian")
    void cancelledBookingStaysListed() {
        Long paid = bookingWithTicket(BookingStatus.PAID, 1);
        Long cancelled = bookingWithTicket(BookingStatus.CANCELLED, 2);
        Long checkedIn = bookingWithTicket(BookingStatus.CHECKED_IN, 3);

        var invoices = userUseCase.getProfile(userId).recentInvoices();

        assertEquals(List.of(checkedIn, cancelled, paid), invoices.stream().map(i -> i.getBookingId()).toList());
        assertEquals("CANCELLED", invoices.get(1).getBookingStatus());
        assertEquals(1, invoices.get(1).getSeats().size());
    }

    @Test
    @DisplayName("Nhiều booking đã hủy không đẩy vé còn hiệu lực khỏi danh sách; mỗi nhóm tối đa 5")
    void cancelledBookingsDoNotPushOutActiveOnes() {
        List<Long> expected = new ArrayList<>();
        bookingWithTicket(BookingStatus.PAID, 0);
        for (int day = 1; day <= 5; day++) {
            expected.add(0, bookingWithTicket(BookingStatus.PAID, day));
        }
        bookingWithTicket(BookingStatus.CANCELLED, 6);
        for (int day = 7; day <= 11; day++) {
            expected.add(0, bookingWithTicket(BookingStatus.CANCELLED, day));
        }

        assertEquals(expected, listedIds());
    }

    @Test
    @DisplayName("Booking hủy khi chưa thanh toán (chưa có vé) không hiện và không chiếm chỗ")
    void unpaidCancelledBookingsAreIgnored() {
        Long cancelled = bookingWithTicket(BookingStatus.CANCELLED, 1);
        for (int day = 2; day <= 7; day++) {
            booking(BookingStatus.CANCELLED, day);
        }

        assertEquals(List.of(cancelled), listedIds());
    }

    @Test
    @DisplayName("DEF-UI-61: booking chờ thanh toán và hết hạn hiện kèm ghế, đồ ăn lấy từ bản nháp")
    void pendingAndExpiredBookingsAreListedFromDrafts() {
        Long paid = bookingWithTicket(BookingStatus.PAID, 1);
        Long expired = booking(BookingStatus.EXPIRED, 2);
        draft(expired, true); // hết hạn thì bản nháp bị xóa mềm
        Long pending = booking(BookingStatus.PENDING, 3);
        draft(pending, false);
        Long purged = booking(BookingStatus.EXPIRED, 4); // bản nháp đã bị dọn sau 30 ngày

        var invoices = userUseCase.getProfile(userId).recentInvoices();

        assertEquals(List.of(purged, pending, expired, paid), invoices.stream().map(i -> i.getBookingId()).toList());
        assertEquals(0, invoices.get(0).getSeats().size());
        assertEquals("PENDING", invoices.get(1).getBookingStatus());
        for (var invoice : invoices.subList(1, 3)) {
            assertEquals(1, invoice.getSeats().size());
            assertEquals(seatId, invoice.getSeats().get(0).getSeatId());
            assertEquals(1, invoice.getFoods().size());
            assertEquals(2, invoice.getFoods().get(0).getQuantity());
            assertEquals(0, new BigDecimal("70000").compareTo(invoice.getFoodTotalPrice()));
        }
    }

    @Test
    @DisplayName("Booking chưa thanh toán không đẩy vé còn hiệu lực khỏi hóa đơn gần đây")
    void unpaidBookingsDoNotPushOutTickets() {
        Long paid = bookingWithTicket(BookingStatus.PAID, 0);
        for (int day = 1; day <= 7; day++) {
            booking(BookingStatus.EXPIRED, day);
        }

        assertEquals(6, listedIds().size());
        assertEquals(paid, listedIds().get(5));
    }

    @Test
    @DisplayName("Vé đã phát hành thì không lấy thêm bản nháp còn sót")
    void issuedTicketsWinOverDrafts() {
        Long paid = bookingWithTicket(BookingStatus.PAID, 1);
        draft(paid, false);

        assertEquals(1, userUseCase.getProfile(userId).recentInvoices().get(0).getSeats().size());
    }

    @Test
    @DisplayName("DEF-UI-62: danh sách booking gồm mọi trạng thái, chia trang không sót, không trùng")
    void bookingListReturnsEveryBookingAcrossPages() {
        List<Long> expected = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            expected.add(0, bookingWithTicket(BookingStatus.PAID, 1)); // cùng thời điểm đặt
        }
        expected.add(0, bookingWithTicket(BookingStatus.CANCELLED, 2));
        expected.add(0, booking(BookingStatus.CANCELLED, 3));
        expected.add(0, booking(BookingStatus.EXPIRED, 4));
        expected.add(0, booking(BookingStatus.PENDING, 5));
        otherUsersBooking();

        List<Long> listed = new ArrayList<>();
        for (int page = 0; page < 3; page++) {
            var result = userUseCase.getBookings(userId, PageRequest.of(page, 5));
            assertEquals(11, result.getTotalElements());
            assertEquals(3, result.getTotalPages());
            result.forEach(invoice -> listed.add(invoice.getBookingId()));
        }

        assertEquals(expected, listed);
        assertEquals(0, userUseCase.getBookings(userId, PageRequest.of(9, 5)).getNumberOfElements());
    }

    @Test
    @DisplayName("DEF-UI-65: booking đã hủy có số tiền và trạng thái hoàn; khoản thu trùng không tính")
    void cancelledBookingCarriesRefund() {
        Long paid = bookingWithTicket(BookingStatus.PAID, 1);
        refund(paid, "DUPLICATE_CHARGE", "100000", "SUCCEEDED");
        Long cancelled = bookingWithTicket(BookingStatus.CANCELLED, 2);
        refund(cancelled, "CUSTOMER_CANCELLED", "80000", "REQUESTED");

        var bookings = userUseCase.getBookings(userId, PageRequest.of(0, 10)).getContent();

        assertEquals(0, new BigDecimal("80000").compareTo(bookings.get(0).getRefundAmount()));
        assertEquals("REQUESTED", bookings.get(0).getRefundStatus());
        assertNull(bookings.get(1).getRefundAmount());
        assertNull(bookings.get(1).getRefundStatus());
        assertEquals("REQUESTED", userUseCase.getProfile(userId).recentInvoices().get(0).getRefundStatus());
    }

    @Test
    @DisplayName("DEF-UI-63: chi thêm hoặc hoàn tiền thì hạng đổi đúng tại mốc; profile trả mốc kế tiếp")
    void rankFollowsTotalPaid() {
        assertRank("SILVER", "GOLD", "10000000");
        spend("9999999"); // đã là 250 điểm vì điểm làm tròn, nhưng chưa đủ 10 triệu
        assertRank("SILVER", "GOLD", "10000000");
        spend("1");
        assertRank("GOLD", "DIAMOND", "20000000");
        spend("10000000");
        assertRank("DIAMOND", null, null);
        transactions.executeWithoutResult(tx -> jpaUserRepository.deductPaidAndRecalcRank(userId, BigDecimal.ONE));
        assertRank("GOLD", "DIAMOND", "20000000");
        transactions.executeWithoutResult(
                tx -> jpaUserRepository.deductPaidAndRecalcRank(userId, new BigDecimal("99000000")));
        assertRank("SILVER", "GOLD", "10000000");
    }

    @Test
    @DisplayName("DEF-UI-63: migration nâng hạng tài khoản đã đạt mốc, không hạ ai, chạy lại được")
    void rankMigrationOnlyPromotes() throws Exception {
        String migration = Files.readString(Path.of("migrations/20261225_07_rank_thresholds.sql"));
        String[][] cases = {
                // tổng chi, hạng cũ, hạng sau khi chạy
                {"9999999", "SILVER", "SILVER"}, {"10000000", "SILVER", "GOLD"}, {"19999999", "GOLD", "GOLD"},
                {"20000000", "GOLD", "DIAMOND"}, {"25000000", "SILVER", "DIAMOND"}, {"0", "DIAMOND", "DIAMOND"}};
        for (String[] c : cases) {
            jdbcTemplate.update("update users set total_paid = ?, rank_level = ? where user_id = ?",
                    new BigDecimal(c[0]), c[1], userId);
            for (int run = 0; run < 2; run++) {
                jdbcTemplate.execute(migration);
                assertEquals(c[2], jdbcTemplate.queryForObject(
                        "select rank_level from users where user_id = ?", String.class, userId));
            }
        }
    }

    private void spend(String amount) {
        transactions.executeWithoutResult(
                tx -> jpaUserRepository.accumulatePaidAndRecalcRank(userId, new BigDecimal(amount)));
    }

    private void assertRank(String rank, String next, String nextMin) {
        var user = userUseCase.getProfile(userId).user();
        assertEquals(rank, user.getRankLevel());
        assertEquals(next, user.getNextRankLevel());
        assertEquals(nextMin, user.getNextRankMinTotalPaid() == null
                ? null : user.getNextRankMinTotalPaid().toPlainString());
    }

    private void draft(Long bookingId, boolean deleted) {
        jdbcTemplate.update("insert into pending_ticket_items (booking_id, seat_id, unit_price, created_at, is_deleted) "
                + "values (?, ?, 100000, now(), ?)", bookingId, seatId, deleted);
        Long foodId = jdbcTemplate.queryForObject("insert into foods (name, price, category, is_available, is_deleted) "
                + "values ('Trà sữa', 35000, 'Drink', true, false) returning food_id", Long.class);
        jdbcTemplate.update("insert into booking_food_draft_items "
                + "(booking_id, food_id, quantity, unit_price, created_at, is_deleted) values (?, ?, 2, 35000, now(), ?)",
                bookingId, foodId, deleted);
    }

    private void refund(Long bookingId, String cause, String amount, String status) {
        Long receiptId = jdbcTemplate.queryForObject("insert into payment_receipts "
                + "(booking_id, gateway, transaction_reference, amount, verified_at, status, created_at) "
                + "values (?, 'VNPAY', ?, 100000, now(), 'ALLOCATED', now()) returning payment_receipt_id",
                Long.class, bookingId, "ref-" + bookingId);
        jdbcTemplate.update("insert into refunds "
                + "(payment_receipt_id, booking_id, cause, amount, status, request_reference, created_at) "
                + "values (?, ?, ?, ?, ?, ?, now())",
                receiptId, bookingId, cause, new BigDecimal(amount), status, "refund-" + bookingId);
    }

    private void otherUsersBooking() {
        Long owner = userId;
        UserJpaEntity other = new UserJpaEntity();
        other.setName("Khách khác");
        other.setEmail("khac@recent-invoices.test");
        other.setPassword("x");
        other.setAuthProvider("EMAIL");
        userId = jpaUserRepository.save(other).getUserId();
        bookingWithTicket(BookingStatus.PAID, 9);
        userId = owner;
    }

    private List<Long> listedIds() {
        return userUseCase.getProfile(userId).recentInvoices().stream().map(i -> i.getBookingId()).toList();
    }

    private Long bookingWithTicket(BookingStatus status, int day) {
        Long bookingId = booking(status, day);
        TicketJpaEntity ticket = new TicketJpaEntity();
        ticket.setBookingId(bookingId);
        ticket.setSeatId(seatId);
        ticket.setShowtimeId(showtimeId);
        ticket.setPrice(new BigDecimal("100000"));
        jpaTicketRepository.save(ticket);
        return bookingId;
    }

    private Long booking(BookingStatus status, int day) {
        BookingJpaEntity booking = new BookingJpaEntity();
        booking.setUserId(userId);
        booking.setShowtimeId(showtimeId);
        booking.setStatus(status);
        booking.setPaymentMethod(BookingPaymentMethod.VNPAY);
        booking.setTotalAmount(new BigDecimal("100000"));
        booking.setDiscountAmount(BigDecimal.ZERO);
        booking.setExpiresAt(BASE);
        booking.setIsDeleted(false);
        Long bookingId = jpaBookingRepository.save(booking).getBookingId();
        jdbcTemplate.update("update bookings set created_at = ? where booking_id = ?", BASE.plusDays(day), bookingId);
        return bookingId;
    }
}
