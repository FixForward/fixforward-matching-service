package com.fixforward.matching.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class HttpProviderMatchingSnapshotClientTest {

    private static final UUID CATEGORY_ID =
            UUID.fromString("40000000-0000-0000-0000-000000000004");
    private static final Instant REQUESTED_START = Instant.parse("2030-01-01T10:00:00Z");
    private static final Instant REQUESTED_END = Instant.parse("2030-01-01T12:00:00Z");

    private MockRestServiceServer server;
    private HttpProviderMatchingSnapshotClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new HttpProviderMatchingSnapshotClient(builder.build(), "http://provider.test");
    }

    @AfterEach
    void verifyRequests() {
        server.verify();
    }

    @Test
    void requestsProviderContractAndDeserializesCompleteMatchingProjection() {
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(
                        "http://provider.test/internal/v1/matching/providers?")))
                .andExpect(method(HttpMethod.GET))
                .andExpect(queryParam("productCategoryId", CATEGORY_ID.toString()))
                .andExpect(queryParam("city", "Hyderabad"))
                .andExpect(queryParam("state", "Telangana"))
                .andExpect(queryParam("postalCode", "500001"))
                .andExpect(queryParam("requestedAppointmentStart", REQUESTED_START.toString()))
                .andExpect(queryParam("requestedAppointmentEnd", REQUESTED_END.toString()))
                .andRespond(withSuccess("""
                        [
                          {
                            "providerId":"50000000-0000-0000-0000-000000000005",
                            "providerName":"Verified Repair Partner",
                            "active":true,
                            "verificationStatus":"VERIFIED",
                            "supportedProductCategoryIds":["40000000-0000-0000-0000-000000000004"],
                            "serviceAreas":[
                              {"city":"Hyderabad","state":"Telangana","postalCode":"500001","active":true}
                            ],
                            "technicians":[
                              {
                                "technicianId":"60000000-0000-0000-0000-000000000006",
                                "active":true,
                                "skills":[
                                  {"name":"pump repair","expertiseLevel":"ADVANCED","yearsExperience":6}
                                ],
                                "available":true,
                                "requestedAppointmentStart":"2030-01-01T10:00:00Z",
                                "requestedAppointmentEnd":"2030-01-01T12:00:00Z",
                                "timezone":"Asia/Kolkata"
                              }
                            ],
                            "feedback":null
                          }
                        ]
                        """, MediaType.APPLICATION_JSON));

        List<ProviderMatchingSnapshot> providers =
                client.getCandidates(CATEGORY_ID, "Hyderabad", "Telangana", "500001",
                        REQUESTED_START, REQUESTED_END);

        assertEquals(1, providers.size());
        ProviderMatchingSnapshot provider = providers.getFirst();
        assertEquals("Verified Repair Partner", provider.providerName());
        assertEquals("VERIFIED", provider.verificationStatus());
        assertEquals(List.of(CATEGORY_ID), provider.supportedProductCategoryIds());
        assertEquals("Hyderabad", provider.serviceAreas().getFirst().city());
        assertEquals("pump repair", provider.technicians().getFirst().skills().getFirst().name());
        assertEquals("ADVANCED", provider.technicians().getFirst().skills().getFirst().expertiseLevel());
        assertEquals(REQUESTED_START, provider.technicians().getFirst().requestedAppointmentStart());
        assertEquals(REQUESTED_END, provider.technicians().getFirst().requestedAppointmentEnd());
        assertEquals("Asia/Kolkata", provider.technicians().getFirst().timezone());
        assertNull(provider.feedback());
    }

    @Test
    void omitsPostalCodeWhenNoPostalCodeWasProvided() {
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(
                        "http://provider.test/internal/v1/matching/providers?")))
                .andExpect(method(HttpMethod.GET))
                .andExpect(queryParam("productCategoryId", CATEGORY_ID.toString()))
                .andExpect(queryParam("city", "Hyderabad"))
                .andExpect(queryParam("state", "Telangana"))
                .andExpect(queryParam("requestedAppointmentStart", REQUESTED_START.toString()))
                .andExpect(queryParam("requestedAppointmentEnd", REQUESTED_END.toString()))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertEquals(List.of(), client.getCandidates(
                CATEGORY_ID, "Hyderabad", "Telangana", null, REQUESTED_START, REQUESTED_END));
    }

    @Test
    void classifiesProviderAuthorizationFailureAsNonRetryable() {
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(
                        "http://provider.test/internal/v1/matching/providers?")))
                .andRespond(withStatus(HttpStatus.FORBIDDEN));

        ProviderSnapshotException exception = assertThrows(ProviderSnapshotException.class,
                () -> client.getCandidates(CATEGORY_ID, "Hyderabad", "Telangana", null,
                        REQUESTED_START, REQUESTED_END));

        assertEquals(403, exception.getStatusCode().value());
        assertEquals(false, exception.isRetryable());
    }

    @Test
    void classifiesProviderServerFailureAsRetryable() {
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(
                        "http://provider.test/internal/v1/matching/providers?")))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        ProviderSnapshotException exception = assertThrows(ProviderSnapshotException.class,
                () -> client.getCandidates(CATEGORY_ID, "Hyderabad", "Telangana", null,
                        REQUESTED_START, REQUESTED_END));

        assertEquals(503, exception.getStatusCode().value());
        assertEquals(true, exception.isRetryable());
    }
}
