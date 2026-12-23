package com.uit.backend_cinema.modules.seat.api.controller;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.uit.backend_cinema.common.util.ApiResponse;
import com.uit.backend_cinema.modules.price_config.domain.service.PriceConfigService;
import com.uit.backend_cinema.modules.seat.api.dto.SeatDTO;
import com.uit.backend_cinema.modules.seat.api.mapper.SeatApiMapper;
import com.uit.backend_cinema.modules.seat.domain.service.SeatService;
import com.uit.backend_cinema.modules.showtime.domain.entity.Showtime;
import com.uit.backend_cinema.modules.showtime.domain.service.ShowtimeService;

@RestController
@RequestMapping("/api/v1/public/seats")
public class OpenSeatController {
    private final SeatService seatService;
    private final SeatApiMapper seatApiMapper;
    private final ShowtimeService showtimeService;
    private final PriceConfigService priceConfigService;

    public OpenSeatController(SeatService seatService, SeatApiMapper seatApiMapper,
                              ShowtimeService showtimeService, PriceConfigService priceConfigService) {
        this.seatService = seatService;
        this.seatApiMapper = seatApiMapper;
        this.showtimeService = showtimeService;
        this.priceConfigService = priceConfigService;
    }

    // Lấy danh sách ghế theo suất chiếu (kèm trạng thái lock và giá)
    // GET /api/v1/public/seats?showtimeId=5
    @GetMapping
    public ResponseEntity<?> getSeatsByShowtime(@RequestParam Long showtimeId) {
        Showtime showtime = showtimeService.getById(showtimeId);
        BigDecimal showtimeMultiplier = priceConfigService.getPriceMultiplier(showtime.getStartTime(), showtime.getFormat());
        List<SeatDTO> seats = seatService.getSeatsByRoomId(showtime.getRoomId(), showtimeId)
                .stream()
                .map(seat -> {
                    SeatDTO dto = seatApiMapper.toDto(seat);
                    dto.setPrice(seat.calculatePrice(showtime.getBasePrice(), showtimeMultiplier));
                    return dto;
                })
                .toList();
        return ResponseEntity.ok(ApiResponse.success(seats));
    }
}
