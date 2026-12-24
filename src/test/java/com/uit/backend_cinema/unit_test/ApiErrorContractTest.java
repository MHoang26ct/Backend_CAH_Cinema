package com.uit.backend_cinema.unit_test;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.uit.backend_cinema.common.exception.BusinessException;
import com.uit.backend_cinema.common.exception.ErrorCode;
import com.uit.backend_cinema.common.exception.GlobalExceptionHandler;
import com.uit.backend_cinema.common.util.JwtUtil;
import com.uit.backend_cinema.modules.auth.api.controller.AuthController;
import com.uit.backend_cinema.modules.auth.api.mapper.UserApiMapper;
import com.uit.backend_cinema.modules.auth.application.AuthUseCase;
import com.uit.backend_cinema.modules.auth.domain.entity.AccountType;
import com.uit.backend_cinema.modules.auth.domain.entity.User;
import com.uit.backend_cinema.modules.auth.domain.repository.UserRepository;
import com.uit.backend_cinema.modules.auth.domain.service.AuthService;
import com.uit.backend_cinema.modules.auth.domain.service.RefreshTokenService;
import com.uit.backend_cinema.modules.auth.infrastructure.security.CustomUserDetailsService;
import com.uit.backend_cinema.modules.booking.domain.repository.BookingRepository;
import com.uit.backend_cinema.modules.movies.domain.entity.Movie;
import com.uit.backend_cinema.modules.movies.domain.service.MovieService;
import com.uit.backend_cinema.modules.notification.domain.service.NotificationService;
import com.uit.backend_cinema.modules.showtime.api.controller.OpenShowtimeController;
import com.uit.backend_cinema.modules.showtime.api.mapper.ShowtimeApiMapper;
import com.uit.backend_cinema.modules.showtime.domain.repository.ShowtimeRepository;
import com.uit.backend_cinema.modules.showtime.domain.service.ShowtimeService;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Mã HTTP và mã lỗi mà client nhận được. */
class ApiErrorContractTest {

    private MockMvc authMvc() {
        RefreshTokenService refreshTokens = mock(RefreshTokenService.class);
        when(refreshTokens.findByToken(anyString())).thenReturn(Optional.empty());
        AuthUseCase useCase = new AuthUseCase(mock(AuthService.class), refreshTokens,
                mock(CustomUserDetailsService.class), mock(JwtUtil.class), mock(UserApiMapper.class));
        return MockMvcBuilders.standaloneSetup(new AuthController(useCase, mock(NotificationService.class)))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    @DisplayName("AUTH-10: refresh token không tồn tại trả 401")
    void unknownRefreshTokenIsUnauthorized() throws Exception {
        authMvc().perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"invalid-refresh-token\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REFRESH_TOKEN_INVALID"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    @DisplayName("Reset token sai và đăng xuất với token sai vẫn trả 400")
    void otherInvalidTokensStayBadRequest() throws Exception {
        authMvc().perform(post("/api/v1/auth/fp-change-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.vn\",\"newPassword\":\"Password123@\",\"resetToken\":\"sai\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
        authMvc().perform(post("/api/v1/auth/logout").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"invalid-refresh-token\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
    }

    @Test
    @DisplayName("DEF-UI-66: quên mật khẩu với email chưa đăng ký trả 404 và không gửi OTP")
    void forgotPasswordOtpIsRefusedForUnknownEmail() throws Exception {
        UserRepository users = mock(UserRepository.class);
        NotificationService notifications = mock(NotificationService.class);
        User member = new User();
        member.setEmail("khach@movix.vn");
        User system = new User();
        system.setEmail("quay@movix.vn");
        system.setAccountType(AccountType.WALK_IN);
        when(users.findByEmail("khach@movix.vn")).thenReturn(Optional.of(member));
        when(users.findByEmail("quay@movix.vn")).thenReturn(Optional.of(system));
        AuthUseCase useCase = new AuthUseCase(new AuthService(users, mock(PasswordEncoder.class), notifications),
                mock(RefreshTokenService.class), mock(CustomUserDetailsService.class), mock(JwtUtil.class),
                mock(UserApiMapper.class));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new AuthController(useCase, notifications))
                .setControllerAdvice(new GlobalExceptionHandler()).build();

        for (String email : List.of("la@movix.vn", "quay@movix.vn")) {
            mvc.perform(post("/api/v1/auth/send-otp").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\"}"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("EMAIL_NOT_REGISTERED"))
                    .andExpect(jsonPath("$.message").value("Email chưa được đăng ký"));
        }
        verifyNoInteractions(notifications);

        // Email viết hoa vẫn là tài khoản đã đăng ký, và các bước sau dùng cùng một dạng email
        mvc.perform(post("/api/v1/auth/send-otp").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"Khach@Movix.vn\"}")).andExpect(status().isOk());
        verify(notifications).sendOtp("khach@movix.vn");
        when(notifications.verifyOtp("khach@movix.vn", "123456")).thenReturn(true);
        mvc.perform(post("/api/v1/auth/verify-otp").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"Khach@Movix.vn\",\"otp\":\"123456\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").value(true));
    }

    @Test
    @DisplayName("CAT-05: suất chiếu của phim không tồn tại trả 404; phim chưa có suất vẫn trả 200")
    void showtimesOfUnknownMovieAreNotFound() throws Exception {
        MovieService movieService = mock(MovieService.class);
        when(movieService.getById(1L)).thenReturn(new Movie());
        when(movieService.getById(999999L))
                .thenThrow(new BusinessException("Không tìm thấy phim", ErrorCode.RESOURCE_NOT_FOUND));
        ShowtimeService service = new ShowtimeService(mock(ShowtimeRepository.class), movieService,
                mock(BookingRepository.class), Clock.systemDefaultZone());
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new OpenShowtimeController(service, mock(ShowtimeApiMapper.class)))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        String today = LocalDate.now().toString();

        mvc.perform(get("/api/v1/public/showtimes/movies/999999").param("date", today))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
        mvc.perform(get("/api/v1/public/showtimes/movies/1").param("date", today))
                .andExpect(status().isOk());
    }
}
