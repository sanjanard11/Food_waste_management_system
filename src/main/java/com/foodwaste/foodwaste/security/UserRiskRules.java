package com.foodwaste.foodwaste.security;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Rule-based FAKE USER detection. No database, no Spring - pure logic.
 * Every rule adds points; the total is the risk score.
 *   score >= 70  -> HIGH   (account is held for admin review)
 *   score >= 35  -> MEDIUM (account allowed, admin is told to look at it)
 */
public final class UserRiskRules {

    public static final int MEDIUM_AT = 35;
    public static final int HIGH_AT = 70;

    private UserRiskRules() {
    }

    public record Signals(
            String role,
            String name,
            String email,
            String phone,
            boolean honeypotFilled,
            Long formMillis,
            int registrationsFromIpLastHour,
            int registrationsFromIpLast24h,
            boolean phoneAlreadyUsed) {

        public static Signals basic(String role, String name, String email, String phone) {
            return new Signals(role, name, email, phone, false, null, 0, 0, false);
        }
    }

    private static final Set<String> DISPOSABLE_DOMAINS = Set.of(
            "mailinator.com", "guerrillamail.com", "guerrillamail.net", "sharklasers.com",
            "10minutemail.com", "10minutemail.net", "tempmail.com", "temp-mail.org",
            "temp-mail.io", "tempmailo.com", "yopmail.com", "yopmail.net", "trashmail.com",
            "throwawaymail.com", "getnada.com", "dispostable.com", "maildrop.cc",
            "fakeinbox.com", "moakt.com", "emailondeck.com", "mohmal.com", "mintemail.com",
            "spamgourmet.com", "mailnesia.com", "burnermail.io", "discard.email",
            "tmpmail.org", "tmpmail.net", "fakemail.net", "mytemp.email", "inboxkitten.com");

    private static final Set<String> JUNK_WORDS = Set.of(
            "test", "testing", "tester", "fake", "dummy", "asdf", "asdfgh", "asdfghjkl",
            "qwerty", "qwertyuiop", "zxcvbn", "abcd", "abc", "xyz", "xxx", "temp",
            "tempuser", "nobody", "noname", "anonymous", "random", "sample", "spam");

    private static final String[] KEYBOARD_RUNS = {"qwert", "asdfg", "zxcvb", "abcde", "poiuy", "lkjhg"};

    private static final Pattern EMAIL_FORMAT =
            Pattern.compile("^[A-Za-z0-9._%+\\-]{1,64}@([A-Za-z0-9\\-]+\\.)+[A-Za-z]{2,}$");
    private static final Pattern REPEATED_LETTER = Pattern.compile("([A-Za-z])\\1{3,}");
    private static final Pattern URL_LIKE =
            Pattern.compile("(https?:|www\\.|\\.com\\b|\\.net\\b|\\.xyz\\b|\\.ru\\b|\\.in/)", Pattern.CASE_INSENSITIVE);

    public static RiskVerdict evaluate(Signals s) {
        List<String> flags = new ArrayList<>();
        int score = 0;
        boolean hardBlock = false;

        String role = s.role() == null ? "" : s.role().toUpperCase(Locale.ROOT);
        String name = s.name() == null ? "" : s.name().trim();
        String email = s.email() == null ? "" : s.email().trim().toLowerCase(Locale.ROOT);

        // ---------- bot signals ----------
        if (s.honeypotFilled()) {
            score += 70;
            hardBlock = true;
            flags.add("Hidden trap field was filled in (automated bot)");
        }
        if (s.formMillis() != null) {
            if (s.formMillis() < 1500) {
                score += 45;
                flags.add("Registration form submitted in under 1.5 seconds");
            } else if (s.formMillis() < 3000) {
                score += 25;
                flags.add("Registration form submitted unusually fast (under 3 seconds)");
            }
        }
        if (s.registrationsFromIpLastHour() >= 6) {
            score += 60;
            flags.add("6 or more accounts created from the same network in the last hour");
        } else if (s.registrationsFromIpLastHour() >= 3) {
            score += 35;
            flags.add("3 or more accounts created from the same network in the last hour");
        } else if (s.registrationsFromIpLast24h() >= 8) {
            score += 30;
            flags.add("8 or more accounts created from the same network today");
        }

        // ---------- email ----------
        if (!EMAIL_FORMAT.matcher(email).matches()) {
            score += 60;
            flags.add("Email address format is invalid");
        } else {
            int at = email.lastIndexOf('@');
            String local = email.substring(0, at);
            String domain = email.substring(at + 1);

            if (isDisposable(domain)) {
                score += 50;
                flags.add("Disposable / temporary email domain (" + domain + ")");
            }
            if (containsJunkWord(local)) {
                score += 25;
                flags.add("Email looks like a test or placeholder address");
            }
            if (local.length() >= 8 && digitRatio(local) > 0.5) {
                score += 15;
                flags.add("Email name is mostly digits");
            }
            if (local.length() > 30) {
                score += 10;
                flags.add("Unusually long email name");
            }
            if (REPEATED_LETTER.matcher(local).find()) {
                score += 15;
                flags.add("Email name has the same letter repeated 4+ times");
            }
            if (hasLongConsonantRun(local) || hasKeyboardRun(local)) {
                score += 15;
                flags.add("Email name looks like random keyboard typing");
            }
            if (local.contains("+")) {
                score += 8;
                flags.add("Email uses a '+tag' alias");
            }
            if ((domain.equals("gmail.com") || domain.equals("googlemail.com"))
                    && count(local, '.') >= 4) {
                score += 8;
                flags.add("Gmail address padded with many dots (alias trick)");
            }
        }

        // ---------- name ----------
        if (name.length() < 2) {
            score += 30;
            flags.add("Name is missing or only one character");
        } else {
            if (URL_LIKE.matcher(name).find()) {
                score += 40;
                flags.add("Name contains a web address (spam pattern)");
            }
            if (REPEATED_LETTER.matcher(name).find()) {
                score += 25;
                flags.add("Name has the same letter repeated 4+ times");
            }
            if (nameLooksLikeMash(name)) {
                score += 25;
                flags.add("Name looks like random keyboard typing");
            }
            if (containsJunkWord(name)) {
                score += 25;
                flags.add("Name looks like a test or placeholder name");
            }
            long digits = name.chars().filter(Character::isDigit).count();
            boolean digitHeavy = role.equals("NGO")
                    ? digits > 0 && (double) digits / name.length() > 0.4
                    : digits > 0;
            if (digitHeavy) {
                score += 10;
                flags.add("Name contains numbers");
            }
        }

        // ---------- phone (optional field) ----------
        String phone = normalizePhone(s.phone());
        if (!phone.isEmpty()) {
            if (!phone.matches("^[6-9]\\d{9}$")) {
                score += 25;
                flags.add("Phone number is not a valid 10-digit mobile number");
            }
            if (allSameDigit(phone) || longestStep(phone) >= 8) {
                score += 30;
                flags.add("Phone number is a repeated or sequential pattern");
            }
            if (s.phoneAlreadyUsed()) {
                score += 30;
                flags.add("Phone number is already used by another account");
            }
        }

        return RiskVerdict.of(score, flags, MEDIUM_AT, HIGH_AT, hardBlock);
    }

    // ------------------------------------------------------------------
    // helpers (package-visible so they can be unit-tested)
    // ------------------------------------------------------------------

    public static String normalizePhone(String raw) {
        if (raw == null) {
            return "";
        }
        String d = raw.replaceAll("\\D", "");
        if (d.length() == 12 && d.startsWith("91")) {
            d = d.substring(2);
        } else if (d.length() == 11 && d.startsWith("0")) {
            d = d.substring(1);
        }
        return d;
    }

    static boolean isDisposable(String domain) {
        for (String d : DISPOSABLE_DOMAINS) {
            if (domain.equals(d) || domain.endsWith("." + d)) {
                return true;
            }
        }
        return false;
    }

    static boolean containsJunkWord(String text) {
        for (String token : text.toLowerCase(Locale.ROOT).split("[^a-z]+")) {
            if (!token.isEmpty() && JUNK_WORDS.contains(token)) {
                return true;
            }
        }
        return false;
    }

    static boolean hasKeyboardRun(String text) {
        String t = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
        for (String run : KEYBOARD_RUNS) {
            if (t.contains(run)) {
                return true;
            }
        }
        return false;
    }

    /** 6+ consonants in a row (e.g. "xkcdqzp"). Skips ALL-CAPS acronyms such as "NSSCRC". */
    static boolean hasLongConsonantRun(String text) {
        for (String token : text.split("[^A-Za-z]+")) {
            if (token.length() < 6) {
                continue;
            }
            if (token.equals(token.toUpperCase(Locale.ROOT)) && token.length() <= 8) {
                continue;
            }
            int run = 0;
            for (char c : token.toLowerCase(Locale.ROOT).toCharArray()) {
                if ("aeiou".indexOf(c) >= 0) {
                    run = 0;
                } else {
                    run++;
                    if (run >= 6) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    static boolean nameLooksLikeMash(String name) {
        return hasLongConsonantRun(name) || hasKeyboardRun(name);
    }

    static double digitRatio(String text) {
        if (text.isEmpty()) {
            return 0;
        }
        long digits = text.chars().filter(Character::isDigit).count();
        return (double) digits / text.length();
    }

    static int count(String text, char c) {
        int n = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == c) {
                n++;
            }
        }
        return n;
    }

    static boolean allSameDigit(String digits) {
        return digits.length() >= 8 && digits.chars().distinct().count() <= 2
                || (!digits.isEmpty() && digits.chars().distinct().count() == 1);
    }

    /** Longest run where each digit is +1 or -1 from the previous one (1234567, 9876543). */
    static int longestStep(String digits) {
        int best = 1;
        int run = 1;
        int dir = 0;
        for (int i = 1; i < digits.length(); i++) {
            int diff = digits.charAt(i) - digits.charAt(i - 1);
            if (diff == 1 || diff == -1) {
                run = (diff == dir) ? run + 1 : 2;
                dir = diff;
            } else {
                run = 1;
                dir = 0;
            }
            best = Math.max(best, run);
        }
        return best;
    }
}
