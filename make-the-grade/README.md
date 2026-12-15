# Make the Grade

## Prerequisites

Start here, before installing anything. This first command only observes your machine and your
cluster, changes nothing, and tells you what is missing:

```bash
scripts/check-prerequisites.sh
```

It acts on **kubectl's current context**, which it prints. Everything in this README acts on that
same cluster, so point `KUBECONFIG` or the current context (`kubectl config use-context <name>`) at
the cluster you mean before installing. It prints one line per item (`ok`, `missing`,
`not responding` or `skipped`, with the reason), exits 0 when tier 1 passes, and closes with one
sentence saying whether the demonstration should work. `--quiet` prints only the failures.

**1. Required to install and run**

| Tool | Install |
|------|---------|
| `kubectl` | https://kubernetes.io/docs/tasks/tools/ |
| Helm | https://helm.sh/docs/intro/install/ |
| A local Kubernetes (1.29 or later), for example kind, minikube, k3d or Docker Desktop | https://kind.sigs.k8s.io/docs/user/quick-start/#installation, https://minikube.sigs.k8s.io/docs/start/, https://k3d.io/#installation, https://docs.docker.com/desktop/features/kubernetes/ |
| `python3` (the walk script and the student simulator; standard library only) | https://www.python.org/downloads/ |
| `curl` (the walk script) | https://curl.se/download.html |

The published images mean nothing has to be built: `helm install` pulls them.

**2. Required only to build your own images**

| Tool | Install |
|------|---------|
| Docker (a running daemon) | https://docs.docker.com/get-started/get-docker/ |
| The `pack` CLI (Cloud Native Buildpacks) | https://buildpacks.io/docs/for-platform-operators/how-to/integrate-ci/pack/ |

Images are built with Buildpacks, so the host needs no JDK, Maven or Node: the Paketo builder
compiles everything inside its own containers.

**3. Only for the fitness functions that observe runtime behavior: the mesh and the observability stack**

The dashboard, the end-to-end traces and the runtime fitness functions need Istio, the Prometheus
Operator (kube-prometheus-stack) with Grafana, and Tempo. **Follow
[`../kubernetes-setup/README.md`](../kubernetes-setup/README.md)**, the single ordered walkthrough of
those installs, with the values files this chart assumes. The application builds, deploys and
runs correctly without any of them; observability is wired, not required.

Nothing in this repository installs Istio. Its own instructions are at
https://istio.io/latest/docs/setup/getting-started/#install; these instructions assume the `demo`
profile, and `default` also works.

New to Kubernetes, Helm or Istio? The repository's root README and `../kubernetes-setup/README.md`
start with a short note on where to learn them: the O'Reilly book *Kubernetes: Up and Running*
and interactive labs on the basics, Helm, Istio, and Prometheus with Grafana. A shared cluster
has its own rules (Pod Security, a scoped mesh, its CNI, an existing Prometheus);
`../kubernetes-setup/README.md` lists what to check before installing.

## About

Make the Grade is a standardized-testing system for an education authority's public and private
schools: students in school years three through twelve take a timed student test in a web
application, every answer is graded and recorded, and administrators maintain student tests,
schedule them and read reports afterwards.

It is built from an Architecture Definition Language (ADL) specification: eight independently
deployable Java services in two business domains and two architecture quanta, an Administration
Quantum that owns both PostgreSQL databases and a Testing Quantum that owns a Valkey cache, joined
only by message brokers (one RabbitMQ broker per quantum), with two React user interfaces, deployed
to Kubernetes with Istio. The static half of the ADL is checked by the build (`./mvnw verify`); the
runtime half is checked by a separate fitness repository that observes the running system.

## Where this sits

This tree is the `make-the-grade/` directory of its repository, beside two hand-maintained
directories. This README is hand-maintained too: the generator writes the code to match it.

```
prompts/              the prompt that generated make-the-grade/ (except this README)
kubernetes-setup/     the cluster layers: Istio, kube-prometheus-stack, Tempo (one ordered walkthrough)
make-the-grade/       this tree
  admin/              the Administration domain: admin-signin-service, test-admin-service, reporting-service
  testing/            the Testing domain: student-signin-service, test-publisher-service,
                      test-taker-service, auto-grader-service, answer-recorder-service
  architecture-fitness/   the static half of the ADL as build tests (./mvnw verify)
  gateways/           admin-gateway (Admin UI) and testing-gateway (Student UI), nginx + React
  contracts/          AsyncAPI schemas of the three event contracts, and their released versions
  charts/mtg/         the Helm umbrella chart
  scripts/            build, load, prerequisite check, test day walk, simulator, red build demo
```

The source layout mirrors the ADL: each domain is a directory named by its `AS` value, each service
a Maven module under it, and each component a Java package under the service's root package
(`mtg.<domain>.<service>`, for example `mtg.testing.autograder.grade`). The only other package in
a service is `app`, which holds the Spring Boot application class and configuration.

## What gets deployed

The chart installs 15 Deployments into the namespace `mtg`:

| Quantum | Deployment | What it does |
|---------|-----------|--------------|
| Administration | `admin-signin-service` | Signs in the two administrators (from `test-db`) and issues a session token |
| Administration | `test-admin-service` | Test Maintenance and Test Scheduling over `test-db`; starting the test day publishes the whole student test as one `scheduled-test` message to `admin-broker` |
| Administration | `reporting-service` | Student, teacher, school and question reports from `answers-db`, reached through `admin-gateway` |
| Administration | `answer-recorder-service` | Testing domain, Administration Quantum: reads `graded-answer` from `testing-broker` and upserts it into `answers-db` |
| Administration | `admin-gateway` | nginx: the Admin UI and the same-origin `/svc/...` forwards to the Administration services |
| Administration | `test-db`, `answers-db` | PostgreSQL, each its own instance with its own credentials |
| Administration | `admin-broker` | RabbitMQ: exchange `mtg.admin`, queue `scheduled-test` |
| Testing | `student-signin-service` | Signs in students against a hardcoded roster; reads no database |
| Testing | `test-publisher-service` | Reads `scheduled-test` from `admin-broker` and fills `qa-cache` |
| Testing | `test-taker-service` | Serves questions from `qa-cache`, forward only; publishes `student-answer` and returns the next question only after the broker confirms it |
| Testing | `auto-grader-service` | Grades `student-answer` against `qa-cache`, publishes `graded-answer` |
| Testing | `testing-gateway` | nginx: the Student UI and the forwards to the Testing services |
| Testing | `qa-cache` | Valkey, the Question Answer Cache |
| Testing | `testing-broker` | RabbitMQ: exchange `mtg.testing`, queues `student-answer` and `graded-answer` |

Two edges cross between the quanta, both a consumer reading the other quantum's broker: the Test
Publisher reads `scheduled-test` from `admin-broker`, and the Answer Recorder reads
`graded-answer` from `testing-broker`. Each quantum publishes only to its own broker. The one
synchronous hop is `admin-gateway` forwarding `/svc/reporting-service/...` to Reporting, inside
the Administration Quantum.

Every service publishes what it reaches in the same three environment variables, so the
boundaries can be checked by machine: `DB_URL` (`postgresql://test-db:5432/test` or
`postgresql://answers-db:5432/answers`), `CACHE_URL` (`redis://qa-cache:6379`) and `BROKER_URL`
(`amqp://admin-broker:5672` or `amqp://testing-broker:5672`). A service that does not reach one of
them does not set it.

## Install from the published images

```bash
kubectl get namespace mtg >/dev/null 2>&1 || kubectl create namespace mtg
# Optional, for the mesh (tier 3): sidecar injection
kubectl label namespace mtg istio-injection=enabled --overwrite
helm upgrade --install mtg charts/mtg -n mtg
kubectl -n mtg rollout status deploy --timeout=5m
```

The images default to `ghcr.io/oreilly-aac/mtg-<name>:latest` with `pullPolicy: Always`.
`rollout status` waits for all 15 Deployments and exits when every one is available; each line it
prints ends in `successfully rolled out`. Under Istio every pod shows `2/2` in
`kubectl -n mtg get pods` (the service and its sidecar); without Istio, `1/1`.

To keep the authority's calendar, set its time zone (an IANA name; default `UTC`). Every "today"
the system computes (the seeded schedule, scheduling a student test for today) uses it:

```bash
helm upgrade --install mtg charts/mtg -n mtg --set global.timeZone=America/New_York
kubectl -n mtg rollout status deploy --timeout=5m
```

For a private registry, create a pull secret in the namespace and name it in
`global.image.pullSecret`; every Deployment then lists it under `imagePullSecrets`.

## Build your own images

`scripts/build-images.sh` builds all ten images (eight services, two gateways) with `pack` and the
Paketo base builder: the Java buildpack compiles each Maven module inside the builder, and the web
servers buildpack builds each React UI and serves it with nginx. There are no Dockerfiles.

```bash
scripts/build-images.sh --list          # the ten image names
scripts/build-images.sh                 # builds local/mtg-<name>:latest
```

It reads `REGISTRY` (a registry prefix; unset means the registry-less `local/`), `IMAGE_TAG`
(default `latest`) and `PUSH` (`1` pushes after building). Given image names from `--list`, it
builds only those. The Java version comes from `.java-version`.

Every local Kubernetes needs an explicit load step, because the cluster runs its own container
runtime. For kind, minikube and k3d, `scripts/load-images.sh` detects the distribution from the
current context and loads the images, then install with the local images:

```bash
scripts/load-images.sh
kubectl get namespace mtg >/dev/null 2>&1 || kubectl create namespace mtg
helm upgrade --install mtg charts/mtg -n mtg \
  --set global.image.registry=local --set global.image.pullPolicy=IfNotPresent
kubectl -n mtg rollout status deploy --timeout=5m
```

**Docker Desktop** runs its own containerd and keeps serving a stale copy of a tag it has already
pulled under `IfNotPresent`, so rebuilding `latest` changes nothing in the cluster. Push to a local
registry under a fresh tag for every build:

```bash
docker run -d --restart=always -p 127.0.0.1:5001:5000 --name mtg-registry registry:2
export REGISTRY=localhost:5001 IMAGE_TAG=dev-$(date +%Y%m%d%H%M%S) PUSH=1
scripts/build-images.sh
kubectl get namespace mtg >/dev/null 2>&1 || kubectl create namespace mtg
helm upgrade --install mtg charts/mtg -n mtg --set global.image.registry=$REGISTRY \
  --set global.image.tag=$IMAGE_TAG --set global.image.pullPolicy=IfNotPresent
kubectl -n mtg rollout status deploy --timeout=5m
```

## Use the two UIs

Each UI is reached by port-forwarding only its gateway. Run these in the background:

```bash
kubectl -n mtg port-forward svc/admin-gateway 8080:8080 &     # Admin UI: http://localhost:8080
kubectl -n mtg port-forward svc/testing-gateway 8081:8080 &   # Student UI: http://localhost:8081
```

Each prints `Forwarding from 127.0.0.1:...` when it is ready. Then:

1. In the Admin UI, sign in as `admin` (or `proctor`), password `make-the-grade`.
2. **Tests** lists both seeded student tests with their questions and answer keys.
3. **Schedule** lists the scheduled tests; `year5-math-a` is scheduled for today and
   `year5-science-a` is not (schedule it from the same screen). Pick the student test in the
   dropdown and press **Start test day**: one `scheduled-test` message carries the whole student
   test to the Testing Quantum.
4. In the Student UI, sign in with a student id, school id and teacher id from the roster:
   `s-001` to `s-025` are `school-1` with teacher `t-1`, `s-026` to `s-050` are `school-2` and
   `t-2`, `s-051` to `s-075` are `school-3` and `t-3`, `s-076` to `s-100` are `school-4` and `t-4`.
   Answer the questions one at a time (there is no way back) until the finished screen.
5. Back in the Admin UI, **Reports** fetches the student, teacher, school and question reports.

Light is the default theme. Dark is reachable three ways: the toggle in each UI's header (kept in
`localStorage`), `?theme=dark` on any page (wins for that load), or the chart value
`global.ui.theme=dark`. Instants (when a test day started, when an answer was recorded) are shown
in your browser's time zone with its abbreviation; calendar dates are shown as stored.

## Walk the test day

```bash
scripts/walk-test-day.sh
```

It walks the test day the way the book does, step by step, and exits 0 when the day is complete.
If an earlier test day's answers are still queued, it first lets them drain and says so, so that
this day's count is this day's alone.

1. An administrator signs in through `admin-gateway` and starts `year5-math-a`.
2. It waits for the Test Publisher to consume `scheduled-test`, reading the queue from the broker
   itself (`?disable_stats=true&enable_queue_totals=true`), so a message published a moment ago is
   seen. With no Test Publisher running it stops here and says so:
   `scheduled-test: 1 ready, 0 consumers: the Test Publisher is not running`.
3. to 5. It runs the student simulator (100 students), then waits for `student-answer` and
   `graded-answer` to drain, printing each queue's depth beside its consumer count every few
   seconds. A queue with no consumer is named as such, for example
   `graded-answer: 500 ready, 0 consumers: the Answer Recorder is not running`.
   It then counts the rows recorded during this test day (not the table total left by earlier
   days) and checks it equals students times questions.
6. It requests the four reports through the admin gateway and prints them.

It manages its own port-forwards (admin gateway on 8080, the two brokers' management APIs on 15672
and 15673) and re-establishes any that drop under load. A failing step prints the HTTP status and
the route, for example `the student report failed: HTTP 503 from /svc/reporting-service/reports/student`.

| Variable | Default | Meaning |
|----------|---------|---------|
| `STUDENTS` | 100 | simulated students (1 to 100) |
| `ROUNDS` | 1 | test days run back to back |
| `TEST_ID` | `year5-math-a` | the scheduled test to start |
| `DRAIN_TIMEOUT` | 900 | seconds to wait for `student-answer` and `graded-answer` to drain before giving up |
| `PUBLISH_TIMEOUT` | 60 | seconds to wait for the Test Publisher in step 2 |
| `NAMESPACE` | `mtg` | the release's namespace |

## Run the student simulator

```bash
python3 scripts/simulate-students.py --students 100 --rounds 3
```

It signs in the students from the roster and has each one answer every question as fast as the Test
Taker serves them, all at once, then prints students, sign-ins, answers submitted, elapsed time and
answers per second. With `--rounds 3` and 100 students it reports 100 students and 300 sign-ins: a
student who signs in again starts the student test over, so every round publishes every answer
again, while the Answer Recorder's upsert keeps one row per student, student test and question.
It runs its own `kubectl port-forward` to `testing-gateway` on port 8081 and re-establishes it when
it drops (`--no-port-forward` uses a forward you started yourself). Standard library only.

## Why grading is metered

A laptop runs 100 students, not the kata's 200,000. To make 100 students outrun one grader the way
200,000 would outrun a real grading tier, the Auto Grader's cost per answer is raised on purpose:
`GRADE_DELAY_MS` (chart value `autoGrader.gradeDelayMs`, default 200) makes one replica grade about
5 answers a second, with a prefetch of 1 and one replica by default (`autoGrader.replicas`). A
student waits only for the publish confirm, never for the grade, so 100 students answering as fast
as they can (500 answers per test day) push `student-answer` past the ADL's threshold of 100 and
keep it there. Scaling the Auto Grader out (up to the ADL's 8 replicas) is how the backlog drains:

```bash
kubectl -n mtg scale deploy/auto-grader-service --replicas=8
kubectl -n mtg rollout status deploy/auto-grader-service --timeout=5m
```

The Auto Grader is ready as soon as its listener is up, so a scale-out takes effect while the
backlog remains. A fitness function outside this repository does this scaling.

## The connection limit is real

`answers-db` accepts at most 10 client connections (the ADL's `MAX_ANSWERS_DB_CONNECTIONS`):
PostgreSQL runs with `max_connections=10` and no slots reserved for superusers, so an eleventh
client connection is refused. The two pools that reach it are sized so that together they never
hold more than 8: the Answer Recorder's pool holds at most 5 (`answerRecorder.dbPoolMax`) and
Reporting's at most 3 (`reporting.dbPoolMax`), each passed as `DB_POOL_MAX`. Both pools are fixed
size, so 8 connections are held and 2 are always free. Their HikariCP metrics (active, idle,
pending) are on `/actuator/prometheus`; at 100 students pending stays at 0.

See it refuse the eleventh: the pools hold 8, these two sessions take the last two, and a third is
refused.

```bash
kubectl -n mtg exec deploy/answers-db -c postgres -- sh -c '
  psql -U answers -d answers -c "select pg_sleep(20)" >/dev/null 2>&1 &
  psql -U answers -d answers -c "select pg_sleep(20)" >/dev/null 2>&1 &
  sleep 2; psql -U answers -d answers -c "select 1"; wait'
```

The last `psql` fails with:

```
psql: error: connection to server on socket "/var/run/postgresql/.s.PGSQL.5432" failed: FATAL:  sorry, too many clients already
```

## The build is the fitness function

```bash
./mvnw verify
```

builds the eight services, runs their unit tests, runs PMD (failing on any method with cyclomatic
complexity of 10 or more) and runs the `architecture-fitness` module: one build test per static ADL
`ASSERT`, each named by the `ASSERT` it executes, so a red build names the rule it broke.

| Build test class | ADL file | What it checks |
|------------------|----------|----------------|
| `StructureAdlTest` | domain services and components | classes only in component packages; no service depends on another; every component dependency rule |
| `DataAdlTest` | data | database and cache ownership, by chart configuration and by the code's cache calls |
| `StaticCouplingAdlTest` | static coupling | the quanta: who reaches which database, cache and broker; no shared library |
| `DynamicCouplingAdlTest` | dynamic coupling | the declared asynchronous edges; no synchronous call between quanta; next question only after the confirm |
| `ContractCouplingAdlTest` | contract coupling | every message carries `contract_version` and validates against its AsyncAPI schema; consumers reject an unknown version; the backward compatibility check |
| `EngineeringPracticesAdlTest` | engineering practices | cyclomatic complexity under 10 (PMD), normalized distance from the main sequence under 0.3 per component (ArchUnit metrics, printed as a table), no 10 or more identical lines shared between services (PMD CPD) |

An example to open: `StructureAdlTest.servicesShareNoClasses` executes
`ASSERT(each SERVICE HAS NO DEPENDENCY ON other services)` from the domain-services ADL.

See the build go red:

```bash
scripts/demo-red-build.sh
```

It copies the tree to a temporary directory, plants a class in the Test Taker (Testing domain)
that imports Test Administration's `ScheduledTestMessage` (Administration domain), runs
`./mvnw -B -q verify -pl architecture-fitness -am` on the copy, prints every failing build test
with the `ASSERT` it quotes, removes the copy and exits 0 when the build failed as expected. The
committed tree is never touched. Green is `BUILD SUCCESS` from `./mvnw verify`; red is the list the
script prints, led by `ASSERT(each SERVICE HAS NO DEPENDENCY ON other services)`, together with the
two shared-library `ASSERT`s the needed module dependency also breaks.

## The message contracts

The three event contracts are JSON documents, not Java classes in a shared module: each service
that produces or consumes one owns its own small record type for it, so no library is shared
between the quanta. Each is published as an AsyncAPI 3.0 document in `contracts/asyncapi/`
(`scheduled-test.yaml`, `student-answer.yaml`, `graded-answer.yaml`) whose payload is a JSON Schema
naming every field the ADL names, `contract_version` included, with additional properties allowed
so a consumer tolerates a field it does not know. Every message carries `contract_version` (`1`)
as a header and as a field, and a consumer rejects a version it does not know.

The repository is the schema registry: the released version of each schema sits in
`contracts/released/<contract>-v1.yaml`, and the build compares the two. It fails when a change
would break an existing consumer (a required field removed or renamed, a field's type changed, a
new required field without a default) and passes an added optional field; planted fixtures prove
the check can fail. A versioned, published, compatibility-checked schema is what earns each event
the top class on the book's contract-abstraction scale.

## Observability

None of this is required to run. With the stack absent, metrics are still exposed and trace export
only logs warnings.

**Metrics.** Every service exposes `/actuator/prometheus`, with the request-latency histogram
`http_server_requests_seconds`, HikariCP pool metrics on the database services and RabbitMQ listener
metrics on every consumer. The consistency counters are `mtg_answers_accepted_total` (Test Taker,
after the publish confirm), `mtg_answers_graded_total` (Auto Grader) and
`mtg_answers_recorded_total` (Answer Recorder, every write). On a cluster with the Prometheus
Operator the chart adds a PodMonitor per application service (each series gets a `service` label
from the pod's `app` label), one per broker for the RabbitMQ Prometheus plugin on 15692
(`rabbitmq_queue_messages_ready` and consumers per queue, with a `broker` label), and one for the
`istio-proxy` sidecars, whose address is built from the pod IP on 15020. For a plain Prometheus
without the Operator, set `global.observability.prometheusAnnotations=true` to add
`prometheus.io/scrape` annotations instead.

**Traces.** Each service exports OTLP traces to `http://tempo.observability:4318/v1/traces`
(`global.tracing.endpoint`), sampling everything. Actuator requests are not traced. One student's
answer is ONE trace: `test-taker-service -> student-answer -> auto-grader-service -> graded-answer
-> answer-recorder-service`; the producer puts the W3C `traceparent` in the message headers, the
consumer continues it, and the Auto Grader publishes from inside its listener, so its publish is a
child of its consume. In Grafana, open Explore, pick Tempo, and search for service
`answer-recorder-service`: a trace spans all three services. The Grafana to Tempo datasource is a
one-time cluster resource from `../kubernetes-setup/README.md`.

**The dashboard.** Port-forward Grafana and open **Make the Grade: test day** in the folder
**Make the Grade**:

```bash
kubectl -n observability port-forward svc/kube-prometheus-stack-grafana 3000:80 &   # Grafana: http://localhost:3000
```

| Panel | Green | Red |
|-------|-------|-----|
| `student-answer queue depth` | below the threshold line at 100 | above it: answers arrive faster than the graders grade |
| `graded answers per second` | graded keeps up with accepted | accepted well above graded while the queue grows |
| `Auto Grader replicas` | desired, available and scraped agree, between 1 and 8 | available below desired during a scale-out |
| `answers-db connections (active, pending) vs the ADL limit (10)` | 8 held, pending 0 | pending above 0, or held at the limit |
| RED panels per service | errors at 0 | errors above 0 |
| `Test Taker next-question p95 vs threshold (200 ms)` | p95 under the 200 ms line | above it |

Every panel joins its series on pods that are up and Running, so a pod replaced by a reinstall or
rollout stops counting once Kubernetes reports it gone. In the first minutes after a rollout,
Prometheus may still hold the replaced pod's last samples, and a panel can briefly show a gap or a
step while the new pods' first scrapes arrive; read the panels again a couple of scrape intervals
later.

## Configuration

| Value | Default | Meaning |
|-------|---------|---------|
| `global.image.registry` | `ghcr.io/oreilly-aac` | image registry prefix (`local` for `local/mtg-<name>`) |
| `global.image.tag` | `latest` | image tag |
| `global.image.pullPolicy` | `Always` | `IfNotPresent` for your own builds |
| `global.image.pullSecret` | empty | an existing Secret listed under `imagePullSecrets` |
| `global.timeZone` | `UTC` | the authority's time zone, passed to every service as `TZ` |
| `global.ui.theme` | `light` | the UIs' default theme (`light` or `dark`) |
| `global.tracing.endpoint` | `http://tempo.observability:4318/v1/traces` | OTLP trace endpoint |
| `autoGrader.replicas` | 1 | Auto Grader replicas |
| `autoGrader.gradeDelayMs` | 200 | `GRADE_DELAY_MS`, the metered cost of grading one answer |
| `testTaker.replicas` | 1 | Test Taker replicas |
| `answerRecorder.dbPoolMax` | 5 | Answer Recorder pool size on `answers-db` |
| `reporting.dbPoolMax` | 3 | Reporting pool size on `answers-db` |
| `answersDb.maxConnections` | 10 | `answers-db` connection limit |

## Clean up

If you ran the fitness functions, run the fitness repository's Clean up first.

Stop the port-forwards this README started (both gateways and Grafana). This matches only processes
whose program is `kubectl`, so it never kills the shell running it:

```bash
ps -eo pid,args | awk '$2 ~ /(^|\/)kubectl$/ && /port-forward/ && /(admin-gateway|testing-gateway|kube-prometheus-stack-grafana)/ {print $1}' | xargs -r kill
```

Grafana keeps an empty "Make the Grade" folder until you delete it in the Grafana UI or remove
Grafana.

Remove the release and the namespace (which removes the databases' volumes and any image pull
secret):

```bash
helm uninstall mtg -n mtg
kubectl delete namespace mtg --wait=true
kubectl get all,pvc -n mtg
```

The last command prints `No resources found in mtg namespace.` when everything is gone.

If you used "Build your own images", remove the images you built (under `local/`, or
`localhost:5001/` for Docker Desktop) and the local registry, if you started one:

```bash
docker images --format '{{.Repository}}:{{.Tag}}' | grep -E '^(local|localhost:5001)/mtg-' | xargs -r docker rmi
docker rm -f mtg-registry 2>/dev/null || true
```

This leaves the cluster layers (Istio, the Prometheus Operator, Grafana, Tempo) in place; to remove
those, see [`../kubernetes-setup/README.md`](../kubernetes-setup/README.md).
