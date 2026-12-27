package com.krikbuzz.service;

import com.krikbuzz.simulator.CricketEngine;
import com.krikbuzz.simulator.Delivery;
import java.util.*;

/** Full batting and bowling card built only from stored deliveries. */
public final class Scorecard {
    public record Batter(String name, int runs, int balls, int fours, int sixes, boolean out, String dismissal, double strikeRate) {}
    public record Bowler(String name, String overs, int runs, int wickets, double economy) {}
    public record Innings(int innings, String team, int runs, int wickets, String overs, double runRate, int extras,
            List<Batter> batting, List<Bowler> bowling, List<String> fallOfWickets) {}

    private static final class Bat { int runs, balls, fours, sixes; String dismissal; }
    private static final class Bowl { int balls, runs, wickets; }

    /** balls: one game, oldest first. */
    public static List<Innings> of(List<Delivery> balls) {
        var out = new ArrayList<Innings>();
        for (int n = 1; n <= 2; n++) {
            int innings = n;
            var list = balls.stream().filter(d -> d.innings() == innings).toList();
            if (list.isEmpty()) continue;
            var bats = new LinkedHashMap<String, Bat>();
            var bowls = new LinkedHashMap<String, Bowl>();
            var fall = new ArrayList<String>();
            int extras = 0;
            for (Delivery d : list) {
                var bat = bats.computeIfAbsent(d.batter(), k -> new Bat());
                var bowl = bowls.computeIfAbsent(d.bowler(), k -> new Bowl());
                bat.runs += d.runsBat();
                if (!"wide".equals(d.extraType())) bat.balls++;
                if (d.runsBat() == 4) bat.fours++;
                if (d.runsBat() == 6) bat.sixes++;
                extras += d.extras();
                if (d.legal()) bowl.balls++;
                // byes and leg byes are not charged to the bowler
                boolean charged = !"bye".equals(d.extraType()) && !"legbye".equals(d.extraType());
                bowl.runs += d.runsBat() + (charged ? d.extras() : 0);
                if (d.wicket()) {
                    bowl.wickets++;
                    bat.dismissal = "b " + d.bowler();
                    fall.add(d.runs() + "/" + d.wickets() + " " + d.batter() + " (" + CricketEngine.overs(d.legalBalls()) + ")");
                }
            }
            var end = list.get(list.size() - 1);
            out.add(new Innings(innings, CricketEngine.battingTeam(innings), end.runs(), end.wickets(),
                    CricketEngine.overs(end.legalBalls()), CricketEngine.runRate(end.runs(), end.legalBalls()), extras,
                    bats.entrySet().stream().map(e -> {
                        Bat b = e.getValue();
                        double sr = b.balls == 0 ? 0 : Math.round(b.runs * 10000.0 / b.balls) / 100.0;
                        return new Batter(e.getKey(), b.runs, b.balls, b.fours, b.sixes, b.dismissal != null,
                                b.dismissal == null ? "not out" : b.dismissal, sr);
                    }).toList(),
                    bowls.entrySet().stream().map(e -> {
                        Bowl b = e.getValue();
                        return new Bowler(e.getKey(), CricketEngine.overs(b.balls), b.runs, b.wickets,
                                CricketEngine.runRate(b.runs, b.balls));
                    }).toList(),
                    fall));
        }
        return out;
    }

    /** Three highlights of a finished innings, computed from its stored balls. */
    public static List<String> highlights(Innings in, List<Delivery> balls) {
        var top = in.batting().stream().max(Comparator.comparingInt(Batter::runs)).orElseThrow();
        var best = in.bowling().stream()
                .max(Comparator.comparingInt(Bowler::wickets).thenComparing(b -> -b.runs())).orElseThrow();
        var overs = new TreeMap<Integer, Integer>();
        balls.stream().filter(d -> d.innings() == in.innings())
                .forEach(d -> overs.merge(d.over(), d.runsBat() + d.extras(), Integer::sum));
        var big = Collections.max(overs.entrySet(), Map.Entry.comparingByValue());
        return List.of(
                top.name() + " top-scored with " + top.runs() + " off " + top.balls(),
                best.wickets() == 0 ? "No bowler took a wicket"
                        : best.name() + " led the bowling with " + best.wickets() + "/" + best.runs(),
                "Over " + big.getKey() + " was the biggest with " + big.getValue() + " runs");
    }
}
