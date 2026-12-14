package com.foodwaste.foodwaste.service;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Offline zero-shot food image classifier using MobileCLIP-S0 ONNX vision model
 * and precomputed text embeddings. Runs locally in Java with no external API
 * billing or network requirement.
 */
@Service
public class LocalFoodClassifier {

    public record ClassificationResult(
            boolean available,
            boolean isFood,
            String category,
            double foodProbability,
            double maxFoodSimilarity,
            double maxNonFoodSimilarity,
            double margin,
            List<String> labels,
            String reason) {

        static ClassificationResult unavailable(String reason) {
            return new ClassificationResult(false, false, "UNAVAILABLE", 0, 0, 0, 0, List.of(), reason);
        }
    }

    private record PromptEntry(String category, String text, float[] embedding) {
    }

    private static final int IMAGE_SIZE = 256;
    private static final double LOGIT_SCALE = 100.0;

    private final boolean enabled;
    private final String modelResource;
    private final String promptsResource;
    private final double minFoodProbability;
    private final double minMargin;

    private volatile boolean initialized = false;
    private volatile String initError = null;
    private OrtEnvironment env;
    private OrtSession session;
    private List<PromptEntry> prompts = List.of();

    public LocalFoodClassifier(
            @Value("${foodsync.vision.local-classifier.enabled:true}") boolean enabled,
            @Value("${foodsync.vision.local-classifier.model:models/mobileclip_s0_vision_fp16.onnx}") String modelResource,
            @Value("${foodsync.vision.local-classifier.prompts:models/food-prompts.json}") String promptsResource,
            @Value("${foodsync.vision.local-classifier.min-food-prob:0.90}") double minFoodProbability,
            @Value("${foodsync.vision.local-classifier.min-margin:0.030}") double minMargin) {
        this.enabled = enabled;
        this.modelResource = modelResource;
        this.promptsResource = promptsResource;
        this.minFoodProbability = minFoodProbability;
        this.minMargin = minMargin;
    }

    public ClassificationResult classify(byte[] imageBytes) {
        if (!enabled) {
            return ClassificationResult.unavailable("Local food classifier is disabled.");
        }
        if (imageBytes == null || imageBytes.length == 0) {
            return ClassificationResult.unavailable("Empty image bytes.");
        }

        ensureInitialized();
        if (initError != null || session == null) {
            return ClassificationResult.unavailable(initError != null ? initError : "Model not loaded.");
        }

        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(imageBytes));
            if (img == null) {
                return ClassificationResult.unavailable("Could not decode image.");
            }

            float[] nchw = preprocess(img);
            float[] imageEmbed = inferEmbedding(nchw);
            return score(imageEmbed);
        } catch (Exception e) {
            return ClassificationResult.unavailable("Local classifier failed: " + e.getMessage());
        }
    }

    private synchronized void ensureInitialized() {
        if (initialized) {
            return;
        }
        initialized = true;
        try {
            List<PromptEntry> loadedPrompts = loadPrompts();
            byte[] modelBytes;
            try (InputStream in = getClass().getClassLoader().getResourceAsStream(modelResource)) {
                if (in == null) {
                    initError = "Food classification model resource not found: " + modelResource;
                    return;
                }
                modelBytes = in.readAllBytes();
            }

            this.env = OrtEnvironment.getEnvironment();
            OrtSession.SessionOptions opts = new OrtSession.SessionOptions();
            opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
            this.session = env.createSession(modelBytes, opts);
            this.prompts = loadedPrompts;
        } catch (Exception e) {
            this.initError = "Failed to initialize MobileCLIP model: " + e.getMessage();
        }
    }

    private List<PromptEntry> loadPrompts() throws Exception {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(promptsResource)) {
            if (in == null) {
                throw new IllegalStateException("Prompt embeddings resource not found: " + promptsResource);
            }
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray arr = root.getAsJsonArray("prompts");
            List<PromptEntry> list = new ArrayList<>(arr.size());
            for (JsonElement el : arr) {
                JsonObject obj = el.getAsJsonObject();
                String cat = obj.get("category").getAsString();
                String text = obj.get("text").getAsString();
                JsonArray embArr = obj.getAsJsonArray("embedding");
                float[] vec = new float[embArr.size()];
                for (int i = 0; i < vec.length; i++) {
                    vec[i] = embArr.get(i).getAsFloat();
                }
                list.add(new PromptEntry(cat, text, vec));
            }
            return List.copyOf(list);
        }
    }

    private float[] inferEmbedding(float[] nchw) throws OrtException {
        long[] shape = new long[]{1, 3, IMAGE_SIZE, IMAGE_SIZE};
        try (OnnxTensor input = OnnxTensor.createTensor(env, FloatBuffer.wrap(nchw), shape);
             OrtSession.Result result = session.run(Map.of("pixel_values", input))) {
            float[][] out = (float[][]) result.get(0).getValue();
            float[] raw = out[0];
            double normSq = 0.0;
            for (float v : raw) {
                normSq += (double) v * v;
            }
            double invNorm = normSq > 1e-12 ? 1.0 / Math.sqrt(normSq) : 1.0;
            float[] normalized = new float[raw.length];
            for (int i = 0; i < raw.length; i++) {
                normalized[i] = (float) (raw[i] * invNorm);
            }
            return normalized;
        }
    }

    private ClassificationResult score(float[] imageEmbed) {
        int n = prompts.size();
        double[] sims = new double[n];
        double maxSim = Double.NEGATIVE_INFINITY;
        double maxFood = Double.NEGATIVE_INFINITY;
        double maxSpecificFood = Double.NEGATIVE_INFINITY;
        double maxDoc = Double.NEGATIVE_INFINITY;
        double maxPerson = Double.NEGATIVE_INFINITY;
        double maxBlank = Double.NEGATIVE_INFINITY;
        double maxOther = Double.NEGATIVE_INFINITY;

        for (int i = 0; i < n; i++) {
            PromptEntry p = prompts.get(i);
            double dot = 0.0;
            float[] te = p.embedding();
            for (int j = 0; j < te.length; j++) {
                dot += (double) te[j] * imageEmbed[j];
            }
            sims[i] = dot;
            if (dot > maxSim) {
                maxSim = dot;
            }
            String lower = p.text().toLowerCase(java.util.Locale.ROOT);
            switch (p.category()) {
                case "FOOD" -> {
                    maxFood = Math.max(maxFood, dot);
                    if (!"a photo of food".equals(lower)) {
                        maxSpecificFood = Math.max(maxSpecificFood, dot);
                    }
                }
                case "DOCUMENT" -> maxDoc = Math.max(maxDoc, dot);
                default -> {
                    maxOther = Math.max(maxOther, dot);
                    if (lower.contains("person") || lower.contains("human face") || lower.contains("selfie")) {
                        maxPerson = Math.max(maxPerson, dot);
                    }
                    if (lower.contains("blank solid color")) {
                        maxBlank = Math.max(maxBlank, dot);
                    }
                }
            }
        }

        double[] probs = new double[n];
        double sumExp = 0.0;
        for (int i = 0; i < n; i++) {
            double e = Math.exp(LOGIT_SCALE * (sims[i] - maxSim));
            probs[i] = e;
            sumExp += e;
        }
        double foodProb = 0.0;
        double specificFoodProb = 0.0;
        double docProb = 0.0;
        double personProb = 0.0;
        double blankProb = 0.0;
        for (int i = 0; i < n; i++) {
            probs[i] /= sumExp;
            PromptEntry p = prompts.get(i);
            String lower = p.text().toLowerCase(java.util.Locale.ROOT);
            if ("FOOD".equals(p.category())) {
                foodProb += probs[i];
                if (!"a photo of food".equals(lower)) {
                    specificFoodProb += probs[i];
                }
            } else if ("DOCUMENT".equals(p.category())) {
                docProb += probs[i];
            } else {
                if (lower.contains("person") || lower.contains("human face") || lower.contains("selfie")) {
                    personProb += probs[i];
                }
                if (lower.contains("blank solid color")) {
                    blankProb += probs[i];
                }
            }
        }

        List<Integer> order = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            order.add(i);
        }
        order.sort(Comparator.comparingDouble((Integer idx) -> probs[idx]).reversed());

        List<String> topLabels = new ArrayList<>();
        for (int k = 0; k < Math.min(4, order.size()); k++) {
            int idx = order.get(k);
            PromptEntry p = prompts.get(idx);
            long pct = Math.round(probs[idx] * 100.0);
            if (pct > 0 || k == 0) {
                topLabels.add(p.category() + ": " + shortLabel(p.text()) + " (" + pct + "%)");
            }
        }

        double maxNonFood = Math.max(maxDoc, maxOther);
        double margin = maxFood - maxNonFood;
        boolean hasSpecificFoodEvidence = specificFoodProb >= 0.08 && (maxSpecificFood - maxNonFood) >= 0.010;
        boolean dominatedByPerson = personProb >= 0.25 || maxPerson >= maxSpecificFood;
        boolean hasBlankSignal = blankProb >= 0.05;
        boolean isFood = margin >= minMargin
                && foodProb >= minFoodProbability
                && hasSpecificFoodEvidence
                && !dominatedByPerson
                && !hasBlankSignal;

        String category;
        String reason;
        if (isFood) {
            category = "FOOD_VERIFIED";
            reason = "Food detected (" + Math.round(foodProb * 100.0) + "% confidence)";
        } else if (maxPerson >= maxDoc && (personProb >= 0.20 || (maxPerson >= maxBlank - 0.03 && maxPerson >= maxOther - 0.02))) {
            category = "NOT_FOOD_PERSON";
            reason = "Detected person photograph instead of actual food";
        } else if (maxDoc >= maxBlank && (docProb >= 0.10 || maxDoc >= maxOther)) {
            category = "NOT_FOOD_DOCUMENT";
            reason = "Detected screenshot, document, or non-food graphic instead of actual food";
        } else if (blankProb >= 0.45 || maxBlank >= Math.max(maxDoc, maxOther)) {
            category = "NOT_FOOD_BLANK";
            reason = "Detected blank, solid-color, or unclear image with no visible food";
        } else {
            category = "NOT_FOOD_OTHER";
            reason = "No food detected in image (classified as non-food object/scene)";
        }

        return new ClassificationResult(
                true, isFood, category, foodProb, maxFood, maxNonFood, margin, topLabels, reason);
    }

    private static String shortLabel(String text) {
        if (text.startsWith("a photo of ")) {
            return text.substring("a photo of ".length());
        }
        return text;
    }

    /**
     * Resize shortest edge to 256 (multi-step bilinear to avoid aliasing), center-crop 256x256,
     * and convert to RGB float32 NCHW scaled to [0, 1].
     */
    static float[] preprocess(BufferedImage src) {
        // Composite onto white RGB canvas in case source is ARGB/grayscale
        BufferedImage rgbImg = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g0 = rgbImg.createGraphics();
        g0.setColor(Color.WHITE);
        g0.fillRect(0, 0, src.getWidth(), src.getHeight());
        g0.drawImage(src, 0, 0, null);
        g0.dispose();

        int w = rgbImg.getWidth();
        int h = rgbImg.getHeight();
        int targetW;
        int targetH;
        if (w < h) {
            targetW = IMAGE_SIZE;
            targetH = Math.max(IMAGE_SIZE, (int) Math.round((double) h * IMAGE_SIZE / w));
        } else {
            targetH = IMAGE_SIZE;
            targetW = Math.max(IMAGE_SIZE, (int) Math.round((double) w * IMAGE_SIZE / h));
        }

        BufferedImage current = rgbImg;
        int curW = w;
        int curH = h;
        // Progressive downscaling avoids aliasing when shrinking high-res camera photos
        while (curW / 2 >= targetW && curH / 2 >= targetH) {
            curW = Math.max(targetW, curW / 2);
            curH = Math.max(targetH, curH / 2);
            BufferedImage step = new BufferedImage(curW, curH, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = step.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(current, 0, 0, curW, curH, null);
            g.dispose();
            current = step;
        }
        if (curW != targetW || curH != targetH) {
            BufferedImage resized = new BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = resized.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(current, 0, 0, targetW, targetH, null);
            g.dispose();
            current = resized;
        }

        int left = (targetW - IMAGE_SIZE) / 2;
        int top = (targetH - IMAGE_SIZE) / 2;
        int plane = IMAGE_SIZE * IMAGE_SIZE;
        float[] nchw = new float[3 * plane];
        for (int y = 0; y < IMAGE_SIZE; y++) {
            for (int x = 0; x < IMAGE_SIZE; x++) {
                int pixel = current.getRGB(left + x, top + y);
                int idx = y * IMAGE_SIZE + x;
                nchw[idx] = ((pixel >> 16) & 0xFF) / 255.0f;
                nchw[plane + idx] = ((pixel >> 8) & 0xFF) / 255.0f;
                nchw[2 * plane + idx] = (pixel & 0xFF) / 255.0f;
            }
        }
        return nchw;
    }

    @PreDestroy
    public void close() {
        if (session != null) {
            try {
                session.close();
            } catch (Exception ignored) {
            }
        }
    }
}
