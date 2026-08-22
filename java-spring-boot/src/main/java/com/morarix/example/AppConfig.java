package com.morarix.example;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import redis.clients.jedis.Jedis;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

import javax.sql.DataSource;
import java.net.URI;

/**
 * Builds the three live clients (Postgres, Redis, S3/LocalStack) this
 * service depends on, reading every value directly via
 * {@link System#getProperty} — populated into system properties by
 * {@link MorarixEnv} from {@code .env.morarix} — instead of Spring's
 * {@code @Value}/{@code application.properties} binding. This keeps the
 * data flow from {@code morarix up} to a live client as directly
 * comparable to {@code env.go}'s {@code os.Getenv} calls (go-postgres) or
 * {@code db.js}'s {@code process.env} reads (node-postgres) as Spring
 * allows.
 *
 * <p>Per {@code morarix.graph.json}, this graph declares discrete
 * host/port/database/user/password (Postgres) and host/port (Redis, S3) —
 * no {@code MORARIX_*_CONNECTION_STRING} is used here, unlike
 * go-postgres's single-dependency graph. The Postgres JDBC URL and the
 * Redis/S3 clients are built up from those discrete pieces instead.
 */
@Configuration
public class AppConfig {

    private static String require(String key) {
        String value = System.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(
                    key + " is not set — run `morarix up` first (see README.md)");
        }
        return value;
    }

    // Exposed as its own bean — not just wrapped straight into a
    // JdbcTemplate — so Spring Boot's DataSourceAutoConfiguration (which
    // only backs off once a DataSource bean already exists in the
    // context) doesn't also try to build its own from unset
    // spring.datasource.* properties and fail at startup.
    @Bean
    public DataSource dataSource() {
        String host = require("MORARIX_DB_HOST");
        String port = require("MORARIX_DB_PORT");
        String database = require("MORARIX_DB_DATABASE");
        String user = require("MORARIX_DB_USER");
        String password = require("MORARIX_DB_PASSWORD");

        String url = "jdbc:postgresql://" + host + ":" + port + "/" + database;

        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setDriverClassName("org.postgresql.Driver");
        dataSource.setUrl(url);
        dataSource.setUsername(user);
        dataSource.setPassword(password);
        return dataSource;
    }

    @Bean
    public JdbcTemplate jdbcTemplate(DataSource dataSource) {
        return new JdbcTemplate(dataSource);
    }

    @Bean
    public Jedis jedis() {
        String host = require("MORARIX_CACHE_HOST");
        int port = Integer.parseInt(require("MORARIX_CACHE_PORT"));

        // A single, synchronous Jedis connection — deliberately minimal
        // (no JedisPool) per this example's scope. A real service handling
        // concurrent requests would want a pool for thread-safety; this
        // example keeps the client as simple as possible to stay directly
        // comparable to a bare redis client call in another language.
        Jedis client = new Jedis(host, port);

        // Redis may or may not have a password set — morarix's cache
        // dependency here doesn't guarantee one either way, so only auth
        // if MORARIX_CACHE_PASSWORD is actually present and non-empty.
        String password = System.getProperty("MORARIX_CACHE_PASSWORD");
        if (password != null && !password.isEmpty()) {
            client.auth(password);
        }
        return client;
    }

    @Bean
    public S3Client s3Client() {
        String host = require("MORARIX_ASSETS_HOST");
        String port = require("MORARIX_ASSETS_PORT");

        return S3Client.builder()
                .endpointOverride(URI.create("http://" + host + ":" + port))
                .region(Region.US_EAST_1)
                // LocalStack's conventional dummy static credentials — not
                // real AWS credentials, and none are required for a local
                // LocalStack container.
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create("test", "test")))
                // Required for LocalStack's S3 addressing (bucket-in-path,
                // not bucket-as-subdomain).
                .forcePathStyle(true)
                .build();
    }
}
