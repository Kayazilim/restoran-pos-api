package com.restoran.kimlik.service;

import com.restoran.kimlik.dto.auth.LoginRequest;
import com.restoran.kimlik.dto.auth.LoginResponse;

public interface AuthService {

    LoginResponse login(LoginRequest request);
}
