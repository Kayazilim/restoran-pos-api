package com.restoran.pos.ai;

import com.restoran.pos.exception.BadRequestException;
import com.restoran.pos.security.CurrentUser;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Tüm yapay zeka işlevlerinin ortak kapısı. Kullanım:
 * <pre>
 * AiGateway.Permit permit = aiGateway.acquire(currentUser);   // kota (429), model çağrılmadan
 * Sonuc sonuc = permit.generate(sistemYonergesi, "&lt;veri&gt;{veri}&lt;/veri&gt;",
 *         Map.of("veri", AiGateway.escape(metin)), Sonuc.class);
 * </pre>
 * Sistem ve kullanıcı mesajı ayrıdır; kullanıcıdan/belgeden gelen her metin yalnızca parametre olarak verilir ve
 * {@link #escape(String)} ile kaçışlanmalıdır. İstem ve yanıt metinleri loglanmaz.
 */
@Component
public class AiGateway {

    private final ObjectProvider<ChatModel> chatModelProvider;
    private final AiQuota quota;
    private final int maxInputChars;
    private final int numPredict;
    private final int numCtx;

    public AiGateway(ObjectProvider<ChatModel> chatModelProvider,
                     AiQuota quota,
                     @Value("${pos.ai.max-input-chars}") int maxInputChars,
                     @Value("${pos.ai.num-predict}") int numPredict,
                     @Value("${pos.ai.num-ctx}") int numCtx) {
        this.chatModelProvider = chatModelProvider;
        this.quota = quota;
        this.maxInputChars = maxInputChars;
        this.numPredict = numPredict;
        this.numCtx = numCtx;
    }

    /** Kullanıcının ortak kotasından bir hak düşer; model yalnızca dönen izinle çağrılabilir. */
    public Permit acquire(CurrentUser user) {
        // Kota anahtarı değişmez kullanıcı kimliğidir; kullanıcı adı değişse de kota sıfırlanmaz.
        quota.consume(user.sub());
        return new Permit();
    }

    /** Kullanıcı mesajının (şablon + parametreler) alabileceği en fazla karakter sayısı. */
    public int maxInputChars() {
        return maxInputChars;
    }

    /** Metnin sınırlayıcı etiketleri taklit etmesini önler. */
    public static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    public final class Permit {

        private Permit() {
        }

        /**
         * @param system       sabit sistem yönergesi (şablon olarak işlenmez)
         * @param userTemplate {ad} yer tutuculu kullanıcı mesajı şablonu
         * @param type         yanıtın ayrıştırılacağı record; alan doğrulaması çağırana aittir
         */
        public <T> T generate(String system, String userTemplate, Map<String, String> params, Class<T> type) {
            int length = userTemplate.length() + params.values().stream().mapToInt(String::length).sum();
            if (length > maxInputChars) {
                throw new BadRequestException("Yapay zekaya gönderilecek metin en fazla " + maxInputChars
                        + " karakter olabilir.");
            }
            ChatModel chatModel = chatModelProvider.getIfAvailable();
            if (chatModel == null) {
                throw AiException.unavailable();
            }
            BeanOutputConverter<T> converter = new BeanOutputConverter<>(type);
            String content;
            try {
                content = ChatClient.create(chatModel).prompt()
                        .options(OllamaChatOptions.builder()
                                .temperature(0.0)
                                .numPredict(numPredict)
                                .numCtx(numCtx)
                                .disableThinking()
                                // Ollama "format": yanıt bu JSON şemasına zorlanır.
                                .format(converter.getJsonSchemaMap()))
                        .system(system)
                        .user(spec -> {
                            spec.text(userTemplate);
                            params.forEach(spec::param);
                        })
                        .call()
                        .content();
            } catch (RuntimeException ex) {
                throw AiErrors.translate(ex);
            }
            if (content == null || content.isBlank()) {
                throw AiException.invalidOutput();
            }
            try {
                T result = converter.convert(content);
                if (result == null) {
                    throw AiException.invalidOutput();
                }
                return result;
            } catch (AiException ex) {
                throw ex;
            } catch (RuntimeException ex) {
                throw AiException.invalidOutput();
            }
        }
    }
}
