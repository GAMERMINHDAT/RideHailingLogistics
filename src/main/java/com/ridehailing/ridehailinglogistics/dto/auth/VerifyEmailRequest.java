package com.ridehailing.ridehailinglogistics.dto.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Getter @Setter
public class VerifyEmailRequest {
    @NotBlank @Email
    private String email;

    @NotBlank
    private String code;
}