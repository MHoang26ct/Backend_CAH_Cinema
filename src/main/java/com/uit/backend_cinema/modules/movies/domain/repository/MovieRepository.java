package com.uit.backend_cinema.modules.movies.domain.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.uit.backend_cinema.modules.movies.domain.entity.Movie;

public interface MovieRepository {
    Optional<Movie> findById(Long movieId);
    Optional<Movie> findByIdIncludingDeleted(Long movieId);
    boolean isDuplicate(String title, LocalDate releaseDate);
    Page<Movie> search(String title, Long genreId, String ageRating, Pageable pageable);
    Movie save(Movie movie);
    List<Movie> findNowShowing();
    List<Movie> findUpcoming();
}
