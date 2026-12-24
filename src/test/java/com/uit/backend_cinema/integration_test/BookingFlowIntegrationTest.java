package com.uit.backend_cinema.integration_test;

import com.uit.backend_cinema.modules.auth.infrastructure.entity.RoleJpaEntity;
import com.uit.backend_cinema.modules.auth.infrastructure.entity.UserJpaEntity;
import com.uit.backend_cinema.modules.auth.infrastructure.repository.JpaRoleRepository;
import com.uit.backend_cinema.modules.auth.infrastructure.repository.JpaUserRepository;
import com.uit.backend_cinema.modules.booking.api.dto.CreateBookingRequestDTO;
import com.uit.backend_cinema.modules.booking.domain.entity.Booking;
import com.uit.backend_cinema.modules.booking.domain.entity.BookingPaymentMethod;
import com.uit.backend_cinema.modules.booking.domain.entity.BookingStatus;
import com.uit.backend_cinema.modules.booking.domain.entity.PrePaymentBookingQuote;
import com.uit.backend_cinema.modules.booking.domain.repository.BookingRepository;
import com.uit.backend_cinema.modules.booking.domain.service.BookingService;
import com.uit.backend_cinema.modules.booking.infrastructure.entity.BookingJpaEntity;
import com.uit.backend_cinema.modules.booking.infrastructure.repository.JpaBookingRepository;
import com.uit.backend_cinema.modules.booking.infrastructure.repository.JpaPaymentConfirmationRepository;
import com.uit.backend_cinema.modules.cinema.infrastructure.entity.RoomJpaEntity;
import com.uit.backend_cinema.modules.cinema.infrastructure.repository.JpaRoomRepository;
import com.uit.backend_cinema.modules.notification.domain.repository.OtpStorage;
import com.uit.backend_cinema.modules.outbox.domain.entity.OutboxEventType;
import com.uit.backend_cinema.modules.outbox.infrastructure.entity.OutboxEventJpaEntity;
import com.uit.backend_cinema.modules.outbox.infrastructure.repository.JpaOutboxEventRepository;
import com.uit.backend_cinema.modules.price_config.domain.helper.MovieFormat;
import com.uit.backend_cinema.modules.seat.domain.entity.SeatStatus;
import com.uit.backend_cinema.modules.seat.domain.repository.SeatLockRepository;
import com.uit.backend_cinema.modules.seat.infrastructure.entity.SeatJpaEntity;
import com.uit.backend_cinema.modules.seat.infrastructure.entity.SeatTypeJpaEntity;
import com.uit.backend_cinema.modules.seat.infrastructure.repository.JpaSeatRepository;
import com.uit.backend_cinema.modules.seat.infrastructure.repository.JpaSeatTypeRepository;
import com.uit.backend_cinema.modules.showtime.domain.entity.ShowtimeStatus;
import com.uit.backend_cinema.modules.showtime.infrastructure.entity.ShowtimeJpaEntity;
import com.uit.backend_cinema.modules.showtime.infrastructure.repository.JpaShowtimeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

@SpringBootTest
public class BookingFlowIntegrationTest extends TestcontainersConfig {

    @Autowired
    private BookingService bookingService;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private com.uit.backend_cinema.modules.showtime.domain.service.ShowtimeCancellationService cancellationService;

    @Autowired
    private com.uit.backend_cinema.modules.showtime.domain.service.ShowtimeService showtimeService;

    @Autowired
    private com.uit.backend_cinema.modules.movies.domain.service.MovieService movieService;

    @Autowired
    private com.uit.backend_cinema.modules.cinema.domain.service.RoomService roomService;

    @Autowired
    private com.uit.backend_cinema.modules.cinema.domain.service.CinemaService cinemaService;

    @Autowired
    private com.uit.backend_cinema.modules.seat.domain.service.SeatMapService seatMapService;

    @Autowired
    private com.uit.backend_cinema.modules.cinema.domain.service.RoomCleanupScheduler roomCleanupScheduler;

    @Autowired
    private com.uit.backend_cinema.modules.showtime.api.mapper.ShowtimeApiMapper showtimeApiMapper;

    @Autowired
    private com.uit.backend_cinema.modules.payment.infrastructure.repository.JpaRefundRepository jpaRefundRepository;

    @Autowired
    private com.uit.backend_cinema.modules.movies.infrastructure.repository.JpaMovieRepository jpaMovieRepository;

    @Autowired
    private com.uit.backend_cinema.modules.cinema.infrastructure.repository.JpaCinemaRepository jpaCinemaRepository;

    @Autowired
    private JpaBookingRepository jpaBookingRepository;

    @Autowired
    private JpaPaymentConfirmationRepository jpaPaymentConfirmationRepository;

    @Autowired
    private JpaOutboxEventRepository jpaOutboxEventRepository;

    @Autowired
    private JpaUserRepository jpaUserRepository;

    @Autowired
    private JpaRoleRepository jpaRoleRepository;

    @Autowired
    private JpaRoomRepository jpaRoomRepository;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Autowired
    private JpaSeatRepository jpaSeatRepository;

    @Autowired
    private JpaSeatTypeRepository jpaSeatTypeRepository;

    @Autowired
    private JpaShowtimeRepository jpaShowtimeRepository;

    @MockBean
    private SeatLockRepository seatLockRepository;

    @MockBean
    private OtpStorage otpStorage;

    private Long userId;
    private Long roomId;
    private Long seatId;
    private Long seatTypeId;
    private Long showtimeId;

    @BeforeEach
    void cleanAndSeed() {
        jpaBookingRepository.deleteAllInBatch();
        jpaPaymentConfirmationRepository.deleteAllInBatch();
        jpaOutboxEventRepository.deleteAllInBatch();
        // SQLRestriction bỏ qua ghế đã xóa mềm nên phải xóa thẳng để không vướng khóa ngoại.
        jdbcTemplate.update("delete from seats");
        jpaSeatTypeRepository.deleteAllInBatch();
        jpaShowtimeRepository.deleteAllInBatch();
        jpaRoomRepository.deleteAllInBatch();
        jpaUserRepository.deleteAllInBatch();
        jpaRoleRepository.deleteAllInBatch();

        // Seed Role
        RoleJpaEntity role = new RoleJpaEntity();
        role.setRoleName("ROLE_USER");
        jpaRoleRepository.save(role);

        // Seed User
        UserJpaEntity user = new UserJpaEntity();
        user.setName("John Doe");
        user.setEmail("johndoe@example.com");
        user.setPassword("password");
        user.setRankLevel("SILVER");
        user.setTotalPaid(BigDecimal.ZERO);
        user.setTotalPoint(0);
        user.setAuthProvider("EMAIL");
        user.setIsDeleted(false);
        user.setRoles(Set.of(role));
        user = jpaUserRepository.save(user);
        this.userId = user.getUserId();

        // Seed Room
        RoomJpaEntity room = new RoomJpaEntity();
        room.setCinemaId(1L);
        room.setRoomName("Room 1");
        room.setDeleted(false);
        room = jpaRoomRepository.save(room);
        this.roomId = room.getRoomId();

        // Seed Seat Type
        SeatTypeJpaEntity seatType = new SeatTypeJpaEntity();
        seatType.setTypeName("STANDARD");
        seatType.setPriceMultiplier(BigDecimal.ONE);
        seatType = jpaSeatTypeRepository.save(seatType);
        this.seatTypeId = seatType.getSeatTypeId();

        // Seed Seat
        SeatJpaEntity seat = new SeatJpaEntity();
        seat.setRoomId(roomId);
        seat.setSeatRow(BigDecimal.ONE);
        seat.setSeatCol(BigDecimal.ONE);
        seat.setSeatType(seatType);
        seat.setStatus(SeatStatus.ACTIVE);
        seat.setIsDeleted(false);
        seat = jpaSeatRepository.save(seat);
        this.seatId = seat.getSeatId();

        // Seed Showtime
        ShowtimeJpaEntity showtime = new ShowtimeJpaEntity();
        showtime.setRoomId(roomId);
        showtime.setMovieId(999L);
        showtime.setFormat(MovieFormat.TYPE_2D);
        showtime.setStatus(ShowtimeStatus.AVAILABLE);
        LocalDateTime startTime = LocalDateTime.now().plusDays(1);
        showtime.setStartTime(startTime);
        showtime.setEndTime(startTime.plusHours(2));
        showtime.setOriginalDurationMicros(ChronoUnit.MICROS.between(startTime, showtime.getEndTime()));
        showtime.setBasePrice(new BigDecimal("100000"));
        showtime.setIsDeleted(false);
        showtime = jpaShowtimeRepository.save(showtime);
        this.showtimeId = showtime.getShowtimeId();

        // Mock Seat Lock behaviors
        when(seatLockRepository.promoteLockIfOwner(any(), any(), any(), anyLong())).thenReturn(true);
        when(seatLockRepository.getLockedBy(any(), any())).thenReturn(String.valueOf(userId));
    }

    @Test
    @DisplayName("1. Tạo Booking Chờ Thanh Toán -> Lưu DB Trạng Thái PENDING")
    void testCreateBookingFlow() {
        CreateBookingRequestDTO request = new CreateBookingRequestDTO();
        request.setShowtimeId(showtimeId);
        request.setSeatIds(Collections.singletonList(seatId));
        request.setPaymentMethod(BookingPaymentMethod.MOMO);

        PrePaymentBookingQuote quote = bookingService.createPrePaymentBooking(userId, request);

        assertNotNull(quote);
        assertNotNull(quote.getBookingId());

        Optional<BookingJpaEntity> dbBooking = jpaBookingRepository.findById(quote.getBookingId());
        assertTrue(dbBooking.isPresent());
        assertEquals(BookingStatus.PENDING, dbBooking.get().getStatus());
        assertEquals(userId, dbBooking.get().getUserId());
    }

    @Test
    @DisplayName("2. Xác Nhận Thanh Toán -> Chuyển Trạng Thái Sang PAID")
    void testConfirmPaymentFlow() {
        CreateBookingRequestDTO request = new CreateBookingRequestDTO();
        request.setShowtimeId(showtimeId);
        request.setSeatIds(Collections.singletonList(seatId));
        request.setPaymentMethod(BookingPaymentMethod.MOMO);
        PrePaymentBookingQuote quote = bookingService.createPrePaymentBooking(userId, request);

        bookingService.confirmPaymentByGateway(quote.getBookingId(), "momo-ref-12345", "MOMO");

        Optional<BookingJpaEntity> dbBooking = jpaBookingRepository.findById(quote.getBookingId());
        assertTrue(dbBooking.isPresent());
        assertEquals(BookingStatus.PAID, dbBooking.get().getStatus());

        var confirmations = jpaPaymentConfirmationRepository.findAll();
        assertEquals(1, confirmations.size());
        assertEquals("momo-ref-12345", confirmations.get(0).getPaymentRef());
    }

    @Test
    @DisplayName("3. Tạo Outbox Event Sau Khi Thanh Toán Thành Công")
    void testOutboxEventCreationFlow() {
        CreateBookingRequestDTO request = new CreateBookingRequestDTO();
        request.setShowtimeId(showtimeId);
        request.setSeatIds(Collections.singletonList(seatId));
        request.setPaymentMethod(BookingPaymentMethod.MOMO);
        PrePaymentBookingQuote quote = bookingService.createPrePaymentBooking(userId, request);

        bookingService.confirmPaymentByGateway(quote.getBookingId(), "momo-ref-9999", "MOMO");

        List<OutboxEventJpaEntity> events = jpaOutboxEventRepository.findAll();
        assertFalse(events.isEmpty());

        boolean hasBookingPaidEvent = events.stream()
                .anyMatch(e -> e.getEventType() == OutboxEventType.BOOKING_PAID &&
                        e.getAggregateId().equals(quote.getBookingId().toString()));
        assertTrue(hasBookingPaidEvent);
    }

    @Test
    @DisplayName("4. Dọn Dẹp Booking Hết Hạn -> Chuyển Trạng Thái PENDING Sang EXPIRED")
    void testExpiredBookingCleanupFlow() {
        CreateBookingRequestDTO request = new CreateBookingRequestDTO();
        request.setShowtimeId(showtimeId);
        request.setSeatIds(Collections.singletonList(seatId));
        request.setPaymentMethod(BookingPaymentMethod.MOMO);
        PrePaymentBookingQuote quote = bookingService.createPrePaymentBooking(userId, request);

        // Giả lập booking hết hạn bằng cách cập nhật expires_at lùi về quá khứ 1 tiếng
        BookingJpaEntity jpaBooking = jpaBookingRepository.findById(quote.getBookingId()).orElseThrow();
        jpaBooking.setExpiresAt(LocalDateTime.now().minusHours(1));
        jpaBookingRepository.saveAndFlush(jpaBooking);

        // Kích hoạt dọn dẹp booking hết hạn
        bookingService.expirePendingBookings();

        Optional<BookingJpaEntity> dbBooking = jpaBookingRepository.findById(quote.getBookingId());
        assertTrue(dbBooking.isPresent());
        assertEquals(BookingStatus.EXPIRED, dbBooking.get().getStatus());
    }

    @Test
    @DisplayName("STF-31: Hủy booking đã thanh toán nhả khóa ghế của chủ đơn, giữ khóa của người khác")
    void cancellingPaidBookingReleasesOnlyOwnerSeatLocks() {
        SeatJpaEntity second = new SeatJpaEntity();
        second.setRoomId(roomId);
        second.setSeatRow(BigDecimal.ONE);
        second.setSeatCol(BigDecimal.valueOf(2));
        second.setSeatType(jpaSeatTypeRepository.findById(seatTypeId).orElseThrow());
        second.setStatus(SeatStatus.ACTIVE);
        second.setIsDeleted(false);
        Long secondSeatId = jpaSeatRepository.save(second).getSeatId();

        // Redis giả lập: ghế -> chủ khóa.
        Map<Long, String> locks = new HashMap<>(Map.of(seatId, String.valueOf(userId),
                secondSeatId, String.valueOf(userId)));
        when(seatLockRepository.getLockedBy(any(), any()))
                .thenAnswer(invocation -> locks.get(invocation.<Long>getArgument(1)));
        doAnswer(invocation -> locks.remove(invocation.<Long>getArgument(1)))
                .when(seatLockRepository).unlock(any(), any());

        CreateBookingRequestDTO request = new CreateBookingRequestDTO();
        request.setShowtimeId(showtimeId);
        request.setSeatIds(List.of(seatId, secondSeatId));
        request.setPaymentMethod(BookingPaymentMethod.MOMO);
        Long bookingId = bookingService.createPrePaymentBooking(userId, request).getBookingId();
        bookingService.confirmPaymentByGateway(bookingId, "momo-ref-cancel-" + bookingId, "MOMO");

        // Khóa ghế thứ hai đã hết hạn và được người khác giữ lại.
        String otherUser = String.valueOf(userId + 1);
        locks.put(secondSeatId, otherUser);

        var quote = bookingService.getCancellationQuote(bookingId, userId, false);
        bookingService.cancelBooking(bookingId, userId, false,
                com.uit.backend_cinema.modules.booking.api.dto.CancelBookingRequestDTO.builder()
                        .quoteToken(quote.getQuoteToken()).build());

        assertEquals(BookingStatus.CANCELLED, jpaBookingRepository.findById(bookingId).orElseThrow().getStatus());
        assertEquals(Map.of(secondSeatId, otherUser), locks);
    }

    private Long createPendingForCancellation() {
        CreateBookingRequestDTO request = new CreateBookingRequestDTO();
        request.setShowtimeId(showtimeId);
        request.setSeatIds(List.of(seatId));
        request.setPaymentMethod(BookingPaymentMethod.MOMO);
        return bookingService.createPrePaymentBooking(userId, request).getBookingId();
    }

    @Test
    void administrativeCancellationBeforeDeadlineCommitsWithoutIssuingTickets() {
        Long bookingId = createPendingForCancellation();
        var date = jpaShowtimeRepository.findById(showtimeId).orElseThrow().getStartTime().toLocalDate();
        assertEquals(1, cancellationService.cancelByRoom(roomId, date, date, "maintenance"));
        var booking = jpaBookingRepository.findById(bookingId).orElseThrow();
        assertEquals(BookingStatus.CANCELLED, booking.getStatus());
        assertTrue(booking.getExpiresAt().isAfter(LocalDateTime.now()));
        assertEquals(ShowtimeStatus.CANCELLED, jpaShowtimeRepository.findById(showtimeId).orElseThrow().getStatus());
        org.mockito.Mockito.verify(seatLockRepository).unlock(showtimeId, seatId);
        assertThrows(com.uit.backend_cinema.common.exception.BusinessException.class,
                () -> bookingService.confirmPaymentByGateway(bookingId, "cancelled-payment", "MOMO"));
        assertTrue(jpaPaymentConfirmationRepository.findAll().isEmpty());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = ShowtimeStatus.class, names = {"SOLD_OUT", "HIDDEN"})
    void cancelByRoomIncludesSoldOutAndHiddenShowtimes(ShowtimeStatus status) {
        Long bookingId = createPendingForCancellation();
        var showtime = jpaShowtimeRepository.findById(showtimeId).orElseThrow();
        showtime.setStatus(status);
        jpaShowtimeRepository.saveAndFlush(showtime);
        var date = showtime.getStartTime().toLocalDate();
        assertEquals(1, cancellationService.cancelByRoom(roomId, date, date, "maintenance"));
        assertEquals(BookingStatus.CANCELLED, jpaBookingRepository.findById(bookingId).orElseThrow().getStatus());
        assertEquals(0, cancellationService.cancelByRoom(roomId, date, date, "maintenance"));
    }

    @Test
    void bookedShowtimeBlocksDeletionUntilCancelledAndStaysReadable() {
        Long bookingId = createPendingForCancellation();
        assertScheduleLocked(() -> showtimeService.deleteShowtime(showtimeId));
        assertScheduleLocked(() -> roomService.delete(roomId));
        LocalDateTime expiresAt = jpaBookingRepository.findById(bookingId).orElseThrow().getExpiresAt();
        assertTrue(bookingRepository.hasScheduleBlockingBookings(showtimeId, expiresAt.plusSeconds(29)));
        assertFalse(bookingRepository.hasScheduleBlockingBookings(showtimeId, expiresAt.plusSeconds(31)));
        assertTrue(jpaRoomRepository.findById(roomId).isPresent());

        var update = showtimeService.getById(showtimeId);
        update.setStatus(ShowtimeStatus.CANCELLED);
        cancellationService.updateShowtime(update);
        assertEquals(BookingStatus.CANCELLED, jpaBookingRepository.findById(bookingId).orElseThrow().getStatus());

        roomService.delete(roomId);
        assertTrue(jpaRoomRepository.findById(roomId).isEmpty());
        assertEquals(ShowtimeStatus.CANCELLED, showtimeService.getById(showtimeId).getStatus());
    }

    @Test
    void deletingMovieKeepsFinishedShowtimesAndPublicQueriesHideDeletedOnes() {
        var movie = new com.uit.backend_cinema.modules.movies.infrastructure.entity.MovieJpaEntity();
        movie.setTitle("Phim thử");
        movie.setDuration(120);
        movie.setAgeRating("P");
        Long movieId = jpaMovieRepository.save(movie).getMovieId();
        var cinema = new com.uit.backend_cinema.modules.cinema.infrastructure.entity.CinemaJpaEntity();
        cinema.setName("Rạp thử");
        cinema.setAddress("Địa chỉ");
        Long cinemaId = jpaCinemaRepository.save(cinema).getCinemaId();
        var room = jpaRoomRepository.findById(roomId).orElseThrow();
        room.setCinemaId(cinemaId);
        jpaRoomRepository.save(room);
        var upcoming = jpaShowtimeRepository.findById(showtimeId).orElseThrow();
        upcoming.setMovieId(movieId);
        jpaShowtimeRepository.save(upcoming);
        LocalDateTime past = LocalDateTime.now().minusDays(2);
        ShowtimeJpaEntity finished = new ShowtimeJpaEntity();
        finished.setRoomId(roomId);
        finished.setMovieId(movieId);
        finished.setFormat(MovieFormat.TYPE_2D);
        finished.setStatus(ShowtimeStatus.AVAILABLE);
        finished.setStartTime(past);
        finished.setEndTime(past.plusHours(2));
        finished.setOriginalDurationMicros(7_200_000_000L);
        finished.setBasePrice(new BigDecimal("100000"));
        finished.setIsDeleted(false);
        Long finishedId = jpaShowtimeRepository.save(finished).getShowtimeId();
        var date = upcoming.getStartTime().toLocalDate();
        assertNotNull(showtimeService.getShowtimesByMovieId(movieId, date));
        assertEquals(1, showtimeService.getShowtimesByCinemaId(cinemaId, date).size());

        Long bookingId = createPendingForCancellation();
        assertScheduleLocked(() -> movieService.deleteMovie(movieId));
        assertScheduleLocked(() -> cinemaService.delete(cinemaId));
        jpaBookingRepository.deleteById(bookingId);

        showtimeService.deleteShowtime(showtimeId);
        assertNull(showtimeService.getShowtimesByMovieId(movieId, date));
        assertTrue(showtimeService.getShowtimesByCinemaId(cinemaId, date).isEmpty());
        assertEquals(movieId, showtimeService.getByIdIncludingDeleted(showtimeId).getMovieId());

        movieService.deleteMovie(movieId);
        cinemaService.delete(cinemaId);
        assertTrue(jpaMovieRepository.findById(movieId).isEmpty());
        assertEquals("Phim thử", movieService.getByIdIncludingDeleted(movieId).getTitle());
        assertTrue(jpaShowtimeRepository.findById(finishedId).isPresent());
    }

    @Test
    void replacedRoomIsHiddenFromRoomListButKeepsItsSeatsAndShowtimes() {
        Long cinemaId = moveSeededRoomToNewCinema();

        Long newRoomId = replaceSeatMapOf(roomId, cinemaId);

        var rooms = roomService.findAllByCinemaId(cinemaId);
        assertEquals(1, rooms.size());
        assertEquals("Room 1", rooms.get(0).getRoomName());
        assertNotEquals(roomId, newRoomId);
        assertEquals("Room 1", roomService.findById(roomId).getRoomName());
        assertTrue(jpaSeatRepository.findById(seatId).isPresent());
        assertEquals(roomId, jpaShowtimeRepository.findById(showtimeId).orElseThrow().getRoomId());
    }

    @Test
    void replacedRoomAndItsReplacementShareOneSchedule() {
        Long cinemaId = moveSeededRoomToNewCinema();
        LocalDateTime tenAm = java.time.LocalDate.now().plusDays(2).atTime(10, 0);
        Long movieId = moveSeededShowtimeTo(tenAm);
        Long newRoomId = replaceSeatMapOf(roomId, cinemaId);
        Long unrelatedRoomId = createRoom(cinemaId, "Room 2");
        long before = jpaShowtimeRepository.count();

        assertOverlap(() -> showtimeService.createShowtime(showtimeAt(movieId, newRoomId, tenAm)));
        assertEquals(before, jpaShowtimeRepository.count());

        showtimeService.createShowtime(showtimeAt(movieId, newRoomId, tenAm.plusHours(8)));
        showtimeService.createShowtime(showtimeAt(movieId, unrelatedRoomId, tenAm));
        assertEquals(before + 2, jpaShowtimeRepository.count());

        // Chiều ngược lại: ID phòng cũ cũng phải thấy suất ở phòng mới.
        assertOverlap(() -> showtimeService.createShowtime(showtimeAt(movieId, roomId, tenAm.plusHours(8))));
        assertEquals(before + 2, jpaShowtimeRepository.count());
    }

    @Test
    void scheduleStaysSharedAfterAnIntermediateRoomIsCleanedUp() {
        Long cinemaId = moveSeededRoomToNewCinema();
        LocalDateTime tenAm = java.time.LocalDate.now().plusDays(2).atTime(10, 0);
        Long movieId = moveSeededShowtimeTo(tenAm);
        Long secondRoomId = replaceSeatMapOf(roomId, cinemaId);
        Long thirdRoomId = replaceSeatMapOf(secondRoomId, cinemaId);
        roomCleanupScheduler.cleanupLegacyRooms();
        assertEquals(Boolean.TRUE, jdbcTemplate.queryForObject(
                "select cleaned_up from pending_room_cleanups where old_room_id = ?", Boolean.class, secondRoomId));

        assertOverlap(() -> showtimeService.createShowtime(showtimeAt(movieId, thirdRoomId, tenAm)));
    }

    @Test
    void adminListingOfAReplacedRoomIncludesShowsFromEveryLinkedId() {
        Long cinemaId = moveSeededRoomToNewCinema();
        var day = java.time.LocalDate.now().plusDays(2);
        Long movieId = moveSeededShowtimeTo(day.atTime(14, 0));
        Long newRoomId = replaceSeatMapOf(roomId, cinemaId);
        Long unrelatedRoomId = createRoom(cinemaId, "Room 2");
        showtimeService.createShowtime(showtimeAt(movieId, newRoomId, day.atTime(18, 0)));
        showtimeService.createShowtime(showtimeAt(movieId, newRoomId, day.atTime(8, 0)));
        showtimeService.createShowtime(showtimeAt(movieId, unrelatedRoomId, day.atTime(10, 0)));

        for (Long requested : List.of(newRoomId, roomId)) {
            var listed = showtimeService.getShowtimesByRoomAndDate(requested, day);
            assertEquals(List.of(day.atTime(8, 0), day.atTime(14, 0), day.atTime(18, 0)),
                    listed.stream().map(s -> s.getStartTime()).toList());
            // Giữ ID phòng thật của từng suất để sửa giá không bị hiểu là chuyển phòng.
            assertEquals(List.of(newRoomId, roomId, newRoomId), listed.stream().map(s -> s.getRoomId()).toList());
        }
    }

    @Test
    void oldRoomShowtimeCanBeEditedAndCancelledThroughTheNewRoomListing() {
        Long cinemaId = moveSeededRoomToNewCinema();
        var day = java.time.LocalDate.now().plusDays(2);
        Long movieId = moveSeededShowtimeTo(day.atTime(14, 0));
        Long bookingId = payForSeededShowtime("old-room-edit");
        Long newRoomId = replaceSeatMapOf(roomId, cinemaId);
        var listed = showtimeService.getShowtimesByRoomAndDate(newRoomId, day);
        assertEquals(1, listed.size());

        var update = showtimeAt(movieId, listed.get(0).getRoomId(), listed.get(0).getStartTime());
        update.setShowtimeId(listed.get(0).getShowtimeId());
        update.setStatus(ShowtimeStatus.AVAILABLE);
        update.setBasePrice(new BigDecimal("120000"));
        cancellationService.updateShowtime(update);

        var saved = jpaShowtimeRepository.findById(showtimeId).orElseThrow();
        assertEquals(roomId, saved.getRoomId());
        assertEquals(0, new BigDecimal("120000").compareTo(saved.getBasePrice()));

        update.setStatus(ShowtimeStatus.CANCELLED);
        cancellationService.updateShowtime(update);

        assertEquals(ShowtimeStatus.CANCELLED, jpaShowtimeRepository.findById(showtimeId).orElseThrow().getStatus());
        assertRefundedForShowtimeCancellation(bookingId);
    }

    @Test
    void cancellingTheNewRoomAlsoCancelsAndRefundsShowsLeftInTheOldRoom() {
        Long cinemaId = moveSeededRoomToNewCinema();
        var day = java.time.LocalDate.now().plusDays(2);
        Long movieId = moveSeededShowtimeTo(day.atTime(14, 0));
        Long bookingId = payForSeededShowtime("old-room-cancel");
        Long newRoomId = replaceSeatMapOf(roomId, cinemaId);
        Long unrelatedRoomId = createRoom(cinemaId, "Room 2");
        showtimeService.createShowtime(showtimeAt(movieId, newRoomId, day.atTime(18, 0)));
        showtimeService.createShowtime(showtimeAt(movieId, unrelatedRoomId, day.atTime(10, 0)));

        assertEquals(2, cancellationService.cancelByRoom(newRoomId, day, day, "maintenance"));

        assertEquals(ShowtimeStatus.CANCELLED, jpaShowtimeRepository.findById(showtimeId).orElseThrow().getStatus());
        assertEquals(ShowtimeStatus.CANCELLED,
                showtimeService.getShowtimesByRoomAndDate(newRoomId, day).get(1).getStatus());
        assertEquals(ShowtimeStatus.AVAILABLE,
                showtimeService.getShowtimesByRoomAndDate(unrelatedRoomId, day).get(0).getStatus());
        assertRefundedForShowtimeCancellation(bookingId);
    }

    @Test
    void newRoomListingStillWorksForPastShowsOfACleanedUpRoom() {
        Long cinemaId = moveSeededRoomToNewCinema();
        var yesterday = java.time.LocalDate.now().minusDays(1);
        moveSeededShowtimeTo(yesterday.atTime(10, 0));
        Long newRoomId = replaceSeatMapOf(roomId, cinemaId);
        roomCleanupScheduler.cleanupLegacyRooms();
        assertTrue(jpaRoomRepository.findById(roomId).isEmpty());

        var listed = showtimeService.getShowtimesByRoomAndDate(newRoomId, yesterday);

        assertEquals(1, listed.size());
        var dto = showtimeApiMapper.toShowtimeDetailDTO(listed.get(0));
        assertEquals(showtimeId, dto.getShowtimeId());
        assertEquals(roomId, dto.getRoomId());
        assertNull(dto.getRoomName());
        assertNull(dto.getCinemaId());
        assertNull(dto.getCinemaName());
        assertNull(dto.getMovieTitle());
    }

    private Long createRoom(Long cinemaId, String name) {
        var room = new RoomJpaEntity();
        room.setCinemaId(cinemaId);
        room.setRoomName(name);
        return jpaRoomRepository.save(room).getRoomId();
    }

    private Long payForSeededShowtime(String paymentRef) {
        Long bookingId = createPendingForCancellation();
        bookingService.confirmPaymentByGateway(bookingId, paymentRef, "MOMO");
        return bookingId;
    }

    private void assertRefundedForShowtimeCancellation(Long bookingId) {
        var booking = jpaBookingRepository.findById(bookingId).orElseThrow();
        assertEquals(BookingStatus.CANCELLED, booking.getStatus());
        var refunds = jpaRefundRepository.findByBookingId(bookingId);
        assertEquals(1, refunds.size());
        assertEquals(com.uit.backend_cinema.modules.payment.domain.entity.RefundCause.SHOWTIME_CANCELLED,
                refunds.get(0).getCause());
        assertEquals(0, booking.getTotalAmount().compareTo(refunds.get(0).getAmount()));
    }

    private Long moveSeededRoomToNewCinema() {
        var cinema = new com.uit.backend_cinema.modules.cinema.infrastructure.entity.CinemaJpaEntity();
        cinema.setName("Rạp thử");
        cinema.setAddress("Địa chỉ");
        Long cinemaId = jpaCinemaRepository.save(cinema).getCinemaId();
        var room = jpaRoomRepository.findById(roomId).orElseThrow();
        room.setCinemaId(cinemaId);
        jpaRoomRepository.save(room);
        return cinemaId;
    }

    private Long moveSeededShowtimeTo(LocalDateTime start) {
        var movie = new com.uit.backend_cinema.modules.movies.infrastructure.entity.MovieJpaEntity();
        movie.setTitle("Phim thử");
        movie.setDuration(120);
        movie.setAgeRating("P");
        Long movieId = jpaMovieRepository.save(movie).getMovieId();
        var showtime = jpaShowtimeRepository.findById(showtimeId).orElseThrow();
        showtime.setMovieId(movieId);
        showtime.setStartTime(start);
        showtime.setEndTime(start.plusHours(2));
        jpaShowtimeRepository.save(showtime);
        return movieId;
    }

    /** Thay sơ đồ ghế và trả ID phòng mới (phòng duy nhất còn hiện trong danh sách lúc này). */
    private Long replaceSeatMapOf(Long oldRoomId, Long cinemaId) {
        var seatType = new com.uit.backend_cinema.modules.seat.domain.entity.SeatType();
        seatType.setSeatTypeId(seatTypeId);
        var newSeat = new com.uit.backend_cinema.modules.seat.domain.entity.Seat();
        newSeat.setSeatRow(BigDecimal.ONE);
        newSeat.setSeatCol(BigDecimal.valueOf(2));
        newSeat.setSeatType(seatType);
        newSeat.setStatus(SeatStatus.ACTIVE);
        newSeat.setIsDeleted(false);
        seatMapService.replaceSeatMap(oldRoomId, List.of(newSeat));
        return roomService.findAllByCinemaId(cinemaId).get(0).getRoomId();
    }

    private com.uit.backend_cinema.modules.showtime.domain.entity.Showtime showtimeAt(
            Long movieId, Long targetRoomId, LocalDateTime start) {
        var showtime = new com.uit.backend_cinema.modules.showtime.domain.entity.Showtime();
        showtime.setMovieId(movieId);
        showtime.setRoomId(targetRoomId);
        showtime.setFormat(MovieFormat.TYPE_2D);
        showtime.setStartTime(start);
        showtime.setBasePrice(new BigDecimal("100000"));
        return showtime;
    }

    private void assertOverlap(org.junit.jupiter.api.function.Executable action) {
        var exception = assertThrows(com.uit.backend_cinema.common.exception.BusinessException.class, action);
        assertEquals(com.uit.backend_cinema.common.exception.ErrorCode.VALIDATION_FAILED, exception.getCode());
        assertEquals("Suất chiếu trùng lặp với suất chiếu hiện có", exception.getMessage());
    }

    private void assertScheduleLocked(org.junit.jupiter.api.function.Executable action) {
        assertEquals(com.uit.backend_cinema.common.exception.ErrorCode.SHOWTIME_SCHEDULE_LOCKED,
                assertThrows(com.uit.backend_cinema.common.exception.BusinessException.class, action).getCode());
    }

    @Test
    void missingPaidReceiptRollsBackScheduleAndEarlierPendingCancellationWithoutUnlockingRedis() {
        Long pendingId = createPendingForCancellation();
        Long paidId = createPendingForCancellation();
        var paid = jpaBookingRepository.findById(paidId).orElseThrow();
        paid.setStatus(BookingStatus.PAID); // Historical booking with no verifiable receipt.
        jpaBookingRepository.saveAndFlush(paid);
        var date = jpaShowtimeRepository.findById(showtimeId).orElseThrow().getStartTime().toLocalDate();
        assertThrows(com.uit.backend_cinema.common.exception.BusinessException.class,
                () -> cancellationService.cancelByRoom(roomId, date, date, "maintenance"));
        assertEquals(ShowtimeStatus.AVAILABLE, jpaShowtimeRepository.findById(showtimeId).orElseThrow().getStatus());
        assertEquals(BookingStatus.PENDING, jpaBookingRepository.findById(pendingId).orElseThrow().getStatus());
        assertEquals(BookingStatus.PAID, jpaBookingRepository.findById(paidId).orElseThrow().getStatus());
        org.mockito.Mockito.verify(seatLockRepository, org.mockito.Mockito.never()).unlock(any(), any());
    }

    @Test
    void legacyQuarantineSurvivesJpaMappingAndPreventsCancellation() {
        Long bookingId = createPendingForCancellation();
        var booking = jpaBookingRepository.findById(bookingId).orElseThrow();
        booking.setStatus(BookingStatus.PAID);
        booking.setLegacySnapshotStatus("REVIEW_REQUIRED");
        jpaBookingRepository.saveAndFlush(booking);
        assertThrows(com.uit.backend_cinema.common.exception.BusinessException.class,
                () -> bookingService.getCancellationQuote(bookingId, userId, false));
        assertThrows(com.uit.backend_cinema.common.exception.BusinessException.class,
                () -> bookingService.cancelBooking(bookingId, userId, false,
                        com.uit.backend_cinema.modules.booking.api.dto.CancelBookingRequestDTO.builder()
                                .expectedRefundAmount(booking.getTotalAmount()).build()));
        assertEquals(BookingStatus.PAID, jpaBookingRepository.findById(bookingId).orElseThrow().getStatus());
    }

    @Test
    @DisplayName("5. Kiểm Tra Khóa Lạc Quan (Optimistic Lock) Khi Cập Nhật Booking Trùng Phiên Bản")
    void testOptimisticLockingOnBooking() {
        CreateBookingRequestDTO request = new CreateBookingRequestDTO();
        request.setShowtimeId(showtimeId);
        request.setSeatIds(Collections.singletonList(seatId));
        request.setPaymentMethod(BookingPaymentMethod.MOMO);
        PrePaymentBookingQuote quote = bookingService.createPrePaymentBooking(userId, request);

        // Fetch cùng một booking ở 2 đối tượng domain khác nhau (có cùng phiên bản version ban đầu)
        Booking booking1 = bookingRepository.findById(quote.getBookingId()).orElseThrow();
        Booking booking2 = bookingRepository.findById(quote.getBookingId()).orElseThrow();

        assertNotNull(booking1.getVersion());
        assertEquals(booking1.getVersion(), booking2.getVersion());

        // Thay đổi và lưu đối tượng thứ nhất -> tăng version lên
        booking1.setStatus(BookingStatus.PAID);
        bookingRepository.save(booking1);

        // Thay đổi và lưu đối tượng thứ hai (phiên bản version trong tay vẫn là 0)
        // Lưu lần này phải ném ra lỗi khóa lạc quan ObjectOptimisticLockingFailureException
        booking2.setStatus(BookingStatus.EXPIRED);
        assertThrows(ObjectOptimisticLockingFailureException.class, () -> {
            bookingRepository.save(booking2);
        });
    }
}
