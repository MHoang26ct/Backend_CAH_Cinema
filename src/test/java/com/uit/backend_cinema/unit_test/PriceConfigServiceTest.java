package com.uit.backend_cinema.unit_test;

import com.uit.backend_cinema.modules.price_config.domain.entity.PriceConfig;
import com.uit.backend_cinema.modules.price_config.domain.helper.DayType;
import com.uit.backend_cinema.modules.price_config.domain.helper.MovieFormat;
import com.uit.backend_cinema.modules.price_config.domain.helper.TimeSlot;
import com.uit.backend_cinema.modules.price_config.domain.repository.HolidayRepository;
import com.uit.backend_cinema.modules.price_config.domain.repository.PriceConfigRepository;
import com.uit.backend_cinema.modules.price_config.domain.service.PriceConfigService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PriceConfigServiceTest {

    @InjectMocks
    private PriceConfigService priceConfigService;

    @Mock
    private PriceConfigRepository priceConfigRepository;

    @Mock
    private HolidayRepository holidayRepository;

    @Test
    @DisplayName("Price config đặc biệt: WEEKDAY MORNING + 2D = 0.80 * 1.00")
    void getPriceMultiplierForWeekdayMorning2D() {
        LocalDateTime showtime = LocalDateTime.of(2026, 5, 7, 9, 0);
        when(holidayRepository.isHoliday(showtime.toLocalDate())).thenReturn(false);
        when(priceConfigRepository.findByMovieFormat(MovieFormat.TYPE_2D))
                .thenReturn(Optional.of(new BigDecimal("1.00")));
        when(priceConfigRepository.findByTimeSlot(TimeSlot.MORNING))
                .thenReturn(Optional.of(new BigDecimal("0.80")));

        BigDecimal result = priceConfigService.getPriceMultiplier(showtime, MovieFormat.TYPE_2D);

        assertEquals(0, result.compareTo(new BigDecimal("0.8000")));
    }

    @Test
    @DisplayName("Price config đặc biệt: WEEKDAY AFTERNOON + 3D = 1.00 * 1.30")
    void getPriceMultiplierForWeekdayAfternoon3D() {
        LocalDateTime showtime = LocalDateTime.of(2026, 5, 7, 13, 0);
        when(holidayRepository.isHoliday(showtime.toLocalDate())).thenReturn(false);
        when(priceConfigRepository.findByMovieFormat(MovieFormat.TYPE_3D))
                .thenReturn(Optional.of(new BigDecimal("1.30")));
        when(priceConfigRepository.findByTimeSlot(TimeSlot.AFTERNOON))
                .thenReturn(Optional.of(new BigDecimal("1.00")));

        BigDecimal result = priceConfigService.getPriceMultiplier(showtime, MovieFormat.TYPE_3D);

        assertEquals(0, result.compareTo(new BigDecimal("1.3000")));
    }

    @Test
    @DisplayName("Price config đặc biệt: WEEKDAY EVENING + IMAX = 1.20 * 1.50")
    void getPriceMultiplierForWeekdayEveningImax() {
        LocalDateTime showtime = LocalDateTime.of(2026, 5, 7, 19, 0);
        when(holidayRepository.isHoliday(showtime.toLocalDate())).thenReturn(false);
        when(priceConfigRepository.findByMovieFormat(MovieFormat.TYPE_IMAX))
                .thenReturn(Optional.of(new BigDecimal("1.50")));
        when(priceConfigRepository.findByTimeSlot(TimeSlot.EVENING))
                .thenReturn(Optional.of(new BigDecimal("1.20")));

        BigDecimal result = priceConfigService.getPriceMultiplier(showtime, MovieFormat.TYPE_IMAX);

        assertEquals(0, result.compareTo(new BigDecimal("1.8000")));
    }

    @Test
    @DisplayName("Price config đặc biệt: WEEKEND không cần time_slot, cuối tuần + IMAX = 1.20 * 1.50")
    void getPriceMultiplierForWeekendImax() {
        LocalDateTime weekendDate = LocalDateTime.of(2026, 4, 26, 12, 0);
        when(holidayRepository.isHoliday(weekendDate.toLocalDate())).thenReturn(false);
        when(priceConfigRepository.findByMovieFormat(MovieFormat.TYPE_IMAX))
                .thenReturn(Optional.of(new BigDecimal("1.50")));
        when(priceConfigRepository.findByDayType(DayType.WEEKEND))
                .thenReturn(Optional.of(new BigDecimal("1.20")));

        BigDecimal result = priceConfigService.getPriceMultiplier(weekendDate, MovieFormat.TYPE_IMAX);

        assertEquals(0, result.compareTo(new BigDecimal("1.8000")));
    }

    @Test
    @DisplayName("Price config đặc biệt: HOLIDAY ưu tiên hơn WEEKEND, ngày lễ + 3D = 1.50 * 1.30")
    void getPriceMultiplierForHoliday3D() {
        LocalDateTime holidayDate = LocalDateTime.of(2026, 1, 1, 12, 0);
        when(holidayRepository.isHoliday(holidayDate.toLocalDate())).thenReturn(true);
        when(priceConfigRepository.findByMovieFormat(MovieFormat.TYPE_3D))
                .thenReturn(Optional.of(new BigDecimal("1.30")));
        when(priceConfigRepository.findByDayType(DayType.HOLIDAY))
                .thenReturn(Optional.of(new BigDecimal("1.50")));

        BigDecimal result = priceConfigService.getPriceMultiplier(holidayDate, MovieFormat.TYPE_3D);

        assertEquals(0, result.compareTo(new BigDecimal("1.9500")));
    }

    @Test
    @DisplayName("Price config: dữ liệu đầu vào null thì ném IllegalArgumentException")
    void getPriceMultiplierRejectsNullInputs() {
        assertThrows(IllegalArgumentException.class,
                () -> priceConfigService.getPriceMultiplier(null, MovieFormat.TYPE_2D));
        assertThrows(IllegalArgumentException.class,
                () -> priceConfigService.getPriceMultiplier(LocalDateTime.now(), null));
    }

    @Test
    @DisplayName("Price config: cập nhật hệ số không làm mất hay đổi chiều cấu hình đang lưu")
    void updatePriceConfigKeepsDimensions() {
        PriceConfig format3D = config(1L, "1.30");
        format3D.setMovieFormat(MovieFormat.TYPE_3D);
        PriceConfig weekend = config(2L, "1.20");
        weekend.setDayType(DayType.WEEKEND);
        PriceConfig weekdayMorning = config(3L, "0.80");
        weekdayMorning.setDayType(DayType.WEEKDAY);
        weekdayMorning.setTimeSlot(TimeSlot.MORNING);
        when(priceConfigRepository.findByConfigId(1L)).thenReturn(Optional.of(format3D));
        when(priceConfigRepository.findByConfigId(2L)).thenReturn(Optional.of(weekend));
        when(priceConfigRepository.findByConfigId(3L)).thenReturn(Optional.of(weekdayMorning));
        when(priceConfigRepository.save(any())).thenAnswer(call -> call.getArgument(0));

        PriceConfig updated3D = priceConfigService.updatePriceConfig(config(1L, "1.40"));
        PriceConfig updatedWeekend = priceConfigService.updatePriceConfig(config(2L, "1.25"));
        PriceConfig otherDimension = config(3L, "0.85");
        otherDimension.setTimeSlot(TimeSlot.EVENING);
        PriceConfig updatedMorning = priceConfigService.updatePriceConfig(otherDimension);

        assertEquals(new BigDecimal("1.40"), updated3D.getMultiplier());
        assertEquals(MovieFormat.TYPE_3D, updated3D.getMovieFormat());
        assertEquals(new BigDecimal("1.25"), updatedWeekend.getMultiplier());
        assertEquals(DayType.WEEKEND, updatedWeekend.getDayType());
        assertEquals(new BigDecimal("0.85"), updatedMorning.getMultiplier());
        assertEquals(DayType.WEEKDAY, updatedMorning.getDayType());
        assertEquals(TimeSlot.MORNING, updatedMorning.getTimeSlot());
    }

    @Test
    @DisplayName("Price config: dòng đã mất hết chiều thì gửi lại được để khôi phục")
    void updatePriceConfigRestoresLostDimensions() {
        when(priceConfigRepository.findByConfigId(1L)).thenReturn(Optional.of(config(1L, "1.30")));
        when(priceConfigRepository.save(any())).thenAnswer(call -> call.getArgument(0));
        PriceConfig request = config(1L, "1.40");
        request.setMovieFormat(MovieFormat.TYPE_3D);

        PriceConfig updated = priceConfigService.updatePriceConfig(request);

        assertEquals(MovieFormat.TYPE_3D, updated.getMovieFormat());
        assertEquals(new BigDecimal("1.40"), updated.getMultiplier());
    }

    private PriceConfig config(Long configId, String multiplier) {
        PriceConfig config = new PriceConfig();
        config.setConfigId(configId);
        config.setMultiplier(new BigDecimal(multiplier));
        return config;
    }
}
