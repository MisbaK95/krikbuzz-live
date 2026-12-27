package com.krikbuzz.simulator;

import com.krikbuzz.service.MatchService;
import com.krikbuzz.websocket.Hub;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.sim.enabled", havingValue = "true")
public class Simulator {
    private final MatchService matches;
    private final Hub hub;

    public Simulator(MatchService matches, Hub hub) { this.matches = matches; this.hub = hub; }

    @Scheduled(initialDelayString = "${app.sim.delay-ms}", fixedDelayString = "${app.sim.delay-ms}")
    public void tick() {
        try { if (hub.isLeader()) matches.bowl("demo"); }
        catch (RuntimeException e) { LoggerFactory.getLogger(getClass()).error("Ball failed; retrying next tick", e); }
    }
}
