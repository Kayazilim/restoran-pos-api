package com.restoran.pos.assistant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Belgeleri temizler ve başlık sınırlarını aşmayan parçalara böler; her parça kendi başlığıyla başlar.
 * <p>
 * Varsayılan 500 karakter, restoran belgelerinde bir konuyu (birkaç kural veya ürün) tek parçada tutacak kadar
 * büyük, topK=3 parçanın küçük modelin 4096 belirteçlik penceresine rahatça sığacağı kadar küçüktür. 80 karakterlik
 * örtüşme yaklaşık bir cümledir; parça sınırına denk gelen koşulun bağlamını korur.
 */
@Component
public class KnowledgeChunker {

    private static final Pattern HTML_COMMENT = Pattern.compile("(?s)<!--.*?(-->|$)");
    private static final Pattern HTML_TAG = Pattern.compile("</?[a-zA-Z!][^<>]*>");
    private static final Pattern CONTROL = Pattern.compile("[\\p{Cc}\\p{Cf}&&[^\\n]]");
    private static final Pattern SENTENCE_END = Pattern.compile("(?<=[.!?…])\\s+(?=[\\p{Lu}\\d\"“(])");
    private static final Pattern HEADING = Pattern.compile("#{1,6}\\s+(.*)");

    private final int chunkSize;
    private final int overlap;

    public KnowledgeChunker(@Value("${pos.assistant.chunk-size}") int chunkSize,
                            @Value("${pos.assistant.chunk-overlap}") int overlap) {
        if (chunkSize < 100 || overlap < 0 || overlap >= chunkSize / 2) {
            throw new IllegalArgumentException("Parça boyutu en az 100, örtüşme boyutun yarısından küçük olmalıdır.");
        }
        this.chunkSize = chunkSize;
        this.overlap = overlap;
    }

    public int chunkSize() {
        return chunkSize;
    }

    public int overlap() {
        return overlap;
    }

    public static String clean(String text) {
        String cleaned = Normalizer.normalize(text, Normalizer.Form.NFC).replace("\r\n", "\n").replace('\r', '\n')
                .replace('\t', ' ');
        cleaned = HTML_COMMENT.matcher(cleaned).replaceAll(" ");
        cleaned = HTML_TAG.matcher(cleaned).replaceAll(" ");
        cleaned = CONTROL.matcher(cleaned).replaceAll("");
        return cleaned.replaceAll("[\\p{Zs}]+", " ").replaceAll(" ?\\n ?", "\n").replaceAll("\\n{3,}", "\n\n").strip();
    }

    public List<String> chunks(String content) {
        List<String> chunks = new ArrayList<>();
        String heading = "";
        List<String> units = new ArrayList<>();
        StringBuilder paragraph = new StringBuilder();
        for (String line : (clean(content) + "\n").split("\n", -1)) {
            var matcher = HEADING.matcher(line);
            if (matcher.matches()) {
                addParagraph(units, paragraph);
                addSection(chunks, heading, units);
                heading = matcher.group(1).strip();
            } else if (line.isBlank()) {
                addParagraph(units, paragraph);
            } else {
                paragraph.append(paragraph.isEmpty() ? "" : "\n").append(line);
            }
        }
        addParagraph(units, paragraph);
        addSection(chunks, heading, units);
        return chunks;
    }

    /** Paragraf sığıyorsa bütün kalır; sığmıyorsa cümlelerine, çok uzun cümle de kelime sınırından bölünür. */
    private void addParagraph(List<String> units, StringBuilder paragraph) {
        if (paragraph.isEmpty()) {
            return;
        }
        String text = paragraph.toString();
        paragraph.setLength(0);
        if (text.length() <= chunkSize) {
            units.add(text);
            return;
        }
        for (String sentence : SENTENCE_END.split(text)) {
            String rest = sentence;
            while (rest.length() > chunkSize) {
                int cut = rest.lastIndexOf(' ', chunkSize);
                cut = cut > chunkSize / 2 ? cut : chunkSize;
                units.add(rest.substring(0, cut).strip());
                rest = rest.substring(cut).strip();
            }
            units.add(rest);
        }
    }

    private void addSection(List<String> chunks, String heading, List<String> units) {
        String prefix = heading.isEmpty() ? "" : heading + "\n";
        StringBuilder current = new StringBuilder();
        for (String unit : units) {
            if (!current.isEmpty() && current.length() + unit.length() + 1 > chunkSize) {
                String previous = current.toString();
                chunks.add(prefix + previous);
                current.setLength(0);
                String tail = tail(previous);
                if (!tail.isEmpty() && tail.length() + unit.length() + 1 <= chunkSize) {
                    current.append(tail);
                }
            }
            current.append(current.isEmpty() ? "" : "\n").append(unit);
        }
        if (!current.isEmpty()) {
            chunks.add(prefix + current);
        }
        units.clear();
    }

    /** Önceki parçanın sonundaki, örtüşme sınırına sığan bölüm (kelime ortasından başlamaz). */
    private String tail(String text) {
        if (overlap == 0 || text.length() <= overlap) {
            return "";
        }
        int start = text.indexOf(' ', text.length() - overlap);
        return start < 0 ? "" : text.substring(start + 1).strip();
    }
}
