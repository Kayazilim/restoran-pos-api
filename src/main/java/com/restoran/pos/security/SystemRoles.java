package com.restoran.pos.security;

/**
 * Ana API'nin iş kurallarında kullandığı rol adları. Rol → yetki eşlemesi kimlik servisindedir;
 * ana API yetkileri yalnızca doğrulanmış JWT'den okur.
 */
public final class SystemRoles {

    public static final String MUSTERI = "MUSTERI";
    public static final String GARSON = "GARSON";
    public static final String KASIYER = "KASIYER";
    public static final String MUTFAK = "MUTFAK";
    public static final String YONETICI = "YONETICI";

    private SystemRoles() {
    }
}
