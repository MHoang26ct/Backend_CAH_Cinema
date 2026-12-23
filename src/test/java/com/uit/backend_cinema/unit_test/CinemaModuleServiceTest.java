package com.uit.backend_cinema.unit_test;

import com.uit.backend_cinema.common.exception.BusinessException;
import com.uit.backend_cinema.common.exception.ErrorCode;
import com.uit.backend_cinema.modules.cinema.domain.entity.Cinema;
import com.uit.backend_cinema.modules.cinema.domain.entity.Room;
import com.uit.backend_cinema.modules.cinema.domain.repository.CinemaRepository;
import com.uit.backend_cinema.modules.cinema.domain.repository.RoomRepository;
import com.uit.backend_cinema.modules.cinema.domain.service.CinemaService;
import com.uit.backend_cinema.modules.cinema.domain.service.RoomService;
import com.uit.backend_cinema.modules.seat.domain.repository.SeatRepository;
import com.uit.backend_cinema.modules.showtime.domain.repository.ShowtimeRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CinemaModuleServiceTest {

    @Test
    @DisplayName("Cinema module: xóa rạp sẽ soft delete room, seat và showtime liên quan")
    void deleteSoftDeletesDependentResources() {
        CinemaRepository cinemaRepository = mock(CinemaRepository.class);
        RoomRepository roomRepository = mock(RoomRepository.class);
        SeatRepository seatRepository = mock(SeatRepository.class);
        ShowtimeRepository showtimeRepository = mock(ShowtimeRepository.class);
        CinemaService cinemaService = new CinemaService(cinemaRepository, roomRepository, seatRepository, showtimeRepository);
        Cinema cinema = new Cinema();
        cinema.setCinemaId(1L);
        Room room = new Room();
        room.setRoomId(2L);

        when(cinemaRepository.findById(1L)).thenReturn(Optional.of(cinema));
        when(roomRepository.findAllByCinemaId(1L)).thenReturn(List.of(room));

        cinemaService.delete(1L);

        verify(showtimeRepository).softDeleteUnfinishedByRoomIds(eq(List.of(2L)), any());
        verify(seatRepository).softDeleteByRoomIds(List.of(2L));
        verify(roomRepository).softDeleteByCinemaId(1L);
        assertTrue(cinema.isDeleted());
        verify(cinemaRepository).save(cinema);
    }

    @Test
    @DisplayName("Cinema module: không xóa rạp còn suất chưa chiếu đã bán vé")
    void deleteCinemaRejectsSoldShowtimes() {
        CinemaRepository cinemaRepository = mock(CinemaRepository.class);
        RoomRepository roomRepository = mock(RoomRepository.class);
        SeatRepository seatRepository = mock(SeatRepository.class);
        ShowtimeRepository showtimeRepository = mock(ShowtimeRepository.class);
        CinemaService cinemaService = new CinemaService(cinemaRepository, roomRepository, seatRepository, showtimeRepository);
        Cinema cinema = new Cinema();
        Room room = new Room();
        room.setRoomId(2L);
        when(cinemaRepository.findById(1L)).thenReturn(Optional.of(cinema));
        when(roomRepository.findAllByCinemaId(1L)).thenReturn(List.of(room));
        when(showtimeRepository.lockUnfinishedByRoomIdsAndCheckBookings(eq(List.of(2L)), any())).thenReturn(true);

        BusinessException ex = assertThrows(BusinessException.class, () -> cinemaService.delete(1L));

        assertEquals(ErrorCode.SHOWTIME_SCHEDULE_LOCKED, ex.getCode());
        assertFalse(cinema.isDeleted());
        verify(showtimeRepository, never()).softDeleteUnfinishedByRoomIds(any(), any());
        verify(roomRepository, never()).softDeleteByCinemaId(1L);
        verifyNoInteractions(seatRepository);
    }

    @Test
    @DisplayName("Room module: chỉ xóa phòng khi không còn suất chưa chiếu đã bán vé")
    void deleteRoomRejectsSoldShowtimes() {
        RoomRepository roomRepository = mock(RoomRepository.class);
        SeatRepository seatRepository = mock(SeatRepository.class);
        ShowtimeRepository showtimeRepository = mock(ShowtimeRepository.class);
        RoomService roomService = new RoomService(roomRepository, mock(CinemaRepository.class), seatRepository, showtimeRepository);
        Room room = new Room();
        when(roomRepository.findById(2L)).thenReturn(Optional.of(room));
        when(showtimeRepository.lockUnfinishedByRoomIdsAndCheckBookings(eq(List.of(2L)), any())).thenReturn(true, false);

        BusinessException ex = assertThrows(BusinessException.class, () -> roomService.delete(2L));
        assertEquals(ErrorCode.SHOWTIME_SCHEDULE_LOCKED, ex.getCode());
        assertFalse(room.isDeleted());
        verifyNoInteractions(seatRepository);

        roomService.delete(2L);
        assertTrue(room.isDeleted());
        verify(showtimeRepository).softDeleteUnfinishedByRoomIds(eq(List.of(2L)), any());
    }
}
