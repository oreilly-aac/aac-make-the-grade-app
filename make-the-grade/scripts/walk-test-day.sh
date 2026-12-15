#!/usr/bin/env bash
# Walks the test day the way the book does, step by step:
#   1. An administrator signs in and starts the scheduled test (one scheduled-test message).
#   2. The Test Publisher loads the student test into the Question Answer Cache.
#   3-5. Students sign in and take the student test; the Auto Grader grades every answer; the
#        Answer Recorder writes every graded answer to answers-db (scripts/simulate-students.py).
#   6. The administrator requests the four reports through the admin gateway.
#
# It acts on kubectl's current context. Everything goes through the two gateways, as a browser
# would; only the queue depths come from the brokers' management APIs.
#
# Environment:
#   NAMESPACE       namespace of the release (default mtg)
#   STUDENTS        simulated students, 1..100 (default 100)
#   ROUNDS          test days run back to back by the simulator (default 1)
#   TEST_ID         the scheduled test to start (default year5-math-a)
#   ADMIN_USER      administrator (default admin); ADMIN_PASSWORD (default make-the-grade)
#   DRAIN_TIMEOUT   seconds to wait for student-answer and graded-answer to drain (default 900)
#   PUBLISH_TIMEOUT seconds to wait for the Test Publisher in step 2 (default 60)
#   ADMIN_PORT, TESTING_PORT, ADMIN_BROKER_PORT, TESTING_BROKER_PORT  local ports (8080, 8081, 15672, 15673)
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
NAMESPACE="${NAMESPACE:-mtg}"
STUDENTS="${STUDENTS:-100}"
ROUNDS="${ROUNDS:-1}"
TEST_ID="${TEST_ID:-year5-math-a}"
ADMIN_USER="${ADMIN_USER:-admin}"
ADMIN_PASSWORD="${ADMIN_PASSWORD:-make-the-grade}"
DRAIN_TIMEOUT="${DRAIN_TIMEOUT:-900}"
PUBLISH_TIMEOUT="${PUBLISH_TIMEOUT:-60}"
ADMIN_PORT="${ADMIN_PORT:-8080}"
TESTING_PORT="${TESTING_PORT:-8081}"
ADMIN_BROKER_PORT="${ADMIN_BROKER_PORT:-15672}"
TESTING_BROKER_PORT="${TESTING_BROKER_PORT:-15673}"

for tool in kubectl curl python3; do
  command -v "$tool" >/dev/null || { echo "The test day needs $tool on PATH (scripts/check-prerequisites.sh)."; exit 1; }
done

say() { printf '%s\n' "$*"; }
step() { printf '\n== Step %s\n' "$*"; }
fail() { printf '\nThe test day stopped: %s\n' "$*"; exit 1; }
json() { python3 -c "import json,sys; d=json.load(sys.stdin); print(eval(sys.argv[1], {'d': d}))" "$1"; }

# ---- self-healing port-forwards --------------------------------------------------------------
declare -A PF_PID PF_TARGET
pf_start() { # name target local remote
  local name="$1" target="$2" local_port="$3" remote="$4"
  PF_TARGET[$name]="$target $local_port $remote"
  kubectl -n "$NAMESPACE" port-forward "$target" "$local_port:$remote" >/dev/null 2>&1 &
  PF_PID[$name]=$!
  for _ in $(seq 1 50); do
    if (exec 3<>"/dev/tcp/127.0.0.1/$local_port") 2>/dev/null; then return 0; fi
    sleep 0.2
  done
  fail "could not port-forward $target to localhost:$local_port in namespace $NAMESPACE"
}
pf_heal() { # name: restart the forward if it died or stopped answering
  local name="$1"; read -r target local_port remote <<<"${PF_TARGET[$name]}"
  if kill -0 "${PF_PID[$name]}" 2>/dev/null && (exec 3<>"/dev/tcp/127.0.0.1/$local_port") 2>/dev/null; then
    return 0
  fi
  say "   (the port-forward to $target dropped; re-establishing it)"
  kill "${PF_PID[$name]}" 2>/dev/null; wait "${PF_PID[$name]}" 2>/dev/null
  pf_start "$name" "$target" "$local_port" "$remote"
}
cleanup() { for pid in "${PF_PID[@]}"; do kill "$pid" 2>/dev/null; done; rm -f "$BODY_FILE"; }
trap cleanup EXIT

# http NAME METHOD URL [BODY] [AUTH]: sets HTTP_STATUS and BODY. Called directly, never in $(...),
# so a port-forward it re-establishes stays known. Retries through a dropped port-forward.
HTTP_STATUS=0
BODY=""
BODY_FILE="$(mktemp)"
http() {
  local name="$1" method="$2" url="$3" data="${4:-}" auth="${5:-}" out code
  for _ in $(seq 1 10); do
    local args=(-sS -o "$BODY_FILE" -w '%{http_code}' -X "$method" -H 'Content-Type: application/json' --max-time 60)
    [[ -n "$auth" ]] && args+=(-H "Authorization: $auth")
    [[ -n "$data" ]] && args+=(--data "$data")
    out="$(curl "${args[@]}" "$url" 2>/dev/null)"; code=$?
    if [[ $code -eq 0 ]]; then
      HTTP_STATUS="$out"; BODY="$(<"$BODY_FILE")"; return 0
    fi
    pf_heal "$name"; sleep 1
  done
  HTTP_STATUS=000; BODY=""; return 1
}

ADMIN="http://127.0.0.1:$ADMIN_PORT"
broker_password() { kubectl -n "$NAMESPACE" get secret "$1-credentials" -o jsonpath='{.data.password}' | base64 -d; }

# queue_state BROKER_NAME PORT QUEUE: sets Q_READY, Q_UNACKED and Q_CONSUMERS as read from the broker
# itself (disable_stats=true&enable_queue_totals=true), not from its lagging message statistics,
# so a message published a moment ago is already counted. With statistics disabled a queue does
# not report its consumers, so they are counted from the broker's live consumer list.
queue_state() {
  local broker="$1" port="$2" queue="$3" auth
  auth="Basic $(printf 'mtg:%s' "${BROKER_PASSWORD[$broker]}" | base64 | tr -d '\n')"
  http "$broker" GET "http://127.0.0.1:$port/api/queues/%2F/$queue?disable_stats=true&enable_queue_totals=true" "" "$auth"
  if [[ "$HTTP_STATUS" != 200 ]]; then
    Q_READY=0; Q_UNACKED=0; Q_CONSUMERS=0
    say "   $queue does not exist on $broker yet (HTTP $HTTP_STATUS from its management API)"
    return 1
  fi
  read -r Q_READY Q_UNACKED <<<"$(printf '%s' "$BODY" | json "'%d %d' % (d.get('messages_ready', 0), d.get('messages_unacknowledged', 0))")"
  http "$broker" GET "http://127.0.0.1:$port/api/consumers/%2F" "" "$auth"
  Q_CONSUMERS="$(printf '%s' "$BODY" | json "sum(1 for c in d if c.get('queue', {}).get('name') == '$queue')")"
}
declare -A BROKER_PASSWORD
declare -A CONSUMER_OF=([scheduled-test]="the Test Publisher" [student-answer]="the Auto Grader" [graded-answer]="the Answer Recorder")
describe_queue() { # queue ready unacked consumers
  local queue="$1" ready="$2" unacked="$3" consumers="$4"
  if [[ "$consumers" -eq 0 && $((ready + unacked)) -gt 0 ]]; then
    printf '%s: %d ready, 0 consumers: %s is not running' "$queue" "$ready" "${CONSUMER_OF[$queue]}"
  else
    printf '%s: %d ready, %d in flight, %d consumer(s)' "$queue" "$ready" "$unacked" "$consumers"
  fi
}

say "The test day on context '$(kubectl config current-context)', namespace $NAMESPACE."
kubectl get namespace "$NAMESPACE" >/dev/null 2>&1 || fail "namespace $NAMESPACE does not exist; install the chart first."
pf_start admin svc/admin-gateway "$ADMIN_PORT" 8080
pf_start admin-broker svc/admin-broker "$ADMIN_BROKER_PORT" 15672
pf_start testing-broker svc/testing-broker "$TESTING_BROKER_PORT" 15672
BROKER_PASSWORD[admin-broker]="$(broker_password admin-broker)"
BROKER_PASSWORD[testing-broker]="$(broker_password testing-broker)"

# An earlier test day's answers still in the queues would be recorded during this one and blur
# its count, so they drain first.
wait_for_drain() { # label
  local started=$SECONDS deadline=$((SECONDS + DRAIN_TIMEOUT))
  while :; do
    queue_state testing-broker "$TESTING_BROKER_PORT" student-answer
    sa_ready=$Q_READY; sa_unacked=$Q_UNACKED; sa_consumers=$Q_CONSUMERS
    queue_state testing-broker "$TESTING_BROKER_PORT" graded-answer
    ga_ready=$Q_READY; ga_unacked=$Q_UNACKED; ga_consumers=$Q_CONSUMERS
    if (( sa_ready + sa_unacked + ga_ready + ga_unacked == 0 )); then
      DRAINED_IN=$((SECONDS - started)); return 0
    fi
    say "   $((SECONDS - started))s  $(describe_queue student-answer "$sa_ready" "$sa_unacked" "$sa_consumers");  $(describe_queue graded-answer "$ga_ready" "$ga_unacked" "$ga_consumers")"
    if (( SECONDS > deadline )); then
      fail "$1 did not drain within DRAIN_TIMEOUT=${DRAIN_TIMEOUT}s."
    fi
    sleep 5
  done
}
queue_state testing-broker "$TESTING_BROKER_PORT" student-answer; earlier=$((Q_READY + Q_UNACKED))
queue_state testing-broker "$TESTING_BROKER_PORT" graded-answer; earlier=$((earlier + Q_READY + Q_UNACKED))
if (( earlier > 0 )); then
  say "   $earlier answers from an earlier test day are still queued; letting them drain first (DRAIN_TIMEOUT ${DRAIN_TIMEOUT}s)."
  wait_for_drain "the earlier test day's answers"
fi

# ---- Step 1 ----------------------------------------------------------------------------------
step "1: an administrator signs in and starts the scheduled test"
http admin POST "$ADMIN/svc/admin-signin-service/sign-in" "{\"userid\":\"$ADMIN_USER\",\"password\":\"$ADMIN_PASSWORD\"}"
[[ "$HTTP_STATUS" == 200 ]] || fail "the administrator sign-in failed: HTTP $HTTP_STATUS from /svc/admin-signin-service/sign-in"
TOKEN="Bearer $(printf '%s' "$BODY" | json "d['token']")"
say "   $ADMIN_USER signed in."
http admin GET "$ADMIN/svc/test-admin-service/schedule" "" "$TOKEN"
[[ "$HTTP_STATUS" == 200 ]] || fail "reading the schedule failed: HTTP $HTTP_STATUS from /svc/test-admin-service/schedule"
printf '%s' "$BODY" | python3 -c '
import json,sys
for e in json.load(sys.stdin):
    print("   scheduled: %-16s school year %s on %s%s" % (e["test_id"], e["grade_level"], e["scheduled_date"], " (today)" if e["today"] else ""))'
SINCE="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
sleep 1
http admin POST "$ADMIN/svc/test-admin-service/schedule/$TEST_ID/start" "" "$TOKEN"
[[ "$HTTP_STATUS" == 200 ]] || fail "starting the test day failed: HTTP $HTTP_STATUS from /svc/test-admin-service/schedule/$TEST_ID/start $BODY"
QUESTIONS="$(printf '%s' "$BODY" | json "d['questions']")"
say "   Started $TEST_ID: $QUESTIONS questions published to admin-broker as one scheduled-test message."

# ---- Step 2 ----------------------------------------------------------------------------------
step "2: the Test Publisher loads the student test into the Question Answer Cache"
deadline=$((SECONDS + PUBLISH_TIMEOUT))
while :; do
  queue_state admin-broker "$ADMIN_BROKER_PORT" scheduled-test
  ready=$Q_READY; unacked=$Q_UNACKED; consumers=$Q_CONSUMERS
  say "   $(describe_queue scheduled-test "$ready" "$unacked" "$consumers")"
  if [[ "$ready" -eq 0 && "$unacked" -eq 0 ]]; then break; fi
  if (( SECONDS > deadline )); then
    fail "the scheduled test is still waiting on admin-broker after ${PUBLISH_TIMEOUT}s ($(describe_queue scheduled-test "$ready" "$unacked" "$consumers"))."
  fi
  sleep 2
done
say "   scheduled-test was consumed: the student test is in qa-cache."

# ---- Steps 3 to 5 ----------------------------------------------------------------------------
step "3-5: $STUDENTS students take the student test; the Auto Grader grades; the Answer Recorder records"
python3 "$ROOT/scripts/simulate-students.py" --namespace "$NAMESPACE" --students "$STUDENTS" --rounds "$ROUNDS" --port "$TESTING_PORT" \
  || fail "the student simulator reported students who could not finish."

say ""
say "   Waiting for the brokers to drain (DRAIN_TIMEOUT ${DRAIN_TIMEOUT}s)..."
wait_for_drain "student-answer and graded-answer"
say "   Both queues drained in ${DRAINED_IN}s."

expected=$((STUDENTS * QUESTIONS))
http admin GET "$ADMIN/svc/reporting-service/reports/question?test_id=$TEST_ID&since=$SINCE" "" "$TOKEN"
[[ "$HTTP_STATUS" == 200 ]] || fail "the question report failed: HTTP $HTTP_STATUS from /svc/reporting-service/reports/question"
rows="$(printf '%s' "$BODY" | json "d['answers']")"
say "   answers-db holds $rows rows recorded during this test day for $TEST_ID (expected $STUDENTS students x $QUESTIONS questions = $expected)."
[[ "$rows" -eq "$expected" ]] || fail "answers-db holds $rows rows for this test day, not $expected."

# ---- Step 6 ----------------------------------------------------------------------------------
step "6: the administrator requests the reports through the admin gateway"
for report in student teacher school question; do
  http admin GET "$ADMIN/svc/reporting-service/reports/$report?test_id=$TEST_ID" "" "$TOKEN"
  [[ "$HTTP_STATUS" == 200 ]] || fail "the $report report failed: HTTP $HTTP_STATUS from /svc/reporting-service/reports/$report"
  printf '%s' "$BODY" | python3 -c '
import json, sys
report = json.load(sys.stdin)
rows = report["rows"]
print("\n   %s report (%d rows, %d answers)" % (report["report"].capitalize(), len(rows), report["answers"]))
if not rows:
    sys.exit()
columns = [c for c in rows[0] if c not in ("last_recorded_at",)]
shown = rows if len(rows) <= 12 else rows[:5] + [None] + rows[-5:]
widths = {c: max(len(c), *(len(str(r[c])) for r in rows)) for c in columns}
print("   " + "  ".join(c.ljust(widths[c]) for c in columns))
for r in shown:
    print("   ..." if r is None else "   " + "  ".join(str(r[c]).ljust(widths[c]) for c in columns))'
done

say ""
say "The test day is complete: $STUDENTS students, $ROUNDS round(s), $rows answers recorded and reported."
