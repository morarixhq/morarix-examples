package com.morarix.example;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
public class WidgetController {

    private final WidgetRepository repository;
    private final WidgetCache cache;
    private final WidgetAssets assets;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbcTemplate;

    public WidgetController(WidgetRepository repository, WidgetCache cache, WidgetAssets assets,
                             ObjectMapper objectMapper, JdbcTemplate jdbcTemplate) {
        this.repository = repository;
        this.cache = cache;
        this.assets = assets;
        this.objectMapper = objectMapper;
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping(value = "/health", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, String>> health() {
        jdbcTemplate.queryForObject("SELECT 1", Integer.class);
        return ResponseEntity.ok(Map.of("status", "ok"));
    }

    @PostMapping(value = "/widgets", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> create(@RequestBody(required = false) Map<String, String> body) {
        String name = body == null ? null : body.get("name");
        if (name == null || name.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "name is required"));
        }
        Widget widget = repository.insert(name);
        // Invalidate the cached list so GET /widgets doesn't keep serving a
        // stale snapshot after this insert.
        cache.invalidateList();
        return ResponseEntity.status(HttpStatus.CREATED).body(widget);
    }

    @GetMapping(value = "/widgets", produces = MediaType.APPLICATION_JSON_VALUE)
    public String list() throws JsonProcessingException {
        // Cache-aside: serve the cached JSON body verbatim on a hit; on a
        // miss, query Postgres, cache the serialized result (30s TTL), then
        // return it.
        String cached = cache.getList();
        if (cached != null) {
            return cached;
        }
        List<Widget> widgets = repository.findAll();
        String json = objectMapper.writeValueAsString(widgets);
        cache.putList(json);
        return json;
    }

    @PutMapping(value = "/widgets/{id}/spec", consumes = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<?> putSpec(@PathVariable int id, @RequestBody String body) {
        if (!repository.exists(id)) {
            return ResponseEntity.notFound().build();
        }
        assets.putSpec(id, body);
        return ResponseEntity.ok().build();
    }

    @GetMapping(value = "/widgets/{id}/spec", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> getSpec(@PathVariable int id) {
        if (!repository.exists(id)) {
            return ResponseEntity.notFound().build();
        }
        return assets.getSpec(id)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
