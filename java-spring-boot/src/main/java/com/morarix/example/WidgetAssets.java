package com.morarix.example;

import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Stores/fetches a widget's spec text in the {@code widget-assets} S3
 * bucket (provisioned via this graph's {@code assets} dependency's
 * {@code resource.bucket_name} — see morarix.graph.json), at key
 * {@code widgets/{id}/spec.txt}.
 */
@Component
public class WidgetAssets {

    private static final String BUCKET = "widget-assets";

    private final S3Client s3Client;

    public WidgetAssets(S3Client s3Client) {
        this.s3Client = s3Client;
    }

    private static String specKey(int widgetId) {
        return "widgets/" + widgetId + "/spec.txt";
    }

    public void putSpec(int widgetId, String content) {
        s3Client.putObject(
                PutObjectRequest.builder().bucket(BUCKET).key(specKey(widgetId)).build(),
                RequestBody.fromString(content, StandardCharsets.UTF_8));
    }

    /** Empty if the object isn't there — callers turn that into a 404. */
    public Optional<String> getSpec(int widgetId) {
        try (var response = s3Client.getObject(
                GetObjectRequest.builder().bucket(BUCKET).key(specKey(widgetId)).build())) {
            return Optional.of(new String(response.readAllBytes(), StandardCharsets.UTF_8));
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
