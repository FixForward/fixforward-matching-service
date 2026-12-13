package com.fixforward.matching.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.nio.charset.StandardCharsets;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import com.fixforward.matching.client.ProviderMatchingSnapshot;
import com.fixforward.matching.client.ProviderMatchingSnapshotClient;
import com.fixforward.matching.client.ProviderSnapshotException;
import com.fixforward.matching.client.RepairRequestMatchingSnapshot;
import com.fixforward.matching.client.RepairRequestMatchingSnapshotClient;
import com.fixforward.matching.event.RepairRequestReadyForMatchingEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Real PostgreSQL + RabbitMQ integration test for the R3.13 no-provider path.
 * Upstream HTTP clients are mocked deliberately: this isolates the message-to-result
 * workflow while the separate OAuth2/live-upstream dependency remains tracked in issue #12.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers(disabledWithoutDocker = true)
class NoEligibleProviderEndToEndIntegrationTest {

    private static final String EXCHANGE = "fixforward.events";
    private static final String ROUTING_KEY = "repair-request.ready-for-matching.v1";
    private static final String DLQ = "matching.repair-request-ready.dlq";
    private static final String JWT_SECRET_BASE64 =
            "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    private static final byte[] JWT_SECRET =
            Base64.getDecoder().decode(JWT_SECRET_BASE64);

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    static final RabbitMQContainer RABBITMQ =
            new RabbitMQContainer("rabbitmq:4-management");

    @DynamicPropertySource
    static void runtimeProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.rabbitmq.host", RABBITMQ::getHost);
        registry.add("spring.rabbitmq.port", RABBITMQ::getAmqpPort);
        registry.add("spring.rabbitmq.username", RABBITMQ::getAdminUsername);
        registry.add("spring.rabbitmq.password", RABBITMQ::getAdminPassword);
        registry.add("JWT_SECRET", () -> JWT_SECRET_BASE64);
        registry.add("OAUTH2_TOKEN_URI", () -> "http://127.0.0.1:19999/oauth2/token");
        registry.add("MATCHING_OAUTH2_CLIENT_ID", () -> "integration-test-client");
        registry.add("MATCHING_OAUTH2_CLIENT_SECRET", () -> "integration-test-secret");
        registry.add("REPAIR_REQUEST_SERVICE_URL", () -> "http://127.0.0.1:19998");
        registry.add("PROVIDER_SERVICE_URL", () -> "http://127.0.0.1:19997");
    }

    @MockitoBean
    RepairRequestMatchingSnapshotClient repairRequestSnapshotClient;

    @MockitoBean
    ProviderMatchingSnapshotClient providerSnapshotClient;

    @Autowired
    RabbitTemplate rabbitTemplate;

    @Autowired
    JdbcTemplate jdbcTemplate;

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @LocalServerPort
    int port;

    @BeforeEach
    void clearDatabase() {
        jdbcTemplate.execute("TRUNCATE TABLE matching_event_inbox, matching_results");
    }

    @Test
    void readinessEventWithNoEligibleProvidersPersistsOutcomeAndEnforcesCustomerOwnership()
            throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        UUID assessmentId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID categoryId = UUID.randomUUID();

        RepairRequestMatchingSnapshot snapshot = new RepairRequestMatchingSnapshot(
                requestId,
                customerId,
                "READY_FOR_MATCHING",
                assessmentId,
                UUID.randomUUID(),
                categoryId,
                "PLUMBING",
                List.of("pump repair"),
                new RepairRequestMatchingSnapshot.ServiceLocation(
                        "Hyderabad", "Telangana", "500001", "IN"),
                Instant.parse("2030-01-01T10:00:00Z"), Instant.parse("2030-01-01T12:00:00Z"),
                2);

        when(repairRequestSnapshotClient.getSnapshot(requestId)).thenReturn(snapshot);
        ProviderMatchingSnapshot unverifiedProvider = new ProviderMatchingSnapshot(
                UUID.randomUUID(), "Unverified Provider", true, "PENDING", List.of(categoryId),
                List.of(new ProviderMatchingSnapshot.ServiceArea(
                        "Hyderabad", "Telangana", "500001", true)),
                List.of(new ProviderMatchingSnapshot.Technician(
                        UUID.randomUUID(), true,
                        List.of(new ProviderMatchingSnapshot.Skill("pump repair", "EXPERT", 8)),
                        true, Instant.parse("2030-01-01T10:00:00Z"),
                        Instant.parse("2030-01-01T12:00:00Z"), "Asia/Kolkata")), null);
        ProviderMatchingSnapshot unsupportedCategoryProvider = new ProviderMatchingSnapshot(
                UUID.randomUUID(), "Wrong Category Provider", true, "VERIFIED",
                List.of(UUID.randomUUID()),
                List.of(new ProviderMatchingSnapshot.ServiceArea(
                        "Hyderabad", "Telangana", "500001", true)),
                List.of(new ProviderMatchingSnapshot.Technician(
                        UUID.randomUUID(), true,
                        List.of(new ProviderMatchingSnapshot.Skill("pump repair", "EXPERT", 8)),
                        true, Instant.parse("2030-01-01T10:00:00Z"),
                        Instant.parse("2030-01-01T12:00:00Z"), "Asia/Kolkata")), null);
        ProviderMatchingSnapshot missingSkillProvider = new ProviderMatchingSnapshot(
                UUID.randomUUID(), "Missing Skill Provider", true, "VERIFIED", List.of(categoryId),
                List.of(new ProviderMatchingSnapshot.ServiceArea(
                        "Hyderabad", "Telangana", "500001", true)),
                List.of(new ProviderMatchingSnapshot.Technician(
                        UUID.randomUUID(), true,
                        List.of(new ProviderMatchingSnapshot.Skill("motor repair", "EXPERT", 8)),
                        true, Instant.parse("2030-01-01T10:00:00Z"),
                        Instant.parse("2030-01-01T12:00:00Z"), "Asia/Kolkata")), null);

        when(providerSnapshotClient.getCandidates(
                eq(categoryId), eq("Hyderabad"), eq("Telangana"), eq("500001"), any(), any()))
                .thenThrow(new ProviderSnapshotException(
                        org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "simulated temporary provider outage"))
                .thenThrow(new ProviderSnapshotException(
                        org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "simulated temporary provider outage"))
                .thenReturn(List.of(unverifiedProvider, unsupportedCategoryProvider, missingSkillProvider));

        RepairRequestReadyForMatchingEvent event = new RepairRequestReadyForMatchingEvent(
                eventId,
                RepairRequestReadyForMatchingEvent.EVENT_TYPE,
                RepairRequestReadyForMatchingEvent.SCHEMA_VERSION,
                Instant.now(),
                requestId,
                assessmentId);

        rabbitTemplate.convertAndSend(EXCHANGE, ROUTING_KEY, event);

        Map<String, Object> persisted = awaitResult(requestId);
        assertEquals("NO_ELIGIBLE_PROVIDERS", persisted.get("outcome"));
        String resultJson = (String) persisted.get("result_json");
        assertTrue(resultJson.replaceAll("\\s+", "").contains("\"candidates\":[]"),
                "No-provider result must contain an empty candidate list");
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM matching_event_inbox WHERE event_id = ?",
                Integer.class, eventId));

        verify(repairRequestSnapshotClient, timeout(10_000).times(3)).getSnapshot(requestId);
        verify(providerSnapshotClient, timeout(10_000).times(3)).getCandidates(
                eq(categoryId), eq("Hyderabad"), eq("Telangana"), eq("500001"), any(), any());

        HttpResponse<String> ownerResponse = getMatchingResult(requestId, customerId);
        assertEquals(200, ownerResponse.statusCode());
        assertNotNull(ownerResponse.body());
        assertTrue(ownerResponse.body().contains("NO_ELIGIBLE_PROVIDERS"));

        UUID differentCustomer = UUID.randomUUID();
        HttpResponse<String> otherResponse = getMatchingResult(requestId, differentCustomer);
        assertEquals(404, otherResponse.statusCode());

        HttpRequest invalidTokenRequest = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port
                        + "/api/v1/matching/repair-requests/" + requestId))
                .header("Authorization", "Bearer invalid.token.value")
                .GET()
                .build();
        HttpResponse<String> invalidTokenResponse = httpClient.send(
                invalidTokenRequest, HttpResponse.BodyHandlers.ofString());
        assertEquals(401, invalidTokenResponse.statusCode());

        // A sequential duplicate delivery must be acknowledged without re-running upstream calls.
        rabbitTemplate.convertAndSend(EXCHANGE, ROUTING_KEY, event);
        Thread.sleep(1_000);
        verify(repairRequestSnapshotClient, times(3)).getSnapshot(requestId);
        verify(providerSnapshotClient, times(3)).getCandidates(
                eq(categoryId), eq("Hyderabad"), eq("Telangana"), eq("500001"), any(), any());
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM matching_event_inbox WHERE event_id = ?",
                Integer.class, eventId));
    }

    @Test
    void readinessEventWithEligibleProviderPersistsMatchedOutcomeAndDeduplicates() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        UUID assessmentId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID categoryId = UUID.randomUUID();
        UUID providerId = UUID.randomUUID();
        UUID technicianId = UUID.randomUUID();

        RepairRequestMatchingSnapshot snapshot = new RepairRequestMatchingSnapshot(
                requestId,
                customerId,
                "READY_FOR_MATCHING",
                assessmentId,
                UUID.randomUUID(),
                categoryId,
                "PLUMBING",
                List.of("pump repair"),
                new RepairRequestMatchingSnapshot.ServiceLocation(
                        "Hyderabad", "Telangana", "500001", "IN"),
                Instant.parse("2030-01-01T10:00:00Z"), Instant.parse("2030-01-01T12:00:00Z"),
                2);
        ProviderMatchingSnapshot eligibleProvider = new ProviderMatchingSnapshot(
                providerId,
                "Verified Repair Partner",
                true,
                "VERIFIED",
                List.of(categoryId),
                List.of(new ProviderMatchingSnapshot.ServiceArea(
                        "Hyderabad", "Telangana", "500001", true)),
                List.of(new ProviderMatchingSnapshot.Technician(
                        technicianId,
                        true,
                        List.of(new ProviderMatchingSnapshot.Skill("pump repair", "EXPERT", 8)),
                        true,
                        Instant.parse("2030-01-01T10:00:00Z"),
                        Instant.parse("2030-01-01T12:00:00Z"),
                        "Asia/Kolkata")),
                null);

        when(repairRequestSnapshotClient.getSnapshot(requestId)).thenReturn(snapshot);
        when(providerSnapshotClient.getCandidates(
                eq(categoryId), eq("Hyderabad"), eq("Telangana"), eq("500001"), any(), any()))
                .thenReturn(List.of(eligibleProvider));

        RepairRequestReadyForMatchingEvent event = new RepairRequestReadyForMatchingEvent(
                eventId,
                RepairRequestReadyForMatchingEvent.EVENT_TYPE,
                RepairRequestReadyForMatchingEvent.SCHEMA_VERSION,
                Instant.now(),
                requestId,
                assessmentId);

        rabbitTemplate.convertAndSend(EXCHANGE, ROUTING_KEY, event);

        Map<String, Object> persisted = awaitResult(requestId);
        assertEquals("MATCHED", persisted.get("outcome"));
        String resultJson = (String) persisted.get("result_json");
        assertTrue(resultJson.contains(providerId.toString()));
        assertTrue(resultJson.contains(technicianId.toString()));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM matching_event_inbox WHERE event_id = ?",
                Integer.class, eventId));

        HttpResponse<String> ownerResponse = getMatchingResult(requestId, customerId);
        assertEquals(200, ownerResponse.statusCode());
        assertTrue(ownerResponse.body().contains("MATCHED"));

        rabbitTemplate.convertAndSend(EXCHANGE, ROUTING_KEY, event);
        Thread.sleep(1_000);
        verify(repairRequestSnapshotClient, times(1)).getSnapshot(requestId);
        verify(providerSnapshotClient, times(1)).getCandidates(
                eq(categoryId), eq("Hyderabad"), eq("Telangana"), eq("500001"), any(), any());
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM matching_event_inbox WHERE event_id = ?",
                Integer.class, eventId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM matching_results WHERE repair_request_id = ?",
                Integer.class, requestId));
    }

    @Test
    void unsupportedEventVersionIsRoutedToDeadLetterQueue() throws Exception {
        RepairRequestReadyForMatchingEvent invalid = new RepairRequestReadyForMatchingEvent(
                UUID.randomUUID(),
                RepairRequestReadyForMatchingEvent.EVENT_TYPE,
                99,
                Instant.now(),
                UUID.randomUUID(),
                UUID.randomUUID());

        rabbitTemplate.convertAndSend(EXCHANGE, ROUTING_KEY, invalid);

        org.springframework.amqp.core.Message deadLetter =
                rabbitTemplate.receive(DLQ, 10_000L);
        assertNotNull(deadLetter, "Unsupported event versions must be dead-lettered");
        verifyNoInteractions(repairRequestSnapshotClient, providerSnapshotClient);
    }

    private Map<String, Object> awaitResult(UUID requestId) throws InterruptedException {
        long deadline = System.nanoTime() + 20_000_000_000L;
        while (System.nanoTime() < deadline) {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "SELECT outcome, result_json::text AS result_json "
                            + "FROM matching_results WHERE repair_request_id = ?", requestId);
            if (!rows.isEmpty()) {
                return rows.get(0);
            }
            Thread.sleep(200);
        }
        throw new AssertionError("Matching result was not persisted within 20 seconds");
    }

    private HttpResponse<String> getMatchingResult(UUID requestId, UUID customerId) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port
                        + "/api/v1/matching/repair-requests/" + requestId))
                .header("Authorization", "Bearer " + customerToken(customerId))
                .GET()
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private String customerToken(UUID customerId) throws Exception {
        long now = Instant.now().getEpochSecond();
        String header = base64Url("{\"alg\":\"HS256\",\"typ\":\"JWT\"}");
        String payload = base64Url("{"
                + "\"sub\":\"integration-customer\","
                + "\"userId\":\"" + customerId + "\","
                + "\"roles\":[\"ROLE_CUSTOMER\"],"
                + "\"iat\":" + now + ","
                + "\"exp\":" + (now + 300)
                + "}");
        String signingInput = header + "." + payload;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(JWT_SECRET, "HmacSHA256"));
        String signature = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(mac.doFinal(signingInput.getBytes(StandardCharsets.US_ASCII)));
        return signingInput + "." + signature;
    }

    private String base64Url(String value) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
