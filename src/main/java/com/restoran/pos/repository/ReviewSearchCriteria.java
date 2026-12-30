package com.restoran.pos.repository;

import com.restoran.pos.entity.ReviewSentiment;

/**
 * Yorum listesi süzgeci. Yetki kısıtı da sorguya girer.
 *
 * @param ownerSub     doluysa yalnız bu kullanıcının yazdığı yorumlar (masa müşterisi)
 * @param openTableId  doluysa yalnız bu masanın açık adisyonundaki siparişlerin yorumları (masa müşterisi)
 * @param visibleToSub doluysa yalnız kullanıcının açtığı veya masasına atandığı siparişlerin yorumları (garson)
 */
public record ReviewSearchCriteria(Integer rating,
                                   ReviewSentiment sentiment,
                                   String ownerSub,
                                   Long openTableId,
                                   String visibleToSub) {
}
