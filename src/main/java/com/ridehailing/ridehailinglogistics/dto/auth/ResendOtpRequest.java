package com.ridehailing.ridehailinglogistics.dto.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Getter @Setter
public class ResendOtpRequest {
    @NotBlank(message = "Gmail không được để trống")
    @Email(message = "Gmail không đúng định dạng")
    private String email;
}