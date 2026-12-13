package com.fixforward.matching.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class HttpRepairRequestMatchingSnapshotClientTest {

    private MockRestServiceServer server;
    private HttpRepairRequestMatchingSnapshotClient client;
    private UUID repairRequestId;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://repair-request.test");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new HttpRepairRequestMatchingSnapshotClient(builder.build());
        repairRequestId = UUID.fromString("10000000-0000-0000-0000-000000000001");
    }

    @AfterEach
    void verifyRequests() {
        server.verify();
    }

    @Test
    void retrievesAndValidatesAuthoritativeSnapshot() {
        server.expect(requestTo("http://repair-request.test/internal/v1/repair-requests/"
                        + repairRequestId + "/matching-snapshot"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {
                          "repairRequestId":"%s",
                          "customerId":"60000000-0000-0000-0000-000000000006",
                          "status":"READY_FOR_MATCHING",
                          "assessmentId":"20000000-0000-0000-0000-000000000002",
                          "productId":"30000000-0000-0000-0000-000000000003",
                          "productCategoryId":"40000000-0000-0000-0000-000000000004",
                          "faultCategory":"PLUMBING",
                          "requiredSkills":["pump repair","electrical"],
                          "serviceLocation":{"city":"Hyderabad","state":"Telangana","postalCode":"500001","country":"IN"},
                          "requestedAppointmentStart":"2030-01-01T10:00:00Z",
                          "requestedAppointmentEnd":"2030-01-01T12:00:00Z",
                          "snapshotVersion":2
                        }
                        """.formatted(repairRequestId), org.springframework.http.MediaType.APPLICATION_JSON));

        var snapshot = client.getSnapshot(repairRequestId);

        assertEquals(repairRequestId, snapshot.repairRequestId());
        assertEquals("READY_FOR_MATCHING", snapshot.status());
        assertEquals(2, snapshot.requiredSkills().size());
        assertEquals("PLUMBING", snapshot.faultCategory());
    }

    @Test
    void mapsNotReadyConflictWithoutRetrying() {
        server.expect(requestTo("http://repair-request.test/internal/v1/repair-requests/"
                        + repairRequestId + "/matching-snapshot"))
                .andRespond(withStatus(HttpStatus.CONFLICT));

        var exception = assertThrows(RepairRequestSnapshotException.class,
                () -> client.getSnapshot(repairRequestId));

        assertEquals(409, exception.getStatusCode().value());
        assertEquals(false, exception.isRetryable());
    }

    @Test
    void treatsUpstreamServerFailureAsRetryable() {
        server.expect(requestTo("http://repair-request.test/internal/v1/repair-requests/"
                        + repairRequestId + "/matching-snapshot"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        var exception = assertThrows(RepairRequestSnapshotException.class,
                () -> client.getSnapshot(repairRequestId));

        assertEquals(503, exception.getStatusCode().value());
        assertEquals(true, exception.isRetryable());
    }

    @Test
    void rejectsSnapshotForDifferentRepairRequest() {
        UUID otherId = UUID.fromString("10000000-0000-0000-0000-000000000099");
        server.expect(requestTo("http://repair-request.test/internal/v1/repair-requests/"
                        + repairRequestId + "/matching-snapshot"))
                .andRespond(withSuccess("""
                        {
                          "repairRequestId":"%s",
                          "customerId":"60000000-0000-0000-0000-000000000006",
                          "status":"READY_FOR_MATCHING",
                          "assessmentId":"20000000-0000-0000-0000-000000000002",
                          "productId":"30000000-0000-0000-0000-000000000003",
                          "productCategoryId":"40000000-0000-0000-0000-000000000004",
                          "faultCategory":"PLUMBING",
                          "requiredSkills":["pump repair"],
                          "serviceLocation":{"city":"Hyderabad","state":"Telangana","country":"IN"},
                          "requestedAppointmentStart":"2030-01-01T10:00:00Z",
                          "requestedAppointmentEnd":"2030-01-01T12:00:00Z",
                          "snapshotVersion":2
                        }
                        """.formatted(otherId), org.springframework.http.MediaType.APPLICATION_JSON));

        var exception = assertThrows(RepairRequestSnapshotException.class,
                () -> client.getSnapshot(repairRequestId));

        assertEquals(502, exception.getStatusCode().value());
    }
}
