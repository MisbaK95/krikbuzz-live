## Run locally (VS Code + IntelliJ)

Needs JDK 21, Node 20+ and MySQL 8 running on port 3306.

1. Copy `.env.example` to `.env` (this folder). Set `MYSQL_PASSWORD`, `JWT_SECRET` (32+ random characters), `ADMIN_EMAIL`, `ADMIN_PASSWORD` and `GEMINI_API_KEY`.
2. IntelliJ IDEA: open `backend/pom.xml` as a project, run `KrikbuzzApplication` (port 8080).
3. VS Code: open `frontend`, run `npm install`, then `npm run dev`, and visit http://localhost:5173.

Fans sign up in the app. The admin is created at startup from `ADMIN_EMAIL`/`ADMIN_PASSWORD`; log in with those to get the "Bowl next ball" control. Changing the password in `.env` and restarting updates it.

Gemini is optional: on a bad key, wrong model or exhausted quota the app uses built-in fallbacks and logs the reason.

# Krikbuzz Live

Java 21 + Spring Boot 3 + MySQL 8, React + TypeScript + Tailwind, raw WebSocket, optional Gemini.
Teams and players are fictional.

## What was verified
| Item | Status |
|---|---|
| `scripts/core-check.sh`: scoring, scorecard totals, Ask answers and refusals, commentary guard, moderation list, replay/live race with 50 channels | **Run, passed** |
| Redis fan-out, leader lease and shared rate limit against a real `redis-server` (`REDIS_PORT=6379 ./scripts/core-check.sh`) | **Run, passed** |
| Spring/JPA sources | Type-checked against hand-written stand-ins only, **not** the real libraries |
| UI in Chromium at 320, 390 and 1280 px, including offline reload, against a mock backend | Run with a substitute bundler and icon/router shims |
| `mvn verify`, `npm run build`, MySQL, real REST/WebSocket server, Gemini, Docker, load and cluster tests | **Not run** (no package registry access where this was last edited) |

Before submitting, run the commands under Tests and fix anything they report.

## Run with Docker (one URL)
    cp .env.example .env      # set MYSQL_PASSWORD, JWT_SECRET, ADMIN_PASSWORD
    docker compose up --build # http://localhost:8080

## Run locally (JDK 21, Maven, Node 22, MySQL 8)
    cp .env.example .env      # fill in
    set -a; . ./.env; set +a
    cd backend && mvn spring-boot:run
    cd frontend && npm install && npm run dev   # http://localhost:5173
The database and tables are created automatically. `GEMINI_API_KEY` is optional.
The admin account is created at startup from `ADMIN_EMAIL` / `ADMIN_PASSWORD`.

## API
| Method and path | Auth | Notes |
|---|---|---|
| GET /api/health | none | `{"status":"ok"}` |
| POST /api/auth/signup, /login | none | returns `{token,user}`; password 8+ characters |
| GET /api/matches | none | `{matches:[...]}` |
| GET /api/matches/demo/balls?since=seq | none | `{balls:[...]}` |
| POST .../predictions `{innings,over,bucket}` | Bearer | `over` is 1-20; 409 if locked or duplicate |
| GET .../predictions/me | Bearer | your recent picks |
| GET .../scorecard | none | batting, bowling and fall of wickets for the current game |
| GET .../summary | none | last finished innings: 3 highlights and an optional AI headline |
| GET .../leaderboard | none | `{leaderboard:[...]}` |
| GET, POST .../chat `{text}` | POST: Bearer | 422 blocked, 429 limit |
| POST .../ask `{question}` | Bearer | `{answer}` |
| POST .../simulate | admin | bowls one ball now |

WebSocket: `ws://localhost:8080/ws?matchId=demo&since=0`. Omitting `since` means live only.
Message types: `ball`, `commentary`, `chat`, `leaderboard`, `summary`.

## Tests
    ./scripts/core-check.sh
    cd backend && mvn verify                        # uses in-memory H2
    cd frontend && npm ci && npm run build
    node scripts/load-test.mjs http://localhost:8080 50 30

## Features
- Roles `fan` and `admin`, enforced on the server. BCrypt passwords, 12 hour JWT, login attempt limit.
- Every ball is stored with a per-match sequence number. Extras are not legal balls.
- Predictions lock under a database row lock, so this holds across instances.
- Chat: 5 messages per 10 seconds; a local English/Hinglish block list, then Gemini if a key is set.
- AI: every ball gets a line built from that ball; with `GEMINI_API_KEY` it is rewritten in the background and
  rejected if it adds numbers, names or outcomes. Gemini is skipped while nobody is connected.
- Extras: AI innings summary, Redis scale-out, offline scorecard (PWA), wicket alerts while the app is open
  or in a background tab, voice Ask with a spoken reply.

## Scaling to two instances
    docker compose --profile scale up --build     # :8080 and :8081 share MySQL and Redis
    node scripts/cluster-test.mjs
One instance holds a Redis lease and runs the simulator. If Redis drops, each instance serves its own sockets
and fills missing balls from MySQL.

## Deploying for a live link
Use any host that builds the `Dockerfile` and offers MySQL 8 (for example Railway, or a VM running Compose).
Set `MYSQL_URL` (JDBC form), `MYSQL_USERNAME`, `MYSQL_PASSWORD`, `JWT_SECRET`, `ADMIN_EMAIL`, `ADMIN_PASSWORD`,
`GEMINI_API_KEY` and `ALLOWED_ORIGINS` (your public URL). The host must allow WebSockets and must not sleep,
or the demo match stops. Then run `node scripts/load-test.mjs https://your-app 50 30`.

## Walkthrough answers
**How does a reconnecting fan get missed balls?** The client sends its last `seq`. The server registers the
socket first (new messages are buffered), reads `seq > since` from MySQL, queues that history, then the buffer,
dropping any `seq` already queued. Each socket has one queue and one sender thread. A cursor newer than the
database is clamped so a reset cannot silence a client.

**How is the AI stopped from inventing stats?** Ask answers are built in Java from stored balls. Gemini may only
pick a fixed intent label for a question the rules do not recognise; its text is never shown. A question naming
someone not in the match is refused. Commentary must pass a guard on numbers, names and outcome words. The guard
is a filter, not a proof: an unusual invented phrase could still pass.

**What breaks first at 100,000 fans?** Socket memory and outbound bandwidth on each instance, then MySQL replay
queries during a mass reconnect. Next steps: more instances behind a load balancer (Redis fan-out exists), a
recent-ball cache for replay and a separate simulator process. The client already jitters its reconnect delay.

## Known limitations
- The Redis client has no TLS, so use a private-network Redis.
- Ask rate limit and login limit are per instance; only the chat limit is shared through Redis.
- Wicket alerts are browser notifications, not server Web Push: nothing arrives once the app is closed.
- Predictions on overs never bowled (innings ended early) stay unscored.
- Balls are never deleted, so `since=0` replay grows over time. Clear the table before a demo.
- Run-outs, free hits and bowler quotas are not simulated. All wickets are credited to the bowler.
- JWT is kept in localStorage; the schema uses Hibernate auto-update, not migrations.
