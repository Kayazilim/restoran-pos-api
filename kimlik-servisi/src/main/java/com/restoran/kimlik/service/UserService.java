package com.restoran.kimlik.service;

import com.restoran.kimlik.dto.user.PasswordChangeRequest;
import com.restoran.kimlik.dto.user.UserCreateRequest;
import com.restoran.kimlik.dto.user.UserPatchRequest;
import com.restoran.kimlik.dto.user.UserResponse;
import com.restoran.kimlik.dto.user.UserSummaryResponse;
import com.restoran.kimlik.dto.user.UserUpdateRequest;

import java.util.List;

public interface UserService {

    List<UserResponse> findAll(String role, Boolean enabled);

    UserResponse findById(Long id);

    UserSummaryResponse findBySub(String sub);

    UserResponse create(UserCreateRequest request);

    UserResponse update(Long id, UserUpdateRequest request, String actorSub);

    UserResponse patch(Long id, UserPatchRequest request, String actorSub);

    void changePassword(Long id, PasswordChangeRequest request);

    void delete(Long id, String actorSub);
}
