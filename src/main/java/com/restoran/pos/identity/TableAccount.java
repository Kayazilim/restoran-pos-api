package com.restoran.pos.identity;

/** @param secret yalnızca hesap açma ve parola yenileme yanıtlarında doludur */
public record TableAccount(String sub, String username, String secret) {

    @Override
    public String toString() {
        // Parola günlüklere sızmasın.
        return "TableAccount[sub=" + sub + ", username=" + username + "]";
    }
}
