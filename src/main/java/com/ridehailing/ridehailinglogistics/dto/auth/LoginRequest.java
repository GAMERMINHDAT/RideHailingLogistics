package com.ridehailing.ridehailinglogistics.dto.auth;

import lombok.*;

@Getter @Setter
public class LoginRequest {
    private String username; // Có thể truyền Gmail vào đây hoặc truyền riêng trường email
    private String email;
    private String password;
}