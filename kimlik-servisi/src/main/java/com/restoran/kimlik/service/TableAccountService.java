package com.restoran.kimlik.service;

import com.restoran.kimlik.dto.table.TableAccountResponse;
import com.restoran.kimlik.dto.table.TableAccountSecretResponse;

/** Masa (QR) hesaplarının yaşam döngüsü; ana API masa işlemlerinde bu uçları çağırır. */
public interface TableAccountService {

    TableAccountSecretResponse create(int tableNumber);

    TableAccountResponse rename(String sub, int tableNumber);

    TableAccountSecretResponse renewSecret(String sub);

    void delete(String sub);
}
