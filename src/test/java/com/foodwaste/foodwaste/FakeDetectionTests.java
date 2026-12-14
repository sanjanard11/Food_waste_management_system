package com.foodwaste.foodwaste;

import com.foodwaste.foodwaste.security.FoodLabelAnalyzer;
import com.foodwaste.foodwaste.security.FoodLabelAnalyzer.Label;
import com.foodwaste.foodwaste.security.ImageForensics;
import com.foodwaste.foodwaste.security.ImageForensics.ImageFacts;
import com.foodwaste.foodwaste.security.ImageRiskScorer;
import com.foodwaste.foodwaste.security.RiskVerdict;
import com.foodwaste.foodwaste.security.UserRiskRules;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** Plain unit tests (no Spring, no database) for fake-user and fake-image detection. */
class FakeDetectionTests {

    private static byte[] photo(long seed, String format) throws Exception {
        Random r = new Random(seed);
        BufferedImage img = new BufferedImage(600, 450, BufferedImage.TYPE_INT_RGB);
        int[][] blobs = new int[8][5];
        for (int[] b : blobs) {
            b[0] = r.nextInt(600); b[1] = r.nextInt(450);
            b[2] = r.nextInt(256); b[3] = r.nextInt(256); b[4] = r.nextInt(256);
        }
        for (int y = 0; y < 450; y++) {
            for (int x = 0; x < 600; x++) {
                long best = Long.MAX_VALUE;
                int[] pick = blobs[0];
                for (int[] b : blobs) {
                    long d = (long) (b[0] - x) * (b[0] - x) + (long) (b[1] - y) * (b[1] - y);
                    if (d < best) { best = d; pick = b; }
                }
                int n = r.nextInt(30) - 15;
                int rr = Math.max(0, Math.min(255, pick[2] + n));
                int gg = Math.max(0, Math.min(255, pick[3] + n));
                int bb = Math.max(0, Math.min(255, pick[4] + n));
                img.setRGB(x, y, (rr << 16) | (gg << 8) | bb);
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, format, out);
        return out.toByteArray();
    }

    @Test
    void normalDonorIsLowRisk() {
        RiskVerdict v = UserRiskRules.evaluate(new UserRiskRules.Signals(
                "DONOR", "Sanjana R", "sanjana.r@gmail.com", "9845012367",
                false, 14000L, 0, 0, false));
        assertEquals("LOW", v.level());
        assertEquals(0, v.score());
    }

    @Test
    void botAndDisposableAccountsAreHigh() {
        RiskVerdict bot = UserRiskRules.evaluate(new UserRiskRules.Signals(
                "DONOR", "Raj Kumar", "raj@gmail.com", null, true, 9000L, 0, 0, false));
        assertTrue(bot.isHigh());
        assertTrue(bot.hardBlock());

        RiskVerdict junk = UserRiskRules.evaluate(UserRiskRules.Signals.basic(
                "DONOR", "Asdfgh Qwerty", "qwerty123@yopmail.com", null));
        assertTrue(junk.isHigh());
    }

    @Test
    void existingTestStyleAccountsAreNeverBlocked() {
        String s = String.valueOf(System.nanoTime());
        assertFalse(UserRiskRules.evaluate(UserRiskRules.Signals.basic(
                "DONOR", "Test Donor " + s, "donor-" + s + "@test.local", null)).isHigh());
        assertFalse(UserRiskRules.evaluate(UserRiskRules.Signals.basic(
                "NGO", "Test NGO " + s, "ngo-" + s + "@test.local", null)).isHigh());
    }

    @Test
    void duplicatePhotoFromAnotherDonorIsHigh() throws Exception {
        ImageFacts f = ImageForensics.inspect(photo(1, "jpg"));
        assertTrue(f.valid());
        RiskVerdict v = ImageRiskScorer.score(f,
                new ImageRiskScorer.Duplicates(42L, false, null, false, 0));
        assertTrue(v.isHigh());
    }

    @Test
    void differentPhotosAreNotNearDuplicates() throws Exception {
        ImageFacts a = ImageForensics.inspect(photo(1, "jpg"));
        ImageFacts b = ImageForensics.inspect(photo(2, "jpg"));
        assertTrue(ImageForensics.hamming(a.dHash(), b.dHash())
                > ImageRiskScorer.NEAR_DUPLICATE_MAX_DISTANCE);
    }

    @Test
    void blankImageAndBadFilesAreCaught() throws Exception {
        BufferedImage white = new BufferedImage(500, 500, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 500; y++) for (int x = 0; x < 500; x++) white.setRGB(x, y, 0xFFFFFF);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(white, "png", out);
        ImageFacts flat = ImageForensics.inspect(out.toByteArray());
        assertTrue(flat.isFlat());
        assertNotEquals("LOW", ImageRiskScorer.score(flat, ImageRiskScorer.Duplicates.none()).level());

        assertFalse(ImageForensics.inspect("not an image".getBytes()).valid());
        assertFalse(ImageForensics.inspect(null).valid());
    }

    @Test
    void foodLabelsDecideFoodVersusNotFood() {
        assertEquals(FoodLabelAnalyzer.Decision.FOOD_VERIFIED, FoodLabelAnalyzer.analyze(
                List.of(new Label("Food", 0.97), new Label("Dish", 0.95)), 0, 0.70).decision());

        assertEquals(FoodLabelAnalyzer.Decision.NOT_FOOD_OTHER, FoodLabelAnalyzer.analyze(
                List.of(new Label("Sky", 0.98), new Label("Mountain", 0.95)), 0, 0.70).decision());

        assertEquals(FoodLabelAnalyzer.Decision.NOT_FOOD_DOCUMENT, FoodLabelAnalyzer.analyze(
                List.of(new Label("Text", 0.97), new Label("Screenshot", 0.9)), 0, 0.70).decision());

        assertEquals(FoodLabelAnalyzer.Decision.FOUND_ONLINE, FoodLabelAnalyzer.analyze(
                List.of(new Label("Food", 0.98)), 2, 0.70).decision());

        assertEquals(FoodLabelAnalyzer.Decision.FOOD_UNCERTAIN, FoodLabelAnalyzer.analyze(
                List.of(new Label("Food", 0.62)), 0, 0.70).decision());
    }

    @Test
    void cameraCaptureWithoutExifIsNotPenalised() throws Exception {
        ImageFacts f = ImageForensics.inspect(photo(7, "jpg"));
        RiskVerdict camera = ImageRiskScorer.score(f, ImageRiskScorer.Duplicates.none(), true);
        RiskVerdict gallery = ImageRiskScorer.score(f, ImageRiskScorer.Duplicates.none(), false);
        assertEquals(0, camera.score());
        assertTrue(gallery.score() > camera.score());
    }

    @Test
    void genuineIndianFoodPhotosAreNotRejected() {
        // Google often names the cuisine/ingredients, not "Ragi Ball": that must still be accepted
        assertEquals(FoodLabelAnalyzer.Decision.FOOD_VERIFIED, FoodLabelAnalyzer.analyze(
                List.of(new Label("Ingredient", 0.82), new Label("Cuisine", 0.78),
                        new Label("Serveware", 0.80)), 0, 0.50).decision());

        // Only plates and bowls recognised: a person checks it, the photo is NOT rejected as fake
        assertEquals(FoodLabelAnalyzer.Decision.FOOD_UNCERTAIN, FoodLabelAnalyzer.analyze(
                List.of(new Label("Tableware", 0.95), new Label("Bowl", 0.90)), 0, 0.50).decision());

        // Low food confidence is also "check", not "reject"
        assertEquals(FoodLabelAnalyzer.Decision.FOOD_UNCERTAIN, FoodLabelAnalyzer.analyze(
                List.of(new Label("Food", 0.40)), 0, 0.50).decision());

        // Clearly not food is still refused
        assertEquals(FoodLabelAnalyzer.Decision.NOT_FOOD_OTHER, FoodLabelAnalyzer.analyze(
                List.of(new Label("Sky", 0.98), new Label("Mountain", 0.95)), 0, 0.50).decision());
    }

    @Test
    void rejectsPersonDocumentGenericOnlyAndAllowsFoodWithPersonInBackground() {
        // Generic "Food" alone at 64% without specific dish or serveware must NOT pass as verified
        assertEquals(FoodLabelAnalyzer.Decision.FOOD_UNCERTAIN, FoodLabelAnalyzer.analyze(
                List.of(new Label("Food", 0.64)), 0, 0.50).decision());

        // Person selfie / portrait must be rejected as NOT_FOOD_PERSON
        assertEquals(FoodLabelAnalyzer.Decision.NOT_FOOD_PERSON, FoodLabelAnalyzer.analyze(
                List.of(new Label("Person", 0.95), new Label("Face", 0.91), new Label("Selfie", 0.88)), 0, 0.65).decision());

        // Genuine food photo with a person visible in background must still be accepted
        assertEquals(FoodLabelAnalyzer.Decision.FOOD_VERIFIED, FoodLabelAnalyzer.analyze(
                List.of(new Label("Person", 0.82), new Label("Biryani", 0.89), new Label("Dish", 0.91)), 0, 0.65).decision());

        // Certificate / ID card / document must be rejected as NOT_FOOD_DOCUMENT
        assertEquals(FoodLabelAnalyzer.Decision.NOT_FOOD_DOCUMENT, FoodLabelAnalyzer.analyze(
                List.of(new Label("Certificate", 0.90), new Label("Document", 0.88), new Label("Text", 0.93)), 0, 0.65).decision());
        assertEquals(FoodLabelAnalyzer.Decision.NOT_FOOD_DOCUMENT, FoodLabelAnalyzer.analyze(
                List.of(new Label("Identity", 0.85), new Label("Card", 0.84), new Label("Food", 0.55)), 0, 0.65).decision());
    }
}
