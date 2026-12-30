package com.restoran.pos;

import com.restoran.pos.assistant.TurkishText;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Ollama yerine geçen test modelleri: embedding kelime köklerinden üretilir, sohbet modeli kendisine giden
 * istemi kaydeder.
 */
@TestConfiguration
public class FakeAiModels {

    private static final Pattern SOURCE_ID = Pattern.compile("<belge id=\"([^\"]+)\">");

    @Bean
    FakeChatModel fakeChatModel() {
        return new FakeChatModel();
    }

    @Bean
    FakeEmbeddingModel fakeEmbeddingModel() {
        return new FakeEmbeddingModel();
    }

    public static List<String> sourceIds(String prompt) {
        return SOURCE_ID.matcher(prompt).results().map(match -> match.group(1)).toList();
    }

    public static String json(boolean answerable, String answer, List<String> ids) {
        return "{\"answerable\": " + answerable + ", \"answer\": \"" + answer + "\", \"sourceChunkIds\": ["
                + ids.stream().map(id -> "\"" + id + "\"").collect(Collectors.joining(",")) + "]}";
    }

    public static class FakeChatModel implements ChatModel {

        public final List<String> prompts = new CopyOnWriteArrayList<>();
        private Function<String, String> responder;

        public FakeChatModel() {
            reset();
        }

        /** Varsayılan: isteme konan tüm parçaları kaynak göstererek cevaplar. */
        public void reset() {
            prompts.clear();
            responder = prompt -> json(true, "Sahte cevap", sourceIds(prompt));
        }

        public void respond(Function<String, String> newResponder) {
            responder = newResponder;
        }

        @Override
        public ChatResponse call(Prompt prompt) {
            String text = prompt.getInstructions().stream().map(Message::getText).collect(Collectors.joining("\n"));
            prompts.add(text);
            return new ChatResponse(List.of(new Generation(new AssistantMessage(responder.apply(text)))));
        }
    }

    public static class FakeEmbeddingModel implements EmbeddingModel {

        public final AtomicInteger embeddedDocuments = new AtomicInteger();

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            List<Embedding> embeddings = new ArrayList<>();
            for (int index = 0; index < request.getInstructions().size(); index++) {
                embeddings.add(new Embedding(vector(withoutInstruction(request.getInstructions().get(index))), index));
            }
            return new EmbeddingResponse(embeddings);
        }

        /** Sorgunun başındaki görev yönergesi gerçek modele aittir; kelime benzerliğini etkilemesin. */
        private static String withoutInstruction(String text) {
            return text.startsWith("Instruct: ") ? text.substring(text.indexOf("\nQuery:") + 7) : text;
        }

        @Override
        public float[] embed(Document document) {
            embeddedDocuments.incrementAndGet();
            return vector(document.getText());
        }

        @Override
        public int dimensions() {
            return 512;
        }

        private static float[] vector(String text) {
            float[] vector = new float[512];
            vector[0] = 0.1f;
            for (String stem : TurkishText.keywordStems(text)) {
                vector[1 + Math.floorMod(stem.hashCode(), 511)] += 1;
            }
            return vector;
        }
    }
}
