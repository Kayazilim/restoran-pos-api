package com.restoran.pos.service.impl;

import com.restoran.pos.entity.DocumentType;
import com.restoran.pos.entity.KnowledgeDocument;
import com.restoran.pos.entity.Product;
import com.restoran.pos.entity.RestaurantTable;
import com.restoran.pos.repository.KnowledgeDocumentRepository;
import com.restoran.pos.repository.ProductRepository;
import com.restoran.pos.repository.RestaurantTableRepository;
import com.restoran.pos.service.DataSeedService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StreamUtils;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * İlk açılışta örnek verileri yükler. Veriler MySQL'de kalıcı olduğundan sonraki açılışlarda mevcut
 * kayıtlar korunur. Kullanıcı, rol ve yetkiler kimlik servisinin sorumluluğundadır.
 */
@Service
public class DataSeedServiceImpl implements DataSeedService {

    private static final Logger log = LoggerFactory.getLogger(DataSeedServiceImpl.class);

    private final RestaurantTableRepository tableRepository;
    private final ProductRepository productRepository;
    private final KnowledgeDocumentRepository documentRepository;

    public DataSeedServiceImpl(RestaurantTableRepository tableRepository,
                               ProductRepository productRepository,
                               KnowledgeDocumentRepository documentRepository) {
        this.tableRepository = tableRepository;
        this.productRepository = productRepository;
        this.documentRepository = documentRepository;
    }

    @Override
    @Transactional
    public void seed() {
        if (tableRepository.findAll().isEmpty()) {
            seedTables();
            log.info("Örnek masalar yüklendi.");
        }
        if (productRepository.findAll().isEmpty()) {
            seedProducts();
            log.info("Örnek menü ürünleri yüklendi.");
        }
        if (documentRepository.count() == 0) {
            seedKnowledgeDocuments();
            log.info("Asistan için menü ve alerjen belgeleri yüklendi.");
        }
    }

    /** Demo masaları; garson ve müşteri kimlikleri kimlik servisinin tohum hesaplarıyla aynıdır. */
    private void seedTables() {
        for (int number = 1; number <= 6; number++) {
            String location = number <= 4 ? "Salon" : "Bahçe";
            RestaurantTable table = new RestaurantTable(number, number % 3 == 0 ? 6 : 4, location, true);
            if (number <= 3) {
                table.assignWaiter(seedSub(2), "Ahmet Garson");
            } else {
                table.assignWaiter(seedSub(3), "Elif Garson");
            }
            table.setCustomerSub(seedSub(100 + number));
            tableRepository.save(table);
        }
    }

    private static String seedSub(int number) {
        return "00000000-0000-4000-8000-%012d".formatted(number);
    }

    private void seedProducts() {
        List.of(
                product("Mercimek Çorbası", "Kırmızı mercimek, soğan ve havuçla; tereyağlı pul biber sosuyla",
                        "Çorbalar", "120.00", 50, "süt,kereviz"),
                product("Ezogelin Çorbası", "Kırmızı mercimek, bulgur ve pirinçle; nane ve tereyağı ile",
                        "Çorbalar", "120.00", 40, "gluten,süt"),
                product("Izgara Köfte", "Dana kıyma, soğan, ekmek içi ve yumurta; pilav ve közlenmiş biber ile",
                        "Ana Yemekler", "380.00", 30, "gluten,yumurta,süt"),
                product("Tavuk Şiş", "Yoğurtlu sosta marine edilmiş tavuk göğsü; bulgur pilavı ile",
                        "Ana Yemekler", "340.00", 30, "süt,gluten"),
                product("Sebzeli Güveç", "Patlıcan, kabak, biber ve domatesle zeytinyağlı güveç (vegan)",
                        "Ana Yemekler", "300.00", 15, ""),
                product("Çoban Salata", "Domates, salatalık, biber, soğan, maydanoz; zeytinyağı ve limon",
                        "Salatalar", "140.00", 25, ""),
                product("Fırın Sütlaç", "Süt, pirinç ve şekerle fırında pişirilir", "Tatlılar", "150.00", 20, "süt"),
                product("Fıstıklı Baklava", "Tereyağlı yufka ve bol Antep fıstığı (son 1 porsiyon)",
                        "Tatlılar", "220.00", 1, "gluten,süt,antep fıstığı"),
                product("Künefe", "Tel kadayıf ve hatay peyniri; şerbetli (şu an tükendi)",
                        "Tatlılar", "260.00", 0, "gluten,süt,antep fıstığı"),
                product("Ayran", "Yoğurt, su ve tuz", "İçecekler", "50.00", 100, "süt"),
                product("Türk Kahvesi", "Orta şekerli, lokum ile", "İçecekler", "80.00", 100, "fındık"),
                product("Limonata", "Taze sıkılmış limon ve nane", "İçecekler", "90.00", 60, "")
        ).forEach(productRepository::save);
    }

    private static Product product(String name, String description, String category, String price,
                                   int stock, String allergens) {
        return new Product(name, description, category, new BigDecimal(price), stock,
                allergens.isBlank() ? null : allergens, true);
    }

    private void seedKnowledgeDocuments() {
        documentRepository.save(new KnowledgeDocument("Menü Bilgileri", DocumentType.MENU,
                readClasspathText("knowledge/menu-bilgileri.md")));
        documentRepository.save(new KnowledgeDocument("Alerjen Bilgileri", DocumentType.ALLERGEN,
                readClasspathText("knowledge/alerjen-bilgileri.md")));
    }

    private static String readClasspathText(String path) {
        try (InputStream input = new ClassPathResource(path).getInputStream()) {
            return StreamUtils.copyToString(input, StandardCharsets.UTF_8).strip();
        } catch (IOException ex) {
            throw new UncheckedIOException("Belge okunamadı: " + path, ex);
        }
    }
}
