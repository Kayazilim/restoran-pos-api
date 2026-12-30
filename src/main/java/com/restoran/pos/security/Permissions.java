package com.restoran.pos.security;

/**
 * Sistemdeki yetki (authority) adları. Her kaynak için okuma, ekleme/güncelleme ve silme
 * ayrı yetki düzeyleriyle korunur; PATCH de güncelleme (WRITE) yetkisi gerektirir.
 */
public final class Permissions {

    public static final String MENU_READ = "MENU_READ";

    public static final String PRODUCT_READ = "PRODUCT_READ";
    public static final String PRODUCT_WRITE = "PRODUCT_WRITE";
    public static final String PRODUCT_DELETE = "PRODUCT_DELETE";

    public static final String TABLE_READ = "TABLE_READ";
    public static final String TABLE_WRITE = "TABLE_WRITE";
    public static final String TABLE_DELETE = "TABLE_DELETE";

    public static final String ORDER_READ = "ORDER_READ";
    public static final String ORDER_WRITE = "ORDER_WRITE";
    public static final String ORDER_DELETE = "ORDER_DELETE";

    public static final String KITCHEN_READ = "KITCHEN_READ";
    public static final String KITCHEN_WRITE = "KITCHEN_WRITE";

    public static final String BILL_READ = "BILL_READ";
    public static final String BILL_WRITE = "BILL_WRITE";

    public static final String USER_READ = "USER_READ";
    public static final String USER_WRITE = "USER_WRITE";
    public static final String USER_DELETE = "USER_DELETE";

    // "ROLE_" önekiyle başlamaması için ROLES_ kullanılır (Spring Security o öneki rollere ayırır).
    public static final String ROLES_READ = "ROLES_READ";
    public static final String ROLES_WRITE = "ROLES_WRITE";
    public static final String ROLES_DELETE = "ROLES_DELETE";

    public static final String REPORT_READ = "REPORT_READ";

    public static final String KNOWLEDGE_READ = "KNOWLEDGE_READ";
    public static final String KNOWLEDGE_WRITE = "KNOWLEDGE_WRITE";
    public static final String KNOWLEDGE_DELETE = "KNOWLEDGE_DELETE";

    public static final String ASSISTANT_USE = "ASSISTANT_USE";

    public static final String REVIEW_READ = "REVIEW_READ";
    public static final String REVIEW_WRITE = "REVIEW_WRITE";
    public static final String REVIEW_DELETE = "REVIEW_DELETE";
    public static final String REVIEW_ANALYZE = "REVIEW_ANALYZE";

    public static final String ACTUATOR_READ = "ACTUATOR_READ";

    /** Kayıt sahipliği kısıtı olmadan tüm masaların sipariş ve adisyonlarına erişim (kasiyer, yönetici). */
    public static final String ALL_TABLES_ACCESS = "ALL_TABLES_ACCESS";

    private Permissions() {
    }
}
