package com.restoran.pos.service;

import com.restoran.pos.dto.assistant.AssistantAnswerResponse;
import com.restoran.pos.dto.assistant.AssistantQuestionRequest;
import com.restoran.pos.dto.assistant.IndexReport;
import com.restoran.pos.security.CurrentUser;

public interface AssistantService {

    AssistantAnswerResponse ask(AssistantQuestionRequest request, CurrentUser user);

    AssistantAnswerResponse search(AssistantQuestionRequest request, CurrentUser user);

    IndexReport index();
}
