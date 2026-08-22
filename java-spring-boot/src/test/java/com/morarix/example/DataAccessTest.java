package com.morarix.example;

// Demonstrates the point of Morarix: this test uses plain JUnit 5 and the
// same client-building code the app itself uses (AppConfig's @Bean
// methods, called directly — they're just ordinary methods, no Spring
// container required here). It knows nothing about Docker or containers,
// only the connection info morarix up already wrote to .env.morarix.
//
// This is the Layer 1 test class: it talks to the Postgres/Redis/S3
// clients directly. See ApiTest for the complementary Layer 2 class that
// talks to the app's real HTTP routes instead.

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import redis.clients.jedis.Jedis;
import software.amazon.awssdk.services.s3.S3Client;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DataAccessTest {

    private static JdbcTemplate jdbcTemplate;
    private static Jedis jedis;
    private static S3Client s3Client;

    @BeforeAll
    static void setUp() {
        MorarixEnv.load(".env.morarix");
        AppConfig config = new AppConfig();
        jdbcTemplate = config.jdbcTemplate(config.dataSource());
        jedis = config.jedis();
        s3Client = config.s3Client();
    }

    @Test
    void insertAndListWidgetsRoundTripThroughPostgres() {
        WidgetRepository repository = new WidgetRepository(jdbcTemplate);

        Widget created = repository.insert("gizmo-" + UUID.randomUUID());

        List<Widget> widgets = repository.findAll();
        assertTrue(widgets.stream()
                .anyMatch(w -> w.id() == created.id() && w.name().equals(created.name())));
        assertTrue(repository.exists(created.id()));
        assertFalse(repository.exists(-1));
    }

    @Test
    void cacheSetGetAndInvalidateRoundTripThroughRedis() {
        WidgetCache cache = new WidgetCache(jedis);
        cache.invalidateList();
        assertNull(cache.getList());

        cache.putList("[{\"id\":1,\"name\":\"cached-widget\"}]");
        assertEquals("[{\"id\":1,\"name\":\"cached-widget\"}]", cache.getList());

        cache.invalidateList();
        assertNull(cache.getList());
    }

    @Test
    void specUploadAndDownloadRoundTripThroughS3() {
        WidgetAssets assets = new WidgetAssets(s3Client);
        int fakeWidgetId = Math.abs(UUID.randomUUID().hashCode());

        assertTrue(assets.getSpec(fakeWidgetId).isEmpty());

        String content = "spec contents for widget " + fakeWidgetId;
        assets.putSpec(fakeWidgetId, content);

        Optional<String> fetched = assets.getSpec(fakeWidgetId);
        assertTrue(fetched.isPresent());
        assertEquals(content, fetched.get());
    }
}
