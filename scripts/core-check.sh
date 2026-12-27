#!/usr/bin/env sh
# Compiles and runs the framework-free core with only a JDK.
set -e
cd "$(dirname "$0")/.."
S=backend/src/main/java/com/krikbuzz; OUT=$(mktemp -d)
javac -d "$OUT" $S/simulator/Delivery.java $S/simulator/CricketEngine.java $S/service/Scoring.java \
  $S/service/RateLimiter.java $S/service/Scorecard.java $S/websocket/FanChannel.java \
  $S/websocket/OrderedRelay.java $S/websocket/RedisClient.java $S/websocket/RedisBus.java \
  $S/ai/AskEngine.java $S/ai/Grounding.java $S/ai/AbuseFilter.java scripts/CoreCheck.java
java -cp "$OUT" CoreCheck
