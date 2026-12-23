package com.uit.backend_cinema.modules.showtime.domain.service;

import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.uit.backend_cinema.modules.booking.domain.service.BookingService;
import com.uit.backend_cinema.modules.showtime.domain.entity.Showtime;
import com.uit.backend_cinema.modules.showtime.domain.entity.ShowtimeStatus;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ShowtimeCancellationService {
    private static final String MANUAL_CANCELLATION_REASON = "Rạp hủy suất chiếu";

    private final ShowtimeService showtimeService;
    private final BookingService bookingService;

    /** The schedule change and all refund obligations either commit together or not at all. */
    @Transactional
    public int cancelByRoom(Long roomId, LocalDate fromDate, LocalDate toDate, String reason) {
        List<Showtime> cancelled = showtimeService.cancelShowtimesByRoomBetweenDates(roomId, fromDate, toDate);
        for (Showtime showtime : cancelled) {
            bookingService.refundBookingsForCancelledShowtime(showtime.getShowtimeId(), reason);
        }
        return cancelled.size();
    }

    /** Cập nhật suất; nếu lần cập nhật này hủy suất thì hủy booking và tạo hoàn tiền trong cùng transaction. */
    @Transactional
    public void updateShowtime(Showtime newShowtime) {
        // Lấy trạng thái cũ ra trước vì bản ghi có thể bị thay đổi tại chỗ khi cập nhật.
        ShowtimeStatus previousStatus = showtimeService.getByIdForUpdate(newShowtime.getShowtimeId()).getStatus();
        showtimeService.updateShowtime(newShowtime);
        if (previousStatus != ShowtimeStatus.CANCELLED && newShowtime.getStatus() == ShowtimeStatus.CANCELLED) {
            bookingService.refundBookingsForCancelledShowtime(newShowtime.getShowtimeId(), MANUAL_CANCELLATION_REASON);
        }
    }
}
