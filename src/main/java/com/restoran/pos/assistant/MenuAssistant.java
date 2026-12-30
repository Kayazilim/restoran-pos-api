package com.restoran.pos.assistant;

import com.restoran.pos.dto.assistant.AssistantAnswerResponse;
import com.restoran.pos.entity.AccessLevel;
import com.restoran.pos.security.CurrentUser;

import java.util.Set;

/**
 * Restoran sorularını yalnızca kullanıcının erişebildiği belgelere dayanarak yanıtlayan asistan.
 * İki gerçekleştirimi vardır: {@link RagMenuAssistant} (@Primary, yerel model + RAG) ve
 * {@link KeywordMenuAssistant} (@Qualifier ile seçilen, model kullanmayan belge araması).
 */
public interface MenuAssistant {

    AssistantAnswerResponse answer(String question, CurrentUser user, Set<AccessLevel> allowedLevels);
}
