package com.ridehailing.ridehailinglogistics.dto.auth;

import lombok.*;

@Getter @Setter
public class GoogleLoginRequest {
    private String idToken;
    private String email;
    private String googleId;
    private String fullName;
}