package com.restoran.pos.service.impl;

import org.springframework.security.access.prepost.PreAuthorize;
import com.restoran.pos.security.Permissions;
import com.restoran.pos.assistant.KeywordMenuAssistant;
import com.restoran.pos.assistant.KnowledgeIndex;
import com.restoran.pos.assistant.MenuAssistant;
import com.restoran.pos.dto.assistant.AssistantAnswerResponse;
import com.restoran.pos.dto.assistant.AssistantQuestionRequest;
import com.restoran.pos.dto.assistant.IndexReport;
import com.restoran.pos.entity.AccessLevel;
import com.restoran.pos.security.CurrentUser;
import com.restoran.pos.service.AssistantService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

@Service
public class AssistantServiceImpl implements AssistantService {

    private final MenuAssistant menuAssistant;
    private final MenuAssistant documentSearch;
    private final KnowledgeIndex knowledgeIndex;

    /**
     * MenuAssistant arayüzünün iki gerçekleştirimi vardır; @Primary olan RAG asistanı enjekte edilir.
     * {@code @Lazy} sayesinde buraya bir vekil (proxy) verilir ve RAG bileşeni ilk soru sorulana kadar oluşturulmaz.
     */
    public AssistantServiceImpl(@Lazy MenuAssistant menuAssistant,
                                @Qualifier(KeywordMenuAssistant.BEAN_NAME) MenuAssistant documentSearch,
                                KnowledgeIndex knowledgeIndex) {
        this.menuAssistant = menuAssistant;
        this.documentSearch = documentSearch;
        this.knowledgeIndex = knowledgeIndex;
    }

    @PreAuthorize("hasAuthority('" + Permissions.ASSISTANT_USE + "')")
    @Override
    public AssistantAnswerResponse ask(AssistantQuestionRequest request, CurrentUser user) {
        return menuAssistant.answer(request.question().strip(), user, AccessLevel.allowedFor(user.roles()));
    }

    @PreAuthorize("hasAuthority('" + Permissions.ASSISTANT_USE + "')")
    @Override
    public AssistantAnswerResponse search(AssistantQuestionRequest request, CurrentUser user) {
        return documentSearch.answer(request.question().strip(), user, AccessLevel.allowedFor(user.roles()));
    }

    @PreAuthorize("hasAuthority('" + Permissions.KNOWLEDGE_WRITE + "')")
    @Override
    public IndexReport index() {
        return knowledgeIndex.synchronize();
    }
}
