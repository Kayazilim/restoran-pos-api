package com.restoran.pos.dto.knowledge;

import com.restoran.pos.entity.AccessLevel;
import com.restoran.pos.entity.DocumentType;
import com.restoran.pos.entity.KnowledgeDocument;

import java.time.Instant;

public record KnowledgeDocumentResponse(
        Long id,
        String code,
        String title,
        DocumentType documentType,
        String documentTypeLabel,
        AccessLevel accessLevel,
        String content,
        Instant createdAt,
        Instant updatedAt) {

    public static KnowledgeDocumentResponse from(KnowledgeDocument document) {
        return new KnowledgeDocumentResponse(document.getId(), document.getCode(), document.getTitle(), document.getDocumentType(),
                document.getDocumentType().getLabel(), document.getAccessLevel(), document.getContent(),
                document.getCreatedAt(), document.getUpdatedAt());
    }
}
