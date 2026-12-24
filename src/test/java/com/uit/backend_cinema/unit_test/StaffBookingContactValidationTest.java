package com.uit.backend_cinema.unit_test;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.uit.backend_cinema.common.exception.GlobalExceptionHandler;
import com.uit.backend_cinema.common.sercurity.CustomUserDetails;
import com.uit.backend_cinema.modules.booking.api.controller.StaffBookingController;
import com.uit.backend_cinema.modules.booking.api.mapper.BookingApiMapper;
import com.uit.backend_cinema.modules.booking.domain.service.BookingService;

class StaffBookingContactValidationTest {

    private static final String PHONE_MESSAGE = "Số điện thoại phải gồm 9–11 chữ số";

    private BookingService bookingService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        bookingService = mock(BookingService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new StaffBookingController(bookingService, mock(BookingApiMapper.class)))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();
        CustomUserDetails staff = new CustomUserDetails(99L, "staff@cinema.vn", "x", List.of());
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(staff, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @ValueSource(strings = {"09012abc67", "09012345", "090123456789", "+84901234567", "0901 234 567", " "})
    @DisplayName("Đơn tại quầy: từ chối số điện thoại sai định dạng")
    void rejectsInvalidPhone(String phone) throws Exception {
        create("contactPhone", phone)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details.contactPhone").value(PHONE_MESSAGE));
        verifyNoInteractions(bookingService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"khach", "khach@", "@example.com", "khach hang@example.com"})
    @DisplayName("Đơn tại quầy: từ chối email sai định dạng")
    void rejectsInvalidEmail(String email) throws Exception {
        create("contactEmail", email)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details.contactEmail").value("Email không đúng định dạng"));
        verifyNoInteractions(bookingService);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"090123456", "09012345678"})
    @DisplayName("Đơn tại quầy: nhận SĐT bỏ trống hoặc 9-11 chữ số")
    void acceptsOptionalPhone(String phone) throws Exception {
        create("contactPhone", phone).andExpect(status().isOk());
        verify(bookingService).createStaffBooking(any(), any());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"khach@example.com"})
    @DisplayName("Đơn tại quầy: nhận email bỏ trống hoặc đúng định dạng")
    void acceptsOptionalEmail(String email) throws Exception {
        create("contactEmail", email).andExpect(status().isOk());
        verify(bookingService).createStaffBooking(any(), any());
    }

    private ResultActions create(String contactField, String value) throws Exception {
        Map<String, Object> body = new HashMap<>(Map.of(
                "showtimeId", 1, "customerType", "WALK_IN", "paymentMethod", "CASH", "seatIds", List.of(101)));
        body.put(contactField, value);
        return mockMvc.perform(post("/api/v1/staff/bookings")
                .contentType(MediaType.APPLICATION_JSON)
                .content(new ObjectMapper().writeValueAsString(body)));
    }
}
