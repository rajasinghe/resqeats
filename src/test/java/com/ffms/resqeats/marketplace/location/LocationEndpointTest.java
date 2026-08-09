package com.ffms.resqeats.marketplace.location;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code GET /locations} over HTTP, unauthenticated.
 *
 * <p>The whole point of this endpoint is that the signup form can populate its
 * district/city pickers before anyone has a token. If it ever slipped behind
 * {@code anyRequest().authenticated()}, registration would break with a 401 and
 * no other test would catch it — so the anonymous call is asserted explicitly.</p>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class LocationEndpointTest {

    @LocalServerPort int port;
    @Autowired ObjectMapper om;

    private RestClient client() {
        return RestClient.builder()
                .baseUrl("http://localhost:" + port + "/api/v1")
                .defaultStatusHandler(status -> true, (req, res) -> { })
                .build();
    }

    @Test
    @DisplayName("reachable with no Authorization header")
    void publicWithoutToken() throws Exception {
        ResponseEntity<String> response = client().get().uri("/locations").retrieve().toEntity(String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);

        JsonNode body = om.readTree(response.getBody());
        assertThat(body.isArray()).isTrue();
        assertThat(body).hasSize(25);

        JsonNode first = body.get(0);
        assertThat(first.has("id")).isTrue();
        assertThat(first.has("district")).isTrue();
        assertThat(first.get("cities").isArray()).isTrue();

        JsonNode city = first.get("cities").get(0);
        assertThat(city.has("id")).isTrue();
        assertThat(city.has("name")).isTrue();
        // The district belongs to the parent object; repeating it on every city
        // (as a null, no less) is noise the frontend has to ignore.
        assertThat(city.has("district")).isFalse();
        assertThat(city.has("districtId")).isFalse();
        assertThat(city.size()).isEqualTo(2);
    }

    @Test
    @DisplayName("a stale token in localStorage does not lock the picker out")
    void ignoresBadToken() {
        ResponseEntity<String> response = client().get().uri("/locations")
                .header("Authorization", "Bearer not.a.jwt")
                .retrieve().toEntity(String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}
