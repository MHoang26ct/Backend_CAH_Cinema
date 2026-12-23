package com.uit.backend_cinema.unit_test;

import com.uit.backend_cinema.modules.voucher.api.entity.CreateVoucherRequestDTO;
import com.uit.backend_cinema.modules.voucher.api.entity.UpdateVoucherRequestDTO;
import com.uit.backend_cinema.modules.voucher.api.mapper.VoucherApiMapper;
import com.uit.backend_cinema.modules.voucher.domain.entity.Voucher;
import com.uit.backend_cinema.modules.voucher.domain.entity.VoucherType;
import com.uit.backend_cinema.modules.voucher.domain.repository.VoucherRepository;
import com.uit.backend_cinema.modules.voucher.domain.service.VoucherService;
import com.uit.backend_cinema.modules.voucher.infrastructure.mapper.VoucherInfraMapper;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VoucherModuleServiceTest {

    @Test
    @DisplayName("Voucher module: apply voucher khi tạo booking sẽ tăng used_count bằng atomic update")
    void applyVoucherForBookingConsumesVoucherAtomically() {
        VoucherRepository voucherRepository = mock(VoucherRepository.class);
        VoucherService voucherService = new VoucherService(voucherRepository, java.time.Clock.systemDefaultZone());

        Voucher voucher = new Voucher();
        voucher.setVoucherId(22L);
        voucher.setType(VoucherType.FIXED_AMOUNT);
        voucher.setValue(BigDecimal.valueOf(30000));
        voucher.setMinOrderValue(BigDecimal.valueOf(100000));
        voucher.setIsActive(true);
        voucher.setIsDeleted(false);
        voucher.setStartAt(LocalDateTime.now().minusDays(1));
        voucher.setExpiredAt(LocalDateTime.now().plusDays(1));

        when(voucherRepository.findById(22L)).thenReturn(Optional.of(voucher));
        when(voucherRepository.consumeVoucherAtomically(eq(22L), any(LocalDateTime.class))).thenReturn(1);

        BigDecimal discount = voucherService.applyVoucherForBooking(22L, BigDecimal.valueOf(150000));

        assertEquals(BigDecimal.valueOf(30000), discount);
        verify(voucherRepository).consumeVoucherAtomically(eq(22L), any(LocalDateTime.class));
    }

    @Test
    @DisplayName("Voucher module: tạo voucher không có đơn tối thiểu sẽ lưu 0")
    void createStoresZeroWhenMinOrderValueIsMissing() {
        VoucherRepository voucherRepository = mock(VoucherRepository.class);
        VoucherService voucherService = new VoucherService(voucherRepository, java.time.Clock.systemDefaultZone());
        CreateVoucherRequestDTO request = new CreateVoucherRequestDTO();
        request.setCode("NOMIN");
        request.setType(VoucherType.FIXED_AMOUNT);
        request.setValue(BigDecimal.valueOf(10000));
        request.setQuantity(5);
        request.setStartAt(LocalDateTime.now());
        request.setExpiredAt(LocalDateTime.now().plusDays(1));
        when(voucherRepository.save(any(Voucher.class))).thenAnswer(call -> call.getArgument(0));

        Voucher saved = voucherService.create(Mappers.getMapper(VoucherApiMapper.class).toDomain(request));

        assertEquals(BigDecimal.ZERO, Mappers.getMapper(VoucherInfraMapper.class).toInfra(saved).getMinOrderValue());
    }

    @Test
    @DisplayName("Voucher module: cập nhật không có đơn tối thiểu hợp lệ và lưu 0")
    void updateAcceptsMissingMinOrderValueAndStoresZero() {
        VoucherRepository voucherRepository = mock(VoucherRepository.class);
        VoucherService voucherService = new VoucherService(voucherRepository, java.time.Clock.systemDefaultZone());
        Voucher existing = new Voucher();
        existing.setVoucherId(22L);
        existing.setCode("NOMIN");
        existing.setMinOrderValue(BigDecimal.valueOf(50000));
        when(voucherRepository.findById(22L)).thenReturn(Optional.of(existing));
        when(voucherRepository.save(any(Voucher.class))).thenAnswer(call -> call.getArgument(0));

        UpdateVoucherRequestDTO request = updateRequest();
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            assertTrue(factory.getValidator().validate(request).isEmpty());
            request.setMinOrderValue(BigDecimal.valueOf(-1));
            assertEquals(1, factory.getValidator().validate(request).size());
            request.setMinOrderValue(null);
        }

        Voucher saved = voucherService.update(Mappers.getMapper(VoucherApiMapper.class).toDomain(request));

        assertEquals(BigDecimal.ZERO, Mappers.getMapper(VoucherInfraMapper.class).toInfra(saved).getMinOrderValue());
        assertEquals(false, saved.getIsActive());
    }

    private UpdateVoucherRequestDTO updateRequest() {
        UpdateVoucherRequestDTO request = new UpdateVoucherRequestDTO();
        request.setVoucherId(22L);
        request.setCode("NOMIN");
        request.setType(VoucherType.FIXED_AMOUNT);
        request.setValue(BigDecimal.valueOf(10000));
        request.setQuantity(5);
        request.setStartAt(LocalDateTime.now());
        request.setExpiredAt(LocalDateTime.now().plusDays(1));
        request.setIsActive(false);
        request.setIsDeleted(false);
        return request;
    }
}
