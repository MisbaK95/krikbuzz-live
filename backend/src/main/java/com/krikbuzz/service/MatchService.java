package com.krikbuzz.service;

import com.krikbuzz.ai.CommentaryService;
import com.krikbuzz.entity.Ball;
import com.krikbuzz.entity.Match;
import com.krikbuzz.exception.ApiException;
import com.krikbuzz.repository.*;
import com.krikbuzz.simulator.*;
import com.krikbuzz.websocket.FanChannel;
import com.krikbuzz.websocket.Hub;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.locks.ReentrantLock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class MatchService {
    /** Serialises ball production and prediction submission, so an over cannot start mid-submit. */
    public final ReentrantLock lock = new ReentrantLock();
    private final MatchRepository matches;
    private final BallRepository balls;
    private final PredictionRepository predictions;
    private final BallWriter writer;
    private final CommentaryService commentary;
    private final Hub hub;
    private final TransactionTemplate tx;
    private final Map<String, String> headlines = new java.util.concurrent.ConcurrentHashMap<>();
    private final CricketEngine engine = new CricketEngine();
    private final Random random = new SecureRandom();

    public MatchService(MatchRepository matches, BallRepository balls, PredictionRepository predictions,
            BallWriter writer, CommentaryService commentary, Hub hub, TransactionTemplate tx) {
        this.matches = matches; this.balls = balls; this.predictions = predictions;
        this.writer = writer; this.commentary = commentary; this.hub = hub; this.tx = tx;
        hub.backfillWith((id, since) -> balls(id, since).stream()
                .map(b -> new FanChannel.Msg((long) b.get("seq"), hub.encode(b))).toList());
    }

    public boolean exists(String id) { return matches.existsById(id); }

    public long latestSeq(String matchId) {
        return balls.findTopByMatchIdOrderBySeqDesc(matchId).map(b -> b.seq).orElse(0L);
    }

    public Match require(String id) {
        return matches.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Match not found"));
    }

    private record Bowled(Ball ball, boolean scored) {}

    public Map<String, Object> bowl(String matchId) {
        lock.lock();
        try {
            // commit first, publish after: fans never see a ball that could be rolled back
            var bowled = tx.execute(status -> {
                Match match = lockMatch(matchId);
                var last = balls.findTopByMatchIdOrderBySeqDesc(matchId);
                var delivery = engine.next(last.map(Ball::delivery).orElse(null), random);
                Ball ball = Ball.of(match, last.map(b -> b.seq + 1).orElse(1L), delivery);
                ball.commentary = CommentaryService.template(delivery);
                return new Bowled(ball, writer.write(ball));
            });
            Ball ball = bowled.ball();
            var message = json(matchId, ball);
            hub.publish(matchId, ball.seq, message);
            if (bowled.scored())
                hub.publish(matchId, 0, Map.of("type", "leaderboard", "leaderboard", leaderboard(matchId)));
            if (ball.inningsEnd) announceSummary(matchId, ball);
            // skip the LLM while nobody is watching, to save quota
            if (hub.hasFans(matchId)) commentary.enhance(ball.delivery(), text -> {
                balls.setCommentary(ball.id, text);
                hub.publish(matchId, 0, Map.of("type", "commentary", "seq", ball.seq, "text", text));
            });
            return message;
        } finally {
            lock.unlock();
        }
    }

    /** Must be the first query of a transaction. */
    public Match lockMatch(String id) {
        return matches.lockById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Match not found"));
    }

    public List<Delivery> deliveries(String matchId, int game) {
        return balls.findByMatchIdAndGameOrderBySeq(matchId, game).stream().map(Ball::delivery).toList();
    }

    public Map<String, Object> scorecard(String matchId) {
        var last = balls.findTopByMatchIdOrderBySeqDesc(matchId).orElse(null);
        var out = new LinkedHashMap<String, Object>();
        out.put("game", last == null ? 1 : last.game);
        out.put("innings", last == null ? List.of() : Scorecard.of(deliveries(matchId, last.game)));
        out.put("result", last == null ? null : CricketEngine.result(last.delivery()));
        return out;
    }

    /** Summary of the most recently finished innings, or null. */
    public Map<String, Object> latestSummary(String matchId) {
        return balls.findTopByMatchIdAndInningsEndTrueOrderBySeqDesc(matchId).map(end -> summary(matchId, end)).orElse(null);
    }

    public List<Map<String, Object>> balls(String matchId, long since) {
        return balls.findByMatchIdAndSeqGreaterThanOrderBySeq(matchId, since).stream().map(b -> json(matchId, b)).toList();
    }

    public Map<String, Object> json(String matchId, Ball b) {
        var score = new LinkedHashMap<String, Object>();
        score.put("runs", b.totalRuns);
        score.put("wickets", b.totalWickets);
        score.put("overs", CricketEngine.overs(b.legalBalls));
        score.put("runRate", CricketEngine.runRate(b.totalRuns, b.legalBalls));
        score.put("target", b.target == 0 ? null : b.target);
        var m = new LinkedHashMap<String, Object>();
        m.put("type", "ball");
        m.put("seq", b.seq);
        m.put("matchId", matchId);
        m.put("game", b.game);
        m.put("innings", b.innings);
        m.put("over", b.overNo);
        m.put("batter", b.batter);
        m.put("bowler", b.bowler);
        m.put("runs", b.runsBat + b.extras);
        m.put("runsBat", b.runsBat);
        m.put("extras", b.extras);
        m.put("extraType", b.extraType);
        m.put("wicket", b.wicket);
        m.put("inningsEnd", b.inningsEnd);
        m.put("battingTeam", CricketEngine.battingTeam(b.innings));
        m.put("score", score);
        m.put("result", CricketEngine.result(b.delivery()));
        m.put("commentary", b.commentary);
        return m;
    }

    public List<Map<String, Object>> list() {
        return matches.findAll().stream().map(match -> {
            var m = new LinkedHashMap<String, Object>();
            m.put("id", match.id);
            m.put("title", match.title);
            m.put("teams", List.of(match.teamA, match.teamB));
            m.put("status", "live");
            var last = balls.findTopByMatchIdOrderBySeqDesc(match.id);
            m.put("latestSeq", last.map(b -> b.seq).orElse(0L));
            m.put("latest", last.map(b -> json(match.id, b)).orElse(null));
            return (Map<String, Object>) m;
        }).toList();
    }

    public List<Map<String, Object>> leaderboard(String matchId) {
        var rows = predictions.leaderboard(matchId);
        var out = new ArrayList<Map<String, Object>>();
        for (Object[] r : rows) {
            out.add(Map.of("rank", out.size() + 1, "userId", r[0], "name", r[1], "points", r[2],
                    "predictions", r[3], "exact", r[4]));
            if (out.size() == 50) break;
        }
        return out;
    }

    private Map<String, Object> summary(String matchId, Ball end) {
        var data = deliveries(matchId, end.game);
        var innings = Scorecard.of(data).stream().filter(i -> i.innings() == end.innings).findFirst().orElseThrow();
        var out = new LinkedHashMap<String, Object>();
        out.put("type", "summary");
        out.put("game", end.game);
        out.put("innings", end.innings);
        out.put("title", innings.team() + " finished on " + end.totalRuns + "/" + end.totalWickets);
        out.put("highlights", Scorecard.highlights(innings, data));
        out.put("headline", headlines.get(matchId + ":" + end.seq));
        return out;
    }

    @SuppressWarnings("unchecked")
    private void announceSummary(String matchId, Ball end) {
        var summary = summary(matchId, end);
        hub.publish(matchId, 0, summary);
        commentary.headline((String) summary.get("title"), (List<String>) summary.get("highlights"), text -> {
            if (headlines.size() > 100) headlines.clear();
            headlines.put(matchId + ":" + end.seq, text);
            hub.publish(matchId, 0, summary(matchId, end));
        });
    }
}
