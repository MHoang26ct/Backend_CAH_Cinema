package com.uit.backend_cinema.modules.showtime.domain.repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import com.uit.backend_cinema.modules.showtime.domain.entity.CinemaShowtimes;
import com.uit.backend_cinema.modules.showtime.domain.entity.MovieShowtimes;
import com.uit.backend_cinema.modules.showtime.domain.entity.Showtime;

public interface ShowtimeRepository {
    Optional<Showtime> findById(Long showtimeId);
    Optional<Showtime> findByIdIncludingDeleted(Long showtimeId);
    Optional<Showtime> findByIdForUpdate(Long showtimeId);
    MovieShowtimes findShowtimesByMovieId(Long movieId, LocalDate date);
    void save(Showtime showtime);

    /** Xóa mềm suất chưa kết thúc; giữ suất đã qua và suất đã hủy để booking cũ còn tra được suất. */
    void softDeleteUnfinishedByRoomIds(List<Long> roomIds, LocalDateTime now);
    void softDeleteUnfinishedByMovieId(Long movieId, LocalDateTime now);

    /**
     * Khóa các suất chưa kết thúc, chưa hủy rồi cho biết có suất nào còn vé đã bán hoặc booking đang giữ chỗ.
     * Tạo booking cũng khóa dòng suất, nên không có booking mới chen vào đến khi transaction kết thúc.
     */
    boolean lockUnfinishedByRoomIdsAndCheckBookings(List<Long> roomIds, LocalDateTime now);
    boolean lockUnfinishedByMovieIdAndCheckBookings(Long movieId, LocalDateTime now);

    List<Showtime> findAllByRoomIdAndDate(Long roomId, LocalDate date);
    List<CinemaShowtimes> findShowtimesByCinemaId(Long cinemaId, LocalDate date);

    /** Các ID phòng khác của cùng một phòng thật (sinh ra do thay sơ đồ ghế), không gồm ID truyền vào. */
    List<Long> findLinkedRoomIds(Long roomId);

    /** Tìm showtime chưa hủy (AVAILABLE, SOLD_OUT, HIDDEN) của các phòng trong khoảng thời gian (dùng cho batch cancel) */
    List<Showtime> findActiveByRoomIdsBetweenDates(List<Long> roomIds, LocalDateTime from, LocalDateTime to);

    /** Chuyển toàn bộ showtime chưa diễn ra (> cutoff) sang room mới (dùng cho room cloning) */
    int updateRoomIdForShowtimesAfterDate(Long oldRoomId, Long newRoomId, LocalDateTime after);

    /** Tìm thời điểm kết thúc muộn nhất của showtime trong phòng (dùng cho cleanup scheduler) */
    Optional<LocalDateTime> findMaxEndTimeByRoomId(Long roomId);
}
