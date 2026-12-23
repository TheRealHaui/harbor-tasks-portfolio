package org.timetracker.support;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.TestPropertySource;
import org.timetracker.db.Db;

import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Base class for tests that need the Spring context and a real SQLite database.
 * All integration tests share one context (and one database file); tables are
 * emptied before every test, the bootstrap admin is kept.
 */
@SpringBootTest
@Import(IntegrationTest.ClockConfig.class)
@TestPropertySource(properties = {
        "app.data-dir=target/test-data",
        "app.db-file=test-${random.uuid}.db",
        "app.bootstrap.admin-password=admin-test-password",
        "app.demo-data=false",
        "app.security.bcrypt-strength=4",
        "app.analysis.preview-limit=50",
        "logging.level.org.timetracker=WARN"
})
public abstract class IntegrationTest {

    /** Tuesday. */
    public static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 15, 10, 0);

    @Autowired
    protected Db db;
    @Autowired
    protected MutableClock clock;
    @Autowired
    protected TestData data;

    @BeforeEach
    void cleanDatabase() {
        clock.set(NOW);
        db.update("DELETE FROM time_entry");
        db.update("DELETE FROM import_batch");
        db.update("DELETE FROM saved_query");
        db.update("DELETE FROM task");
        db.update("DELETE FROM project");
        db.update("DELETE FROM client");
        db.update("DELETE FROM user_role WHERE user_id IN (SELECT id FROM app_user WHERE username <> 'admin')");
        db.update("DELETE FROM app_user WHERE username <> 'admin'");
    }

    @TestConfiguration
    static class ClockConfig {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(NOW, ZoneId.of("Europe/Vienna"));
        }

        @Bean
        TestData testData() {
            return new TestData();
        }
    }
}
