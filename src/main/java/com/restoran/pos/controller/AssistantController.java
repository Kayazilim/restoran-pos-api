package com.restoran.pos.controller;

import com.restoran.pos.dto.assistant.AssistantAnswerResponse;
import com.restoran.pos.dto.assistant.AssistantQuestionRequest;
import com.restoran.pos.dto.assistant.IndexReport;
import com.restoran.pos.security.Permissions;
import com.restoran.pos.security.PosUserDetails;
import com.restoran.pos.service.AssistantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/assistant")
@Tag(name = "Belge Asistanı", description = "Yalnızca erişilebilen restoran belgelerine dayanan RAG asistanı")
public class AssistantController {

    private final AssistantService assistantService;

    public AssistantController(AssistantService assistantService) {
        this.assistantService = assistantService;
    }

    @PostMapping("/questions")
    @PreAuthorize("hasAuthority('" + Permissions.ASSISTANT_USE + "')")
    @Operation(summary = "Asistana soru sor",
            description = "Cevap yalnızca rolünüzün erişebildiği belgelerden üretilir; dayanak yoksa 'answerable=false' "
                    + "döner. Kota aşımı 429, geçersiz model çıktısı 502, model yok 503, zaman aşımı 504.")
    public AssistantAnswerResponse ask(@Valid @RequestBody AssistantQuestionRequest request,
                                       @Parameter(hidden = true) @AuthenticationPrincipal PosUserDetails principal) {
        return assistantService.ask(request, principal.currentUser());
    }

    @PostMapping("/search")
    @PreAuthorize("hasAuthority('" + Permissions.ASSISTANT_USE + "')")
    @Operation(summary = "Belgelerde model kullanmadan ara",
            description = "Eşleşen belge parçalarını değiştirmeden döndürür; erişim düzeyi filtresi aynıdır.")
    public AssistantAnswerResponse search(@Valid @RequestBody AssistantQuestionRequest request,
                                          @Parameter(hidden = true) @AuthenticationPrincipal PosUserDetails principal) {
        return assistantService.search(request, principal.currentUser());
    }

    @PostMapping("/index")
    @PreAuthorize("hasAuthority('" + Permissions.KNOWLEDGE_WRITE + "')")
    @Operation(summary = "Vektör indeksini belgelerle eşitle")
    public IndexReport index() {
        return assistantService.index();
    }
}
