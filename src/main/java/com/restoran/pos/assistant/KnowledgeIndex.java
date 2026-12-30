package com.restoran.pos.assistant;

import com.restoran.pos.ai.AiErrors;
import com.restoran.pos.ai.AiException;
import com.restoran.pos.dto.assistant.IndexReport;
import com.restoran.pos.entity.AccessLevel;
import com.restoran.pos.entity.KnowledgeDocument;
import com.restoran.pos.repository.KnowledgeDocumentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Kalıcı vektör indeksi: SimpleVectorStore dosyası ve yanında hangi belgenin hangi özetle indekslendiğini tutan
 * manifest. Yalnızca değişen belgeler yeniden embed edilir. Güncelleme yeni bir depo üzerinde yapılıp tek atamayla
 * yayımlanır; bu sırada gelen sorgular eski depoyu kullanmaya devam eder.
 */
@Component
public class KnowledgeIndex {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeIndex.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final ObjectProvider<EmbeddingModel> embeddingModelProvider;
    private final KnowledgeDocumentRepository documentRepository;
    private final KnowledgeChunker chunker;
    private final KnowledgeIndexState state;
    private final TransactionTemplate readTransaction;
    private final Path storePath;
    private final Path manifestPath;
    private final String embeddingModelName;
    private final String queryInstruction;
    private final ReentrantLock lock = new ReentrantLock();

    private volatile Snapshot snapshot;

    public KnowledgeIndex(ObjectProvider<EmbeddingModel> embeddingModelProvider,
                          KnowledgeDocumentRepository documentRepository,
                          KnowledgeChunker chunker,
                          KnowledgeIndexState state,
                          PlatformTransactionManager transactionManager,
                          @Value("${pos.assistant.index-path}") String indexPath,
                          @Value("${spring.ai.ollama.embedding.model}") String embeddingModelName,
                          @Value("${pos.assistant.query-instruction}") String queryInstruction) {
        this.embeddingModelProvider = embeddingModelProvider;
        this.documentRepository = documentRepository;
        this.chunker = chunker;
        this.state = state;
        this.readTransaction = new TransactionTemplate(transactionManager);
        this.readTransaction.setReadOnly(true);
        this.storePath = Path.of(indexPath).toAbsolutePath();
        this.manifestPath = Path.of(this.storePath + ".manifest.json");
        this.embeddingModelName = embeddingModelName;
        this.queryInstruction = queryInstruction;
    }

    public static String chunkId(String documentCode, int index) {
        return "%s-%02d".formatted(documentCode, index + 1);
    }

    /** Belgenin indekslenen her özelliğinin özeti; herhangi biri değişirse belge yeniden embed edilir. */
    public static String fingerprint(KnowledgeDocument document) {
        return sha256((document.getTitle() + '\u0000' + document.getAccessLevel() + '\u0000' + document.getContent())
                .getBytes(StandardCharsets.UTF_8));
    }

    /** Yalnızca izinli düzeylerdeki parçalar arasında arar. */
    public List<Hit> search(String query, Set<AccessLevel> allowedLevels, int topK, double threshold) {
        Snapshot current = current();
        if (current.documents().isEmpty()) {
            return List.of();
        }
        List<Object> levels = allowedLevels.stream().<Object>map(Enum::name).toList();
        List<Document> found;
        try {
            found = current.store().similaritySearch(SearchRequest.builder()
                    // qwen3-embedding yalnız sorguda görev yönergesi bekler; belgeler yönergesiz embed edilir.
                    .query(queryInstruction.isBlank() ? query : "Instruct: " + queryInstruction + "\nQuery:" + query)
                    .topK(topK)
                    .similarityThreshold(threshold)
                    .filterExpression(new FilterExpressionBuilder().in("accessLevel", levels).build())
                    .build());
        } catch (RuntimeException ex) {
            throw AiErrors.translate(ex);
        }
        return found.stream().map(document -> {
            String code = String.valueOf(document.getMetadata().get("documentId"));
            Entry entry = current.documents().get(code);
            return new Hit(code,
                    String.valueOf(document.getMetadata().get("chunkId")),
                    String.valueOf(document.getMetadata().get("accessLevel")),
                    entry == null ? "" : entry.fingerprint(),
                    document.getText());
        }).toList();
    }

    /** İndeksi belgelerle eşitler (yönetici ucu ve ilk/değişiklik sonrası sorgu). */
    public IndexReport synchronize() {
        lock.lock();
        try {
            return synchronizeLocked();
        } finally {
            lock.unlock();
        }
    }

    private Snapshot current() {
        Snapshot current = snapshot;
        if (current != null && current.version() == state.currentVersion()) {
            return current;
        }
        // Başka bir istek güncelliyorsa beklemeden eski depo kullanılır; bayat parçaları asistanın DB denetimi eler.
        if (current != null && !lock.tryLock()) {
            return current;
        }
        if (current == null) {
            lock.lock();
        }
        try {
            if (snapshot == null || snapshot.version() != state.currentVersion()) {
                synchronizeLocked();
            }
            return snapshot;
        } finally {
            lock.unlock();
        }
    }

    private IndexReport synchronizeLocked() {
        EmbeddingModel embeddingModel = embeddingModelProvider.getIfAvailable();
        if (embeddingModel == null) {
            throw AiException.unavailable();
        }
        long version = state.currentVersion();
        List<KnowledgeDocument> documents = readTransaction.execute(status -> documentRepository.findAll());

        Snapshot previous = snapshot != null ? snapshot : load(embeddingModel);
        Map<String, Entry> oldEntries = previous == null ? Map.of() : previous.documents();
        Map<String, Entry> entries = new LinkedHashMap<>();
        List<Document> additions = new ArrayList<>();
        List<String> removals = new ArrayList<>();
        int reused = 0;
        for (KnowledgeDocument document : documents) {
            if (document.getCode() == null) {
                continue;
            }
            String fingerprint = fingerprint(document);
            Entry old = oldEntries.get(document.getCode());
            if (old != null && old.fingerprint().equals(fingerprint)) {
                entries.put(document.getCode(), old);
                reused += old.chunkIds().size();
                continue;
            }
            List<String> parts = chunker.chunks(document.getContent());
            List<String> ids = new ArrayList<>();
            for (int index = 0; index < parts.size(); index++) {
                String id = chunkId(document.getCode(), index);
                ids.add(id);
                additions.add(Document.builder()
                        .id(id)
                        .text(document.getTitle() + "\n" + parts.get(index))
                        .metadata("documentId", document.getCode())
                        .metadata("chunkId", id)
                        .metadata("title", document.getTitle())
                        .metadata("accessLevel", document.getAccessLevel().name())
                        .build());
            }
            entries.put(document.getCode(), new Entry(fingerprint, document.getAccessLevel().name(),
                    document.getTitle(), ids));
        }
        oldEntries.forEach((code, old) -> {
            if (entries.get(code) != old) {
                removals.addAll(old.chunkIds());
            }
        });

        boolean changed = previous == null || !additions.isEmpty() || !removals.isEmpty()
                || !entries.equals(oldEntries);
        SimpleVectorStore store = changed ? rebuild(embeddingModel, previous, additions, removals, entries)
                : previous.store();
        snapshot = new Snapshot(version, store, entries);
        int total = entries.values().stream().mapToInt(entry -> entry.chunkIds().size()).sum();
        log.info("Bilgi tabanı indeksi: belge={}, parça={}, embed={}, yeniden kullanılan={}, silinen={}",
                entries.size(), total, additions.size(), reused, removals.size());
        return new IndexReport(entries.size(), total, additions.size(), reused, removals.size());
    }

    private SimpleVectorStore rebuild(EmbeddingModel embeddingModel, Snapshot previous, List<Document> additions,
                                      List<String> removals, Map<String, Entry> entries) {
        try {
            Files.createDirectories(storePath.getParent());
            Path temporary = Files.createTempFile(storePath.getParent(), "rag", ".tmp");
            try {
                SimpleVectorStore store = SimpleVectorStore.builder(embeddingModel).build();
                if (previous != null) {
                    previous.store().save(temporary.toFile());
                    store.load(temporary.toFile());
                }
                if (!removals.isEmpty()) {
                    store.delete(removals);
                }
                if (!additions.isEmpty()) {
                    try {
                        store.add(additions);
                    } catch (RuntimeException ex) {
                        throw AiErrors.translate(ex);
                    }
                }
                store.save(temporary.toFile());
                String checksum = sha256(Files.readAllBytes(temporary));
                move(temporary, storePath);
                Files.write(temporary, JSON.writeValueAsBytes(new Manifest(embeddingModelName, chunker.chunkSize(),
                        chunker.overlap(), checksum, entries)));
                move(temporary, manifestPath);
                return store;
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException ex) {
            throw new UncheckedIOException("Vektör indeksi yazılamadı", ex);
        }
    }

    /** Diskteki indeksi yükler; yoksa, bozuksa veya model/parça ayarı değiştiyse null (tam yeniden kurulum). */
    private Snapshot load(EmbeddingModel embeddingModel) {
        File storeFile = storePath.toFile();
        if (!storeFile.isFile() || !Files.isRegularFile(manifestPath)) {
            return null;
        }
        try {
            Manifest manifest = JSON.readValue(Files.readAllBytes(manifestPath), Manifest.class);
            if (!embeddingModelName.equals(manifest.embeddingModel()) || manifest.chunkSize() != chunker.chunkSize()
                    || manifest.chunkOverlap() != chunker.overlap() || manifest.documents() == null
                    || !sha256(Files.readAllBytes(storePath)).equals(manifest.storeChecksum())) {
                log.info("Vektör indeksi ayarlarla uyuşmuyor; yeniden kurulacak.");
                return null;
            }
            SimpleVectorStore store = SimpleVectorStore.builder(embeddingModel).build();
            store.load(storeFile);
            return new Snapshot(-1, store, manifest.documents());
        } catch (IOException | RuntimeException ex) {
            log.warn("Vektör indeksi okunamadı; yeniden kurulacak: {}", ex.getClass().getSimpleName());
            return null;
        }
    }

    private static void move(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** @param fingerprint parçanın indekslendiği andaki belge özeti (güncellik denetimi için) */
    public record Hit(String documentId, String chunkId, String accessLevel, String fingerprint, String text) {
    }

    private record Snapshot(long version, SimpleVectorStore store, Map<String, Entry> documents) {
    }

    record Entry(String fingerprint, String accessLevel, String title, List<String> chunkIds) {
    }

    record Manifest(String embeddingModel, int chunkSize, int chunkOverlap, String storeChecksum,
                    Map<String, Entry> documents) {
    }
}
