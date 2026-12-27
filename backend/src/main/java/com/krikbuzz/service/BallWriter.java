package com.krikbuzz.service;

import com.krikbuzz.entity.Ball;
import com.krikbuzz.repository.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Saving a ball and scoring its over commit together. */
@Component
public class BallWriter {
    private final BallRepository balls;
    private final PredictionRepository predictions;

    public BallWriter(BallRepository balls, PredictionRepository predictions) {
        this.balls = balls; this.predictions = predictions;
    }

    @Transactional
    public boolean write(Ball ball) {
        balls.saveAndFlush(ball);
        if (!ball.delivery().overComplete()) return false;
        String m = ball.match.id;
        int runs = balls.findByMatchIdAndGameAndInningsAndOverNo(m, ball.game, ball.innings, ball.overNo)
                .stream().mapToInt(b -> b.runsBat + b.extras).sum();
        var open = predictions.findByMatchIdAndGameAndInningsAndOverNoAndPointsIsNull(m, ball.game, ball.innings, ball.overNo);
        open.forEach(p -> p.points = Scoring.points(p.bucket, runs));
        return !open.isEmpty();
    }
}
