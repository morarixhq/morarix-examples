package com.morarix.example;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * The only class that knows how to reach Postgres. Everything else
 * (WidgetController, tests) goes through this.
 *
 * <p>This graph declares no {@code seed_files} for the {@code db}
 * dependency, so — exactly like go-postgres's {@code ensureSchema()} —
 * this app creates the {@code widgets} table itself on startup rather than
 * relying on Morarix to have created it. See node-postgres for the
 * opposite, {@code seed_files}-driven approach.
 */
@Repository
public class WidgetRepository {

    private final JdbcTemplate jdbcTemplate;

    public WidgetRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
        ensureSchema();
    }

    private void ensureSchema() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS widgets (
                    id SERIAL PRIMARY KEY,
                    name TEXT NOT NULL,
                    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
                )
                """);
    }

    public Widget insert(String name) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO widgets (name) VALUES (?) RETURNING id, name",
                (rs, rowNum) -> new Widget(rs.getInt("id"), rs.getString("name")),
                name);
    }

    public List<Widget> findAll() {
        return jdbcTemplate.query(
                "SELECT id, name FROM widgets ORDER BY id",
                (rs, rowNum) -> new Widget(rs.getInt("id"), rs.getString("name")));
    }

    public boolean exists(int id) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM widgets WHERE id = ?", Integer.class, id);
        return count != null && count > 0;
    }
}
