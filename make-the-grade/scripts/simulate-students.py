#!/usr/bin/env python3
"""Simulate students taking the scheduled student test on the test day.

Signs in N students from the hardcoded roster (s-001.., four schools of 25, teacher t-N teaches
school-N) through the testing gateway, and has each one request and answer every question as fast
as the Test Taker serves them, all students at once. Each answer returns only after the broker has
confirmed it, so the student-answer queue fills as fast as the Test Taker can accept answers.

--rounds N runs the whole test day N times back to back. A student who signs in again starts the
student test over, so every round publishes every answer again; the Answer Recorder's upsert keeps
one row per student, student test and question.

Standard library only. By default the simulator runs its own `kubectl port-forward` to the testing
gateway and re-establishes it when it drops under load (kubectl port-forward does that), then
retries the request it was making.
"""

import argparse
import http.client
import json
import random
import shutil
import socket
import subprocess
import sys
import threading
import time
from dataclasses import dataclass, field

STUDENTS_PER_SCHOOL = 25
RETRYABLE = (ConnectionError, http.client.HTTPException, socket.timeout, TimeoutError, OSError)


def roster(count):
    """The first `count` students of the deterministic roster."""
    students = []
    for n in range(1, count + 1):
        school = (n - 1) // STUDENTS_PER_SCHOOL + 1
        students.append({"student_id": "s-%03d" % n, "school_id": "school-%d" % school,
                         "teacher_id": "t-%d" % school})
    return students


class PortForward:
    """A kubectl port-forward to the testing gateway that heals itself when it drops."""

    def __init__(self, namespace, service, local_port, remote_port, enabled):
        self.namespace, self.service = namespace, service
        self.local_port, self.remote_port = local_port, remote_port
        self.enabled = enabled
        self.process = None
        self.lock = threading.Lock()
        self.generation = 0
        self.restarts = 0

    def reachable(self):
        try:
            with socket.create_connection(("127.0.0.1", self.local_port), timeout=1):
                return True
        except OSError:
            return False

    def start(self):
        if not self.enabled:
            return
        if self.reachable() and self.process is None:
            print("Using the existing forward on localhost:%d." % self.local_port)
            return
        self._spawn()

    def _spawn(self):
        if shutil.which("kubectl") is None:
            sys.exit("kubectl is not on PATH; start a port-forward yourself and pass --no-port-forward")
        self.process = subprocess.Popen(
            ["kubectl", "-n", self.namespace, "port-forward", "svc/" + self.service,
             "%d:%d" % (self.local_port, self.remote_port)],
            stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        deadline = time.time() + 20
        while time.time() < deadline:
            if self.reachable():
                return
            time.sleep(0.2)
        sys.exit("could not port-forward svc/%s in namespace %s to localhost:%d"
                 % (self.service, self.namespace, self.local_port))

    def heal(self, seen_generation):
        """Called after a connection error: re-establish the forward once per failure wave."""
        if not self.enabled:
            time.sleep(0.5)
            return
        with self.lock:
            if self.generation != seen_generation:
                return
            if self.process is not None and self.process.poll() is None and self.reachable():
                return
            if self.process is not None:
                self.process.kill()
                self.process.wait()
            self.restarts += 1
            print("  the port-forward to %s dropped; re-establishing it (%d)" % (self.service, self.restarts),
                  flush=True)
            self._spawn()
            self.generation += 1

    def stop(self):
        if self.process is not None:
            self.process.terminate()
            try:
                self.process.wait(timeout=5)
            except subprocess.TimeoutExpired:
                self.process.kill()


@dataclass
class Totals:
    sign_ins: int = 0
    answers: int = 0
    finished: int = 0
    retries: int = 0
    failures: list = field(default_factory=list)
    lock: threading.Lock = field(default_factory=threading.Lock)

    def add(self, **counts):
        with self.lock:
            for key, value in counts.items():
                setattr(self, key, getattr(self, key) + value)


class Client:
    """One student's HTTP connection to the gateway; retries through a dropped port-forward."""

    def __init__(self, host, port, forward, totals, attempts=40):
        self.host, self.port = host, port
        self.forward, self.totals = forward, totals
        self.attempts = attempts
        self.conn = None
        self.token = None

    def call(self, method, path, body=None):
        for _ in range(self.attempts):
            generation = self.forward.generation
            try:
                return self._once(method, path, body)
            except RETRYABLE:
                self._reset()
                self.totals.add(retries=1)
                self.forward.heal(generation)
                time.sleep(0.2 + random.random() * 0.3)
        raise RuntimeError("%s %s kept failing to connect" % (method, path))

    def _once(self, method, path, body):
        if self.conn is None:
            self.conn = http.client.HTTPConnection(self.host, self.port, timeout=30)
        headers = {"Content-Type": "application/json", "Accept": "application/json"}
        if self.token:
            headers["Authorization"] = "Bearer " + self.token
        self.conn.request(method, path, body=json.dumps(body) if body is not None else None, headers=headers)
        response = self.conn.getresponse()
        raw = response.read()
        try:
            payload = json.loads(raw) if raw else {}
        except ValueError:
            payload = {"raw": raw.decode("utf-8", "replace")}
        return response.status, payload

    def _reset(self):
        if self.conn is not None:
            self.conn.close()
        self.conn = None


def take_test(client, student, totals, wait_for_test):
    """Sign in and answer every question, forward only. Returns the number of answers submitted."""
    status, body = client.call("POST", "/svc/student-signin-service/sign-in", student)
    if status != 200:
        raise RuntimeError("sign-in failed: HTTP %d from /svc/student-signin-service/sign-in %s" % (status, body))
    client.token = body["token"]
    totals.add(sign_ins=1)
    delivery = next_question(client, wait_for_test)
    submitted = 0
    while delivery.get("status") == "question":
        delivery, accepted = answer(client, delivery)
        submitted += accepted
    totals.add(answers=submitted, finished=1)
    return submitted


def next_question(client, wait_for_test):
    deadline = time.time() + wait_for_test
    while True:
        status, body = client.call("GET", "/svc/test-taker-service/next")
        if status == 200:
            return body
        if status == 409 and time.time() < deadline:
            time.sleep(1)
            continue
        raise RuntimeError("no question: HTTP %d from /svc/test-taker-service/next %s" % (status, body))


def answer(client, question):
    """Submit one answer; returns (next delivery, 1 if this answer was accepted else 0)."""
    choice = random.choice(question["choices"])
    for _ in range(20):
        status, body = client.call("POST", "/svc/test-taker-service/answer",
                                   {"question_id": question["question_id"], "answer": choice})
        if status == 200:
            return body, 1
        if status == 409 and isinstance(body.get("current"), dict) and body["current"]:
            # The answer was accepted before a dropped connection lost its response: carry on.
            return body["current"], 1
        if status in (502, 503, 504):
            time.sleep(0.5)
            continue
        raise RuntimeError("answer refused: HTTP %d from /svc/test-taker-service/answer %s" % (status, body))
    raise RuntimeError("the broker never confirmed an answer for %s" % question["question_id"])


def run_round(students, host, port, forward, totals, wait_for_test):
    def student_thread(student):
        client = Client(host, port, forward, totals)
        try:
            take_test(client, student, totals, wait_for_test)
        except Exception as error:  # noqa: BLE001, a failure is reported in the summary
            with totals.lock:
                totals.failures.append("%s: %s" % (student["student_id"], error))
        finally:
            client._reset()

    threads = [threading.Thread(target=student_thread, args=(s,), daemon=True) for s in students]
    for thread in threads:
        thread.start()
    for thread in threads:
        thread.join()


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--students", type=int, default=100, help="students from the roster, 1..100 (default 100)")
    parser.add_argument("--rounds", type=int, default=1, help="run the test day this many times in a row (default 1)")
    parser.add_argument("--namespace", default="mtg", help="Kubernetes namespace (default mtg)")
    parser.add_argument("--port", type=int, default=8081, help="local port of the testing gateway forward (default 8081)")
    parser.add_argument("--no-port-forward", action="store_true",
                        help="do not run kubectl port-forward; use a gateway already reachable on --port")
    parser.add_argument("--wait-for-test", type=int, default=60,
                        help="seconds to wait for the Test Publisher to load the student test (default 60)")
    parser.add_argument("--seed", type=int, default=None, help="random seed for the chosen answers")
    args = parser.parse_args()
    if not 1 <= args.students <= 100:
        parser.error("--students must be between 1 and 100: the roster holds 100 students")
    random.seed(args.seed)

    forward = PortForward(args.namespace, "testing-gateway", args.port, 8080, not args.no_port_forward)
    forward.start()
    students = roster(args.students)
    totals = Totals()
    print("The test day: %d students, %d round(s), through the testing gateway on localhost:%d"
          % (len(students), args.rounds, args.port), flush=True)
    started = time.time()
    try:
        for round_number in range(1, args.rounds + 1):
            before = totals.answers
            round_start = time.time()
            run_round(students, "127.0.0.1", args.port, forward, totals, args.wait_for_test)
            print("  round %d: %d answers submitted in %.1f s" % (round_number, totals.answers - before,
                                                                  time.time() - round_start), flush=True)
    finally:
        forward.stop()
    elapsed = time.time() - started

    print()
    print("Students:           %d" % len(students))
    print("Sign-ins:           %d" % totals.sign_ins)
    print("Answers submitted:  %d" % totals.answers)
    print("Elapsed:            %.1f s" % elapsed)
    print("Answers per second: %.1f" % (totals.answers / elapsed if elapsed > 0 else 0.0))
    print("Retried requests:   %d (port-forward re-established %d times)" % (totals.retries, forward.restarts))
    if totals.failures:
        print("Students who could not finish: %d" % len(totals.failures))
        for failure in totals.failures[:10]:
            print("  " + failure)
        return 1
    print("Every student finished the student test.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
