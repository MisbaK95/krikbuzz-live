package com.krikbuzz.ai;

import com.krikbuzz.service.Scorecard;
import com.krikbuzz.simulator.CricketEngine;
import com.krikbuzz.simulator.Delivery;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Every number in an answer is computed here from stored balls. The LLM may only choose an Intent.
 * A question containing a word this engine does not understand is not answered by rules, so
 * "how many wickets did Kohli take" is never silently answered with the team total.
 */
public final class AskEngine {
    public enum Intent { SCORE, TOP_SCORER, TOP_BOWLER, WICKETS, RUN_RATE, REQUIRED_RATE, OVERS, BALLS_LEFT, BATTING,
        BOWLING, LAST_OVER, OVER_RUNS, LAST_WICKET, FOURS, SIXES, EXTRAS, TARGET, RESULT, PLAYER, UNKNOWN }

    public static final String REFUSAL = "I can't answer that from this match's data. Ask about the score, "
            + "top scorer, top bowler, wickets, run rate, overs, a player, boundaries, extras, target or result.";

    private static final Pattern OUT_OF_SCOPE = Pattern.compile(
            "\\b(will|predict|prediction|projected|should|would|why|weather|yesterday|last match|previous match|career|"
            + "average|history|toss|umpire|partnership|maiden|powerplay|captain|venue|stadium)\\b");

    private static final Set<String> VOCABULARY = new HashSet<>(Arrays.asList(("a about all an and are as at ball balls bat bats batsman "
            + "batsmen batted batter batters batting be been best boundaries boundary bowl bowled bowler bowlers bowling "
            + "bowls by can chase conceded crease current currently did do does doing done economy end extra extras faced "
            + "far fall fell first for four fours from game get gone got had has have he highest hit hits how i in "
            + "innings is it last latest least left let lost made many match me most much name need needed needs now of "
            + "on out over overall overs please previous rate remaining required result run runner runs score scored "
            + "scorer scores second she show situation six sixes so stats strike striker take taken taker takes target "
            + "tell team than that the their them they this till to top total wicket wickets win winner with won yet "
            + "already fallen give show please made making scoring hitting lost down up got current how much "
            + "you up we us whats what which who whom whose").split(" ")));

    public static boolean outOfScope(String q) { return OUT_OF_SCOPE.matcher(q.toLowerCase()).find(); }

    /** True when the question is clearly about someone or something not in this match ("Kohli's wickets"). */
    public static boolean namesStranger(String question) {
        var unknown = unknownWords(question);
        if (unknown.isEmpty()) return false;
        var m = Pattern.compile("(?<!^)\\b[A-Z][a-z]{2,}").matcher(question.strip());
        while (m.find()) if (unknown.contains(m.group().toLowerCase())) return true;
        String q = question.toLowerCase();
        return unknown.stream().anyMatch(w -> has(q, "\\b" + w + "'s\\b") || has(q, "\\b(did|has|does|is) " + w + "\\b"));
    }

    private static List<String> unknownWords(String question) {
        String q = question.toLowerCase().replaceAll("['’]s\\b", "");
        var known = new HashSet<String>();
        CricketEngine.PLAYERS.forEach(t -> t.forEach(n -> known.addAll(List.of(n.toLowerCase().split(" ")))));
        CricketEngine.TEAMS.forEach(n -> known.addAll(List.of(n.toLowerCase().split(" "))));
        return Arrays.stream(q.split("[^\\p{L}]+"))
                .filter(w -> !w.isEmpty() && !VOCABULARY.contains(w) && !known.contains(w)
                        && !w.matches("st|nd|rd|th")).toList();
    }

    public Intent classify(String question, List<Delivery> balls) {
        String q = question.toLowerCase().replaceAll("['’]s\\b", "");
        if (outOfScope(q) || !unknownWords(question).isEmpty()) return Intent.UNKNOWN;
        if (player(q) != null) return Intent.PLAYER;
        if (overNumber(q) > 0) return Intent.OVER_RUNS;
        // any other number ("score after 10 overs") asks for a moment in time we do not answer
        if (has(q.replaceAll("\\b(1st|2nd)\\b", ""), "\\d")) return Intent.UNKNOWN;
        if (has(q, "who (has )?won|\\bresult\\b|\\bwinner\\b")) return Intent.RESULT;
        if (has(q, "required (run )?rate|rate (required|needed)")) return Intent.REQUIRED_RATE;
        if (has(q, "top (run.?)?scorer|highest (run.?)?scorer|most runs|best batt?(er|sman)|(who )?scored (the )?most"))
            return Intent.TOP_SCORER;
        if (has(q, "top bowler|best bowler|most wickets|wicket.?taker")) return Intent.TOP_BOWLER;
        if (has(q, "last wicket|(last|latest) (to get |got )?out|who (got|was) out")) return Intent.LAST_WICKET;
        if (has(q, "(last|previous) over")) return Intent.LAST_OVER;
        if (has(q, "run.?rate")) return Intent.RUN_RATE;
        if (has(q, "balls? (are )?(left|remaining)|how many balls")) return Intent.BALLS_LEFT;
        if (has(q, "wickets?")) return Intent.WICKETS;
        if (has(q, "\\bfours?\\b")) return Intent.FOURS;
        if (has(q, "\\b(six|sixes)\\b")) return Intent.SIXES;
        if (has(q, "\\bextras?\\b")) return Intent.EXTRAS;
        if (has(q, "target|chase|need")) return Intent.TARGET;
        if (has(q, "who.*bowl|current bowler")) return Intent.BOWLING;
        if (has(q, "who.*bat|which team|batting|on strike|at the crease|striker|current batt?(er|sman)")) return Intent.BATTING;
        if (has(q, "\\bscore\\b|how many runs|total|situation")) return Intent.SCORE;
        if (has(q, "overs")) return Intent.OVERS;
        return Intent.UNKNOWN;
    }

    private static boolean has(String q, String regex) { return Pattern.compile(regex).matcher(q).find(); }

    private static int overNumber(String q) {
        Matcher m = Pattern.compile("\\bover (?:number )?(\\d{1,3})\\b|\\b(\\d{1,3})(?:st|nd|rd|th) over\\b").matcher(q);
        return m.find() ? Integer.parseInt(m.group(1) != null ? m.group(1) : m.group(2)) : 0;
    }

    /** A player named in full, or by a first name or surname that only one player has. */
    private static String player(String q) {
        var all = CricketEngine.PLAYERS.stream().flatMap(List::stream).toList();
        for (String name : all) if (has(q, "\\b" + Pattern.quote(name.toLowerCase()) + "\\b")) return name;
        for (String name : all)
            for (String part : name.toLowerCase().split(" "))
                if (has(q, "\\b" + Pattern.quote(part) + "\\b")
                        && all.stream().filter(n -> List.of(n.toLowerCase().split(" ")).contains(part)).count() == 1)
                    return name;
        return null;
    }

    private static int inningsAskedFor(String q, int current) {
        if (has(q, "first innings|1st innings")) return 1;
        if (has(q, "second innings|2nd innings")) return 2;
        boolean one = has(q, "\\b(mumbai|monsoon)\\b"), two = has(q, "\\b(chennai|comets)\\b");
        return one == two ? current : one ? 1 : 2;
    }

    /** balls: the current game, oldest first. */
    public String answer(Intent intent, String question, List<Delivery> balls) {
        if (intent == Intent.UNKNOWN || outOfScope(question)) return REFUSAL;
        if (balls.isEmpty()) return "No balls have been bowled yet.";
        String q = question.toLowerCase().replaceAll("['’]s\\b", "");
        Delivery last = balls.get(balls.size() - 1);
        if (intent == Intent.RESULT) {
            String result = CricketEngine.result(last);
            return result != null ? result + "." : "The match is not finished yet, so there is no result.";
        }
        if (intent == Intent.PLAYER) return playerLine(player(q), q, balls);

        int innings = inningsAskedFor(q, last.innings());
        List<Delivery> in = balls.stream().filter(d -> d.innings() == innings).toList();
        if (in.isEmpty()) return CricketEngine.battingTeam(innings) + " have not batted yet.";
        // "top scorer in the match" spans both innings
        List<Delivery> scope = has(q, "\\b(match|game|overall)\\b") ? balls : in;
        Delivery d = in.get(in.size() - 1);
        String team = CricketEngine.battingTeam(innings);
        String overs = CricketEngine.overs(d.legalBalls());
        int left = CricketEngine.BALLS_PER_INNINGS - d.legalBalls();
        return switch (intent) {
            case SCORE -> team + " are " + d.runs() + "/" + d.wickets() + " after " + overs + " overs.";
            case WICKETS -> team + " have lost " + d.wickets() + " wickets.";
            case RUN_RATE -> team + "'s run rate is " + CricketEngine.runRate(d.runs(), d.legalBalls()) + ".";
            case OVERS -> overs + " overs have been bowled in this innings.";
            case BALLS_LEFT -> left + " balls remain in " + team + "'s innings.";
            case BATTING -> d.inningsEnd() ? team + " batted last; the innings is complete."
                    : team + " are batting. " + CricketEngine.player(innings, d.striker()) + " is on strike, with "
                            + CricketEngine.player(innings, d.nonStriker()) + " at the other end.";
            case BOWLING -> d.inningsEnd() ? "The innings is complete."
                    : d.bowler() + " bowled the latest ball.";
            case TOP_SCORER -> leader(scope, true);
            case TOP_BOWLER -> leader(scope, false);
            case LAST_WICKET -> in.stream().filter(Delivery::wicket).reduce((a, b) -> b)
                    .map(w -> w.batter() + " was the last out, to " + w.bowler() + ", at " + w.runs() + "/" + w.wickets() + ".")
                    .orElse(team + " have not lost a wicket.");
            case LAST_OVER -> {
                int over = in.stream().filter(Delivery::overComplete).mapToInt(Delivery::over).max().orElse(0);
                yield over == 0 ? "No over has been completed yet." : overLine(over, in);
            }
            case OVER_RUNS -> {
                int over = overNumber(q);
                yield in.stream().noneMatch(b -> b.over() == over)
                        ? "Over " + over + " has not been bowled in " + team + "'s innings." : overLine(over, in);
            }
            case FOURS -> team + " have hit " + in.stream().filter(b -> b.runsBat() == 4).count() + " fours.";
            case SIXES -> team + " have hit " + in.stream().filter(b -> b.runsBat() == 6).count() + " sixes.";
            case EXTRAS -> team + " have received " + in.stream().mapToInt(Delivery::extras).sum() + " extras.";
            case TARGET -> d.target() == 0 ? "There is no target in the first innings."
                    : "Target " + d.target() + ". " + team + " need " + Math.max(0, d.target() - d.runs())
                            + " more from " + left + " balls.";
            case REQUIRED_RATE -> d.target() == 0 ? "There is no target in the first innings."
                    : d.inningsEnd() ? "The chase is over."
                    : team + " need " + CricketEngine.runRate(d.target() - d.runs(), left) + " runs per over.";
            case PLAYER, RESULT, UNKNOWN -> REFUSAL;
        };
    }

    private static String overLine(int over, List<Delivery> in) {
        return "Over " + over + " has produced " + in.stream().filter(b -> b.over() == over)
                .mapToInt(b -> b.runsBat() + b.extras()).sum() + " runs.";
    }

    private static String playerLine(String name, String q, List<Delivery> balls) {
        if (name == null) return REFUSAL;
        Scorecard.Batter bat = null;
        Scorecard.Bowler bowl = null;
        for (var in : Scorecard.of(balls)) {
            for (var b : in.batting()) if (b.name().equals(name)) bat = b;
            for (var b : in.bowling()) if (b.name().equals(name)) bowl = b;
        }
        boolean bowlingQ = has(q, "wickets?|economy|conceded|bowl");
        boolean battingQ = has(q, "runs?\\b|score|sixe?s?\\b|fours?\\b|boundar|strike rate|balls|faced|\\bout\\b|bat");
        if (!bowlingQ && !battingQ && !has(q, "stats|doing|how is")) return REFUSAL;
        if (has(q, "conceded")) battingQ = false;
        if (bowlingQ && !battingQ)
            return bowl == null ? name + " has not bowled in this game." : bowlingText(bowl);
        if (battingQ && !bowlingQ)
            return bat == null ? name + " has not batted in this game." : battingText(bat, q);
        var parts = new ArrayList<String>();
        if (bat != null) parts.add(battingText(bat, q));
        if (bowl != null) parts.add(bowlingText(bowl));
        return parts.isEmpty() ? name + " has not batted or bowled in this game." : String.join(" ", parts);
    }

    private static String battingText(Scorecard.Batter b, String q) {
        if (has(q, "sixe?s?\\b")) return b.name() + " has hit " + b.sixes() + " sixes.";
        if (has(q, "fours?\\b")) return b.name() + " has hit " + b.fours() + " fours.";
        if (has(q, "strike rate")) return b.name() + "'s strike rate is " + b.strikeRate() + ".";
        return b.name() + " has " + b.runs() + " runs from " + b.balls() + " balls"
                + (b.out() ? " and is out." : " and is not out.");
    }

    private static String bowlingText(Scorecard.Bowler b) {
        return b.name() + " has " + b.wickets() + " wickets for " + b.runs() + " runs in " + b.overs()
                + " overs (economy " + b.economy() + ").";
    }

    private static String leader(List<Delivery> balls, boolean batting) {
        var totals = new LinkedHashMap<String, Integer>();
        for (Delivery d : balls)
            totals.merge(batting ? d.batter() : d.bowler(), batting ? d.runsBat() : d.wicket() ? 1 : 0, Integer::sum);
        String unit = batting ? "runs" : "wickets";
        int best = Collections.max(totals.values());
        if (best == 0) return "No " + unit + " yet.";
        var names = totals.entrySet().stream().filter(e -> e.getValue() == best).map(Map.Entry::getKey).toList();
        return (batting ? "Top scorer: " : "Top wicket-taker: ") + String.join(" and ", names) + " with " + best + " " + unit + ".";
    }
}
