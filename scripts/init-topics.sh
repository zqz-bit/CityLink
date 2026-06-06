#!/usr/bin/env bash
set -euo pipefail

BOOTSTRAP="${CITYLINK_KAFKA_BOOTSTRAP:-localhost:9092}"
if command -v kafka-topics.sh >/dev/null 2>&1; then
  KAFKA_TOPICS_BIN="kafka-topics.sh"
elif [ -x /opt/kafka/bin/kafka-topics.sh ]; then
  KAFKA_TOPICS_BIN="/opt/kafka/bin/kafka-topics.sh"
else
  echo "kafka-topics.sh not found; run this inside the Kafka container or install Kafka CLI" >&2
  exit 1
fi

TOPICS=(
  flash.claim.accepted
  order.created
  order.paid
  order.expire.requested
  content.story.published
  search.index.venue
  search.index.story
  ai.task.requested
  ai.task.completed
  user.behavior.logged
  notification.send
)

for topic in "${TOPICS[@]}"; do
  "$KAFKA_TOPICS_BIN" --bootstrap-server "$BOOTSTRAP" --create --if-not-exists \
    --topic "$topic" --partitions 3 --replication-factor 1
  "$KAFKA_TOPICS_BIN" --bootstrap-server "$BOOTSTRAP" --create --if-not-exists \
    --topic "$topic.dlt" --partitions 3 --replication-factor 1
done

echo "CityLink topics are ready on $BOOTSTRAP"
