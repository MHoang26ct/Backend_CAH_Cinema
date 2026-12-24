package com.uit.backend_cinema.modules.cinema.domain.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.uit.backend_cinema.common.exception.BusinessException;
import com.uit.backend_cinema.common.exception.ErrorCode;
import com.uit.backend_cinema.modules.cinema.domain.entity.PendingRoomCleanup;
import com.uit.backend_cinema.modules.cinema.domain.entity.Room;
import com.uit.backend_cinema.modules.cinema.domain.repository.CinemaRepository;
import com.uit.backend_cinema.modules.cinema.domain.repository.PendingRoomCleanupRepository;
import com.uit.backend_cinema.modules.cinema.domain.repository.RoomRepository;
import com.uit.backend_cinema.modules.seat.domain.repository.SeatRepository;
import com.uit.backend_cinema.modules.showtime.domain.repository.ShowtimeRepository;

@Service
@Transactional(readOnly = true)
public class RoomService {

    private final RoomRepository roomRepository;
    private final CinemaRepository cinemaRepository;
    private final SeatRepository seatRepository;
    private final ShowtimeRepository showtimeRepository;
    private final PendingRoomCleanupRepository pendingRoomCleanupRepository;

    public RoomService(RoomRepository roomRepository, CinemaRepository cinemaRepository,
            SeatRepository seatRepository, ShowtimeRepository showtimeRepository,
            PendingRoomCleanupRepository pendingRoomCleanupRepository) {
        this.roomRepository = roomRepository;
        this.cinemaRepository = cinemaRepository;
        this.seatRepository = seatRepository;
        this.showtimeRepository = showtimeRepository;
        this.pendingRoomCleanupRepository = pendingRoomCleanupRepository;
    }

    public Room findById(long roomId) {
        return roomRepository.findById(roomId)
                .orElseThrow(() -> new BusinessException("Phòng chiếu không tồn tại", ErrorCode.RESOURCE_NOT_FOUND));
    }

    public List<Room> findAllByCinemaId(long cinemaId) {
        // Kiểm tra cinema tồn tại
        cinemaRepository.findById(cinemaId)
                .orElseThrow(() -> new BusinessException("Rạp chiếu phim không tồn tại", ErrorCode.RESOURCE_NOT_FOUND));
        // Ẩn phòng cũ đã thay sơ đồ ghế: phòng vẫn tồn tại cho suất chiếu còn lại đến khi được dọn.
        Set<Long> replacedRoomIds = pendingRoomCleanupRepository.findAllNotCleanedUp().stream()
                .map(PendingRoomCleanup::getOldRoomId)
                .collect(Collectors.toSet());
        return roomRepository.findAllByCinemaId(cinemaId).stream()
                .filter(room -> !replacedRoomIds.contains(room.getRoomId()))
                .toList();
    }

    @Transactional
    public Room create(Room room) {
        // Kiểm tra cinema tồn tại trước khi tạo phòng
        cinemaRepository.findById(room.getCinemaId())
                .orElseThrow(() -> new BusinessException("Rạp chiếu phim không tồn tại", ErrorCode.RESOURCE_NOT_FOUND));
        return roomRepository.save(room);
    }

    @Transactional
    public Room update(Room updatedRoom) {
        Room existing = roomRepository.findById(updatedRoom.getRoomId())
                .orElseThrow(() -> new BusinessException("Phòng chiếu không tồn tại", ErrorCode.RESOURCE_NOT_FOUND));
        existing.setRoomName(updatedRoom.getRoomName());
        return roomRepository.save(existing);
    }

    @Transactional
    public void delete(long roomId) {
        Room existing = roomRepository.findById(roomId)
                .orElseThrow(() -> new BusinessException("Phòng chiếu không tồn tại", ErrorCode.RESOURCE_NOT_FOUND));
        LocalDateTime now = LocalDateTime.now();
        if (showtimeRepository.lockUnfinishedByRoomIdsAndCheckBookings(List.of(roomId), now)) {
            throw new BusinessException("Không thể xóa phòng vì còn suất chiếu đã bán vé. Hãy hủy suất chiếu trước.",
                    ErrorCode.SHOWTIME_SCHEDULE_LOCKED);
        }
        showtimeRepository.softDeleteUnfinishedByRoomIds(List.of(roomId), now);
        seatRepository.softDeleteByRoomId(roomId);
        existing.setDeleted(true);
        roomRepository.save(existing);
    }
}
