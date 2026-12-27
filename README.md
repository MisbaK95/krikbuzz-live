# Krikbuzz Live

A live cricket match centre: ball-by-ball scoring over WebSocket, over predictions, a leaderboard, fan chat
with moderation, and questions answered from match data. The demo match (`id = demo`) runs in a loop.
Teams and players are fictional.

**Stack:** Java 21, Spring Boot 3, MySQL 8, Redis (optional), React 18, TypeScript, Tailwind CSS, Vite,
Gemini (optional). Design notes are in [ARCHITECTURE.md](ARCHITECTURE.md).

## Setup

### Docker (app, MySQL and Redis)
    cp .env.example .env              # fill in the values below
    docker compose up --build         # http://localhost:8080

### Without Docker
Needs JDK 21, Maven, Node 22 and a running MySQL 8.

    cp .env.example .env
    set -a; . ./.env; set +a
    cd backend && mvn spring-boot:run                 # API and WebSocket on :8080

In a second terminal:

    cd frontend && npm install && npm run dev         # http://localhost:5173

The database and tables are created on first start.

## .env.example
    MYSQL_URL="jdbc:mysql://localhost:3306/krikbuzz?createDatabaseIfNotExist=true&allowPublicKeyRetrieval=true&useSSL=false"
    MYSQL_USERNAME=root
    MYSQL_PASSWORD=change-me
    # at least 32 characters; e.g. openssl rand -base64 48
    JWT_SECRET=
    GEMINI_API_KEY=
    GEMINI_MODEL=gemini-3.5-flash-lite
    ADMIN_EMAIL=admin@example.com
    ADMIN_PASSWORD=
    # leave empty for a single instance; Docker Compose sets these itself
    REDIS_HOST=
    REDIS_PORT=
    REDIS_PASSWORD=

| Variable | Required | Purpose |
|---|---|---|
| `MYSQL_URL`, `MYSQL_USERNAME`, `MYSQL_PASSWORD` | Yes | Database connection |
| `JWT_SECRET` | Yes | Signs login tokens; startup fails below 32 bytes |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | For admin | Creates the admin account at startup |
| `GEMINI_API_KEY`, `GEMINI_MODEL` | No | AI commentary, summary headline, moderation, intent mapping |
| `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD` | No | Fan-out across instances |
| `ALLOWED_ORIGINS` | On a live host | Comma-separated browser origins |
| `PORT` | No | HTTP port, default 8080 |

## Test logins
For testing only. Never reuse these passwords elsewhere.

| Role | Email | Password | How it is created |
|---|---|---|---|
| Admin | `admin@example.com` | `Admin@12345` | Put these in `ADMIN_EMAIL` and `ADMIN_PASSWORD` before starting |
| Fan | `fan1@example.com` | `Fan@12345` | Sign up in the app, or run the command below |
| Fan | `fan2@example.com` | `Fan@12345` | Same |

    for n in 1 2; do
      curl -s -X POST http://localhost:8080/api/auth/signup -H 'Content-Type: application/json' \
        -d "{\"email\":\"fan$n@example.com\",\"password\":\"Fan@12345\",\"name\":\"Fan $n\"}"
    done

On a public deployment, use a different admin password and share it privately.

## API
| Method and path | Access | Notes |
|---|---|---|
| `GET /api/health` | Public | `{"status":"ok"}` |
| `POST /api/auth/signup`, `/api/auth/login` | Public | Returns `{token, user}`; password of 8+ characters |
| `GET /api/matches` | Public | `{matches: [...]}` |
| `GET /api/matches/:id/balls?since=seq` | Public | `{balls: [...]}` |
| `GET /api/matches/:id/scorecard`, `/summary` | Public | Current card; last finished innings |
| `GET /api/matches/:id/leaderboard`, `/chat` | Public | Standings; recent messages |
| `POST /api/matches/:id/predictions` `{innings, over, bucket}` | Fan | 409 if locked or repeated |
| `GET /api/matches/:id/predictions/me` | Fan | Your recent picks |
| `POST /api/matches/:id/chat` `{text}` | Fan | 422 blocked, 429 too fast |
| `POST /api/matches/:id/ask` `{question}` | Fan | `{answer}` |
| `POST /api/matches/:id/simulate` | Admin | Bowls one ball |

Send the token as `Authorization: Bearer <token>`. WebSocket: `/ws?matchId=demo&since=<seq>`
(leave out `since` for live only). Message types: `ball`, `commentary`, `chat`, `leaderboard`, `summary`.

## Feature status
"Written" means the code is in the project. "Checked" means it was actually run.

| Requirement | Status | How far it was checked |
|---|---|---|
| M1 Auth and roles | Written | Spring tests not run |
| M2 Live feed and scorecard | Written | Scoring and scorecard totals checked |
| M3 Realtime and replay | Written | Replay ordering checked; real WebSocket load test not run |
| M4 Predictions and leaderboard | Written | Points rules checked; locking and database not run |
| M5 Chat, rate limit, moderation | Written | Limiter and block list checked; Gemini not run |
| M6 AI commentary and Ask | Written | Rule-based answers and guard checked; Gemini not run |
| M7 UI and accessibility | Written | Checked in Chromium with a mock backend; no screen reader test |
| G1 Redis scale-out | Written | Redis client checked on a real server; two app instances not run |
| G2 Innings summary | Written | Highlights checked; AI headline not run |
| Bonus: offline scorecard | Written | Checked in Chromium with a mock backend |
| Bonus: wicket alerts | Written | Not tested; only while the app is open, not server push |
| Bonus: voice Ask | Written | Not tested; depends on browser support |
| Live deployment | Not done | |

`mvn verify`, `npm run build`, Docker, MySQL and the load tests have not yet been run on this version.
Update the table after you run them.

## Tests
    ./scripts/core-check.sh                                   # core rules, JDK only
    REDIS_PORT=6379 ./scripts/core-check.sh                   # also checks Redis (needs a local server)
    cd backend && mvn verify                                  # unit and API tests on in-memory H2
    cd frontend && npm ci && npm run build
    node scripts/load-test.mjs http://localhost:8080 50 30    # 50 WebSocket clients

Two instances:

    docker compose --profile scale up --build                 # :8080 and :8081
    node scripts/cluster-test.mjs                             # after the match has bowled over 20 balls

## AI usage log

### AI inside the product
| Use | Model | What protects it |
|---|---|---|
| Ball commentary | Gemini | Built from one ball; output with unsupported numbers, names or outcomes is dropped |
| Innings headline | Gemini | Dropped if it adds a number |
| Chat moderation | Block list, then Gemini | Message treated as data; if Gemini fails, only the block list applies |
| Ask the match | Rules, then Gemini for intent only | The server computes every figure; model text is never shown |

### AI used to build the project
| Date | Tool | Work done | Checking |
|---|---|---|---|
| 27 Dec 2026 | Claude (Claude Sonnet 5.6) | Audit against the problem statement; backend fixes; scorecard, summary and Redis support; UI redesign; tests; these documents | As listed under Feature status |
| _add date_ | _add any other tool you used_ | _what it did_ | _what you checked yourself_ |

## Known limitations
- With Redis on, Gemini commentary is requested even when no fan is connected, which uses quota.
- If the simulator instance stops, another takes over only after about 7 to 10 seconds.
- The two instances in Compose start close together; if the second fails on an empty database, start it again.
- The Redis client has no TLS. Use Redis on a private network.
- Ask and login limits are per instance; the chat limit is shared through Redis.
- Balls are never deleted, so a replay from `since=0` keeps growing.
- Predictions for overs that are never bowled stay unscored.
- Run-outs, free hits and bowler quotas are not simulated.
- The login token is kept in `localStorage`; the schema is managed by Hibernate, not migrations.
