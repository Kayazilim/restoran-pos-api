package com.restoran.pos;

import com.restoran.pos.exception.ConflictException;
import com.restoran.pos.exception.ResourceNotFoundException;
import com.restoran.pos.identity.IdentityClient;
import com.restoran.pos.identity.IdentityUnavailableException;
import com.restoran.pos.identity.IdentityUser;
import com.restoran.pos.identity.TableAccount;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Kimlik servisinin bellek içi sahtesi; {@code down} ile kapalı servis canlandırılır. */
public class FakeIdentityClient implements IdentityClient {

    private final Map<String, IdentityUser> users = new ConcurrentHashMap<>();
    /** sub → masa hesabı kullanıcı adı. */
    private final Map<String, String> tableAccounts = new ConcurrentHashMap<>();
    private volatile boolean down;

    public FakeIdentityClient() {
        addUser(2, "garson1", true, "GARSON");
        addUser(3, "garson2", true, "GARSON");
        addUser(4, "kasiyer", true, "KASIYER");
        addUser(6, "pasif.garson", false, "GARSON");
        for (int number = 1; number <= 6; number++) {
            tableAccounts.put(TestJwt.sub(100 + number), "masa-" + number);
        }
    }

    private void addUser(int number, String username, boolean enabled, String role) {
        String sub = TestJwt.sub(number);
        users.put(sub, new IdentityUser(sub, username, username, enabled, Set.of(role)));
    }

    public void setDown(boolean down) {
        this.down = down;
    }

    public String accountName(String sub) {
        return tableAccounts.get(sub);
    }

    public boolean hasAccountNamed(String username) {
        return tableAccounts.containsValue(username);
    }

    @Override
    public IdentityUser findUser(String sub) {
        ensureUp();
        IdentityUser user = users.get(sub);
        if (user == null) {
            throw new ResourceNotFoundException("Kullanıcı bulunamadı: sub=" + sub);
        }
        return user;
    }

    @Override
    public synchronized TableAccount createTableAccount(int tableNumber) {
        ensureUp();
        String username = freeName(tableNumber);
        String sub = UUID.randomUUID().toString();
        tableAccounts.put(sub, username);
        return new TableAccount(sub, username, UUID.randomUUID().toString());
    }

    @Override
    public synchronized void renameTableAccount(String sub, int tableNumber) {
        ensureUp();
        tableAccounts.put(sub, freeName(tableNumber));
    }

    @Override
    public TableAccount rotateTableSecret(String sub) {
        ensureUp();
        return new TableAccount(sub, tableAccounts.get(sub), UUID.randomUUID().toString());
    }

    @Override
    public void deleteTableAccount(String sub) {
        ensureUp();
        tableAccounts.remove(sub);
    }

    private String freeName(int tableNumber) {
        String username = "masa-" + tableNumber;
        if (tableAccounts.containsValue(username)) {
            throw new ConflictException("Hesap zaten var: " + username);
        }
        return username;
    }

    private void ensureUp() {
        if (down) {
            throw new IdentityUnavailableException();
        }
    }
}
