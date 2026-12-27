package com.krikbuzz.ai;

import com.krikbuzz.simulator.Delivery;
import java.util.Set;
import java.util.regex.Pattern;

/** Rejects generated text that says more than the ball data does. A rejected line keeps the template. */
public final class Grounding {
    private static final Pattern DIGITS = Pattern.compile("\\d+");
    private static final Pattern CLAIMS = Pattern.compile("(?i)\\b(one|two|three|four|five|six|seven|eight|nine|ten|"
            + "twenty|thirty|forty|fifty|hundred|century|half.century|hat.?trick|first|second|third|record|average|"
            + "strike rate|partnership|milestone|career|season|tournament)\\b");
    private static final Set<String> OPENERS = Set.of("A", "An", "And", "As", "But", "No", "Oh", "Out", "OUT", "Just",
            "What", "That", "The", "There", "This", "It", "He", "Big", "Huge", "Gone", "Dot", "Wide", "FOUR", "SIX",
            "Cracking", "Brilliant", "Superb", "Lovely", "Good", "Tidy", "Excellent", "Another", "Wicket", "Boom",
            "Single", "Nothing", "Bang", "Poor", "Great", "Smashed", "Sharp", "Clean");

    public static boolean numbersGrounded(String line, String facts) {
        return DIGITS.matcher(line).results()
                .allMatch(m -> Pattern.compile("\\b" + m.group() + "\\b").matcher(facts).find());
    }

    public static boolean commentary(String line, Delivery d, String facts) {
        if (line.length() > 250 || !numbersGrounded(line, facts)) return false;
        String lower = line.toLowerCase();
        // outcome words must agree with what happened
        if (!d.wicket() && lower.matches(".*\\b(wicket|bowled him|caught|lbw|dismissed|stumped|out!|is out)\\b.*")) return false;
        if (d.wicket() && !lower.matches(".*\\b(wicket|out|gone|dismissed|departs|falls)\\b.*")) return false;
        String claims = lower;
        if (d.runsBat() == 4) claims = claims.replaceAll("\\bfour\\b", "");
        else if (lower.matches(".*\\b(four|boundary)\\b.*")) return false;
        if (d.runsBat() == 6) claims = claims.replaceAll("\\bsix\\b", "");
        else if (lower.matches(".*\\b(six|maximum)\\b.*")) return false;
        if (CLAIMS.matcher(claims).find()) return false;
        // no new names: every capitalised word must come from the facts or be a common opener
        return Pattern.compile("\\b\\p{Lu}[\\p{L}']*").matcher(line).results()
                .map(m -> m.group().replaceAll("'s$", ""))
                .allMatch(w -> OPENERS.contains(w) || facts.contains(w));
    }
}
