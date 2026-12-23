package com.uit.backend_cinema.unit_test;

import com.uit.backend_cinema.common.exception.BusinessException;
import com.uit.backend_cinema.common.exception.ErrorCode;
import com.uit.backend_cinema.modules.movies.domain.entity.Movie;
import com.uit.backend_cinema.modules.movies.domain.repository.MovieRepository;
import com.uit.backend_cinema.modules.movies.domain.service.MovieService;
import com.uit.backend_cinema.modules.showtime.domain.repository.ShowtimeRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MoviesModuleServiceTest {

    @Test
    @DisplayName("Movie module: không tạo phim trùng title và release date")
    void createMovieRejectsDuplicateMovie() {
        MovieRepository movieRepository = mock(MovieRepository.class);
        ShowtimeRepository showtimeRepository = mock(ShowtimeRepository.class);
        MovieService movieService = new MovieService(movieRepository, showtimeRepository);
        Movie movie = new Movie();
        movie.setTitle("CAH Cinema");
        movie.setReleaseDate(LocalDate.of(2026, 5, 7));

        when(movieRepository.isDuplicate("CAH Cinema", LocalDate.of(2026, 5, 7))).thenReturn(true);

        assertThrows(BusinessException.class, () -> movieService.createMovie(movie));
        verify(movieRepository, never()).save(any(Movie.class));
    }

    @Test
    @DisplayName("Movie module: chỉ xóa phim khi không còn suất chưa chiếu đã bán vé")
    void deleteMovieRejectsSoldShowtimes() {
        MovieRepository movieRepository = mock(MovieRepository.class);
        ShowtimeRepository showtimeRepository = mock(ShowtimeRepository.class);
        MovieService movieService = new MovieService(movieRepository, showtimeRepository);
        Movie movie = new Movie();
        when(movieRepository.findById(5L)).thenReturn(Optional.of(movie));
        when(showtimeRepository.lockUnfinishedByMovieIdAndCheckBookings(eq(5L), any())).thenReturn(true, false);

        BusinessException ex = assertThrows(BusinessException.class, () -> movieService.deleteMovie(5L));
        assertEquals(ErrorCode.SHOWTIME_SCHEDULE_LOCKED, ex.getCode());
        assertEquals("Không thể xóa phim vì còn suất chiếu đã bán vé. Hãy hủy suất chiếu trước.", ex.getMessage());
        verify(showtimeRepository, never()).softDeleteUnfinishedByMovieId(any(), any());
        verify(movieRepository, never()).save(any(Movie.class));

        movieService.deleteMovie(5L);
        assertEquals(true, movie.getIsDeleted());
        verify(showtimeRepository).softDeleteUnfinishedByMovieId(eq(5L), any());
        verify(movieRepository).save(movie);
    }
}
