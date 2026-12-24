package com.uit.backend_cinema.modules.showtime.infrastructure.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.uit.backend_cinema.modules.showtime.infrastructure.entity.ShowtimeJpaEntity;

public interface JpaShowtimeRepository extends JpaRepository<ShowtimeJpaEntity, Long> {

    /** Native query để bỏ qua SQLRestriction trên is_deleted. */
    @Query(value = "select * from showtimes where showtime_id = :id", nativeQuery = true)
    Optional<ShowtimeJpaEntity> findByIdIncludingDeleted(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ShowtimeJpaEntity s where s.showtimeId = :id")
    Optional<ShowtimeJpaEntity> findByIdForUpdate(@Param("id") Long id);

    @Query("""
        SELECT s FROM ShowtimeJpaEntity s
        WHERE s.roomId = :roomId
        AND s.startTime >= :startOfDay
        AND s.startTime < :endOfDay
        ORDER BY s.startTime ASC
    """)
    List<ShowtimeJpaEntity> findAllByRoomIdAndDate(@Param("roomId") Long roomId,
                                                   @Param("startOfDay") LocalDateTime startOfDay,
                                                   @Param("endOfDay") LocalDateTime endOfDay);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        update ShowtimeJpaEntity s set s.isDeleted = true
        where s.roomId in :roomIds and s.endTime > :now and s.status <> 'CANCELLED' and s.isDeleted = false
    """)
    void softDeleteUnfinishedByRoomIds(@Param("roomIds") List<Long> roomIds, @Param("now") LocalDateTime now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        update ShowtimeJpaEntity s set s.isDeleted = true
        where s.movieId = :movieId and s.endTime > :now and s.status <> 'CANCELLED' and s.isDeleted = false
    """)
    void softDeleteUnfinishedByMovieId(@Param("movieId") Long movieId, @Param("now") LocalDateTime now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select s from ShowtimeJpaEntity s
        where s.roomId in :roomIds and s.endTime > :now and s.status <> 'CANCELLED' and s.isDeleted = false
        order by s.showtimeId
    """)
    List<ShowtimeJpaEntity> lockUnfinishedByRoomIds(@Param("roomIds") List<Long> roomIds, @Param("now") LocalDateTime now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select s from ShowtimeJpaEntity s
        where s.movieId = :movieId and s.endTime > :now and s.status <> 'CANCELLED' and s.isDeleted = false
        order by s.showtimeId
    """)
    List<ShowtimeJpaEntity> lockUnfinishedByMovieId(@Param("movieId") Long movieId, @Param("now") LocalDateTime now);

    /**
     * Đi theo mọi bản ghi thay sơ đồ ghế, kể cả đã dọn, vì phòng trung gian có thể được dọn trước phòng cũ hơn.
     * UNION loại dòng trùng nên truy vấn luôn dừng. CAST để chạy được với cả cột INT lẫn BIGINT.
     */
    @Query(value = """
        with recursive linked(room_id) as (
            select cast(:roomId as bigint)
          union
            select cast(case when p.old_room_id = l.room_id then p.new_room_id else p.old_room_id end as bigint)
            from linked l
            join pending_room_cleanups p on l.room_id in (p.old_room_id, p.new_room_id)
        )
        select room_id from linked where room_id <> :roomId
    """, nativeQuery = true)
    List<Long> findLinkedRoomIds(@Param("roomId") Long roomId);

    /** Cùng điều kiện với JpaBookingRepository.hasScheduleBlockingBookings, cho nhiều suất. */
    @Query(value = """
        select exists(select 1 from bookings
          where showtime_id in (:showtimeIds) and is_deleted = false
            and (status in ('PAID', 'CHECKED_IN')
              or (status = 'PENDING' and coalesce(reconciliation_deadline, expires_at) > :now)))
    """, nativeQuery = true)
    boolean hasBlockingBookings(@Param("showtimeIds") List<Long> showtimeIds, @Param("now") LocalDateTime now);

    /** Lock before selecting bookings so concurrent checkout cannot enter a cancelled showtime. Same lock order as the delete queries. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT s FROM ShowtimeJpaEntity s
        WHERE s.roomId IN :roomIds
          AND s.startTime >= :from
          AND s.startTime < :to
          AND s.status <> 'CANCELLED'
          AND s.isDeleted = false
        ORDER BY s.showtimeId
    """)
    List<ShowtimeJpaEntity> findActiveByRoomIdsBetweenDates(
            @Param("roomIds") List<Long> roomIds,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to);

    /** Chuyển showtime sang room mới (dùng cho room cloning sau khi sửa sơ đồ ghế) */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE ShowtimeJpaEntity s SET s.roomId = :newRoomId
        WHERE s.roomId = :oldRoomId
          AND s.startTime >= :after
          AND s.isDeleted = false
    """)
    int updateRoomIdForShowtimesAfterDate(
            @Param("oldRoomId") Long oldRoomId,
            @Param("newRoomId") Long newRoomId,
            @Param("after") LocalDateTime after);

    /** Tìm thời điểm kết thúc muộn nhất của showtime (dùng cho cleanup scheduler) */
    @Query("SELECT MAX(s.endTime) FROM ShowtimeJpaEntity s WHERE s.roomId = :roomId AND s.isDeleted = false")
    Optional<LocalDateTime> findMaxEndTimeByRoomId(@Param("roomId") Long roomId);
}
