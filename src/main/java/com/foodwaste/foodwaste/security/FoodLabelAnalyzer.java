package com.foodwaste.foodwaste.security;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Decides, from Google Cloud Vision labels, whether a photo shows FOOD.
 * Pure logic (no network), so it can be unit-tested.
 *
 * What this proves:    Google recognised food in the picture.
 * What it does NOT prove: that the photo was taken by this donor, with this camera,
 *                         or that it is not AI-generated.
 */
public final class FoodLabelAnalyzer {

    public record Label(String description, double score) {
    }

    public enum Decision {
        FOOD_VERIFIED,        // food recognised with enough confidence
        FOOD_UNCERTAIN,       // maybe food - needs a human
        NOT_FOOD_PERSON,      // person-only / selfie / portrait
        NOT_FOOD_DOCUMENT,    // screenshot / document / text
        NOT_FOOD_OTHER,       // landscape, building, object ... no food
        FOUND_ONLINE          // food, but this exact image exists on the web
    }

    public record Analysis(
            Decision decision,
            double foodScore,
            double documentScore,
            double contextScore,
            List<String> foodLabels,
            List<String> topLabels) {
    }

    /** Below this food confidence (and without plate/bowl evidence) the photo is treated as "no food". */
    public static final double UNCERTAIN_BELOW = 0.30;

    private static final Set<String> GENERIC_FOOD_WORDS = Set.of(
            "food", "foods", "cuisine", "ingredient", "ingredients", "recipe", "indian", "asian",
            "cooked", "fried", "grilled", "roasted", "steamed", "boiled", "vegetarian", "vegan");

    // Words that mean "this is food / a dish". Google often describes Indian dishes with generic
    // labels (Food, Dish, Cuisine, Ingredient, Recipe ...) rather than the dish name, so these are broad.
    private static final Set<String> FOOD_WORDS = Set.of(
            "food", "foods", "dish", "cuisine", "meal", "ingredient", "ingredients", "recipe", "snack",
            "dessert", "fruit", "fruits", "vegetable", "vegetables", "produce", "bread", "rice", "curry",
            "soup", "salad", "breakfast", "lunch", "dinner", "brunch", "baked", "cake", "pizza",
            "sandwich", "noodle", "noodles", "pasta", "biryani", "briyani", "dosa", "dosai", "idli",
            "chapati", "chapathi", "roti", "sweet", "sweets", "sauce", "meat", "seafood", "dal", "dhal",
            "pastry", "cookie", "biscuit", "burger", "fries", "egg", "eggs", "chicken", "mutton", "fish",
            "paneer", "sambar", "sambhar", "rasam", "chutney", "pulao", "palav", "pilaf", "khichdi",
            "upma", "paratha", "naan", "samosa", "laddu", "halwa", "poori", "puri", "vada", "vadai",
            "pongal", "bisibele", "thali", "masala", "raita", "lassi", "payasam", "kheer", "kebab",
            "kabab", "tikka", "tandoori", "korma", "uttapam", "pakora", "bonda", "bajji", "ragi",
            "millet", "beverage", "drink", "juice", "legume", "legumes", "lentil", "lentils", "bean",
            "beans", "chickpea", "pulse", "cereal", "grain", "dumpling", "stew", "gravy", "pickle",
            "porridge", "vegetarian", "vegan", "indian", "asian", "fried", "grilled", "roasted",
            "cooked", "steamed", "boiled", "spice", "spices", "seasoning", "condiment", "tiffin",
            "sushi", "wrap", "toast", "cheese", "yogurt", "curd", "butter", "lemon", "coconut", "potato",
            "tomato", "onion", "garlic", "ginger", "chilli", "pepper", "mango", "banana");

    // Weak evidence of a served meal (plates, bowls, spoons ...). Not enough to call it food on its own,
    // but enough to mark uncertain instead of auto-approving.
    private static final Set<String> CONTEXT_WORDS = Set.of(
            "tableware", "dishware", "plate", "plates", "bowl", "bowls", "serveware", "cutlery", "spoon",
            "fork", "platter", "cookware", "bakeware", "ladle", "kitchen", "kitchenware", "cooking",
            "tray", "container", "lunchbox", "bento", "leaf", "tin", "pot", "pan", "wok", "utensil");

    private static final Set<String> DOCUMENT_WORDS = Set.of(
            "text", "font", "document", "screenshot", "paper", "webpage", "website", "handwriting",
            "diagram", "software", "multimedia", "poster", "logo", "brand", "number", "display",
            "interface", "icon", "web", "advertising", "menu", "certificate", "diploma", "card",
            "identity", "id", "aadhaar", "passport", "license", "receipt", "invoice", "ticket",
            "form", "page", "screen", "laptop", "monitor", "phone", "newspaper", "magazine", "badge", "envelope");

    private static final Set<String> PERSON_WORDS = Set.of(
            "person", "human", "face", "selfie", "portrait", "man", "woman", "boy", "girl",
            "child", "people", "headshot", "smile", "hair", "forehead", "chin", "beard", "eyebrow");

    private FoodLabelAnalyzer() {
    }

    /**
     * @param minConfidence food confidence at or above which the photo is accepted outright
     */
    public static Analysis analyze(List<Label> labels, int fullMatchingImages, double minConfidence) {

        double food = 0;
        double specificFood = 0;
        double doc = 0;
        double person = 0;
        double context = 0;
        List<String> foodLabels = new ArrayList<>();

        for (Label l : labels) {
            String d = l.description() == null ? "" : l.description().toLowerCase(Locale.ROOT);
            if (containsWord(d, FOOD_WORDS)) {
                food = Math.max(food, l.score());
                foodLabels.add(l.description() + " " + Math.round(l.score() * 100) + "%");
                if (!containsOnlyWords(d, GENERIC_FOOD_WORDS)) {
                    specificFood = Math.max(specificFood, l.score());
                }
            }
            if (containsWord(d, CONTEXT_WORDS)) {
                context = Math.max(context, l.score());
            }
            if (containsWord(d, DOCUMENT_WORDS)) {
                doc = Math.max(doc, l.score());
            }
            if (containsWord(d, PERSON_WORDS)) {
                person = Math.max(person, l.score());
            }
        }

        List<String> top = labels.stream()
                .sorted(Comparator.comparingDouble(Label::score).reversed())
                .limit(6)
                .map(l -> l.description() + " " + Math.round(l.score() * 100) + "%")
                .toList();

        Decision decision;
        if (doc >= 0.60 && specificFood < 0.70 && (food < 0.75 || doc >= food)) {
            decision = Decision.NOT_FOOD_DOCUMENT;                 // screenshot / document / certificate / ID card
        } else if (person >= 0.65 && specificFood < 0.55 && food < 0.75) {
            decision = Decision.NOT_FOOD_PERSON;                   // person-only / selfie photo without clear food
        } else if (food >= minConfidence) {
            if (doc >= 0.85 && food < 0.85) {
                decision = Decision.NOT_FOOD_DOCUMENT;             // food picture inside a web page / screenshot
            } else if (specificFood == 0 && context == 0 && food < 0.85 && fullMatchingImages == 0) {
                decision = Decision.FOOD_UNCERTAIN;                // generic "food" alone is not proof
            } else if (fullMatchingImages > 0) {
                decision = Decision.FOUND_ONLINE;
            } else {
                decision = Decision.FOOD_VERIFIED;
            }
        } else if (food >= UNCERTAIN_BELOW || context >= 0.70) {
            decision = Decision.FOOD_UNCERTAIN;                    // ambiguous/unclear food evidence
        } else {
            decision = Decision.NOT_FOOD_OTHER;
        }

        return new Analysis(decision, food, doc, context, foodLabels, top);
    }

    private static boolean containsWord(String description, Set<String> words) {
        for (String token : description.split("[^a-z]+")) {
            if (!token.isEmpty() && words.contains(token)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsOnlyWords(String description, Set<String> words) {
        boolean any = false;
        for (String token : description.split("[^a-z]+")) {
            if (!token.isEmpty()) {
                any = true;
                if (!words.contains(token)) {
                    return false;
                }
            }
        }
        return any;
    }
}
