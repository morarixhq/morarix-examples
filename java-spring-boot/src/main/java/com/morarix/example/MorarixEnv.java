package com.morarix.example;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Reads the {@code .env.morarix} file that {@code morarix up} writes
 * (KEY=VALUE lines, one per line, blank lines and lines starting with
 * {@code #} skipped) and copies each entry into the JVM's system
 * properties via {@link System#setProperty}.
 *
 * <p>This plays exactly the same role here that {@code env.go} plays in
 * the go-postgres reference example and that {@code dotenv}
 * ({@code require("dotenv").config(...)}) plays in node-postgres: a small,
 * Morarix-unaware bridge between the file {@code morarix up} writes and
 * however the rest of this app reads configuration. Nothing beyond this
 * class knows {@code .env.morarix} exists as a file — the rest of the app
 * reads plain {@code System.getProperty("MORARIX_...")} calls (see
 * {@link AppConfig}), deliberately avoiding Spring's
 * {@code @Value}/{@code application.properties} indirection so the data
 * flow from disk to a live client stays as directly comparable to
 * {@code env.go} / {@code db.js} as Spring allows.
 *
 * <p>Must run before the Spring {@code ApplicationContext} is built, since
 * {@link AppConfig}'s {@code @Bean} methods read these system properties
 * while the context is being assembled. See {@link Application#main} for
 * production startup and {@link MorarixEnvInitializer} for how the test
 * classes guarantee the same ordering.
 */
public final class MorarixEnv {

    private MorarixEnv() {
    }

    public static void load(String path) {
        Path file = Path.of(path);
        if (!Files.exists(file)) {
            // Nothing to load — the engineer's own shell/tooling may already
            // have exported these into the process environment, or
            // `morarix up` hasn't run yet (surfaced later as a clear
            // "not set" error the first time a client bean is built — see
            // AppConfig.require()).
            return;
        }
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            for (String rawLine : lines) {
                String line = rawLine.strip();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                int eq = line.indexOf('=');
                if (eq < 0) {
                    continue;
                }
                String key = line.substring(0, eq).strip();
                String value = line.substring(eq + 1).strip();
                System.setProperty(key, value);
            }
        } catch (IOException e) {
            throw new IllegalStateException("failed to read " + path, e);
        }
    }
}
