package com.krikbuzz.websocket;

import com.krikbuzz.service.MatchService;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.*;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

@Configuration
@EnableWebSocket
public class SocketConfig implements WebSocketConfigurer {
    private final Hub hub;
    private final MatchService matches;

    public SocketConfig(Hub hub, MatchService matches) { this.hub = hub; this.matches = matches; }

    @Override public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(new TextWebSocketHandler() {
            @Override public void afterConnectionEstablished(WebSocketSession session) throws Exception {
                var query = UriComponentsBuilder.fromUri(session.getUri()).build().getQueryParams();
                String matchId = query.getFirst("matchId");
                String since = query.getFirst("since");
                if (matchId == null || !matches.exists(matchId) || (since != null && !since.matches("\\d{1,18}"))) {
                    session.close(CloseStatus.BAD_DATA);
                    return;
                }
                // a cursor ahead of the database (e.g. after a reset) must not silence the live feed
                long from = since == null ? 0 : Math.min(Long.parseLong(since), matches.latestSeq(matchId));
                var channel = hub.add(matchId, session, from);
                // no since parameter = live only
                try {
                    channel.finishReplay(since == null ? java.util.List.of() : matches.balls(matchId, from).stream()
                            .map(b -> new FanChannel.Msg((long) b.get("seq"), hub.encode(b))).toList());
                } catch (RuntimeException e) {
                    hub.drop(session);  // the client reconnects and asks again
                }
            }
            @Override public void afterConnectionClosed(WebSocketSession session, CloseStatus status) { hub.drop(session); }
            @Override public void handleTransportError(WebSocketSession session, Throwable error) { hub.drop(session); }
        }, "/ws").setAllowedOriginPatterns("*");  // public read-only feed; no cookies
    }
}
