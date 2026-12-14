package com.foodwaste.foodwaste.service;

import com.foodwaste.foodwaste.security.FoodLabelAnalyzer.Label;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Calls the real Google Cloud Vision REST API (images:annotate) with
 * LABEL_DETECTION (what is in the photo) and WEB_DETECTION (does this exact image exist online).
 *
 * Needs: Cloud Vision API enabled + billing on your Google Cloud project, and EITHER
 *   foodsync.vision.api-key=...            (an API key restricted to Cloud Vision API), OR
 *   the Firebase/Google service-account file (default) with the Vision API enabled in its project.
 */
@Service
public class GoogleVisionClient {

    public record VisionResult(
            boolean available,
            String error,
            List<Label> labels,
            int fullMatchingImages,
            int pagesWithMatchingImages) {

        static VisionResult unavailable(String error) {
            return new VisionResult(false, error, List.of(), 0, 0);
        }
    }

    private static final String ENDPOINT = "https://vision.googleapis.com/v1/images:annotate";

    private final boolean enabled;
    private final String apiKey;
    private final String credentialsResource;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();

    private GoogleCredentials credentials;

    public GoogleVisionClient(
            @Value("${foodsync.vision.enabled:true}") boolean enabled,
            @Value("${foodsync.vision.api-key:}") String apiKey,
            @Value("${foodsync.vision.credentials:firebase/foodsync-64a72-4674efb65b63.json}") String credentialsResource) {
        this.enabled = enabled;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.credentialsResource = credentialsResource;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public VisionResult analyze(byte[] imageBytes) {

        if (!enabled) {
            return VisionResult.unavailable("Google Vision is turned off in application.properties.");
        }

        try {
            JsonObject image = new JsonObject();
            image.addProperty("content", Base64.getEncoder().encodeToString(imageBytes));

            JsonArray features = new JsonArray();
            features.add(feature("LABEL_DETECTION", 25));
            features.add(feature("OBJECT_LOCALIZATION", 15));
            features.add(feature("WEB_DETECTION", 10));

            JsonObject request = new JsonObject();
            request.add("image", image);
            request.add("features", features);

            JsonArray requests = new JsonArray();
            requests.add(request);

            JsonObject body = new JsonObject();
            body.add("requests", requests);

            String url = ENDPOINT;
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .timeout(Duration.ofSeconds(25))
                    .header("Content-Type", "application/json; charset=utf-8");

            if (!apiKey.isEmpty()) {
                url = ENDPOINT + "?key=" + URLEncoder.encode(apiKey, StandardCharsets.UTF_8);
            } else {
                builder.header("Authorization", "Bearer " + accessToken());
            }

            HttpResponse<String> response = http.send(
                    builder.uri(URI.create(url))
                            .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                            .build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

            JsonObject json = parse(response.body());

            if (response.statusCode() != 200) {
                return VisionResult.unavailable(
                        "Google Vision returned HTTP " + response.statusCode() + ": " + errorMessage(json));
            }

            JsonArray responses = json == null ? null : array(json, "responses");
            if (responses == null || responses.isEmpty()) {
                return VisionResult.unavailable("Google Vision returned an empty response.");
            }

            JsonObject first = responses.get(0).getAsJsonObject();
            if (first.has("error")) {
                return VisionResult.unavailable("Google Vision error: " + errorMessage(first));
            }

            List<Label> labels = new ArrayList<>();
            JsonArray labelArray = array(first, "labelAnnotations");
            if (labelArray != null) {
                for (JsonElement e : labelArray) {
                    JsonObject o = e.getAsJsonObject();
                    labels.add(new Label(
                            o.has("description") ? o.get("description").getAsString() : "",
                            o.has("score") ? o.get("score").getAsDouble() : 0));
                }
            }

            // objects Google found in the picture ("Food", "Bowl", "Plate" ...) count as labels too
            JsonArray objectArray = array(first, "localizedObjectAnnotations");
            if (objectArray != null) {
                for (JsonElement e : objectArray) {
                    JsonObject o = e.getAsJsonObject();
                    labels.add(new Label(
                            o.has("name") ? o.get("name").getAsString() : "",
                            o.has("score") ? o.get("score").getAsDouble() : 0));
                }
            }

            int full = 0;
            int pages = 0;
            if (first.has("webDetection") && first.get("webDetection").isJsonObject()) {
                JsonObject web = first.getAsJsonObject("webDetection");
                JsonArray f = array(web, "fullMatchingImages");
                JsonArray p = array(web, "pagesWithMatchingImages");
                full = f == null ? 0 : f.size();
                pages = p == null ? 0 : p.size();
            }

            return new VisionResult(true, null, labels, full, pages);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return VisionResult.unavailable("Google Vision request was interrupted.");
        } catch (Exception e) {
            return VisionResult.unavailable("Could not reach Google Vision: " + e.getMessage());
        }
    }

    private static JsonObject feature(String type, int max) {
        JsonObject f = new JsonObject();
        f.addProperty("type", type);
        f.addProperty("maxResults", max);
        return f;
    }

    private synchronized String accessToken() throws Exception {
        if (credentials == null) {
            try (InputStream in = getClass().getClassLoader().getResourceAsStream(credentialsResource)) {
                if (in == null) {
                    throw new IllegalStateException("Credentials file not found: " + credentialsResource);
                }
                credentials = GoogleCredentials.fromStream(in)
                        .createScoped(List.of("https://www.googleapis.com/auth/cloud-platform"));
            }
        }
        credentials.refreshIfExpired();
        return credentials.getAccessToken().getTokenValue();
    }

    private static JsonObject parse(String text) {
        try {
            JsonElement e = JsonParser.parseString(text);
            return e.isJsonObject() ? e.getAsJsonObject() : null;
        } catch (Exception ex) {
            return null;
        }
    }

    private static JsonArray array(JsonObject o, String name) {
        return o.has(name) && o.get(name).isJsonArray() ? o.getAsJsonArray(name) : null;
    }

    private static String errorMessage(JsonObject o) {
        try {
            if (o != null && o.has("error") && o.get("error").isJsonObject()) {
                JsonObject err = o.getAsJsonObject("error");
                if (err.has("message")) {
                    return err.get("message").getAsString();
                }
            }
        } catch (Exception ignored) {
            // fall through
        }
        return "no details";
    }
}
