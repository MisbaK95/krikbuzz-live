package com.krikbuzz.ai;

import com.krikbuzz.simulator.Delivery;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;

@Service
public class CommentaryService {
    private final GeminiClient gemini;
    // One worker, tiny queue: under load old balls keep their template line instead of building a backlog.
    private final ExecutorService pool = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(3), new ThreadPoolExecutor.DiscardOldestPolicy());
    private final ExecutorService summaries = Executors.newSingleThreadExecutor();

    // spaces out commentary calls so a free-tier quota is not spent on every ball
    @org.springframework.beans.factory.annotation.Value("${app.gemini.commentary-interval-ms:6000}")
    private long intervalMs;
    private volatile long lastCall;

    public CommentaryService(GeminiClient gemini) { this.gemini = gemini; }

    /** The line every ball is stored with, built only from that ball. */
    public static String template(Delivery d) {
        String lead = d.bowler() + " to " + d.batter() + ", ";
        if (d.wicket()) return lead + "OUT! A big wicket falls.";
        if ("wide".equals(d.extraType())) return lead + "wide called.";
        if ("noball".equals(d.extraType())) return lead + "no-ball, " + plural(d.runsBat() + d.extras(), "run") + " added.";
        if (d.extraType() != null)
            return lead + plural(d.extras(), "bye".equals(d.extraType()) ? "bye" : "leg bye") + ".";
        return lead + switch (d.runsBat()) {
            case 0 -> "no run.";
            case 4 -> "FOUR!";
            case 6 -> "SIX! That is huge.";
            default -> plural(d.runsBat(), "run") + ".";
        };
    }

    private static String plural(int n, String word) { return n + " " + word + (n == 1 ? "" : "s"); }

    /** Never blocks the caller. */
    public void enhance(Delivery d, Consumer<String> done) {
        String facts = template(d);
        long now = System.currentTimeMillis();
        if (now - lastCall < intervalMs) return;  // the ball keeps its template line
        lastCall = now;
        pool.execute(() -> gemini.generate("Rewrite this cricket ball description as one lively line under 25 words. "
                        + "Use only the given facts. Add no names, numbers, shot types, field positions or statistics.", facts)
                .map(line -> line.replace('\n', ' '))
                .filter(line -> Grounding.commentary(line, d, facts))
                .ifPresent(done));
    }

    /** One AI sentence for an innings summary; dropped if it contains a number the highlights do not. */
    public void headline(String title, List<String> highlights, Consumer<String> done) {
        String facts = title + ". " + String.join(". ", highlights);
        summaries.execute(() -> gemini.generate("Write one sentence under 35 words summing up this cricket innings. "
                        + "Use only the given facts. Add no other names, numbers or events.", facts)
                .map(line -> line.replace('\n', ' '))
                .filter(line -> line.length() <= 300 && Grounding.numbersGrounded(line, facts))
                .ifPresent(done));
    }
}
