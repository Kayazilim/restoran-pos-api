package com.restoran.pos.repository;

import com.restoran.pos.entity.Bill;
import com.restoran.pos.entity.BillStatus;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface BillRepository {

    Bill save(Bill bill);

    Optional<Bill> findById(Long id);

    /**
     * Yanıt üretmek için: adisyon; table, orders (ve siparişlerin items + product ilişkileri) ve payments ile
     * sabit sayıda sorguda yüklenir.
     */
    Optional<Bill> findDetailedById(Long id);

    Optional<Bill> findByIdForUpdate(Long id);

    /** Masanın açık adisyonunu kilitleyerek okur (masa başına tek açık adisyon garantisi). */
    Optional<Bill> findOpenByTableIdForUpdate(Long tableId);

    Optional<Long> findTableIdByBillId(Long billId);

    /** Dönen adisyonların ilişkileri {@link #findDetailedById(Long)} ile aynı biçimde yüklüdür. */
    List<Bill> search(BillStatus status, Long tableId, String waiterSub);

    Bill update(Bill bill);

    void delete(Bill bill);

    Set<Long> findTableIdsWithOpenBill();

    boolean existsByTableId(Long tableId);
}
