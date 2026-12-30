package com.restoran.pos.security;

import com.restoran.pos.entity.Bill;
import com.restoran.pos.entity.BillStatus;
import com.restoran.pos.entity.CustomerOrder;
import com.restoran.pos.entity.OrderReview;
import com.restoran.pos.entity.RestaurantTable;
import com.restoran.pos.exception.ResourceNotFoundException;
import org.springframework.stereotype.Component;

/**
 * Kayıt sahipliği denetimi: garson kendisine atanmış masaların ve kendi açtığı siparişlerin, müşteri yalnızca
 * bağlı olduğu masanın açık adisyonundaki kayıtların sahibidir. ALL_TABLES_ACCESS yetkisine sahip roller
 * (kasiyer, yönetici) tümünü görür. Görülmemesi gereken kayıt, var olmayan kayıtla aynı 404 mesajını alır.
 */
@Component
public class AccessPolicy {

    public boolean hasAllTablesAccess(CurrentUser user) {
        return user.hasPermission(Permissions.ALL_TABLES_ACCESS);
    }

    public boolean canAccessTable(CurrentUser user, RestaurantTable table) {
        if (user.isTableBound()) {
            return table.getId().equals(user.tableId());
        }
        return hasAllTablesAccess(user) || user.sub().equals(table.getWaiterSub());
    }

    public boolean canAccessOrder(CurrentUser user, CustomerOrder order) {
        if (user.isTableBound()) {
            return order.getTable().getId().equals(user.tableId()) && order.getBill().getStatus() == BillStatus.OPEN;
        }
        return user.sub().equals(order.getOwnerSub()) || canAccessTable(user, order.getTable());
    }

    /**
     * Yorum okuma: siparişe erişebilen personel; müşteri ise yalnız kendi yorumu ve açık adisyon kuralıyla
     * (masa hesabı oturumlar arasında paylaşılır).
     */
    public boolean canAccessReview(CurrentUser user, OrderReview review) {
        return canAccessOrder(user, review.getOrder())
                && (!user.isTableBound() || user.sub().equals(review.getOwnerSub()));
    }

    public void checkTableAccess(CurrentUser user, RestaurantTable table) {
        if (!canAccessTable(user, table)) {
            throw ResourceNotFoundException.of("Masa", table.getId());
        }
    }

    public void checkOrderAccess(CurrentUser user, CustomerOrder order) {
        if (!canAccessOrder(user, order)) {
            throw ResourceNotFoundException.of("Sipariş", order.getId());
        }
    }

    public void checkBillAccess(CurrentUser user, Bill bill) {
        if (!canAccessTable(user, bill.getTable())
                || (user.isTableBound() && bill.getStatus() != BillStatus.OPEN)) {
            throw ResourceNotFoundException.of("Adisyon", bill.getId());
        }
    }
}
