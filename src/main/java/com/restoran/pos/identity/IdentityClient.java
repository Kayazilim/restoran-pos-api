package com.restoran.pos.identity;

/**
 * Kimlik servisindeki kullanıcı ve masa hesabı uçları. Çağrılar, isteği yapan yöneticinin Bearer token'ı ile
 * yapılır; ana API'nin kendine ait yetkili bir hesabı yoktur.
 */
public interface IdentityClient {

    /** {@code GET /api/users/by-sub/{sub}}; kullanıcı yoksa 404. */
    IdentityUser findUser(String sub);

    /** Yeni "masa-{numara}" müşteri hesabı açar; parola (secret) yalnızca bu yanıtta döner. */
    TableAccount createTableAccount(int tableNumber);

    void renameTableAccount(String sub, int tableNumber);

    /** QR yenileme: eski parola geçersiz olur. */
    TableAccount rotateTableSecret(String sub);

    void deleteTableAccount(String sub);
}
