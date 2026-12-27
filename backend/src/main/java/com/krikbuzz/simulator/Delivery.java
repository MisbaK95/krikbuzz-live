package com.krikbuzz.simulator;

/** One ball plus the match state after it. The latest Delivery is all the engine needs to resume. */
public record Delivery(int game, int innings, int over, int runsBat, int extras, String extraType,
        boolean wicket, int runs, int wickets, int legalBalls, int target, boolean inningsEnd,
        String batter, String bowler, int striker, int nonStriker, int nextBatter) {
    public boolean legal() { return !"wide".equals(extraType) && !"noball".equals(extraType); }
    public boolean overComplete() { return inningsEnd || (legal() && legalBalls % 6 == 0); }
}
