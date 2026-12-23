package org.timetracker.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.timetracker.db.MigrationRunner;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;

@Configuration
public class DataSourceConfig {

    private static final Logger log = LoggerFactory.getLogger(DataSourceConfig.class);

    @Bean(destroyMethod = "close")
    public HikariDataSource dataSource(AppProperties props) {
        Path dir = Path.of(props.getDataDir()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot create data directory " + dir, e);
        }
        Path dbFile = dir.resolve(props.getDbFile());
        log.info("Using SQLite database {}", dbFile);

        HikariConfig cfg = new HikariConfig();
        // pragmas are applied by sqlite-jdbc on every new connection
        cfg.setJdbcUrl("jdbc:sqlite:" + dbFile + "?foreign_keys=true&journal_mode=WAL&busy_timeout=10000&synchronous=NORMAL");
        cfg.setDriverClassName("org.sqlite.JDBC");
        // SQLite has a single writer anyway. A few connections allow parallel reads in WAL mode.
        cfg.setMaximumPoolSize(4);
        cfg.setMinimumIdle(1);
        cfg.setPoolName("sqlite");
        return new HikariDataSource(cfg);
    }

    @Bean(initMethod = "migrate")
    public MigrationRunner migrationRunner(DataSource dataSource, Clock clock) {
        return new MigrationRunner(dataSource, clock);
    }

    @Bean
    public Clock clock(AppProperties props) {
        return Clock.system(props.zoneId());
    }
}
