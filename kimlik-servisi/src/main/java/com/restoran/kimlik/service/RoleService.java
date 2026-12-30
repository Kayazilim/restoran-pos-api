package com.restoran.kimlik.service;

import com.restoran.kimlik.dto.role.PermissionResponse;
import com.restoran.kimlik.dto.role.RoleCreateRequest;
import com.restoran.kimlik.dto.role.RolePatchRequest;
import com.restoran.kimlik.dto.role.RoleResponse;
import com.restoran.kimlik.dto.role.RoleUpdateRequest;

import java.util.List;

public interface RoleService {

    List<RoleResponse> findAll();

    RoleResponse findById(Long id);

    RoleResponse create(RoleCreateRequest request);

    RoleResponse update(Long id, RoleUpdateRequest request);

    RoleResponse patch(Long id, RolePatchRequest request);

    void delete(Long id);

    List<PermissionResponse> findAllPermissions();
}
