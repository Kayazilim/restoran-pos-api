package com.restoran.kimlik.controller;

import com.restoran.kimlik.dto.role.PermissionResponse;
import com.restoran.kimlik.service.RoleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/permissions")
@Tag(name = "Roller", description = "Genişletilebilir rol/yetki eşlemesi")
public class PermissionController {

    private final RoleService roleService;

    public PermissionController(RoleService roleService) {
        this.roleService = roleService;
    }

    @GetMapping
    @Operation(summary = "Tanımlı tüm yetkileri listele")
    public List<PermissionResponse> findAll() {
        return roleService.findAllPermissions();
    }
}
