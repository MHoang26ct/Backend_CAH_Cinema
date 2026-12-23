package com.uit.backend_cinema.unit_test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.uit.backend_cinema.modules.seat.api.controller.AdminSeatController;
import com.uit.backend_cinema.modules.seat.api.dto.CreateSeatDTO;
import com.uit.backend_cinema.modules.seat.api.mapper.SeatApiMapper;
import com.uit.backend_cinema.modules.seat.domain.entity.SeatType;
import com.uit.backend_cinema.modules.seat.domain.repository.SeatLockRepository;
import com.uit.backend_cinema.modules.seat.domain.repository.SeatRepository;
import com.uit.backend_cinema.modules.seat.domain.repository.SeatTypeRepository;
import com.uit.backend_cinema.modules.seat.domain.service.SeatMapService;
import com.uit.backend_cinema.modules.seat.domain.service.SeatService;
import com.uit.backend_cinema.modules.ticket.domain.service.TicketService;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

class AdminSeatMapApiTest {

    @ParameterizedTest
    @ValueSource(strings = {"1", "1.0", "1.5"})
    @DisplayName("Sơ đồ ghế: nhận hàng và cột từ 1 trở lên")
    void acceptsRowAndColFromOne(String position) {
        assertEquals(Set.of(), invalidFields(position));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.5", "0", "-1"})
    @DisplayName("Sơ đồ ghế: từ chối hàng và cột nhỏ hơn 1")
    void rejectsRowAndColBelowOne(String position) {
        assertEquals(Set.of("row", "col"), invalidFields(position));
    }

    @Test
    @DisplayName("Admin lấy danh sách loại ghế kèm hệ số giá")
    void returnsAllSeatTypes() throws Exception {
        SeatTypeRepository seatTypeRepository = mock(SeatTypeRepository.class);
        SeatService seatService = new SeatService(mock(SeatRepository.class), mock(SeatLockRepository.class),
                seatTypeRepository, mock(TicketService.class));
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new AdminSeatController(
                seatService, Mappers.getMapper(SeatApiMapper.class), mock(SeatMapService.class))).build();
        when(seatTypeRepository.getAllSeatTypes()).thenReturn(List.of(
                seatType(1L, "STANDARD", "1.0"), seatType(2L, "VIP", "1.5")));

        mockMvc.perform(get("/api/v1/admin/seats/types"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[1].seatTypeId").value(2))
                .andExpect(jsonPath("$.data[1].typeName").value("VIP"))
                .andExpect(jsonPath("$.data[1].priceMultiplier").value(1.5));
    }

    private Set<String> invalidFields(String position) {
        CreateSeatDTO dto = new CreateSeatDTO();
        dto.setRoomId(1L);
        dto.setSeatTypeId(1L);
        dto.setRow(new BigDecimal(position));
        dto.setCol(new BigDecimal(position));
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            return factory.getValidator().validate(dto).stream()
                    .map(violation -> violation.getPropertyPath().toString())
                    .collect(Collectors.toSet());
        }
    }

    private SeatType seatType(Long id, String name, String multiplier) {
        SeatType seatType = new SeatType();
        seatType.setSeatTypeId(id);
        seatType.setTypeName(name);
        seatType.setPriceMultiplier(new BigDecimal(multiplier));
        return seatType;
    }
}
