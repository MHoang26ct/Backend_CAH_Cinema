package com.uit.backend_cinema.modules.booking.api.dto;

import java.util.ArrayList;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import com.uit.backend_cinema.modules.booking.domain.entity.BookingPaymentMethod;
import com.uit.backend_cinema.modules.booking.domain.entity.CustomerType;
import com.uit.backend_cinema.modules.food_order.api.entity.FoodOrderItemRequestDTO;
import lombok.Data;

@Data
public class CreateStaffBookingRequestDTO {
    @NotNull(message = "Showtime ID không được để trống")
    private Long showtimeId;

    @NotNull(message = "Loại khách hàng không được để trống")
    private CustomerType customerType;

    private Long customerId;

    private String contactName;

    // Cho phép bỏ trống; có giá trị thì phải đúng định dạng
    @Email(message = "Email không đúng định dạng")
    private String contactEmail;

    // Khớp frontend src/lib/phone.ts
    @Pattern(regexp = "(\\d{9,11})?", message = "Số điện thoại phải gồm 9–11 chữ số")
    private String contactPhone;

    private Long voucherId;

    @NotNull(message = "Phương thức thanh toán không được để trống")
    private BookingPaymentMethod paymentMethod;

    @NotEmpty(message = "Danh sách ghế không được trống")
    private List<Long> seatIds;

    @Valid
    private List<FoodOrderItemRequestDTO> foodItems = new ArrayList<>();
}
