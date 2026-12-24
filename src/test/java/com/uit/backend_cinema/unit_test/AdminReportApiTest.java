package com.uit.backend_cinema.unit_test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.uit.backend_cinema.common.exception.GlobalExceptionHandler;
import com.uit.backend_cinema.modules.report.api.controller.AdminReportController;
import com.uit.backend_cinema.modules.report.domain.service.ReportService;

class AdminReportApiTest {

    private static final List<String> ENDPOINTS =
            List.of("overview", "revenue/daily", "revenue/by-movie", "revenue/by-cinema");

    private ReportService reportService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        reportService = mock(ReportService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new AdminReportController(reportService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    static Stream<Arguments> invalidDateParams() {
        return ENDPOINTS.stream().flatMap(endpoint -> Stream.of(
                Arguments.of(endpoint, "to=2026-01-31", "Tham số 'from' là bắt buộc"),
                Arguments.of(endpoint, "from=2026-01-01", "Tham số 'to' là bắt buộc"),
                Arguments.of(endpoint, "from=&to=2026-01-31", "Tham số 'from' là bắt buộc"),
                Arguments.of(endpoint, "from=2026-01-01&to=", "Tham số 'to' là bắt buộc"),
                Arguments.of(endpoint, "from=abc&to=2026-01-31", "Tham số 'from' không đúng định dạng"),
                Arguments.of(endpoint, "from=2026-01-01&to=31-01-2026", "Tham số 'to' không đúng định dạng")));
    }

    @ParameterizedTest(name = "{0}?{1}")
    @MethodSource("invalidDateParams")
    @DisplayName("Báo cáo: thiếu, trống hoặc sai định dạng from/to trả 400")
    void rejectsInvalidDateParams(String endpoint, String query, String message) throws Exception {
        mockMvc.perform(get("/api/v1/admin/reports/" + endpoint + "?" + query))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value(message));
        verifyNoInteractions(reportService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"overview", "revenue/daily", "revenue/by-movie", "revenue/by-cinema"})
    @DisplayName("Báo cáo: from/to hợp lệ trả 200")
    void acceptsValidDateParams(String endpoint) throws Exception {
        mockMvc.perform(get("/api/v1/admin/reports/" + endpoint + "?from=2026-01-01&to=2026-01-31"))
                .andExpect(status().isOk());
    }
}
