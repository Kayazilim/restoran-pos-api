package com.restoran.pos;

import com.restoran.pos.assistant.KnowledgeChunker;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class KnowledgeChunkerTest {

    @Test
    void cleansMarkupAndSplitsLongParagraphsAtSentenceBoundaries() {
        String sentence = "Bu cümle uzun paragrafın bir parçasıdır ve sınırı test eder. ";
        List<String> chunks = new KnowledgeChunker(200, 80).chunks(
                "# Başlık\n\n<b>Kalın</b><!-- gizli -->\u0007   metin\n\n## Uzun\n\n" + sentence.repeat(10));

        assertThat(chunks.getFirst()).isEqualTo("Başlık\nKalın metin");
        assertThat(chunks.subList(1, chunks.size())).hasSizeGreaterThan(2).allSatisfy(chunk -> {
            assertThat(chunk).startsWith("Uzun\n").endsWith("test eder.");
            assertThat(chunk.length()).isLessThanOrEqualTo(200 + "Uzun\n".length());
        });
    }
}
