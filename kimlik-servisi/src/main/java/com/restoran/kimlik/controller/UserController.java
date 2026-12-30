package com.restoran.kimlik.controller;

import com.restoran.kimlik.dto.user.PasswordChangeRequest;
import com.restoran.kimlik.dto.user.UserCreateRequest;
import com.restoran.kimlik.dto.user.UserPatchRequest;
import com.restoran.kimlik.dto.user.UserResponse;
import com.restoran.kimlik.dto.user.UserSummaryResponse;
import com.restoran.kimlik.dto.user.UserUpdateRequest;
import com.restoran.kimlik.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/users")
@Tag(name = "Kullanıcılar", description = "Hesaplar ve rol atamaları (yalnızca YÖNETİCİ)")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    @Operation(summary = "Kullanıcıları listele", description = "Rol ve aktiflik bilgisine göre parametreli JPQL ile filtrelenebilir.")
    public List<UserResponse> findAll(
            @Parameter(description = "Rol filtresi", example = "GARSON") @RequestParam(required = false) String role,
            @Parameter(description = "Aktiflik filtresi", example = "true") @RequestParam(required = false) Boolean enabled) {
        return userService.findAll(role, enabled);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Kimliğe göre kullanıcı getir")
    public UserResponse findById(@PathVariable Long id) {
        return userService.findById(id);
    }

    @GetMapping("/by-sub/{sub}")
    @Operation(summary = "Token kimliğine (sub) göre kullanıcı özeti getir")
    public UserSummaryResponse findBySub(@PathVariable String sub) {
        return userService.findBySub(sub);
    }

    @PostMapping
    @Operation(summary = "Yeni kullanıcı oluştur", description = "Parola Argon2id ile hash'lenerek saklanır.")
    @ApiResponse(responseCode = "201", description = "Kullanıcı oluşturuldu",
            content = @Content(schema = @Schema(implementation = UserResponse.class)))
    public ResponseEntity<UserResponse> create(@Valid @RequestBody UserCreateRequest request) {
        UserResponse created = userService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Kullanıcıyı tam güncelle (PUT)")
    public UserResponse update(@PathVariable Long id, @Valid @RequestBody UserUpdateRequest request,
                               @Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt) {
        return userService.update(id, request, jwt.getSubject());
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Kullanıcıyı kısmi güncelle (PATCH)", description = "Ör. hesabı pasifleştirme veya rol atama.")
    public UserResponse patch(@PathVariable Long id, @Valid @RequestBody UserPatchRequest request,
                              @Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt) {
        return userService.patch(id, request, jwt.getSubject());
    }

    @PutMapping("/{id}/password")
    @Operation(summary = "Kullanıcının parolasını değiştir")
    @ApiResponse(responseCode = "204", description = "Parola değiştirildi")
    public ResponseEntity<Void> changePassword(@PathVariable Long id, @Valid @RequestBody PasswordChangeRequest request) {
        userService.changePassword(id, request);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Kullanıcıyı sil", description = "Kendi hesabınız ve masa hesapları silinemez (409).")
    @ApiResponse(responseCode = "204", description = "Kullanıcı silindi")
    public ResponseEntity<Void> delete(@PathVariable Long id,
                                       @Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt) {
        userService.delete(id, jwt.getSubject());
        return ResponseEntity.noContent().build();
    }
}
