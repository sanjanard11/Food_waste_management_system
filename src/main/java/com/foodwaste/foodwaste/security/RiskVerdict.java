package com.foodwaste.foodwaste.security;

import java.util.List;

/**
 * Result of a fake-user or fake-image check.
 * score  : 0 (clean) .. 100 (almost certainly fake)
 * level  : LOW / MEDIUM / HIGH
 * flags  : human-readable reasons shown to the admin
 */
public record RiskVerdict(int score, String level, List<String> flags, boolean hardBlock) {

    public static RiskVerdict of(int rawScore, List<String> flags,
                                 int mediumAt, int highAt, boolean hardBlock) {
        int s = Math.max(0, Math.min(100, rawScore));
        String level = s >= highAt ? "HIGH" : (s >= mediumAt ? "MEDIUM" : "LOW");
        return new RiskVerdict(s, level, List.copyOf(flags), hardBlock);
    }

    public boolean isHigh() {
        return "HIGH".equals(level);
    }

    public boolean isMedium() {
        return "MEDIUM".equals(level);
    }

    public String flagsText() {
        String text = String.join(" | ", flags);
        return text.length() > 950 ? text.substring(0, 947) + "..." : text;
    }
}
