package com.uit.backend_cinema.modules.showtime.api.controller;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.uit.backend_cinema.common.util.ApiResponse;
import com.uit.backend_cinema.modules.showtime.domain.service.ShowtimeCancellationService;
import com.uit.backend_cinema.modules.showtime.api.dto.CancelByRoomRequestDTO;
import com.uit.backend_cinema.modules.showtime.api.dto.CreateShowtimeDTO;
import com.uit.backend_cinema.modules.showtime.api.dto.UpdateShowtimeDTO;
import com.uit.backend_cinema.modules.showtime.api.mapper.ShowtimeApiMapper;
import com.uit.backend_cinema.modules.showtime.domain.entity.Showtime;
import com.uit.backend_cinema.modules.showtime.domain.service.ShowtimeService;

@RestController
@RequestMapping("/api/v1/admin/showtime")
public class AdminShowtimeController {
    private final ShowtimeService showtimeService;
    private final ShowtimeApiMapper mapper;
    private final ShowtimeCancellationService cancellationService;

    public AdminShowtimeController(ShowtimeService showtimeService, ShowtimeApiMapper mapper,
                                   ShowtimeCancellationService cancellationService) {
        this.showtimeService = showtimeService;
        this.mapper = mapper;
        this.cancellationService = cancellationService;
    }

    @PostMapping
    public ResponseEntity<?> createShowtime(@Valid @RequestBody CreateShowtimeDTO createShowtimeDTO) {
        showtimeService.createShowtime(mapper.toDomain(createShowtimeDTO));
        return ResponseEntity.ok(ApiResponse.success("Tạo suất chiếu thành công"));
    }

    @PutMapping
    public ResponseEntity<?> updateShowtime(@Valid @RequestBody UpdateShowtimeDTO updateShowtimeDTO) {
        cancellationService.updateShowtime(mapper.toDomain(updateShowtimeDTO));
        return ResponseEntity.ok(ApiResponse.success("Cập nhật suất chiếu thành công"));
    }

    @DeleteMapping("/{showtimeId}")
    public ResponseEntity<?> deleteShowtime(@PathVariable Long showtimeId) {
        showtimeService.deleteShowtime(showtimeId);
        return ResponseEntity.ok(ApiResponse.success("Xóa suất chiếu thành công"));
    }

    /**
     * GET /api/v1/admin/showtime/rooms/{roomId}?date=yyyy-MM-dd
     * Xem toàn bộ showtime của phòng theo ngày (bao gồm mọi status: AVAILABLE, SOLD_OUT, HIDDEN, CANCELLED).
     * Gồm cả suất còn ở phòng cũ đã thay sơ đồ ghế (giữ roomId thật). Dùng để admin xem trước khi thực hiện thao tác.
     */
    @GetMapping("/rooms/{roomId}")
    public ResponseEntity<?> getShowtimesByRoom(
            @PathVariable Long roomId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        List<Showtime> showtimes = showtimeService.getShowtimesByRoomAndDate(roomId, date);
        return ResponseEntity.ok(ApiResponse.success(showtimes.stream()
                .map(mapper::toShowtimeDetailDTO)
                .toList()));
    }

    /**
     * POST /api/v1/admin/showtime/cancel-by-room
     * Batch cancel toàn bộ showtime chưa kết thúc, chưa hủy (kể cả SOLD_OUT, HIDDEN) của phòng trong khoảng ngày,
     * gồm cả suất ở các ID phòng liên kết do thay sơ đồ ghế.
     * Hủy booking PAID/PENDING, tạo nghĩa vụ hoàn tiền cho payment đã thu và gửi email thông báo.
     */
    @PostMapping("/cancel-by-room")
    public ResponseEntity<?> cancelShowtimesByRoom(
            @Valid @RequestBody CancelByRoomRequestDTO requestDTO
    ) {
        int cancelled = cancellationService.cancelByRoom(requestDTO.getRoomId(),
                requestDTO.getFromDate(), requestDTO.getToDate(), requestDTO.getReason());
        return ResponseEntity.ok(ApiResponse.success(
                "Đã hủy " + cancelled + " suất chiếu và tạo yêu cầu hoàn tiền cho booking đủ điều kiện"));
    }
}
