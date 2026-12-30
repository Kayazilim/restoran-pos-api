package com.restoran.kimlik.controller;

import com.restoran.kimlik.dto.table.TableAccountRequest;
import com.restoran.kimlik.dto.table.TableAccountResponse;
import com.restoran.kimlik.dto.table.TableAccountSecretResponse;
import com.restoran.kimlik.service.TableAccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@RestController
@RequestMapping("/api/table-accounts")
@Tag(name = "Masa hesapları", description = "Masadaki QR kodun kullandığı hesaplar")
public class TableAccountController {

    private final TableAccountService tableAccountService;

    public TableAccountController(TableAccountService tableAccountService) {
        this.tableAccountService = tableAccountService;
    }

    @PostMapping
    @Operation(summary = "Masa hesabı oluştur")
    @ApiResponse(responseCode = "201", description = "Hesap oluşturuldu; anahtar yalnız bu yanıtta görünür",
            useReturnTypeSchema = true)
    public ResponseEntity<TableAccountSecretResponse> create(@Valid @RequestBody TableAccountRequest request) {
        TableAccountSecretResponse created = tableAccountService.create(request.tableNumber());
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/users/by-sub/{sub}").buildAndExpand(created.sub()).toUri();
        return ResponseEntity.created(location).cacheControl(CacheControl.noStore()).body(created);
    }

    @PutMapping("/{sub}")
    @Operation(summary = "Masa numarası değişince hesabı yeniden adlandır")
    public TableAccountResponse rename(@PathVariable String sub, @Valid @RequestBody TableAccountRequest request) {
        return tableAccountService.rename(sub, request.tableNumber());
    }

    @PostMapping("/{sub}/secret")
    @Operation(summary = "QR anahtarını yenile")
    public ResponseEntity<TableAccountSecretResponse> renewSecret(@PathVariable String sub) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(tableAccountService.renewSecret(sub));
    }

    @DeleteMapping("/{sub}")
    @Operation(summary = "Masa hesabını sil")
    @ApiResponse(responseCode = "204", description = "Hesap silindi")
    public ResponseEntity<Void> delete(@PathVariable String sub) {
        tableAccountService.delete(sub);
        return ResponseEntity.noContent().build();
    }
}
