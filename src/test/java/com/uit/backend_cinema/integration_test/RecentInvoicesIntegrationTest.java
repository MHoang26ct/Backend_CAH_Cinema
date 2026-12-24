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
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Danh sách booking gần nhất trong GET /api/v1/users/me, trên PostgreSQL thật. */
@SpringBootTest
class RecentInvoicesIntegrationTest extends TestcontainersConfig {

    private static final LocalDateTime BASE = LocalDateTime.of(2026, 1, 1, 8, 0);

    @Autowired private UserUseCase userUseCase;
    @Autowired private JdbcTemplate jdbcTemplate;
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
        for (String table : List.of("tickets", "bookings", "seats", "seat_types", "showtimes", "rooms", "movies", "cinemas")) {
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
