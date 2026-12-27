package com.krikbuzz.simulator;

import java.util.List;
import java.util.Random;

/** Pure T20 scoring rules; no framework dependencies. Teams and players are fictional. */
public final class CricketEngine {
    public static final int BALLS_PER_INNINGS = 120;
    public static final List<String> TEAMS = List.of("Mumbai Monsoon", "Chennai Comets");
    public static final List<List<String>> PLAYERS = List.of(
        List.of("Arjun Rane", "Vivek Shah", "Kabir Menon", "Ishan Kale", "Neel Dsouza", "Rohit Bhave",
                "Sameer Khan", "Tanmay Joshi", "Yash Patil", "Omkar Sawant", "Faiz Ali"),
        List.of("Karthik Raman", "Surya Nair", "Dev Anand", "Pranav Iyer", "Hari Prasad", "Vignesh Kumar",
                "Ashwin Babu", "Mohan Das", "Naveen Raj", "Selva Mani", "Imran Sheikh"));

    public static String battingTeam(int innings) { return TEAMS.get(innings - 1); }
    public static String player(int innings, int index) { return PLAYERS.get(innings - 1).get(index); }
    public static double runRate(int runs, int legalBalls) {
        return legalBalls == 0 ? 0 : Math.round(runs * 600.0 / legalBalls) / 100.0;
    }
    public static String overs(int legalBalls) { return legalBalls / 6 + "." + legalBalls % 6; }

    public Delivery next(Delivery prev, Random random) {
        int game = 1, innings = 1, runs = 0, wickets = 0, balls = 0, target = 0;
        int striker = 0, other = 1, nextBatter = 2;
        if (prev != null && !prev.inningsEnd()) {
            game = prev.game(); innings = prev.innings(); runs = prev.runs(); wickets = prev.wickets();
            balls = prev.legalBalls(); target = prev.target();
            striker = prev.striker(); other = prev.nonStriker(); nextBatter = prev.nextBatter();
        } else if (prev != null && prev.innings() == 1) {
            game = prev.game(); innings = 2; target = prev.runs() + 1;
        } else if (prev != null) {
            game = prev.game() + 1;
        }
        int over = balls / 6 + 1;
        String batter = PLAYERS.get(innings - 1).get(striker);
        String bowler = PLAYERS.get(2 - innings).get(6 + (over - 1) % 5);

        int bat = 0, extras = 0, roll = random.nextInt(100);
        String type = null;
        boolean wicket = false;
        if (roll < 4) { type = "wide"; extras = 1; }
        else if (roll < 6) { type = "noball"; extras = 1; bat = new int[]{0, 1, 4}[random.nextInt(3)]; }
        else if (roll < 9) { type = random.nextBoolean() ? "bye" : "legbye"; extras = 1 + random.nextInt(2); }
        else if (roll < 14) { wicket = true; }
        else {
            int r = random.nextInt(100);
            bat = r < 34 ? 0 : r < 70 ? 1 : r < 80 ? 2 : r < 82 ? 3 : r < 93 ? 4 : 6;
        }
        boolean legal = !"wide".equals(type) && !"noball".equals(type);
        runs += bat + extras;
        if (legal) balls++;
        int ran = ("bye".equals(type) || "legbye".equals(type)) ? extras : bat;
        if (ran % 2 == 1) { int t = striker; striker = other; other = t; }
        if (wicket) {
            wickets++;
            if (wickets < 10) striker = nextBatter++;
        }
        if (legal && balls % 6 == 0) { int t = striker; striker = other; other = t; }
        boolean end = wickets == 10 || balls == BALLS_PER_INNINGS || (target > 0 && runs >= target);
        return new Delivery(game, innings, over, bat, extras, type, wicket, runs, wickets, balls, target,
                end, batter, bowler, striker, other, nextBatter);
    }

    public static String result(Delivery d) {
        if (d == null || d.innings() != 2 || !d.inningsEnd()) return null;
        if (d.runs() >= d.target()) return TEAMS.get(1) + " won by " + (10 - d.wickets()) + " wickets";
        if (d.runs() == d.target() - 1) return "Match tied";
        return TEAMS.get(0) + " won by " + (d.target() - 1 - d.runs()) + " runs";
    }
}
