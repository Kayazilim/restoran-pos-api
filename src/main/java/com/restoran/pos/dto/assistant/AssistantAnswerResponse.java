package com.restoran.pos.dto.assistant;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Asistan cevabı. 'answerable' false ise belgelerde dayanak bulunamamıştır ve cevap uydurulmamıştır.")
public record AssistantAnswerResponse(
        String question,
        @Schema(description = "Cevap erişilebilen belgelere dayanıyorsa true") boolean answerable,
        String answer,
        List<AssistantSource> sources) {

    /** Her durumda aynı metin: erişilemeyen bir belgenin varlığı hakkında ipucu vermez. */
    public static final String NOT_FOUND_ANSWER =
            "Bu soruya belgelerde bir dayanak bulamadım; tahmin yürütmüyorum. Lütfen bir yetkiliye danışın.";

    public static AssistantAnswerResponse answered(String question, String answer, List<AssistantSource> sources) {
        return new AssistantAnswerResponse(question, true, answer, sources);
    }

    public static AssistantAnswerResponse notFound(String question) {
        return new AssistantAnswerResponse(question, false, NOT_FOUND_ANSWER, List.of());
    }
}
