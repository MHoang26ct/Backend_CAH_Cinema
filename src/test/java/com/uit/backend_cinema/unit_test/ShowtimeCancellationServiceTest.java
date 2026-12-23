package com.uit.backend_cinema.unit_test;

import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import com.uit.backend_cinema.common.exception.BusinessException;
import com.uit.backend_cinema.common.exception.ErrorCode;
import com.uit.backend_cinema.modules.booking.domain.service.BookingService;
import com.uit.backend_cinema.modules.price_config.domain.helper.MovieFormat;
import com.uit.backend_cinema.modules.showtime.api.mapper.ShowtimeApiMapper;
import com.uit.backend_cinema.modules.showtime.domain.entity.Showtime;
import com.uit.backend_cinema.modules.showtime.domain.entity.ShowtimeStatus;
import com.uit.backend_cinema.modules.showtime.domain.service.ShowtimeCancellationService;
import com.uit.backend_cinema.modules.showtime.domain.service.ShowtimeService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ShowtimeCancellationServiceTest {
    private final ShowtimeService showtimes = mock(ShowtimeService.class);
    private final BookingService bookings = mock(BookingService.class);
    private final ShowtimeCancellationService service = new ShowtimeCancellationService(showtimes, bookings);

    private Showtime showtime(ShowtimeStatus status) {
        Showtime showtime = DateTimeRulesTest.show(LocalDateTime.of(2026, 9, 22, 10, 0), 120);
        showtime.setStatus(status);
        return showtime;
    }

    @Test
    @DisplayName("updateShowtime: chuyển sang CANCELLED thì hoàn booking, kể cả khi bản ghi cũ bị đổi tại chỗ")
    void cancellingRefundsBookings() {
        Showtime existing = showtime(ShowtimeStatus.SOLD_OUT);
        Showtime update = showtime(ShowtimeStatus.CANCELLED);
        when(showtimes.getByIdForUpdate(3L)).thenReturn(existing);
        doAnswer(call -> {
            existing.setStatus(ShowtimeStatus.CANCELLED);
            return null;
        }).when(showtimes).updateShowtime(update);

        service.updateShowtime(update);

        var order = inOrder(showtimes, bookings);
        order.verify(showtimes).getByIdForUpdate(3L);
        order.verify(showtimes).updateShowtime(update);
        order.verify(bookings).refundBookingsForCancelledShowtime(eq(3L), anyString());
    }

    @Test
    @DisplayName("updateShowtime: không hoàn khi không phải lần hủy hoặc cập nhật bị từ chối")
    void otherUpdatesDoNotRefund() {
        when(showtimes.getByIdForUpdate(3L)).thenReturn(showtime(ShowtimeStatus.AVAILABLE));
        service.updateShowtime(showtime(ShowtimeStatus.HIDDEN));

        doThrow(new BusinessException("locked", ErrorCode.SHOWTIME_SCHEDULE_LOCKED)).when(showtimes).updateShowtime(any());
        assertThrows(BusinessException.class, () -> service.updateShowtime(showtime(ShowtimeStatus.CANCELLED)));

        org.mockito.Mockito.reset(showtimes);
        when(showtimes.getByIdForUpdate(3L)).thenReturn(showtime(ShowtimeStatus.CANCELLED));
        service.updateShowtime(showtime(ShowtimeStatus.CANCELLED));

        verifyNoInteractions(bookings);
    }

    @Test
    @DisplayName("Định dạng: response trả 2D, request nhận cả 2D lẫn TYPE_2D")
    void formatUsesDisplayValueAndAcceptsEnumName() {
        ShowtimeApiMapper mapper = Mappers.getMapper(ShowtimeApiMapper.class);
        Showtime showtime = showtime(ShowtimeStatus.AVAILABLE);
        for (MovieFormat format : MovieFormat.values()) {
            showtime.setFormat(format);
            assertEquals(format.getValue(), mapper.toShowtimeDetailDTO(showtime).getFormat());
            assertEquals(format, MovieFormat.fromValue(format.getValue()));
            assertEquals(format, MovieFormat.fromValue(format.name()));
        }
        assertNull(MovieFormat.fromValue("4DX"));
        assertNull(MovieFormat.fromValue(null));
    }
}
