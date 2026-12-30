package com.restoran.kimlik;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

class AccountManagementTest extends KimlikTestSupport {

    private static final String ADMIN_SUB = "00000000-0000-4000-8000-000000000001";
    private static final String TABLE_1_SUB = "00000000-0000-4000-8000-000000000101";

    @Test
    void userCrudAndPatch() throws Exception {
        String admin = bearer("yonetici", "Yonetici123!");
        Map<String, Object> request = Map.of("username", "garson9", "password", "Garson123!",
                "fullName", "Deneme Garson", "roles", List.of("GARSON"));
        JsonNode created = body(as(withJson(post("/api/users"), request), admin), 201);
        long id = created.get("id").asLong();
        String sub = created.get("sub").asString();
        assertThat(created.has("password")).isFalse();
        body(as(withJson(post("/api/users"), request), admin), 409);

        assertThat(body(as(get("/api/users/by-sub/" + sub), admin), 200).get("username").asString())
                .isEqualTo("garson9");
        body(as(get("/api/users/by-sub/yok"), admin), 404);

        JsonNode patched = body(as(withJson(patch("/api/users/" + id), Map.of("fullName", "Yeni Ad")), admin), 200);
        assertThat(patched.get("fullName").asString()).isEqualTo("Yeni Ad");
        assertThat(patched.get("sub").asString()).isEqualTo(sub);

        for (String invalid : List.of("{\"fullName\":null}", "{\"enabled\":null}", "{\"roles\":null}",
                "{\"enabled\":\"\"}", "{\"enabled\":0}", "{\"username\":null}", "{\"fullName\":\"   \"}", "{\"username\":\"   \"}", "{\"roles\":[null]}",
                "{\"roles\":[\" \"]}", "{\"roles\":[]}", "{bozuk", "{\"id\":999}")) {
            body(as(withJson(patch("/api/users/" + id), invalid), admin), 400);
        }
        JsonNode nullError = body(as(withJson(patch("/api/users/" + id), "{\"fullName\":null}"), admin), 400);
        assertThat(nullError.get("fieldErrors").get(0).get("field").asString()).isEqualTo("fullName");

        body(as(withJson(put("/api/users/" + id), Map.of("username", "garson9", "fullName", "Tam Ad",
                "enabled", true, "roles", List.of("KASIYER"))), admin), 200);
        body(as(withJson(put("/api/users/" + id + "/password"), Map.of("newPassword", "Yeni12345!")), admin), 204);
        login("garson9", "Garson123!", 401);
        login("garson9", "Yeni12345!", 200);

        body(as(withJson(patch("/api/users/" + id), Map.of("enabled", false)), admin), 200);
        login("garson9", "Yeni12345!", 401);
        body(as(delete("/api/users/" + id), admin), 204);
        body(as(get("/api/users/" + id), admin), 404);
    }

    @Test
    void adminCannotLockThemselvesOut() throws Exception {
        String admin = bearer("yonetici", "Yonetici123!");
        JsonNode self = body(as(get("/api/users?role=YONETICI"), admin), 200).get(0);
        assertThat(self.get("sub").asString()).isEqualTo(ADMIN_SUB);
        long id = self.get("id").asLong();
        body(as(withJson(patch("/api/users/" + id), Map.of("enabled", false)), admin), 409);
        body(as(withJson(patch("/api/users/" + id), Map.of("roles", List.of("GARSON"))), admin), 409);
        body(as(delete("/api/users/" + id), admin), 409);
    }

    @Test
    void tableAccountsAreProtectedFromUserEndpoints() throws Exception {
        String admin = bearer("yonetici", "Yonetici123!");
        JsonNode account = null;
        for (JsonNode user : body(as(get("/api/users?role=MUSTERI"), admin), 200)) {
            if (user.get("sub").asString().equals(TABLE_1_SUB)) {
                account = user;
            }
        }
        assertThat(account).isNotNull();
        long id = account.get("id").asLong();
        body(as(withJson(put("/api/users/" + id), Map.of("username", "x-masa", "fullName", "X",
                "enabled", true, "roles", List.of("GARSON"))), admin), 409);
        body(as(withJson(patch("/api/users/" + id), Map.of("fullName", "X")), admin), 409);
        body(as(withJson(put("/api/users/" + id + "/password"), Map.of("newPassword", "Yeni12345!")), admin), 409);
        body(as(delete("/api/users/" + id), admin), 409);
    }

    @Test
    void tableAccountLifecycle() throws Exception {
        String admin = bearer("yonetici", "Yonetici123!");
        body(as(withJson(post("/api/table-accounts"), Map.of("tableNumber", 41)), bearer("garson1", "Garson123!")), 403);

        JsonNode created = body(as(withJson(post("/api/table-accounts"), Map.of("tableNumber", 41)), admin), 201);
        String sub = created.get("sub").asString();
        String secret = created.get("secret").asString();
        assertThat(created.get("username").asString()).isEqualTo("masa-41");
        body(as(withJson(post("/api/table-accounts"), Map.of("tableNumber", 41)), admin), 409);
        assertThat(login("masa-41", secret, 200).get("roles").get(0).asString()).isEqualTo("MUSTERI");

        JsonNode renamed = body(as(withJson(put("/api/table-accounts/" + sub), Map.of("tableNumber", 42)), admin), 200);
        assertThat(renamed.get("username").asString()).isEqualTo("masa-42");
        assertThat(renamed.has("secret")).isFalse();
        body(as(withJson(put("/api/table-accounts/" + sub), Map.of("tableNumber", 1)), admin), 409);
        body(as(withJson(put("/api/table-accounts/" + sub), "{}"), admin), 400);

        String newSecret = body(as(post("/api/table-accounts/" + sub + "/secret"), admin), 200).get("secret").asString();
        login("masa-42", secret, 401);
        login("masa-42", newSecret, 200);

        body(as(delete("/api/table-accounts/" + ADMIN_SUB), admin), 404);
        body(as(delete("/api/table-accounts/" + sub), admin), 204);
        body(as(delete("/api/table-accounts/" + sub), admin), 404);
        login("masa-42", newSecret, 401);
    }

    @Test
    void roleManagement() throws Exception {
        String admin = bearer("yonetici", "Yonetici123!");
        long id = body(as(withJson(post("/api/roles"), Map.of("name", "PAKET_SERVIS", "description", "Paket",
                "permissions", List.of("MENU_READ"))), admin), 201).get("id").asLong();
        body(as(withJson(patch("/api/roles/" + id), "{\"description\":null}"), admin), 400);
        body(as(withJson(patch("/api/roles/" + id), "{\"description\":\"  \"}"), admin), 400);
        body(as(delete("/api/roles/" + id), admin), 204);
        assertThat(body(as(get("/api/permissions"), admin), 200).size()).isGreaterThan(25);
    }
}
