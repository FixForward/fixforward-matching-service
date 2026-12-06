package com.fixforward.matching.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Exercises PostgreSQL conflict statements against a real database.
 * Connections and statements are prepared before worker threads start so
 * connection setup cannot strand one worker behind the concurrency barrier.
 */
@Testcontainers(disabledWithoutDocker = true)
class MatchingPostgresConcurrencyTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine");

    private static final String INSERT_INBOX = """
            INSERT INTO matching_event_inbox
                (event_id, event_type, schema_version, occurred_at, repair_request_id,
                 assessment_id, processing_status, snapshot_json, received_at, validated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?, ?)
            ON CONFLICT (event_id) DO NOTHING
            """;

    private static final String UPSERT_RESULT = """
            INSERT INTO matching_results
                (id, repair_request_id, customer_id, assessment_id, outcome, ranking_version, result_json, evaluated_at)
            VALUES (?, ?, ?, ?, ?, ?, CAST(? AS jsonb), CURRENT_TIMESTAMP)
            ON CONFLICT (repair_request_id) DO UPDATE SET
                customer_id = EXCLUDED.customer_id,
                assessment_id = EXCLUDED.assessment_id,
                outcome = EXCLUDED.outcome,
                ranking_version = EXCLUDED.ranking_version,
                result_json = EXCLUDED.result_json,
                evaluated_at = CURRENT_TIMESTAMP
            """;

    @BeforeAll
    static void migrateSchema() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();
    }

    @BeforeEach
    void clearTables() throws Exception {
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("TRUNCATE TABLE matching_event_inbox, matching_results");
        }
    }

    @Test
    void concurrentDuplicateInboxInsertCreatesExactlyOneMarker() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        UUID assessmentId = UUID.randomUUID();
        Instant now = Instant.now();

        try (Connection firstConnection = connection();
             Connection secondConnection = connection();
             PreparedStatement firstStatement = firstConnection.prepareStatement(INSERT_INBOX);
             PreparedStatement secondStatement = secondConnection.prepareStatement(INSERT_INBOX)) {
            firstConnection.setAutoCommit(false);
            secondConnection.setAutoCommit(false);
            bindInbox(firstStatement, eventId, requestId, assessmentId, now);
            bindInbox(secondStatement, eventId, requestId, assessmentId, now);

            List<Integer> outcomes = executeTogether(firstConnection, firstStatement,
                    secondConnection, secondStatement);

            assertEquals(1, outcomes.stream().mapToInt(Integer::intValue).sum(),
                    "Only one delivery may insert the event marker");
            assertEquals(1, count("SELECT COUNT(*) FROM matching_event_inbox"));
        }
    }

    @Test
    void concurrentDistinctEventsUpsertOneResultForRepairRequest() throws Exception {
        UUID requestId = UUID.randomUUID();
        UUID firstAssessment = UUID.randomUUID();
        UUID secondAssessment = UUID.randomUUID();

        try (Connection firstConnection = connection();
             Connection secondConnection = connection();
             PreparedStatement firstStatement = firstConnection.prepareStatement(UPSERT_RESULT);
             PreparedStatement secondStatement = secondConnection.prepareStatement(UPSERT_RESULT)) {
            firstConnection.setAutoCommit(false);
            secondConnection.setAutoCommit(false);
            bindResult(firstStatement, requestId, firstAssessment, "MATCHED");
            bindResult(secondStatement, requestId, secondAssessment, "NO_ELIGIBLE_PROVIDERS");

            executeTogether(firstConnection, firstStatement, secondConnection, secondStatement);

            assertEquals(1, count("SELECT COUNT(*) FROM matching_results"));
            try (Connection connection = connection();
                 PreparedStatement statement = connection.prepareStatement(
                         "SELECT assessment_id, outcome FROM matching_results WHERE repair_request_id = ?")) {
                statement.setObject(1, requestId);
                try (ResultSet result = statement.executeQuery()) {
                    assertTrue(result.next());
                    UUID storedAssessment = result.getObject(1, UUID.class);
                    String storedOutcome = result.getString(2);
                    assertTrue(storedAssessment.equals(firstAssessment)
                                    || storedAssessment.equals(secondAssessment));
                    assertTrue(storedOutcome.equals("MATCHED")
                                    || storedOutcome.equals("NO_ELIGIBLE_PROVIDERS"));
                    assertTrue(!result.next(), "The unique repair-request row must not duplicate");
                }
            }
        }
    }

    private List<Integer> executeTogether(Connection firstConnection, PreparedStatement firstStatement,
                                          Connection secondConnection, PreparedStatement secondStatement)
            throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> first = executor.submit(() -> executeAfterStart(firstConnection, firstStatement, start));
            Future<Integer> second = executor.submit(() -> executeAfterStart(secondConnection, secondStatement, start));
            start.countDown();
            return List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS),
                    "PostgreSQL concurrency workers did not terminate");
        }
    }

    private int executeAfterStart(Connection connection, PreparedStatement statement,
                                  CountDownLatch start) throws Exception {
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrency start signal was not released");
        }
        try {
            int affected = statement.executeUpdate();
            connection.commit();
            return affected;
        } catch (Exception exception) {
            connection.rollback();
            throw exception;
        }
    }

    private void bindInbox(PreparedStatement statement, UUID eventId, UUID requestId,
                           UUID assessmentId, Instant now) throws Exception {
        statement.setObject(1, eventId);
        statement.setString(2, "RepairRequestReadyForMatching");
        statement.setInt(3, 1);
        statement.setObject(4, now.atOffset(ZoneOffset.UTC));
        statement.setObject(5, requestId);
        statement.setObject(6, assessmentId);
        statement.setString(7, "SNAPSHOT_VALIDATED");
        statement.setString(8, "{\"snapshot\":true}");
        statement.setObject(9, now.atOffset(ZoneOffset.UTC));
        statement.setObject(10, now.atOffset(ZoneOffset.UTC));
    }

    private void bindResult(PreparedStatement statement, UUID requestId,
                            UUID assessmentId, String outcome) throws Exception {
        statement.setObject(1, UUID.randomUUID());
        statement.setObject(2, requestId);
        statement.setObject(3, UUID.randomUUID());
        statement.setObject(4, assessmentId);
        statement.setString(5, outcome);
        statement.setInt(6, 1);
        statement.setString(7, "{\"outcome\":\"" + outcome + "\"}");
    }

    private int count(String sql) throws Exception {
        try (Connection connection = connection();
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {
            result.next();
            return result.getInt(1);
        }
    }

    private Connection connection() throws Exception {
        return DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }
}
