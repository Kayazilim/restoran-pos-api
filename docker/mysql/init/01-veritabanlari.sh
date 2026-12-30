#!/bin/bash
# Yalnız boş veri diziniyle İLK açılışta çalışır: iki veritabanı ve her biri için yalnız kendi şemasına
# yetkili ayrı bir kullanıcı. DROP, GRANT ve genel (*.*) yetki verilmez.
set -e

olustur() {
    local veritabani="$1" kullanici="$2" parola="$3"
    if [[ ! "$kullanici" =~ ^[A-Za-z0-9_]{1,32}$ ]] || [[ -z "$parola" ]]; then
        echo "Hata: $veritabani için kullanıcı adı ([A-Za-z0-9_]) veya parola geçersiz." >&2
        return 1
    fi
    # SQL dizgesi için ters eğik çizgi ve tek tırnak kaçışlanır.
    local kacisli=${parola//\\/\\\\}
    kacisli=${kacisli//\'/\\\'}
    # GRANT içindeki veritabanı adında "_" joker sayıldığı için kaçışlanır.
    MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --protocol=socket -uroot <<SQL
CREATE DATABASE IF NOT EXISTS \`$veritabani\` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS '$kullanici'@'%' IDENTIFIED BY '$kacisli';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES ON \`${veritabani//_/\\_}\`.* TO '$kullanici'@'%';
SQL
}

if [[ "$DB_USERNAME" == "$KIMLIK_DB_USERNAME" ]]; then
    echo "Hata: DB_USERNAME ile KIMLIK_DB_USERNAME farklı olmalıdır." >&2
    exit 1
fi
olustur restoran_pos "$DB_USERNAME" "$DB_PASSWORD"
olustur restoran_kimlik "$KIMLIK_DB_USERNAME" "$KIMLIK_DB_PASSWORD"
