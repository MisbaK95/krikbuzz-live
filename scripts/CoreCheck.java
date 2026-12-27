import com.krikbuzz.ai.*;
import com.krikbuzz.service.*;
import com.krikbuzz.simulator.*;
import com.krikbuzz.websocket.*;
import java.util.*;
import java.util.concurrent.*;

/** Dependency-free checks of the core rules. Run: scripts/core-check.sh */
public class CoreCheck {
    static int checks;
    static void check(boolean ok, String what) { checks++; if (!ok) throw new AssertionError(what); }

    public static void main(String[] args) throws Exception {
        var engine = new CricketEngine();
        var ask = new AskEngine();
        for (int seed = 0; seed < 200; seed++) {
            var random = new Random(seed);
            Delivery prev = null;
            List<Delivery> game = new ArrayList<>();
            int runs = 0, wickets = 0, legal = 0;
            while (CricketEngine.result(prev) == null) {
                Delivery d = engine.next(prev, random);
                if (prev != null && prev.inningsEnd()) { runs = 0; wickets = 0; legal = 0; }
                runs += d.runsBat() + d.extras(); if (d.legal()) legal++; if (d.wicket()) wickets++;
                check(d.runs() == runs && d.wickets() == wickets && d.legalBalls() == legal, "totals");
                check(legal <= 120 && wickets <= 10 && d.striker() != d.nonStriker(), "limits");
                game.add(d); prev = d;
            }
            check(ask.answer(AskEngine.Intent.SCORE, "score", game).contains(runs + "/" + wickets), "ask score");
            check(engine.next(prev, random).game() == 2, "loops to next game");
            for (var in : Scorecard.of(game)) {
                int bat = in.batting().stream().mapToInt(Scorecard.Batter::runs).sum();
                check(bat + in.extras() == in.runs(), "scorecard: batters + extras = total");
                check(in.bowling().stream().mapToInt(Scorecard.Bowler::wickets).sum() == in.wickets(), "scorecard wickets");
                check(in.fallOfWickets().size() == in.wickets(), "fall of wickets");
                check(Scorecard.highlights(in, game).size() == 3, "three highlights");
            }
        }
        check(Scoring.points("0-5", 5) == 10 && Scoring.points("0-5", 6) == 3 && Scoring.points("0-5", 11) == 0
                && Scoring.points("11+", 10) == 3, "points");
        var limit = new RateLimiter(5, 10_000);
        for (int i = 0; i < 5; i++) check(limit.tryAcquire("u", i), "within limit");
        check(!limit.tryAcquire("u", 9_999) && limit.tryAcquire("u", 10_000), "window");
        check(ask.classify("Who will win?", List.of()) == AskEngine.Intent.UNKNOWN, "refuses prediction");
        check(ask.classify("Who is the top scorer?", List.of()) == AskEngine.Intent.TOP_SCORER, "top scorer");

        askChecks(engine, ask);
        groundingChecks();
        relayChecks();
        String redis = System.getenv("REDIS_PORT");
        if (redis != null) redisChecks(Integer.parseInt(redis));

        // replay/live race: publisher runs while 50 clients join with history snapshots
        List<FanChannel.Msg> store = new CopyOnWriteArrayList<>();
        List<FanChannel> clients = new CopyOnWriteArrayList<>();
        var pool = Executors.newFixedThreadPool(8);
        var publisher = pool.submit(() -> {
            for (long s = 1; s <= 3000; s++) {
                var m = new FanChannel.Msg(s, Long.toString(s));
                store.add(m); clients.forEach(c -> c.offer(m));
            }
        });
        List<Future<?>> joins = new ArrayList<>();
        for (int i = 0; i < 50; i++) joins.add(pool.submit(() -> {
            var c = new FanChannel(0); clients.add(c); c.finishReplay(List.copyOf(store));
        }));
        publisher.get(); for (var j : joins) j.get(); pool.shutdown();
        for (var c : clients) {
            long expected = 1;
            for (String s : c.queue()) check(Long.parseLong(s) == expected++, "gap or duplicate");
            check(expected == 3001, "missing tail");
        }
        System.out.println("CoreCheck passed: " + checks + " assertions");
    }

    static void askChecks(CricketEngine engine, AskEngine ask) {
        var random = new Random(7);
        List<Delivery> game = new ArrayList<>();
        Delivery prev = null;
        for (int i = 0; i < 60; i++) { prev = engine.next(prev, random); game.add(prev); }
        for (String q : new String[]{"What is the score?", "Who is the top scorer?", "Who has scored the most runs?",
                "Top bowler", "What's the run rate?", "How many wickets have fallen?", "How many sixes?", "Extras so far?",
                "Who is batting?", "How many balls are left?", "How many runs in over 2?", "Who got out last?",
                "What is Mumbai's score?", "Arjun Rane runs"})
            check(!ask.answer(ask.classify(q, game), q, game).equals(AskEngine.REFUSAL), "should answer: " + q);
        for (String q : new String[]{"Who will win?", "How many wickets did Bumrah take?", "What is Kohli's score?",
                "What was the score after 3 overs?", "What is the projected score?", "What is Arjun Rane's age?",
                "Who is the captain?", "What is the weather?"})
            check(ask.answer(ask.classify(q, game), q, game).equals(AskEngine.REFUSAL), "should refuse: " + q);
        check(AskEngine.namesStranger("How many wickets did Bumrah take?"), "stranger");
        check(!AskEngine.namesStranger("Tell me how things stand"), "not a stranger");
        check(ask.answer(AskEngine.Intent.SCORE, "What is Chennai's score?", game).contains("not batted"), "team aware");
    }

    static void groundingChecks() {
        var dot = new Delivery(1, 1, 1, 0, 0, null, false, 0, 0, 1, 0, false, "Arjun Rane", "Imran Sheikh", 0, 1, 2);
        String facts = "Imran Sheikh to Arjun Rane, no run.";
        check(Grounding.commentary("Tidy from Imran Sheikh, Arjun Rane cannot score.", dot, facts), "grounded line");
        for (String bad : new String[]{"SIX from Arjun Rane!", "Imran Sheikh takes the wicket!", "Rane brings up fifty",
                "Dot ball, Kohli watches", "That is 4 for Arjun Rane"})
            check(!Grounding.commentary(bad, dot, facts), "must reject: " + bad);
        for (String bad : new String[]{"you idiot", "f u c k off", "b1tch", "fuuuuck", "tu chutiya hai", "मादरचोद", "I will kill you"})
            check(AbuseFilter.matches(bad), "abuse: " + bad);
        for (String ok : new String[]{"what a shot", "Mumbai will smash it", "terrible bowling today", "a b c"})
            check(!AbuseFilter.matches(ok), "banter: " + ok);
    }

    static void relayChecks() {
        var relay = new OrderedRelay();
        var out = new ArrayList<Long>();
        java.util.function.LongFunction<List<FanChannel.Msg>> db = since ->
                java.util.stream.LongStream.rangeClosed(since + 1, 6).mapToObj(s -> new FanChannel.Msg(s, "")).toList();
        for (long s : new long[]{1, 2, 5, 3, 4, 6}) relay.accept(new FanChannel.Msg(s, ""), db, m -> out.add(m.seq()));
        check(out.equals(List.of(1L, 2L, 3L, 4L, 5L, 6L)), "gap filled, no duplicates: " + out);
    }

    /** Two "instances" against a real Redis: run with REDIS_PORT=6379. */
    static void redisChecks(int port) throws Exception {
        var a = new LinkedBlockingQueue<String>();
        var b = new LinkedBlockingQueue<String>();
        try (var one = new RedisBus("127.0.0.1", port, "", a::add); var two = new RedisBus("127.0.0.1", port, "", b::add)) {
            for (int i = 0; i < 100 && !(one.subscribed() && two.subscribed()); i++) Thread.sleep(20);
            check(one.publish("demo\n1\n{\"x\":\"ü ₹\"}"), "published");
            check(a.poll(1, TimeUnit.SECONDS).contains("ü ₹") && b.poll(1, TimeUnit.SECONDS) != null, "both instances receive");
            check(one.lead(5000) && !two.lead(5000) && one.lead(5000), "one simulator leader");
            String key = "u" + System.nanoTime();
            for (int i = 0; i < 5; i++) check((i % 2 == 0 ? one : two).tryAcquire(key, 5, 10_000, 1000 + i), "shared limit allows");
            check(!two.tryAcquire(key, 5, 10_000, 2000), "shared limit blocks the 6th");
        }
        System.out.println("Redis fan-out checks passed");
    }
}
