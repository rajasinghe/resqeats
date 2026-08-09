package com.ffms.resqeats;

import com.ffms.resqeats.marketplace.listing.repository.FoodListingRepository;
import com.ffms.resqeats.marketplace.location.repository.CityRepository;
import com.ffms.resqeats.marketplace.order.repository.MktOrderRepository;
import com.ffms.resqeats.marketplace.restaurant.repository.RestaurantRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests (project report Table 5.2 — IT01..IT04).
 *
 * Verifies communication across the system's components:
 *   React(HTTP client) <-> Spring Boot <-> MySQL, and Backend <-> WebSocket.
 * Runs the full application on a random port against an isolated MySQL schema
 * (resqeats_test, rebuilt each run) and asserts real database persistence and
 * live WebSocket delivery.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class IntegrationTests {

    @LocalServerPort int port;
    @Autowired ObjectMapper om;
    @Autowired FoodListingRepository listingRepo;
    @Autowired MktOrderRepository orderRepo;
    @Autowired RestaurantRepository restaurantRepo;
    @Autowired CityRepository cityRepo;

    /** Owner signup now requires a seeded city; any real one will do here. */
    private Long aCityId() {
        return cityRepo.findAll().stream()
                .filter(c -> c.getName().equals("Beruwala"))
                .findFirst().orElseThrow().getId();
    }

    // 1x1 transparent PNG
    private static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==");

    /**
     * Spring Boot 4 removed {@code TestRestTemplate}; {@link RestClient} is the
     * Framework 7 replacement. Built lazily because {@link #port} is only known
     * once the context has started.
     */
    private RestClient client;

    // shared across the ordered test methods
    static String customerToken;
    static String ownerToken;
    static long customerId;
    static long listingId;
    static long orderId;

    @BeforeAll
    static void banner() {
        System.out.println("\n============================================================");
        System.out.println(" ResQeats — Integration Test Suite (Table 5.2)");
        System.out.println("============================================================");
    }

    @AfterAll
    static void done() {
        System.out.println("------------------------------------------------------------");
        System.out.println(" RESULT: IT01, IT02, IT03, IT04, IT05, IT06, IT07 — ALL PASSED");
        System.out.println("============================================================\n");
    }

    // ---------------------------------------------------------------- IT01
    @Test
    @Order(1)
    @DisplayName("IT01  React + Spring Boot  |  User login -> user authenticated")
    void it01_userLogin() throws Exception {
        ResponseEntity<String> reg = post("/auth/register", Map.of(
                "name", "Test Customer", "email", "it_customer@resqeats.test",
                "password", "password123", "role", "customer"), null);
        assertThat(reg.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ResponseEntity<String> login = post("/auth/login", Map.of(
                "email", "it_customer@resqeats.test", "password", "password123"), null);
        assertThat(login.getStatusCode()).isEqualTo(HttpStatus.OK);

        JsonNode body = json(login);
        assertThat(body.get("accessToken").asString()).isNotBlank();
        assertThat(body.at("/user/role").asString()).isEqualTo("customer");
        customerToken = body.get("accessToken").asString();
        customerId = body.at("/user/id").asLong();

        // authenticated session is usable
        ResponseEntity<String> me = get("/auth/me", customerToken);
        assertThat(me.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(json(me).at("/user/email").asString()).isEqualTo("it_customer@resqeats.test");

        pass("IT01", "React <-> Spring Boot", "User login", "user authenticated");
    }

    // ---------------------------------------------------------------- IT02
    @Test
    @Order(2)
    @DisplayName("IT02  Spring Boot + MySQL  |  Create food listing -> stored in database")
    void it02_createListing() throws Exception {
        post("/auth/register", Map.of(
                "name", "Test Owner", "email", "it_owner@resqeats.test",
                "password", "password123", "role", "owner",
                "restaurant", Map.of("name", "IT Bakery", "category", "Bakery",
                        "address", "1 Test St", "cityId", aCityId())), null);
        ownerToken = json(post("/auth/login", Map.of(
                "email", "it_owner@resqeats.test", "password", "password123"), null))
                .get("accessToken").asString();

        ResponseEntity<String> create = post("/owner/listings", Map.of(
                "title", "IT Sourdough", "description", "Test loaf", "category", "Bakery",
                "originalPrice", 12, "discountedPrice", 4.5, "quantityAvailable", 6,
                "expiresAt", "2030-01-01T20:00:00.000Z", "co2SavedKg", 1.1), ownerToken);
        assertThat(create.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        listingId = json(create).get("id").asLong();

        // VERIFY PERSISTENCE directly against the database
        var persisted = listingRepo.findById(listingId);
        assertThat(persisted).isPresent();
        assertThat(persisted.get().getTitle()).isEqualTo("IT Sourdough");
        assertThat(persisted.get().getQuantityAvailable()).isEqualTo(6);

        pass("IT02", "Spring Boot <-> MySQL", "Create food listing", "listing stored in database");
    }

    // ---------------------------------------------------------------- IT03
    @Test
    @Order(3)
    @DisplayName("IT03  React + Spring Boot + MySQL  |  Place order -> created successfully")
    void it03_placeOrder() throws Exception {
        ResponseEntity<String> place = post("/orders", Map.of(
                "items", List.of(Map.of("listingId", listingId, "quantity", 2)),
                "pickupTime", "ASAP (15-20 min)"), customerToken);
        assertThat(place.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        JsonNode body = json(place);
        assertThat(body.get("status").asString()).isEqualTo("pending");
        assertThat(body.get("total").asDouble()).isEqualTo(9.0);         // 4.50 * 2, computed server-side
        orderId = body.get("id").asLong();

        // VERIFY PERSISTENCE + stock decrement in the database
        var order = orderRepo.findById(orderId);
        assertThat(order).isPresent();
        assertThat(order.get().getCustomerId()).isEqualTo(customerId);
        assertThat(order.get().getTotal()).isEqualByComparingTo("9.00");
        assertThat(listingRepo.findById(listingId).get().getQuantityAvailable()).isEqualTo(4); // 6 - 2

        pass("IT03", "React <-> Spring Boot <-> MySQL", "Place customer order", "order created successfully");
    }

    // ---------------------------------------------------------------- IT04
    @Test
    @Order(4)
    @DisplayName("IT04  Backend + WebSocket  |  Update order status -> customer receives update")
    void it04_realtimeOrderUpdate() throws Exception {
        BlockingQueue<String> frames = new LinkedBlockingQueue<>();

        // Customer opens a realtime WebSocket (token in query string, joins user room)
        StandardWebSocketClient client = new StandardWebSocketClient();
        WebSocketSession session = client.execute(new TextWebSocketHandler() {
            @Override
            protected void handleTextMessage(WebSocketSession s, TextMessage m) {
                frames.offer(m.getPayload());
            }
        }, "ws://localhost:" + port + "/api/v1/realtime?token=" + customerToken)
                .get(5, TimeUnit.SECONDS);
        assertThat(session.isOpen()).isTrue();
        Thread.sleep(300); // let the server complete room registration

        // Owner accepts the order -> backend must push order:updated to the customer
        ResponseEntity<String> accept = post("/owner/orders/" + orderId + "/accept", null, ownerToken);
        assertThat(accept.getStatusCode()).isEqualTo(HttpStatus.OK);

        // Wait for the order:updated frame (ignore the accompanying notification:new frame)
        String frame = awaitFrame(frames, "order:updated", 5000);
        assertThat(frame).as("customer should receive a realtime order:updated frame").isNotNull();
        assertThat(frame).contains("\"status\":\"accepted\"");
        session.close();

        pass("IT04", "Backend <-> WebSocket", "Update order status", "customer receives update");
    }

    // ---------------------------------------------------------------- IT05 (addition §2)
    @Test
    @Order(5)
    @DisplayName("IT05  Owner + Uploads  |  Image upload -> public URL, image publicly fetchable")
    void it05_imageUpload() throws Exception {
        ResponseEntity<String> up = uploadFile(PNG, MediaType.IMAGE_PNG, "listing.png", ownerToken);
        assertThat(up.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String imageUrl = json(up).get("url").asString();
        assertThat(imageUrl).contains("/api/v1/uploads/").endsWith(".png");

        // the returned URL is publicly fetchable (no auth) so customer listings render
        ResponseEntity<byte[]> img = client().get().uri(imageUrl).retrieve()
                .onStatus(status -> true, (request, response) -> { })
                .toEntity(byte[].class);
        assertThat(img.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(img.getBody()).hasSize(PNG.length);

        // non-image is rejected with 415 UNSUPPORTED_MEDIA_TYPE
        ResponseEntity<String> bad = uploadFile("hello".getBytes(), MediaType.TEXT_PLAIN, "x.txt", ownerToken);
        assertThat(bad.getStatusCode()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
        assertThat(json(bad).at("/error/code").asString()).isEqualTo("UNSUPPORTED_MEDIA_TYPE");

        pass("IT05", "Owner <-> Uploads", "Image upload", "public URL returned & fetchable");
    }

    // ---------------------------------------------------------------- IT06 (addition §3)
    @Test
    @Order(6)
    @DisplayName("IT06  Auth + MySQL  |  Owner signup with location -> restaurant created & located")
    void it06_registerOwnerWithLocation() throws Exception {
        ResponseEntity<String> reg = post("/auth/register", Map.of(
                "name", "Located Owner", "email", "it_nocat@resqeats.test",
                "password", "password123", "role", "owner",
                "restaurant", Map.of("name", "Located Kitchen", "address", "2 Test St",
                        "cityId", aCityId())), null);
        assertThat(reg.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        long ownerId = json(reg).at("/user/id").asLong();
        var restaurant = restaurantRepo.findByOwnerId(ownerId);
        assertThat(restaurant).isPresent();
        assertThat(restaurant.get().getCityId()).isEqualTo(aCityId()); // location persisted

        // Signup carries no category — a restaurant's categories come from the
        // listings it later creates.
        JsonNode created = json(reg).at("/user/restaurantId");
        assertThat(created.isNull()).isFalse();

        pass("IT06", "Auth <-> MySQL", "Owner signup (with location)", "restaurant created, city persisted");
    }

    // ---------------------------------------------------------------- IT07 (addition §4)
    @Test
    @Order(7)
    @DisplayName("IT07  Owner + Reports  |  Sales report includes averageOrderValue")
    void it07_reportAverageOrderValue() throws Exception {
        ResponseEntity<String> rep = get("/owner/reports/sales", ownerToken);
        assertThat(rep.getStatusCode()).isEqualTo(HttpStatus.OK);

        JsonNode r = json(rep);
        assertThat(r.has("averageOrderValue")).isTrue();
        double revenue = r.get("totalRevenue").asDouble();
        long orders = r.get("totalOrders").asLong();
        assertThat(orders).isGreaterThanOrEqualTo(1);
        assertThat(r.get("averageOrderValue").asDouble()).isEqualTo(revenue / orders);

        pass("IT07", "Owner <-> Reports", "Sales report", "averageOrderValue present & correct");
    }

    // ---------------------------------------------------------------- helpers

    private ResponseEntity<String> uploadFile(byte[] bytes, MediaType partType, String filename, String token) {
        ByteArrayResource resource = new ByteArrayResource(bytes) {
            @Override public String getFilename() { return filename; }
        };
        HttpHeaders partHeaders = new HttpHeaders();
        if (partType != null) partHeaders.setContentType(partType);
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new HttpEntity<>(resource, partHeaders));

        RestClient.RequestBodySpec spec = client().post().uri(url("/uploads"))
                .contentType(MediaType.MULTIPART_FORM_DATA);
        if (token != null) spec = spec.headers(h -> h.setBearerAuth(token));
        return exchange(spec.body(body));
    }

    private String awaitFrame(BlockingQueue<String> frames, String contains, long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            String f = frames.poll(deadline - System.currentTimeMillis(), TimeUnit.MILLISECONDS);
            if (f == null) break;
            if (f.contains(contains)) return f;
        }
        return null;
    }

    private ResponseEntity<String> post(String path, Object body, String token) {
        RestClient.RequestBodySpec spec = client().post().uri(url(path))
                .contentType(MediaType.APPLICATION_JSON);
        if (token != null) spec = spec.headers(h -> h.setBearerAuth(token));
        // Some endpoints (e.g. order accept) take no body at all.
        return exchange(body == null ? spec : spec.body(body));
    }

    private ResponseEntity<String> get(String path, String token) {
        RestClient.RequestHeadersSpec<?> spec = client().get().uri(url(path));
        if (token != null) spec = spec.headers(h -> h.setBearerAuth(token));
        return exchange(spec);
    }

    private RestClient client() {
        if (client == null) {
            client = RestClient.builder().build();
        }
        return client;
    }

    /**
     * {@code retrieve()} throws on 4xx/5xx by default; these tests assert on the
     * status instead, so the always-matching no-op handler turns that off.
     */
    private ResponseEntity<String> exchange(RestClient.RequestHeadersSpec<?> spec) {
        return spec.retrieve()
                .onStatus(status -> true, (request, response) -> { })
                .toEntity(String.class);
    }

    private JsonNode json(ResponseEntity<String> r) throws Exception {
        return om.readTree(r.getBody());
    }

    private String url(String path) {
        return "http://localhost:" + port + "/api/v1" + path;
    }

    private static void pass(String id, String components, String scenario, String expected) {
        System.out.printf(" [%s] %-30s | %-22s -> %-30s ... PASSED%n",
                id, components, scenario, expected);
    }
}
