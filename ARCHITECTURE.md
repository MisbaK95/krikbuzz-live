# Architecture

## Diagram
```mermaid
flowchart LR
  subgraph Browser
    UI[React app]
    SW[Service worker]
  end
  subgraph App["Spring Boot instance (1 or more)"]
    API[REST controllers]
    HUB[WebSocket hub]
    SIM[Ball simulator]
    SVC[Match service]
    AI[AI services]
  end
  DB[(MySQL)]
  R[(Redis, optional)]
  G[Gemini API, optional]

  UI -->|HTTPS| API
  HUB -->|balls, chat, leaderboard| UI
  SW -.->|offline app shell and scorecard| UI
  SIM --> SVC
  API --> SVC
  API --> AI
  SVC --> DB
  SVC --> HUB
  SVC --> AI
  AI --> G
  HUB <-->|publish and subscribe| R
  SIM -->|leader lease| R
```

## Life of a ball
1. The simulator ticks every 2.5 seconds. With Redis, only the instance holding the lease bowls.
2. In one transaction the service locks the match row, reads the last ball, creates the next one with a
   template line, saves it and, if the over ended, scores that over's predictions.
3. After the commit the hub publishes the ball, through Redis when it is configured.
4. Each instance queues it for its own sockets. One thread per socket sends, so a slow phone delays only itself.
5. Gemini may rewrite the line later; the new text arrives as a separate `commentary` message.

## Reconnect
```mermaid
sequenceDiagram
  participant C as Client
  participant H as Hub
  participant D as MySQL
  C->>H: connect with since = last seq
  H->>H: register socket and buffer live balls
  H->>D: balls after since
  D-->>H: history
  H-->>C: history, then buffer without duplicates
  H-->>C: live balls
```
Registering before reading is what closes the gap: a ball saved during the read is in the buffer. Across
instances, a jump in `seq` from Redis is filled from MySQL before the newer ball is passed on.

## Data model
Names below are the Java entity fields.

```mermaid
erDiagram
  USER ||--o{ PREDICTION : makes
  USER ||--o{ CHAT_MESSAGE : writes
  MATCH ||--o{ BALL : has
  MATCH ||--o{ PREDICTION : for
  MATCH ||--o{ CHAT_MESSAGE : for
  USER {
    long id PK
    string email UK
    string name
    string passwordHash
    enum role
  }
  MATCH {
    string id PK
    string title
    string teamA
    string teamB
  }
  BALL {
    long id PK
    long seq
    int game
    int innings
    int overNo
    string batter
    string bowler
    int runsBat
    int extras
    string extraType
    boolean wicket
    int totalRuns
    int totalWickets
    int legalBalls
    int target
    boolean inningsEnd
    string commentary
  }
  PREDICTION {
    long id PK
    int game
    int innings
    int overNo
    string bucket
    int points
  }
  CHAT_MESSAGE {
    long id PK
    string userName
    string text
    instant createdAt
  }
```

- `(match, seq)` is unique, so two balls can never share a number.
- `(user, match, game, innings, overNo)` is unique, so a fan gets one prediction per over.
- Each ball also stores the striker, non-striker and next batter, so the simulator resumes after a restart.
- `game` rises each time the demo match starts again.
- The scorecard, summary and Ask answers are calculated from balls, not stored separately.

## Trade-offs
| Choice | Gain | Cost |
|---|---|---|
| Plain WebSocket, no STOMP or Socket.IO | Small protocol that matches the required contract | Replay and reconnect logic is our own |
| Running totals stored on every ball | Instant scoreboard; simple resume | Totals are repeated in each row |
| Database row lock for ball and prediction | An over cannot start while a pick is being saved, on any instance | Writes for a match happen one at a time |
| Publish after commit | Fans never see a ball that was rolled back | A crash in between delays it until replay or the next ball |
| Redis pub/sub rather than a stream or broker | Simple and fast | No delivery guarantee, so gaps are filled from MySQL |
| Small built-in Redis client | No extra dependency | No TLS or connection pool |
| Template line first, AI rewrite later | The feed never waits for the model | Some balls keep the template under load |
| Rules compute Ask answers | Figures come from stored balls | Unusual phrasing is refused |
| Fail open when Gemini moderation is down | Chat keeps working | Only the block list protects it then |
| Predictions scored when the over ends | Leaderboard updates at once | An over cut short is scored on its partial runs |

## Scale: what breaks first at 100,000 fans
Socket memory and outgoing bandwidth on each instance, then MySQL when many fans reconnect together.
The next steps would be more instances behind a load balancer, a cache of recent balls for replay, and the
simulator as its own process.
