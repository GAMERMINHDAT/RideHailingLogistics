package com.ridehailing.ridehailinglogistics.dto.wallet;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

@Getter @Setter
public class TopupInitiateRequest {
    @NotNull(message = "Thiếu customerId")
    private Long customerId;

    @NotNull(message = "Thiếu số tiền nạp")
    @Min(value = 10000, message = "Số tiền nạp tối thiểu 10.000 VND")
    private Double amount;

    @NotBlank(message = "Chọn phương thức/ngân hàng nạp tiền")
    private String provider; // VNPAY, ZALOPAY, MBBANK, TECHCOMBANK...
}