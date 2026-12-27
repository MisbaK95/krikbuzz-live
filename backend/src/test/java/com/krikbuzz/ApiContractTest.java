package com.krikbuzz;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.krikbuzz.service.MatchService;
import java.net.URI;
import java.net.http.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.*;
import org.springframework.http.HttpHeaders;
import org.springframework.test.annotation.DirtiesContext;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:${random.uuid};MODE=MySQL;DB_CLOSE_DELAY=-1", "spring.datasource.username=sa",
        "spring.datasource.password=", "app.jwt.secret=test-only-secret-test-only-secret-123",
        "app.gemini.key=", "app.sim.enabled=false", "app.admin.email=admin@test.dev", "app.admin.password=admin-test-pass"})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ApiContractTest {
    @Autowired TestRestTemplate rest;
    @Autowired MatchService matches;
    @LocalServerPort int port;

    ResponseEntity<JsonNode> post(String path, String token, Object body) {
        var headers = new HttpHeaders();
        if (token != null) headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return rest.exchange(path, HttpMethod.POST, new HttpEntity<>(body, headers), JsonNode.class);
    }

    @Test void contract() {
        assertEquals("ok", rest.getForObject("/api/health", JsonNode.class).get("status").asText());
        var signup = post("/api/auth/signup", null, Map.of("email", "f@test.dev", "password", "password123", "name", "Fan"));
        String fan = signup.getBody().get("token").asText();
        var base = "/api/matches/demo";
        var pick = Map.of("innings", 1, "over", 1, "bucket", "6-10");
        assertEquals(401, post(base + "/predictions", null, pick).getStatusCode().value());
        assertEquals(403, post(base + "/simulate", fan, Map.of()).getStatusCode().value());
        assertEquals(200, post(base + "/predictions", fan, pick).getStatusCode().value());
        assertEquals(409, post(base + "/predictions", fan, pick).getStatusCode().value());

        String admin = post("/api/auth/login", null, Map.of("email", "admin@test.dev", "password", "admin-test-pass"))
                .getBody().get("token").asText();
        for (int i = 0; i < 12; i++) assertEquals(200, post(base + "/simulate", admin, Map.of()).getStatusCode().value());
        assertEquals(12, rest.getForObject(base + "/balls?since=0", JsonNode.class).get("balls").size());
        assertEquals(1, rest.getForObject(base + "/leaderboard", JsonNode.class).get("leaderboard").size());
        assertEquals(422, post(base + "/chat", fan, Map.of("text", "you idiot")).getStatusCode().value());
        for (int i = 0; i < 4; i++) assertEquals(200, post(base + "/chat", fan, Map.of("text", "go!")).getStatusCode().value());
        assertEquals(429, post(base + "/chat", fan, Map.of("text", "go!")).getStatusCode().value());
        assertTrue(post(base + "/ask", fan, Map.of("question", "What is the score?")).getBody().get("answer").asText().contains("/"));
    }

    @Test void scorecardSummaryAndErrors() {
        var base = "/api/matches/demo";
        assertTrue(rest.getForObject(base + "/summary", JsonNode.class).get("summary").isNull());
        for (int i = 0; i < 200 && rest.getForObject(base + "/summary", JsonNode.class).get("summary").isNull(); i++)
            matches.bowl("demo");
        assertEquals(3, rest.getForObject(base + "/summary", JsonNode.class).at("/summary/highlights").size());
        assertFalse(rest.getForObject(base + "/scorecard", JsonNode.class).at("/scorecard/innings/0/batting").isEmpty());
        assertEquals(400, rest.getForEntity(base + "/balls?since=abc", JsonNode.class).getStatusCode().value());
        assertEquals(404, rest.getForEntity("/api/matches/nope/chat", JsonNode.class).getStatusCode().value());
    }

    @Test void fiftyClientsReplayThenReceiveLive() throws Exception {
        matches.bowl("demo");
        long last = (long) matches.bowl("demo").get("seq");
        var inboxes = new ArrayList<BlockingQueue<String>>();
        var client = HttpClient.newHttpClient();
        for (int i = 0; i < 50; i++) {
            var inbox = new LinkedBlockingQueue<String>();
            inboxes.add(inbox);
            client.newWebSocketBuilder().buildAsync(URI.create("ws://localhost:" + port + "/ws?matchId=demo&since=" + (last - 1)),
                    new WebSocket.Listener() {
                        final StringBuilder text = new StringBuilder();
                        @Override public CompletionStage<?> onText(WebSocket ws, CharSequence part, boolean done) {
                            text.append(part);
                            if (done) { inbox.add(text.toString()); text.setLength(0); }
                            ws.request(1);
                            return null;
                        }
                    }).get(5, TimeUnit.SECONDS);
        }
        for (var inbox : inboxes) assertTrue(inbox.poll(5, TimeUnit.SECONDS).contains("\"seq\":" + last));
        long next = (long) matches.bowl("demo").get("seq");
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
        for (var inbox : inboxes) {
            String message;
            do {
                message = inbox.poll(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
                assertNotNull(message, "live ball not delivered within 1 s");
            } while (!message.contains("\"type\":\"ball\""));
            assertTrue(message.contains("\"seq\":" + next));
        }
    }
}
