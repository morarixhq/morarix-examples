package com.morarix.example;

import org.springframework.stereotype.Component;
import redis.clients.jedis.Jedis;

/**
 * Cache-aside for {@code GET /widgets}: a single key ({@code widgets:list})
 * holding the full widget list as a pre-serialized JSON string, with a
 * 30-second TTL. {@link WidgetController} is responsible for the
 * check-miss-populate flow and for invalidating this on every insert;
 * this class only wraps the three Redis operations that flow needs.
 */
@Component
public class WidgetCache {

    private static final String LIST_KEY = "widgets:list";
    private static final int TTL_SECONDS = 30;

    private final Jedis jedis;

    public WidgetCache(Jedis jedis) {
        this.jedis = jedis;
    }

    /** Returns the cached JSON body, or {@code null} on a cache miss. */
    public String getList() {
        return jedis.get(LIST_KEY);
    }

    public void putList(String json) {
        jedis.setex(LIST_KEY, TTL_SECONDS, json);
    }

    /** Called on every widget insert so a stale list is never served. */
    public void invalidateList() {
        jedis.del(LIST_KEY);
    }
}
