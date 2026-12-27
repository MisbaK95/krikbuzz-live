package com.krikbuzz;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.krikbuzz.ai.*;
import com.krikbuzz.service.*;
import com.krikbuzz.simulator.*;
import com.krikbuzz.websocket.FanChannel;
import java.util.*;
import org.junit.jupiter.api.Test;

class CoreTest {
    @Test void extrasDoNotCountAsLegalBalls() {
        var engine = new CricketEngine();
        var random = new Random(1);
        Delivery prev = null;
        for (int i = 0; i < 2000; i++) {
            var d = engine.next(prev, random);
            int before = prev == null || prev.inningsEnd() ? 0 : prev.legalBalls();
            assertEquals(before + (d.legal() ? 1 : 0), d.legalBalls());
            prev = d;
        }
    }
    @Test void scoringAndRateLimit() {
        assertEquals(10, Scoring.points("6-10", 6));
        assertEquals(3, Scoring.points("11+", 6));
        var limiter = new RateLimiter(5, 10_000);
        for (int i = 0; i < 5; i++) assertTrue(limiter.tryAcquire("a", 0));
        assertFalse(limiter.tryAcquire("a", 1));
    }
    @Test void replayComesBeforeBufferedLiveWithoutDuplicates() {
        var c = new FanChannel(1);
        c.offer(new FanChannel.Msg(3, "3"));
        c.finishReplay(List.of(new FanChannel.Msg(2, "2"), new FanChannel.Msg(3, "3")));
        assertEquals(List.of("2", "3"), List.copyOf(c.queue()));
    }
    @Test void moderationBlocksLocallyAndUsesGemini() {
        var gemini = mock(GeminiClient.class);
        var moderation = new ModerationService(gemini);
        assertTrue(moderation.isAbusive("you idiot"));
        verifyNoInteractions(gemini);
        when(gemini.generate(anyString(), anyString())).thenReturn(Optional.of("BLOCK"));
        assertTrue(moderation.isAbusive("something subtle"));
        when(gemini.generate(anyString(), anyString())).thenReturn(Optional.empty());
        assertFalse(moderation.isAbusive("great shot"));
    }
    @Test void askRefusesPredictions() {
        assertEquals(AskEngine.REFUSAL, new AskEngine().answer(AskEngine.Intent.SCORE, "Who will win?", List.of()));
    }
    @Test void askNeverAnswersAboutSomeoneElse() {
        var engine = new CricketEngine();
        var ball = engine.next(null, new Random(3));
        var ask = new AskEngine();
        String q = "How many wickets did Bumrah take?";
        assertEquals(AskEngine.REFUSAL, ask.answer(ask.classify(q, List.of(ball)), q, List.of(ball)));
        assertTrue(AskEngine.namesStranger(q));
    }
    @Test void commentaryGuardRejectsInventions() {
        var d = new Delivery(1, 1, 1, 0, 0, null, false, 0, 0, 1, 0, false, "Arjun Rane", "Imran Sheikh", 0, 1, 2);
        assertFalse(Grounding.commentary("SIX by Arjun Rane!", d, CommentaryService.template(d)));
        assertTrue(Grounding.commentary("Arjun Rane cannot score off Imran Sheikh.", d, CommentaryService.template(d)));
    }
}
