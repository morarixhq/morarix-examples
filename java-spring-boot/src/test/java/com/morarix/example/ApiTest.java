package com.morarix.example;

// The complementary layer to DataAccessTest: that class talks to the
// Postgres/Redis/S3 clients directly, this one talks to the app's real
// HTTP routes and DTOs (JSON and text/plain request/response bodies) via
// a real embedded server (@SpringBootTest(webEnvironment = RANDOM_PORT))
// and TestRestTemplate. This is what actually proves the app's routing,
// serialization, and cache-aside wiring are correct against the real,
// live dependencies morarix up already provisioned — a mocked unit test
// can't catch these bugs, and a Layer 1 (DB/cache/S3-only) test skips the
// HTTP layer entirely.
//
// @ContextConfiguration(initializers = MorarixEnvInitializer.class) is
// what guarantees MorarixEnv.load() runs before the Spring context (and
// therefore AppConfig's @Bean methods) is built — see
// MorarixEnvInitializer's javadoc.

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ContextConfiguration;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ContextConfiguration(initializers = MorarixEnvInitializer.class)
class ApiTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    void healthReportsOk() {
        ResponseEntity<Map> response = restTemplate.getForEntity("/health", Map.class);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("ok", response.getBody().get("status"));
    }

    @Test
    void postWidgetsCreatesAWidgetAndRejectsAMissingName() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        String widgetName = "widget-api-" + UUID.randomUUID();
        HttpEntity<Map<String, String>> request = new HttpEntity<>(Map.of("name", widgetName), headers);
        ResponseEntity<Map> created = restTemplate.postForEntity("/widgets", request, Map.class);

        assertEquals(HttpStatus.CREATED, created.getStatusCode());
        assertEquals(widgetName, created.getBody().get("name"));
        assertNotNull(created.getBody().get("id"));

        HttpEntity<Map<String, String>> invalidRequest = new HttpEntity<>(Map.of(), headers);
        ResponseEntity<Map> rejected = restTemplate.postForEntity("/widgets", invalidRequest, Map.class);
        assertEquals(HttpStatus.BAD_REQUEST, rejected.getStatusCode());
    }

    @Test
    void getWidgetsServesAConsistentListAcrossACacheHit() {
        // Seed at least one widget so the list isn't trivially empty.
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        restTemplate.postForEntity(
                "/widgets",
                new HttpEntity<>(Map.of("name", "cache-seed-" + UUID.randomUUID()), headers),
                Map.class);

        // First call: cache miss, populates widgets:list in Redis (30s TTL).
        ResponseEntity<String> first = restTemplate.getForEntity("/widgets", String.class);
        // Second call: cache hit, served verbatim from Redis.
        ResponseEntity<String> second = restTemplate.getForEntity("/widgets", String.class);

        assertEquals(HttpStatus.OK, first.getStatusCode());
        assertEquals(HttpStatus.OK, second.getStatusCode());
        assertEquals(first.getBody(), second.getBody());
    }

    @Test
    void specUploadAndDownloadRoundTripThroughTheApi() {
        HttpHeaders jsonHeaders = new HttpHeaders();
        jsonHeaders.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<Map> created = restTemplate.postForEntity(
                "/widgets",
                new HttpEntity<>(Map.of("name", "spec-widget-" + UUID.randomUUID()), jsonHeaders),
                Map.class);
        int id = ((Number) created.getBody().get("id")).intValue();

        HttpHeaders textHeaders = new HttpHeaders();
        textHeaders.setContentType(MediaType.TEXT_PLAIN);
        String specBody = "spec text for widget " + id;
        ResponseEntity<Void> putResponse = restTemplate.exchange(
                "/widgets/{id}/spec", HttpMethod.PUT,
                new HttpEntity<>(specBody, textHeaders), Void.class, id);
        assertEquals(HttpStatus.OK, putResponse.getStatusCode());

        ResponseEntity<String> getResponse = restTemplate.getForEntity("/widgets/{id}/spec", String.class, id);
        assertEquals(HttpStatus.OK, getResponse.getStatusCode());
        assertEquals(specBody, getResponse.getBody());

        ResponseEntity<String> missingWidget = restTemplate.getForEntity("/widgets/{id}/spec", String.class, -1);
        assertEquals(HttpStatus.NOT_FOUND, missingWidget.getStatusCode());
    }
}
