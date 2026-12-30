package com.restoran.pos.assistant;

import com.restoran.pos.dto.assistant.AssistantAnswerResponse;
import com.restoran.pos.dto.assistant.AssistantSource;
import com.restoran.pos.entity.AccessLevel;
import com.restoran.pos.entity.KnowledgeDocument;
import com.restoran.pos.repository.KnowledgeDocumentRepository;
import com.restoran.pos.security.CurrentUser;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Model kullanmayan belge araması: soru kelimeleriyle en iyi eşleşen belge parçalarını değiştirmeden döndürür.
 */
@Component(KeywordMenuAssistant.BEAN_NAME)
public class KeywordMenuAssistant implements MenuAssistant {

    public static final String BEAN_NAME = "keywordMenuAssistant";
    private static final int MAX_PASSAGES = 3;

    private final KnowledgeDocumentRepository documentRepository;
    private final KnowledgeChunker chunker;

    public KeywordMenuAssistant(KnowledgeDocumentRepository documentRepository, KnowledgeChunker chunker) {
        this.documentRepository = documentRepository;
        this.chunker = chunker;
    }

    @Override
    @Transactional(readOnly = true)
    public AssistantAnswerResponse answer(String question, CurrentUser user, Set<AccessLevel> allowedLevels) {
        Set<String> stems = TurkishText.keywordStems(question);
        List<ScoredPassage> scored = new ArrayList<>();
        for (KnowledgeDocument document : documentRepository.findAll()) {
            if (stems.isEmpty() || !allowedLevels.contains(document.getAccessLevel())) {
                continue;
            }
            List<String> passages = chunker.chunks(document.getContent());
            for (int index = 0; index < passages.size(); index++) {
                String folded = TurkishText.fold(passages.get(index));
                long score = stems.stream().filter(folded::contains).count();
                if (score > 0) {
                    AssistantSource source = new AssistantSource(document.getCode(),
                            KnowledgeIndex.chunkId(document.getCode(), index), document.getTitle());
                    scored.add(new ScoredPassage(source, passages.get(index), score));
                }
            }
        }
        if (scored.isEmpty()) {
            return AssistantAnswerResponse.notFound(question);
        }

        // Yalnızca en yüksek skora sahip bölümler alınır; zayıf eşleşmeler cevaba karışmaz.
        long bestScore = scored.stream().mapToLong(ScoredPassage::score).max().orElse(0);
        List<ScoredPassage> best = scored.stream()
                .filter(passage -> passage.score() == bestScore)
                .sorted(Comparator.comparing((ScoredPassage passage) -> passage.source().chunkId()))
                .limit(MAX_PASSAGES)
                .toList();

        String answer = best.stream()
                .map(passage -> "[" + passage.source().title() + "] " + passage.text())
                .collect(Collectors.joining("\n\n"));
        return AssistantAnswerResponse.answered(question, answer,
                best.stream().map(ScoredPassage::source).toList());
    }

    private record ScoredPassage(AssistantSource source, String text, long score) {
    }
}
