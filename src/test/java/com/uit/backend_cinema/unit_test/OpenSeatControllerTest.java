package com.uit.backend_cinema.unit_test;

import com.uit.backend_cinema.common.util.ApiResponse;
import com.uit.backend_cinema.modules.price_config.domain.helper.DayType;
import com.uit.backend_cinema.modules.price_config.domain.helper.MovieFormat;
import com.uit.backend_cinema.modules.price_config.domain.helper.TimeSlot;
import com.uit.backend_cinema.modules.price_config.domain.repository.HolidayRepository;
import com.uit.backend_cinema.modules.price_config.domain.repository.PriceConfigRepository;
import com.uit.backend_cinema.modules.price_config.domain.service.PriceConfigService;
import com.uit.backend_cinema.modules.seat.api.controller.OpenSeatController;
import com.uit.backend_cinema.modules.seat.api.dto.SeatDTO;
import com.uit.backend_cinema.modules.seat.api.mapper.SeatApiMapper;
import com.uit.backend_cinema.modules.seat.domain.entity.Seat;
import com.uit.backend_cinema.modules.seat.domain.entity.SeatType;
import com.uit.backend_cinema.modules.seat.domain.service.SeatService;
import com.uit.backend_cinema.modules.showtime.domain.entity.Showtime;
import com.uit.backend_cinema.modules.showtime.domain.service.ShowtimeService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mapstruct.factory.Mappers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OpenSeatControllerTest {
    private static final LocalDate HOLIDAY = LocalDate.of(2026, 1, 1);

    private final SeatService seatService = mock(SeatService.class);
    private final ShowtimeService showtimeService = mock(ShowtimeService.class);
    private final PriceConfigRepository priceConfigRepository = mock(PriceConfigRepository.class);
    private final HolidayRepository holidayRepository = mock(HolidayRepository.class);
    private final SeatApiMapper seatApiMapper = Mappers.getMapper(SeatApiMapper.class);
    private final OpenSeatController controller = new OpenSeatController(seatService, seatApiMapper,
            showtimeService, new PriceConfigService(priceConfigRepository, holidayRepository));

    @ParameterizedTest(name = "{0} lúc {1}: ghế thường {2}, ghế VIP {3}")
    @DisplayName("Giá ghế = hệ số loại ghế × giá gốc × hệ số suất")
    @CsvSource({
            "TYPE_2D,   2026-05-07T09:00, 80000,  120000", // ngày thường, sáng
            "TYPE_3D,   2026-05-07T13:00, 130000, 195000", // ngày thường, chiều
            "TYPE_IMAX, 2026-05-07T19:00, 165000, 247500", // ngày thường, tối
            "TYPE_2D,   2026-04-26T12:00, 120000, 180000", // cuối tuần
            "TYPE_3D,   2026-04-26T12:00, 156000, 234000",
            "TYPE_IMAX, 2026-04-26T12:00, 180000, 270000",
            "TYPE_2D,   2026-01-01T12:00, 150000, 225000", // lễ
            "TYPE_3D,   2026-01-01T12:00, 195000, 292500",
            "TYPE_IMAX, 2026-01-01T12:00, 225000, 337500"
    })
    void seatPriceMatchesFormula(MovieFormat format, LocalDateTime startTime, BigDecimal normal, BigDecimal vip) {
        when(priceConfigRepository.findByMovieFormat(MovieFormat.TYPE_2D)).thenReturn(multiplier("1.00"));
        when(priceConfigRepository.findByMovieFormat(MovieFormat.TYPE_3D)).thenReturn(multiplier("1.30"));
        when(priceConfigRepository.findByMovieFormat(MovieFormat.TYPE_IMAX)).thenReturn(multiplier("1.50"));
        when(priceConfigRepository.findByTimeSlot(TimeSlot.MORNING)).thenReturn(multiplier("0.80"));
        when(priceConfigRepository.findByTimeSlot(TimeSlot.AFTERNOON)).thenReturn(multiplier("1.00"));
        when(priceConfigRepository.findByTimeSlot(TimeSlot.EVENING)).thenReturn(multiplier("1.10"));
        when(priceConfigRepository.findByDayType(DayType.WEEKEND)).thenReturn(multiplier("1.20"));
        when(priceConfigRepository.findByDayType(DayType.HOLIDAY)).thenReturn(multiplier("1.50"));
        when(holidayRepository.isHoliday(HOLIDAY)).thenReturn(true);

        Showtime showtime = new Showtime();
        showtime.setRoomId(3L);
        showtime.setFormat(format);
        showtime.setStartTime(startTime);
        showtime.setBasePrice(new BigDecimal("100000"));
        when(showtimeService.getById(5L)).thenReturn(showtime);
        when(seatService.getSeatsByRoomId(3L, 5L)).thenReturn(List.of(seat(1L, "1.00"), seat(2L, "1.50")));

        List<SeatDTO> seats = seatsOf(5L);

        assertEquals(0, normal.compareTo(seats.get(0).getPrice()));
        assertEquals(0, vip.compareTo(seats.get(1).getPrice()));
        // Hệ số suất chỉ tính một lần cho cả danh sách ghế
        verify(priceConfigRepository, times(1)).findByMovieFormat(any());
    }

    @Test
    @DisplayName("Ghế không gắn với suất chiếu thì price để null")
    void mapperLeavesPriceNull() {
        assertNull(seatApiMapper.toDto(seat(1L, "1.00")).getPrice());
    }

    @SuppressWarnings("unchecked")
    private List<SeatDTO> seatsOf(Long showtimeId) {
        return ((ApiResponse<List<SeatDTO>>) controller.getSeatsByShowtime(showtimeId).getBody()).getData();
    }

    private Optional<BigDecimal> multiplier(String value) {
        return Optional.of(new BigDecimal(value));
    }

    private Seat seat(Long seatId, String priceMultiplier) {
        SeatType seatType = new SeatType();
        seatType.setPriceMultiplier(new BigDecimal(priceMultiplier));
        Seat seat = new Seat();
        seat.setSeatId(seatId);
        seat.setSeatRow(BigDecimal.ONE);
        seat.setSeatCol(BigDecimal.ONE);
        seat.setSeatType(seatType);
        return seat;
    }
}
