package com.foodwaste.foodwaste.security;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;

/**
 * FAKE IMAGE inspection. Pure Java (no Spring, no extra libraries).
 * It extracts facts from an uploaded photo:
 *   - is it really a JPEG/PNG and can it be decoded?
 *   - SHA-256 (exact duplicate) + dHash (near-duplicate / re-saved copy)
 *   - camera EXIF present?  editor or AI-generator markers in the metadata?
 *   - blank / flat / blurry image?  screenshot-sized image?
 */
public final class ImageForensics {

    public static final long MAX_BYTES = 5L * 1024 * 1024;
    public static final int MIN_SIDE = 200;
    public static final long MAX_PIXELS = 40_000_000L;

    static {
        ImageIO.setUseCache(false);
        System.setProperty("java.awt.headless", "true");
    }

    public record ImageFacts(
            boolean valid,
            String problem,
            String format,
            int width,
            int height,
            long sizeBytes,
            String sha256,
            long dHash,
            boolean hasExif,
            String editorSoftware,
            String aiMarker,
            double contrastStdDev,
            double sharpness,
            boolean screenshotSize) {

        public boolean isFlat() {
            return contrastStdDev < ImageForensics.FLAT_STDDEV;
        }
    }

    static final double FLAT_STDDEV = 12.0;

    private static final String[] EDITORS = {
            "photoshop", "gimp", "canva", "picsart", "pixlr", "fotor", "adobe firefly"};

    // Only markers that really say "AI generated". Phone cameras (Pixel, Samsung, Leica ...) now sign
    // REAL photos with C2PA content credentials, so "c2pa"/"jumbf" must NOT be treated as AI.
    private static final String[] AI_MARKERS = {
            "midjourney", "dall-e", "dall\u00b7e", "stable diffusion", "stablediffusion",
            "sdxl", "comfyui", "automatic1111", "novelai", "leonardo.ai", "adobe firefly",
            "trainedalgorithmicmedia"};

    private static final Set<String> SCREEN_SIZES = Set.of(
            "1080x1920", "1080x2340", "1080x2400", "1170x2532", "1179x2556", "1284x2778",
            "1290x2796", "750x1334", "828x1792", "1125x2436", "1440x2560", "1440x3040",
            "1440x3200", "1366x768", "1920x1080", "1536x864", "1440x900", "2560x1440",
            "1280x720", "1600x900", "2560x1600", "2880x1800");

    private ImageForensics() {
    }

    public static ImageFacts inspect(byte[] data) {
        if (data == null || data.length == 0) {
            return invalid("No photo was received.", 0);
        }
        if (data.length > MAX_BYTES) {
            return invalid("Photo is larger than 5 MB. Please upload a smaller one.", data.length);
        }
        String format = sniffFormat(data);
        if (format == null) {
            return invalid("Only real JPEG or PNG photos are accepted.", data.length);
        }

        BufferedImage img;
        int w;
        int h;
        try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) {
                return invalid("The photo file is corrupted or unreadable.", data.length);
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                w = reader.getWidth(0);
                h = reader.getHeight(0);
                if ((long) w * h > MAX_PIXELS) {
                    return invalid("Photo resolution is too large.", data.length);
                }
                if (Math.min(w, h) < MIN_SIDE) {
                    return invalid("Photo is too small (minimum " + MIN_SIDE + "x" + MIN_SIDE + " pixels).", data.length);
                }
                img = reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            return invalid("The photo file is corrupted or unreadable.", data.length);
        }
        if (img == null) {
            return invalid("The photo file is corrupted or unreadable.", data.length);
        }

        // ---- sample a 144x128 luminance grid (fast, independent of photo size) ----
        final int gw = 144;
        final int gh = 128;
        double[][] g = new double[gh][gw];
        for (int y = 0; y < gh; y++) {
            int sy = Math.min(h - 1, (int) ((y + 0.5) * h / gh));
            for (int x = 0; x < gw; x++) {
                int sx = Math.min(w - 1, (int) ((x + 0.5) * w / gw));
                g[y][x] = luminance(img.getRGB(sx, sy));
            }
        }

        // ---- dHash: 9x8 block averages, compare neighbours ----
        double[][] cell = new double[8][9];
        for (int cy = 0; cy < 8; cy++) {
            for (int cx = 0; cx < 9; cx++) {
                double sum = 0;
                for (int y = cy * 16; y < cy * 16 + 16; y++) {
                    for (int x = cx * 16; x < cx * 16 + 16; x++) {
                        sum += g[y][x];
                    }
                }
                cell[cy][cx] = sum / 256.0;
            }
        }
        long hash = 0L;
        int bit = 0;
        for (int cy = 0; cy < 8; cy++) {
            for (int cx = 0; cx < 8; cx++) {
                if (cell[cy][cx] > cell[cy][cx + 1]) {
                    hash |= (1L << bit);
                }
                bit++;
            }
        }

        // ---- contrast (std-dev) and sharpness (variance of Laplacian) ----
        double mean = 0;
        for (double[] row : g) {
            for (double v : row) {
                mean += v;
            }
        }
        mean /= (gw * gh);
        double var = 0;
        for (double[] row : g) {
            for (double v : row) {
                var += (v - mean) * (v - mean);
            }
        }
        double stdDev = Math.sqrt(var / (gw * gh));

        double lapMean = 0;
        double lapSq = 0;
        int n = 0;
        for (int y = 1; y < gh - 1; y++) {
            for (int x = 1; x < gw - 1; x++) {
                double lap = 4 * g[y][x] - g[y - 1][x] - g[y + 1][x] - g[y][x - 1] - g[y][x + 1];
                lapMean += lap;
                lapSq += lap * lap;
                n++;
            }
        }
        lapMean /= n;
        double sharpness = lapSq / n - lapMean * lapMean;

        // ---- metadata markers ----
        String text = metadataText(data);
        boolean hasExif = format.equals("JPEG")
                ? text.contains("exif\u0000\u0000")
                : text.contains("exif");
        // "compositeWithTrainedAlgorithmicMedia" = a normal photo edited with an AI tool (e.g. phone magic eraser).
        // That is a mild flag, not "AI generated".
        boolean aiEdited = text.contains("compositewithtrainedalgorithmicmedia");
        String cleaned = text.replace("compositewithtrainedalgorithmicmedia", "");
        String editor = firstMatch(text, EDITORS);
        if (editor == null && aiEdited) {
            editor = "AI-assisted edit";
        }
        String ai = firstMatch(cleaned, AI_MARKERS);
        if (ai == null && cleaned.contains("steps:") && cleaned.contains("sampler")) {
            ai = "stable-diffusion parameters";
        }

        boolean screenshot = SCREEN_SIZES.contains(w + "x" + h) || SCREEN_SIZES.contains(h + "x" + w);

        return new ImageFacts(true, null, format, w, h, data.length, sha256(data), hash,
                hasExif, editor, ai, stdDev, sharpness, screenshot);
    }

    // ------------------------------------------------------------------

    private static ImageFacts invalid(String problem, long size) {
        return new ImageFacts(false, problem, null, 0, 0, size, null, 0L,
                false, null, null, 0, 0, false);
    }

    static String sniffFormat(byte[] d) {
        if (d.length > 3 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8 && (d[2] & 0xFF) == 0xFF) {
            return "JPEG";
        }
        if (d.length > 8 && (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G'
                && d[4] == 0x0D && d[5] == 0x0A && d[6] == 0x1A && d[7] == 0x0A) {
            return "PNG";
        }
        return null;
    }

    private static double luminance(int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        if (a < 255) { // transparent pixels count as white
            r = (r * a + 255 * (255 - a)) / 255;
            g = (g * a + 255 * (255 - a)) / 255;
            b = (b * a + 255 * (255 - a)) / 255;
        }
        return 0.299 * r + 0.587 * g + 0.114 * b;
    }

    /** First 256 KB + last 64 KB of the file as lower-case text (metadata lives there). */
    private static String metadataText(byte[] data) {
        int head = Math.min(data.length, 262_144);
        StringBuilder sb = new StringBuilder(new String(data, 0, head, StandardCharsets.ISO_8859_1));
        if (data.length > head) {
            int tail = Math.min(data.length - head, 65_536);
            sb.append(new String(data, data.length - tail, tail, StandardCharsets.ISO_8859_1));
        }
        return sb.toString().toLowerCase(Locale.ROOT);
    }

    private static String firstMatch(String text, String[] needles) {
        for (String needle : needles) {
            if (text.contains(needle)) {
                return needle;
            }
        }
        return null;
    }

    private static String sha256(byte[] data) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    public static int hamming(long a, long b) {
        return Long.bitCount(a ^ b);
    }

    public static String hashToHex(long hash) {
        return String.format("%016x", hash);
    }

    public static long hexToHash(String hex) {
        return Long.parseUnsignedLong(hex, 16);
    }
}
