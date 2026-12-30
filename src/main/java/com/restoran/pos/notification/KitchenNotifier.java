package com.restoran.pos.notification;

import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Instant;

/**
 * Mutfak ekranlarına sunucudan anlık bildirim gönderen kanal.
 */
public interface KitchenNotifier {

    /** @param expiresAt bağlantının en geç kapanacağı an (token bitişi) */
    SseEmitter subscribe(String username, Instant expiresAt);

    void publish(KitchenOrderEvent event);

    int activeSubscriberCount();
}
