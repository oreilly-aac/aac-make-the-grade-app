# Generate Make the Grade (Java, ADL-guided)

> This prompt generates "Make the Grade", a standardized-testing system for an education
> authority's public and private schools: eight independently deployable Java services in two business
> domains and two architecture quanta, an Administration quantum with both PostgreSQL
> databases and a Testing quantum with a key-value cache, joined only by a message broker,
> with two React user interfaces, deployed to Kubernetes
> with Istio. The Architecture Definition Language (ADL) below is the specification. Build a
> system that satisfies every `DEFINE` and `ASSERT` in it.
>
> The prompt is the product: submit it to a fresh AI code-generation session in an empty
> working directory, with no project instruction files and no prior context. The
> repository this output lands in publishes it so a reader can see how the system was
> made; the reader is not expected to run it.
>
> `make-the-grade/README.md` is hand-maintained and part of this input: copy it into the
> tree unchanged. The book points readers at it. Do not write or rewrite it: build the code,
> chart and scripts so that every command, value, port, path and section it prints works
> exactly as written. Wherever this prompt says what "the README" says or shows, read that as
> the README's specification, already met by the file you are given. If the code cannot
> match the README, stop and report the conflict instead of changing either.

## The requirements the ADL answers

An education authority wants a system to support standardized assessment testing for every
school year from the third through the twelfth. Students take a timed student test in a
web application from their school, signed in by student id, school and teacher. A student
test holds multiple choice and true/false questions, presented in a fixed order per school
year; a student can only move forward, and when an answer
is submitted the next question is presented. Every answer and its grade (right or wrong)
must end up in a single relational answer database. No student answer may be lost if the
system crashes. Administrators maintain tests and answer keys, schedule tests, and
generate student, teacher, school and question reports afterwards. The real system serves
800,000 students, 200,000 at a time, against an answer database capped at 300
connections. This exercise runs the same architecture at a scale a laptop cluster can
show: 100 concurrent students and an answer database that accepts 10 connections.

## The ADL (build a system that satisfies these eight files)

Structure:

```
DESCRIPTION Describe the Make the Grade domain services and their components
NAMESPACE MtgNS
CATEGORY Structural
DEFINE SYSTEM Make the Grade AS mtg
    USING LANGUAGE Java

    DEFINE DOMAIN Administration AS admin
        DEFINE SERVICE Admin Sign-in AS admin-signin-service
            DEFINE COMPONENT Admin Authentication AS auth
        DEFINE SERVICE Test Administration AS test-admin-service
            DEFINE COMPONENT Test Maintenance AS maintenance
            DEFINE COMPONENT Test Scheduling AS scheduling
        DEFINE SERVICE Reporting AS reporting-service
            DEFINE COMPONENT Student Reports AS student_reports
            DEFINE COMPONENT Teacher Reports AS teacher_reports
            DEFINE COMPONENT School Reports AS school_reports
            DEFINE COMPONENT Question Reports AS question_reports

    DEFINE DOMAIN Testing AS testing
        DEFINE SERVICE Student Sign-in AS student-signin-service
            DEFINE COMPONENT Roster Authentication AS auth
        DEFINE SERVICE Test Publisher AS test-publisher-service
            DEFINE COMPONENT Cache Loader AS loader
        DEFINE SERVICE Test Taker AS test-taker-service
            DEFINE COMPONENT Question Delivery AS questions
            DEFINE COMPONENT Answer Submission AS answers
        DEFINE SERVICE Auto Grader AS auto-grader-service
            DEFINE COMPONENT Answer Capture AS capture
            DEFINE COMPONENT Auto Grade AS grade
        DEFINE SERVICE Answer Recorder AS answer-recorder-service
            DEFINE COMPONENT Answer Writer AS writer

# Structural class-to-component assertion
ASSERT(CLASSES are only CONTAINED within COMPONENTS within SERVICES)

# Service boundary assertions: services share no classes, only messages
ASSERT(each SERVICE HAS NO DEPENDENCY ON other services)

# Component dependency assertions
ASSERT(Test Scheduling IS DEPENDENT ON Test Maintenance)
ASSERT(Test Maintenance HAS NO DEPENDENCY ON other components)
ASSERT(Student Reports, Teacher Reports, School Reports and Question Reports
       HAVE NO DEPENDENCY ON each other)
ASSERT(Answer Submission IS DEPENDENT ON Question Delivery)
ASSERT(Question Delivery HAS NO DEPENDENCY ON other components)
ASSERT(Answer Capture IS DEPENDENT ON Auto Grade)
ASSERT(Auto Grade HAS NO DEPENDENCY ON other components)
```

Data:

```
DESCRIPTION Define service, database and cache relationships
NAMESPACE MtgNS
CATEGORY Data
DEFINE SYSTEM Make the Grade AS mtg
    DEFINE DATABASE Test Database AS test-db
    DEFINE DATABASE Student Answers Database AS answers-db
    DEFINE CACHE Question Answer Cache AS qa-cache

    DEFINE DOMAIN Administration AS admin
        DEFINE SERVICE Admin Sign-in AS admin-signin-service
        DEFINE SERVICE Test Administration AS test-admin-service
        DEFINE SERVICE Reporting AS reporting-service

    DEFINE DOMAIN Testing AS testing
        DEFINE SERVICE Student Sign-in AS student-signin-service
        DEFINE SERVICE Test Publisher AS test-publisher-service
        DEFINE SERVICE Test Taker AS test-taker-service
        DEFINE SERVICE Auto Grader AS auto-grader-service
        DEFINE SERVICE Answer Recorder AS answer-recorder-service

# Database ownership
ASSERT(Test Database is only accessed by Test Administration and Admin Sign-in)
ASSERT(Student Answers Database is only accessed by Answer Recorder and Reporting)

# The cache is filled from the schedule queue, never read from the Test Database.
# Questions and answer keys belong to the Test Publisher; a student's position in the
# test belongs to the Test Taker, which is the only service that tracks it.
ASSERT(Question and answer key entries in the Question Answer Cache
       are only written by Test Publisher)
ASSERT(Student position entries in the Question Answer Cache
       are only written by Test Taker)
ASSERT(Question Answer Cache is only read by Test Taker and Auto Grader)

# The roster is hardcoded in the sign-in service for this exercise
ASSERT(Student Sign-in accesses no database)
```

```
DESCRIPTION No student answer is lost between the Test Taker and the Student Answers Database
NAMESPACE MtgNS
CATEGORY Data
DEFINE SYSTEM Make the Grade AS mtg
    DEFINE CACHE Question Answer Cache AS qa-cache
    DEFINE DATABASE Student Answers Database AS answers-db

ASSERT(Once the broker is drained, every answer the Test Taker accepted has been
       written to the Student Answers Database with its grade)
ASSERT(The Student Answers Database holds one row per student, test and question:
       the student's latest answer)
ASSERT(Every recorded grade equals the answer key held in the Question Answer Cache
       for that test and question)
```

Static coupling, the quanta:

```
DESCRIPTION Define the quanta, what each contains, and the communication between them
NAMESPACE MtgNS
CATEGORY Static Coupling
DEFINE SYSTEM Make the Grade AS mtg
    DEFINE QUANTUM Administration Quantum
    DEFINE QUANTUM Testing Quantum

    DEFINE DATABASE Test Database AS test-db WITHIN Administration Quantum
    DEFINE DATABASE Student Answers Database AS answers-db WITHIN Administration Quantum
    DEFINE CACHE Question Answer Cache AS qa-cache WITHIN Testing Quantum
    DEFINE BROKER Administration Broker AS admin-broker WITHIN Administration Quantum
    DEFINE BROKER Testing Broker AS testing-broker WITHIN Testing Quantum

    DEFINE GATEWAY Admin Gateway AS admin-gateway WITHIN Administration Quantum
    DEFINE GATEWAY Testing Gateway AS testing-gateway WITHIN Testing Quantum

    DEFINE DOMAIN Administration AS admin
        DEFINE SERVICE Admin Sign-in AS admin-signin-service WITHIN Administration Quantum
        DEFINE SERVICE Test Administration AS test-admin-service WITHIN Administration Quantum
        DEFINE SERVICE Reporting AS reporting-service WITHIN Administration Quantum

    DEFINE DOMAIN Testing AS testing
        DEFINE SERVICE Student Sign-in AS student-signin-service WITHIN Testing Quantum
        DEFINE SERVICE Test Publisher AS test-publisher-service WITHIN Testing Quantum
        DEFINE SERVICE Test Taker AS test-taker-service WITHIN Testing Quantum
        DEFINE SERVICE Auto Grader AS auto-grader-service WITHIN Testing Quantum
        DEFINE SERVICE Answer Recorder AS answer-recorder-service WITHIN Administration Quantum

    DEFINE COMMUNICATION Test Administration TO Test Publisher AS asynchronous
    DEFINE COMMUNICATION Test Taker TO Auto Grader AS asynchronous
    DEFINE COMMUNICATION Auto Grader TO Answer Recorder AS asynchronous
    DEFINE COMMUNICATION Admin Gateway TO Reporting AS synchronous

ASSERT(Test Database is only accessed by Administration Quantum services)
ASSERT(Student Answers Database is only accessed by Administration Quantum services)
ASSERT(Do not allow static coupling between quanta not specified here)
ASSERT(No library is shared between Administration Quantum and Testing Quantum)
ASSERT(Each quantum publishes only to its own broker: Test Administration publishes the
       scheduled test to the Administration Broker, Test Taker and Auto Grader publish
       the student answer and the graded answer to the Testing Broker)
ASSERT(The only communication between quanta is a consumer reading the other quantum's
       broker: Test Publisher reads the scheduled test from the Administration Broker
       and Answer Recorder reads the graded answer from the Testing Broker)
```

Dynamic coupling, the sagas:

```
DESCRIPTION The two workflows that cross service boundaries, with their communication, coordination and consistency
NAMESPACE MtgNS
CATEGORY Dynamic Coupling

DEFINE SAGA Test Scheduling Saga AS
    DEFINE COMMUNICATION MtgNS.Test Administration TO MtgNS.Test Publisher AS asynchronous
    DEFINE COORDINATION Choreography
    DEFINE CONSISTENCY Eventual

DEFINE SAGA Answer Grading Saga AS
    DEFINE COMMUNICATION MtgNS.Test Taker TO MtgNS.Auto Grader AS asynchronous
    DEFINE COMMUNICATION MtgNS.Auto Grader TO MtgNS.Answer Recorder AS asynchronous
    DEFINE COORDINATION Choreography
    DEFINE CONSISTENCY Eventual

ASSERT(Communication between services adheres to the defined communication declarations)
ASSERT(No synchronous communication between quanta)
ASSERT(Test Taker returns the next question only after the answer is on the broker)
ASSERT(Testing Quantum is temporally coupled to Administration Quantum: Test Taker
       serves a test only after Test Publisher fills the Question Answer Cache from
       the scheduled test)
```

Contract coupling:

```
DESCRIPTION Contract abstraction of each channel a quantum publishes
DESCRIPTION Read with mtg-static-quantum.adl to compute quantum contract abstraction (QCA)
DESCRIPTION and distance from the quantum main sequence.
DESCRIPTION
DESCRIPTION A channel's contract abstraction cannot be observed from a running cluster alone.
DESCRIPTION It is declared here, and the build holds the system to it: each event contract is
DESCRIPTION a published AsyncAPI schema in the app repository, which serves as the schema
DESCRIPTION registry, and a compatibility check fails the build on a breaking change.
NAMESPACE MtgNS
CATEGORY Contract Coupling

DEFINE SYSTEM Make the Grade AS mtg

    DEFINE CONTRACT scheduled-test BETWEEN {Test Administration, Test Publisher}
           AS NAME-VALUE-PAIRS
           including {test_id, grade_level, questions[question_id, text, choices, answer_key]}
    DEFINE CONTRACT student-answer BETWEEN {Test Taker, Auto Grader}
           AS NAME-VALUE-PAIRS
           including {student_id, teacher_id, school_id, test_id, question_id, answer}
    DEFINE CONTRACT graded-answer BETWEEN {Auto Grader, Answer Recorder}
           AS NAME-VALUE-PAIRS
           including {student_id, teacher_id, school_id, test_id, question_id, answer, correct}
    DEFINE CONTRACT report-request BETWEEN {Admin Gateway, Reporting}
           AS STRICT USING REST

    DEFINE CAPABILITY Contract Abstraction AS versioned-event FOR scheduled-test
    DEFINE CAPABILITY Contract Abstraction AS versioned-event FOR student-answer
    DEFINE CAPABILITY Contract Abstraction AS versioned-event FOR graded-answer
    DEFINE CAPABILITY Published Schema AS asyncapi FOR scheduled-test
    DEFINE CAPABILITY Published Schema AS asyncapi FOR student-answer
    DEFINE CAPABILITY Published Schema AS asyncapi FOR graded-answer
    DEFINE CAPABILITY Compatibility Check AS backward FOR scheduled-test
    DEFINE CAPABILITY Compatibility Check AS backward FOR student-answer
    DEFINE CAPABILITY Compatibility Check AS backward FOR graded-answer

    DEFINE CONST NDQMS_MAX = 0.5
    DEFINE CONST NDQMS_MEAN_MAX = 0.3
    DEFINE CAPABILITY Contract Abstraction AS versioned-sync-api FOR report-request

ASSERT(Every published channel declares a Contract Abstraction capability)
ASSERT(Every message on the broker carries the version of its contract)
ASSERT(Every message on the broker validates against its published schema)
ASSERT(No change to a published schema breaks its existing consumers)
ASSERT(No quantum's NDQMS exceeds NDQMS_MAX and the mean NDQMS stays within NDQMS_MEAN_MAX)
ASSERT(No quantum publishes a shared-database channel)
ASSERT(No quantum publishes a shared-library channel)
```

Engineering practices:

```
DESCRIPTION Code-level limits every Make the Grade service must respect
NAMESPACE MtgNS
CATEGORY Engineering Practices
DEFINE CONST MAX_CYCLOMATIC_COMPLEXITY = 10
DEFINE CONST MAX_DISTANCE = 0.3
DEFINE CONST MAX_DUP_LINES = 10
DEFINE SYSTEM Make the Grade AS mtg

FOREACH SERVICE s IN mtg DO
    FOREACH CLASS cls IN s DO
        FOREACH METHOD m IN cls DO
            ASSERT(cyclomatic complexity of m < MAX_CYCLOMATIC_COMPLEXITY)
        END
    END
    FOREACH COMPONENT c IN s DO
        ASSERT(normalized distance from the main sequence of c < MAX_DISTANCE)
    END
    ASSERT(no code file in s shares MAX_DUP_LINES or more
           identical lines of code with any file in another service)
END
```

Infrastructure:

```
TYPE operational
DESCRIPTION Scalability, responsiveness, queue depth and connection limits at exercise scale
NAMESPACE MtgNS
CATEGORY Infrastructure
DEFINE SYSTEM Make the Grade AS mtg
    DEFINE CONST MAX_CONCURRENT_STUDENTS = 100
    DEFINE CONST MAX_ANSWERS_DB_CONNECTIONS = 10
    DEFINE CONST ANSWER_QUEUE_DEPTH_THRESHOLD = 100
    DEFINE CONST NEXT_QUESTION_P95 = 200ms
    DEFINE CONST MESH_SLOW_BOUND = 250ms
    DEFINE CONST MESH_SLOW_SHARE = 0.05
    DEFINE CONST MIN_AUTO_GRADERS = 1
    DEFINE CONST MAX_AUTO_GRADERS = 8

    DEFINE CAPABILITY Scalability AS max MAX_CONCURRENT_STUDENTS concurrent students FOR Test Taker
    DEFINE CAPABILITY Responsiveness AS p95 < NEXT_QUESTION_P95 FOR Test Taker
    DEFINE CAPABILITY Elasticity AS dynamically-scale-up FOR Auto Grader

# Responsiveness and scalability
ASSERT(next-question responsiveness stays within NEXT_QUESTION_P95
       at MAX_CONCURRENT_STUDENTS)
# The mesh records latency in coarse buckets (100, 250, 500 ms), so it cannot place a p95
# against 200 ms; the service's own histogram can. The mesh's view of the same requests is
# held to the nearest bound it can measure.
ASSERT(no more than MESH_SLOW_SHARE of next-question requests take longer than
       MESH_SLOW_BOUND in the mesh's view at MAX_CONCURRENT_STUDENTS)

# Queue depth: the student-answer queue is read as fast as it is written
ASSERT(student-answer queue depth stays below ANSWER_QUEUE_DEPTH_THRESHOLD)
ASSERT(Auto Grader scales out to MAX_AUTO_GRADERS when student-answer queue depth
       reaches ANSWER_QUEUE_DEPTH_THRESHOLD and scales in to MIN_AUTO_GRADERS once the
       queue drains)
ASSERT(Auto Grader never runs fewer than MIN_AUTO_GRADERS or more than MAX_AUTO_GRADERS
       replicas)

# Connections: the Student Answers Database has a hard limit and must never be exhausted
ASSERT(the connection pools that reach the Student Answers Database together hold fewer
       than MAX_ANSWERS_DB_CONNECTIONS connections)
ASSERT(at least one Student Answers Database connection is free at MAX_CONCURRENT_STUDENTS)
ASSERT(no request waits for a Student Answers Database connection at MAX_CONCURRENT_STUDENTS)
```

## Your task

Build a working, deployable Make the Grade that satisfies the ADL above. Design the
internals however you see fit, but honor every `DEFINE` and `ASSERT`: the service list and
their components, the two quanta and what each owns, the database and cache ownership, the
communication style on every edge, the versioned contracts, the code-level limits, and the
exercise-scale constants.

The static half of the ADL is checked by the build. The runtime half is checked later by a
separate fitness repository that observes this system through its own read-only MCP tools.
That repository is not yours to write: do NOT create an `adl/`, `fitness/` or `mcp-tools/`
directory, not even a faithful copy. Your job is to make the running system observable
enough that those tools can hold it to the ADL, and the "Names the fitness repository
depends on" section pins what they read.

Punctuation in every file you write is ASCII. Never emit an em dash (U+2014) or an en dash
(U+2013), in Markdown, code comments, string literals, or filenames; filenames are letters,
digits, space, hyphen, underscore and period only. Use a plain `-`, or rephrase with a comma,
a colon, parentheses, or two sentences. Watch Markdown table cells in particular: a
`|`-delimited row makes a dash feel like the natural separator between a link and the command
that follows it, and that is where an em dash tends to creep in. Write `, then` or a second
sentence there instead.

Spelling in every file you write is US English: honor, honored, behavior, color, organize,
license, center.

## Mandatory technology stack

- **One Maven multi-module mono-repo, Java everywhere.** One module per service, eight
  modules, plus one `architecture-fitness` module described below. Include the Maven
  Wrapper (`mvnw`, `mvnw.cmd`, `.mvn/wrapper/`) so it builds with only a JDK; local
  commands use `./mvnw`. Java (current LTS), Spring Boot per service, Spring Data JPA
  with Hibernate for the two database-owning services, Spring AMQP for the broker, Spring
  Data Redis for the cache.
- **Pin a recent LTS release of every runtime** (Java LTS, Node LTS), chosen at generation
  time. For libraries and plugins, use the latest GA release compatible with the pinned
  runtime. Verify versions at generation time; do NOT pin from memory.
- **Source layout mirrors the ADL.** The repository root is the system (`mtg`). Each
  domain is a directory named by its ADL `AS` value (`admin`, `testing`); each service is
  a Maven module directory under its domain named by its `AS` value (for example
  `admin/test-admin-service`); each component is a Java package under the service's root
  package named by its `AS` value. The root package of a service is
  `mtg.<domain>.<service>` with the hyphens and the `-service` suffix removed
  (`mtg.admin.testadmin`, `mtg.testing.autograder`). Every production class lives in a
  component package, or in a `app` package holding only the Spring Boot application class
  and configuration; nothing else sits at a service's root package. This mapping is what
  the structural fitness functions test, so keep it exact.
- **PostgreSQL, two databases:** `test-db` and `answers-db`, both in the Administration
  Quantum, each a separate instance with its own credentials, so a
  service pointed at the other database cannot log in and its pod fails readiness.
  `answers-db` accepts at most 10 client connections, the ADL's
  `MAX_ANSWERS_DB_CONNECTIONS`; configure PostgreSQL so that the eleventh client
  connection is refused, and size the connection pools of Answer Recorder and Reporting so
  that together they can never hold more than 10 and so that, at 100 concurrent students,
  a connection is still free: the Answer Recorder's pool holds at most 5 and Reporting's at
  most 3, 8 together, set by the chart values `answerRecorder.dbPoolMax` and
  `reporting.dbPoolMax` (environment `DB_POOL_MAX`). The fitness repository's red and
  recovery steps quote these numbers, so they are pinned. Expose the pool metrics (active, idle, pending) through
  Micrometer so a fitness function can read connection waits.
- **Valkey as the Question/Answer cache** (`qa-cache`), one instance, deployed with the
  app. The Test Publisher writes the day's scheduled test into it; the Test Taker reads
  questions from it and the Auto Grader reads answer keys from it. No service reads the
  Test Database for questions or keys at test time.
- **RabbitMQ as the message brokers, one per quantum** (the domain-broker pattern), both
  deployed with the app, each with the management plugin and the Prometheus plugin enabled
  so queue depth is both an API and a metric: `admin-broker` in the Administration Quantum
  carries `scheduled-test`, and `testing-broker` in the Testing Quantum carries
  `student-answer` and `graded-answer`. Each quantum publishes only to its own broker; a
  consumer in the other quantum reads that broker directly (the Test Publisher reads
  `scheduled-test` from `admin-broker`, the Answer Recorder reads `graded-answer` from
  `testing-broker`), and those two reads are the only edges between the quanta. A broker
  carries messages between services and never becomes a back door into a database.
  Wherever this prompt says "the broker", read the broker that carries the queue in
  question. Keep its Kubernetes
  probes CHEAP: a `tcpSocket` probe on the AMQP port, never an exec probe that shells out
  to the broker's diagnostics CLI, which starts a second runtime just to answer and
  routinely exceeds the default probe timeout, so the liveness probe restarts a broker that
  was healthy the whole time. Whenever an exec probe is the only option anywhere in this
  system, set an explicit `timeoutSeconds` well above the command's real cost.
- **Two React single-page apps:** an **Admin UI** and a **Student UI**, each served by its
  own nginx container that is also that side's gateway (below). Light theme by default,
  because the book's screenshots are printed; a dark theme too, reachable three ways that
  must all work: a small toggle in each UI's header that persists in `localStorage`; the
  query parameter `?theme=dark` on any page, which wins over the stored choice for that
  load; and the Helm value `global.ui.theme` (`light` or `dark`, default `light`) that
  the nginx container exposes to the page. Both themes are real palettes, and every screen
  renders correctly in both. Clean and simple.
- **The two gateways are the two nginx reverse proxies.** `admin-gateway` serves the Admin
  UI and forwards its API calls same-origin (`/svc/<service>/...`) to the Administration
  services over cluster DNS, and forwards `/svc/reporting-service/...` to the Reporting
  service in the same quantum. That forward is the ADL's one synchronous hop, so it must
  be a real HTTP hop through the mesh, not a static file; the quanta themselves meet only
  on the broker. `testing-gateway` serves the Student UI and forwards to the Testing
  services. The browser makes only same-origin calls (no CORS anywhere), hardcodes no
  service host or port, and reaching a UI needs a `kubectl port-forward` to only that
  gateway. Keep the proxies namespace-agnostic (resolve service names through the pod's
  own DNS search domain). Do NOT assume an Ingress controller or the Gateway API.
- **Images are built with Cloud Native Buildpacks, no Dockerfiles anywhere.** Every image
  builds with the `pack` CLI against the Paketo base builder: the Java services through
  the Paketo Java buildpack, which compiles the Maven module inside the builder (set
  `BP_MAVEN_BUILT_MODULE` or build from the module directory, whichever the buildpack
  documents for a multi-module build; verify at generation time), and the two
  nginx-served UIs through the Paketo web servers buildpack. The host needs only a Docker
  daemon and `pack`, never a JDK, Maven or Node; `./mvnw` exists for development and for
  the static fitness functions, not for building images. Ship
  `scripts/build-images.sh` that builds all ten images (eight services, two gateways)
  with a registry prefix and a tag from the environment, defaulting to a registry-less
  `local/<name>:latest`, and `scripts/load-images.sh` that loads them into a local cluster.
  EVERY local Kubernetes distribution needs an explicit load step; do NOT claim Docker
  Desktop shares the Docker daemon (it runs its own containerd and keeps serving a stale
  image of the same tag under `IfNotPresent`); for Docker Desktop document pushing to a
  local registry under a fresh tag per build. The databases, the cache and the broker use
  stock upstream images.
- **Deployable to any generic Kubernetes cluster via a Helm umbrella chart** at
  `charts/mtg`: a subchart per service and per gateway, plus the two PostgreSQL instances,
  Valkey and RabbitMQ. Image registry, repository and tag are Helm values with no
  dependency on any CI system, GitOps controller or private registry; plain image tags, no
  SemVer. The DEFAULT image reference is `ghcr.io/oreilly-aac/mtg-<name>:latest` with
  `pullPolicy: Always`, because the published images are what a reader installs from; the
  README documents overriding to the local build (`--set global.image.registry=local
  --set global.image.pullPolicy=IfNotPresent`, or equivalent) for anyone building their
  own. Every Deployment wires its database, cache and broker connections through Helm
  values, so `helm install` alone brings up a working system; never rely on post-install
  `kubectl` patching. Default namespace `mtg`.
- **Istio-ready:** the services run under the mesh (sidecar injection), every container
  port is named (`http`, `amqp`, `postgres`, `redis`) so the mesh classifies traffic, and
  every Deployment carries `app` and `version` labels, because a separate fitness
  repository applies Istio `VirtualService` fault injection and the reader's Prometheus
  attributes mesh telemetry by those labels. The app builds, deploys and runs correctly
  whether or not Istio and a Prometheus, Grafana and Tempo stack are present; observability
  is wired, not required.
- Instrumented for observability per the "Observability contract" section below.

## Domains, services, data ownership and the test day (the physical architecture)

**Administration domain, Administration Quantum, `test-db` and `answers-db`:**

- `admin-signin-service`: authenticates the two administrators (userid and password,
  seeded) and issues a session token the Admin UI carries on every call.
- `test-admin-service`: Test Maintenance keeps tests, questions, choices and answer keys
  in `test-db`; Test Scheduling keeps the schedule (which test, which grade, which day),
  and holds the one action the whole exercise turns on: an administrator selects a
  scheduled test from a dropdown and starts the test day, which publishes the entire
  test, questions and answer keys included, as one `scheduled-test` message to the broker.
  That is the only way a test ever leaves the Administration Quantum.
- `reporting-service`: student, teacher, school and question reports, computed from
  `answers-db`. It belongs to the Administration domain and sits in the Administration
  Quantum with the database it reads; the Admin UI reaches it through the `admin-gateway`
  forward. Reports are requested and returned as JSON; keep them simple (counts, percent
  correct, per-question correct rate).

**Testing domain, Testing Quantum, `qa-cache` (Answer Recorder excepted):**

- `student-signin-service`: validates a student sign-in (student id, school id, teacher
  id) against a roster that is HARDCODED in the service for this exercise, and issues a
  session token. It reads no database. The roster is deterministic so the seed data and
  the simulator can reproduce it: 100 students, ids `s-001` through `s-100`, in four
  schools `school-1` through `school-4`, 25 students per school, one teacher per school
  `t-1` through `t-4`, all in school year 5.
- `test-publisher-service`: consumes `scheduled-test` and loads the questions, choices
  and answer keys for that test into `qa-cache` under keys that name the test and
  question. Idempotent: publishing the same test twice overwrites the same keys.
- `test-taker-service`: serves the next question for a signed-in student from
  `qa-cache` (forward only; it tracks each student's position in the cache), accepts the
  student's answer, publishes it as a `student-answer` message, and returns the next
  question ONLY after the broker has confirmed the publish (publisher confirms on). That
  wait is the kata's "no answer is lost" rule: the answer is durable before the student
  moves on. The Test Taker holds no database.
- `auto-grader-service`: consumes `student-answer`, compares the answer to the key in
  `qa-cache`, and publishes a `graded-answer` carrying the fields the contract names.
  Grading is deliberately metered, and the README says so and why: a laptop runs 100
  students, not the kata's 200,000, so one grader's cost per answer is raised until 100
  students outrun it the way 200,000 would outrun a real grading tier. A configurable
  per-answer time (`GRADE_DELAY_MS`, Helm value `autoGrader.gradeDelayMs`, default 200, so
  one replica grades about 5 answers a second) and a prefetch of 1, with one replica by
  default. Keep the Auto Grader's start fast (readiness as soon as its listener is up), so
  a scale-out takes effect while a backlog remains. With 100 students answering as fast as the Test Taker serves them,
  answers arrive faster than one grader grades, and the `student-answer` queue backs up.
  Scaling the Auto Grader out (more replicas) is how the backlog drains, and a fitness
  function outside this repository will do that scaling; the Deployment must therefore
  scale cleanly to several replicas with no shared state beyond the cache.
- `answer-recorder-service`: consumes `graded-answer` and writes every one to `answers-db`
  as an upsert on student, test and question: one row per student, test and question
  holds the student's latest answer and its grade, so a retake replaces the earlier
  answer and every graded answer is a real write to the database, and a redelivered
  message rewrites the same values and never duplicates a row. It sets `recorded_at` on
  every write. It is the only writer of `answers-db`. It belongs to the Testing
  domain but sits in the Administration Quantum with the database it writes, so the
  `graded-answer` queue is the second edge between the quanta, beside `scheduled-test`.

**Data ownership rule the design must honor:** `test-db` is accessed only by
`test-admin-service` and `admin-signin-service`; `answers-db` only by
`answer-recorder-service` and `reporting-service`; `qa-cache` is written only by
`test-publisher-service` and read only by `test-taker-service` and `auto-grader-service`.
Every other interaction crosses a broker.

**The boundaries MUST be machine-checkable, and the app and the fitness tools MUST
agree on how.** Every service that reaches a database publishes it in ONE uniform
Deployment env var, `DB_URL`, holding a `postgresql://<host>:5432/<db>` URL; every
service that reaches the cache publishes it in `CACHE_URL` holding a `redis://<host>:6379`
URL; every service that reaches a broker publishes it in `BROKER_URL` holding an
`amqp://<host>:5672` URL. Each service reaches exactly one broker: Test Administration
`admin-broker`; the Test Publisher `admin-broker` (it consumes there); the Test Taker, the
Auto Grader and the Answer Recorder `testing-broker`. The same names on every service, and a service that does not
reach one of them does not set the var. If a framework needs its own variable, set both
to the same value. A fitness function that finds no services because the app never set
the var it reads is a defect, not a pass.

**No shared library between quanta.** The three message contracts are JSON documents
described in this prompt, not Java classes in a shared module. Each service that
produces or consumes a message owns its own small record type for it. A `common` or
`shared` Maven module used by services in both quanta would statically couple the quanta
and fail the ADL; do not create one. Every message carries `contract_version` (value
`1`) as a message header and as a field, and a consumer rejects a message whose version it
does not know.

**Published schemas with a compatibility check (the ADL's `Published Schema` and
`Compatibility Check` capabilities).** Each event contract is an AsyncAPI 3.0 document,
`contracts/asyncapi/<contract>.yaml` (`scheduled-test`, `student-answer`, `graded-answer`),
whose message payload is a JSON Schema with every field the ADL names, `contract_version`
included, and `additionalProperties` allowed so a consumer tolerates a field it does not
know. The repository is the schema registry: the released version of each schema is kept
beside it as `contracts/released/<contract>-v1.yaml`, and the build compares them. The
build fails when a schema change would break an existing consumer: a required field
removed or renamed, a field's type changed, or a new required field added without a
default. Adding an optional field passes. These documents are what earns each event the
top class on the book's contract-abstraction scale, so the README says so.

## Seed data

`test-db` is pre-seeded, idempotently (create each row only if absent), on first start of
`test-admin-service`: two administrators (`admin` and `proctor`, password `make-the-grade`),
the deterministic roster above, and two grade-5 tests of 5 questions each, three multiple
choice (four choices) and two true/false, with answer keys, one scheduled for "today" and
one unscheduled, so the dropdown has something to select. Five questions keeps a live
demonstration short. The questions are the fun part of this demonstration, so write them
to entertain: Monty Python (the airspeed velocity of an unladen swallow, what floats in
water), Douglas Adams (the answer to life, the universe and everything), Star Trek and Star
Wars, Tolkien, and the like, each still a well-formed question with one unambiguous
correct answer, nothing lorem ipsum and nothing a reader could find offensive. The two
tests are `year5-math-a` (the math test, numbers and logic with the same humor) and
`year5-science-a` (the science test).

## The prerequisite check, `scripts/check-prerequisites.sh`

A reader should be able to ask "will this work on my cluster?" before anything is
installed and without anything changing. Ship a bash script, named exactly
`scripts/check-prerequisites.sh`, that only observes and never installs, and prints a
report in three tiers matching the README's prerequisites:

1. **Required to install and run:** `kubectl` on the path and a reachable current
   context; `helm`; `python3` (the walk script and the simulator need it); `curl` (the walk script needs it); a Kubernetes version the chart supports; and, when the namespace
   already exists, whether every expected Deployment is ready (the eight services, the two
   gateways, the two databases, the cache, both brokers).
2. **Required to build your own images:** `docker` with a running daemon, and `pack`.
   Reported as optional, with the note that the published images make building
   unnecessary.
3. **Needed by the dashboard and the runtime fitness functions:** the `istio-injection`
   label on the namespace and an `istiod` Deployment ready; the Prometheus Operator CRDs
   (`podmonitors.monitoring.coreos.com`) present and a Prometheus pod ready in
   `observability`; a Grafana pod ready; a Tempo Service in `observability` answering on
   its query port; and, when the system is installed and the Prometheus Operator CRDs are
   present, the system's `PodMonitor`s present in its namespace (`kubectl get podmonitor`).
   The chart renders its `PodMonitor`s only when those CRDs exist at install time, so a
   system installed before the layers has none and Prometheus scrapes nothing from it: that
   line reads `missing` and names the fix, `helm upgrade mtg charts/mtg -n mtg
   --reuse-values`, noting that a restart does not create them. Each line that fails says what it disables in plain words, for example
   `Tempo is not responding: end-to-end traces and per-hop latency will not be available`,
   and points at `kubernetes-setup/README.md` by its path from the repository root (the
   root README runs the script from there), whatever directory the script runs from.

Every line is one of `ok`, `missing`, `not responding` or `skipped`, with the reason.
Tiers 2 and 3 only warn. The script exits 0 when tier 1 passes, 1 when it does not, and
closes with one sentence: either that the demonstration should work, or that it may not
work correctly and which pieces are the cause. `--quiet` prints only the failures. Keep it
portable (bash 4, `kubectl`, `helm`, `curl`; no `jq`).

## The test day (must work end to end)

The exercise is one test day. Ship a script that walks it the way the book does, named
exactly `scripts/walk-test-day.sh`, and a student simulator named exactly
`scripts/simulate-students.py` (Python 3, standard library only, so a reader with Python
needs nothing to `pip install`). The simulator signs in N students from the roster
(default 100, `--students`), and for each one requests and answers every question as fast
as the Test Taker serves them, concurrently, and prints a summary (students, sign-ins,
answers submitted, elapsed time, answers per second; with `--rounds 3` and 100 students it
reports 100 students and 300 sign-ins, never 300 students). It also takes `--rounds N` (default 1) to
run the whole test day N times in a row, for a demonstration longer than five questions
allow: a student who signs in again starts the test over (the Test Taker resets that
student's position on a new sign-in; within a sign-in the test is forward only), the
answers are published again, and the Answer Recorder's upsert keeps one row per student,
test and question holding the latest answer, so the row count in `answers-db` stays
students times questions however many rounds run while every round writes to the
database. In the README, the script's output and any
other text a reader sees, call the whole thing **the test day** and the items below
**steps**, never "workflow" and never "smoke test".

1. An administrator signs in to the Admin UI and starts the scheduled test from the
   dropdown (`admin-signin-service`, `test-admin-service`): one `scheduled-test` message.
2. The Test Publisher loads the test into the cache (`test-publisher-service`).
3. Students sign in (`student-signin-service`) and take the test, forward only, one
   question at a time (`test-taker-service`): one `student-answer` message per answer,
   each confirmed durable before the next question appears.
4. The Auto Grader grades each answer against the cache (`auto-grader-service`): one
   `graded-answer` message per answer.
5. The Answer Recorder writes every graded answer to `answers-db`
   (`answer-recorder-service`).
6. The administrator requests the reports (`reporting-service` through `admin-gateway`).

The walk script and the simulator must survive a port-forward dropping under load, which
`kubectl port-forward` does: detect the lost connection, re-establish the forward, and
continue, rather than stopping partway through the day.

The walk script performs step 1 through the admin gateway the way the browser would,
waits for step 2, runs the simulator for steps 3 to 5, waits for the broker to drain,
then requests the four reports in step 6 and prints them.

## User interfaces

- **Admin UI** (React, behind `admin-gateway`): sign-in; a Tests area that lists tests
  with their questions and keys; a Schedule area with the scheduled tests and the
  dropdown plus a "Start test day" button that publishes the selected test; a Reports
  area with four buttons that fetch and show the four reports.
- **Student UI** (React, behind `testing-gateway`): sign-in with student id, school id and
  teacher id; then one question at a time with its choices, a Submit button, no back
  button, a progress indicator, and a finished screen with the count of answers
  submitted. The Student UI shows no grades.

## Observability contract

Every service emits metrics and traces so that on a cluster with a Prometheus Operator
(kube-prometheus-stack) plus Grafana and Tempo, metrics accumulate, a dashboard populates,
and one student's answer is queryable as ONE end-to-end trace from the Test Taker through
the Auto Grader to the Answer Recorder across two broker hops. None of it is required to
run: with the stack absent, metrics are still exposed and trace export no-ops.

Metrics:

- Expose `/actuator/prometheus` on every service. Emit the request-latency histogram
  `http_server_requests_seconds` via Micrometer with
  `management.metrics.distribution.percentiles-histogram.http.server.requests=true`.
  Expose the HikariCP pool metrics on the two database-owning services and the RabbitMQ
  listener metrics on every consumer.
- Scrape with a **PodMonitor per application service**, each relabeling the pod's name
  onto a `service` metric label so every series is attributable to a named service. Add a
  PodMonitor for each broker's RabbitMQ Prometheus plugin (port 15692) so
  `rabbitmq_queue_messages_ready` and the consumer count per queue are available with the
  broker named on every series, and one
  for the `istio-proxy` sidecars that builds the address from the pod IP with a relabeling
  (`sourceLabels: [__meta_kubernetes_pod_ip]`, `targetLabel: __address__`, `replacement:
  $1:15020`); do NOT set `targetPort: 15020` on it, because the Operator resolves
  `targetPort` against ports declared in the pod spec and an injected sidecar declares
  none, so the target is silently dropped. Do NOT put `prometheus.io/scrape` annotations on
  the pods on an Operator cluster; offer them only as an alternative for a plain Prometheus.

Tracing (end to end ACROSS the broker):

- **Verify the observability property namespace against the Spring Boot version you
  pin, at generation time.** Configuration keys move between major versions, and Spring
  ignores an unknown property silently, so a stale key yields a service that starts
  clean, serves traffic, exports metrics, logs no error and emits ZERO traces. This has
  happened before on a sibling system: `management.otlp.tracing.endpoint` is the Spring
  Boot 3.x key, and on Spring Boot 4.x it is
  `management.opentelemetry.tracing.export.otlp.endpoint`. Read the reference
  documentation for the version you pinned; do not carry property names or the starter
  set over from memory.
- Export OTLP traces to the in-cluster Tempo directly, full `.../v1/traces` path, sample
  at 1.0 by default; export degrades to a warning when Tempo is absent.
- Do NOT trace the actuator endpoints (an `ObservationPredicate` that rejects `/actuator`
  server requests); they are probe and scrape traffic that would bury real traces.
- One answer MUST be ONE trace: `test-taker-service -> student-answer -> auto-grader-service
  -> graded-answer -> answer-recorder-service`. The producer injects the W3C `traceparent`
  into the message headers and the consumer continues the trace. Enable listener AND
  template observation (`spring.rabbitmq.listener.simple.observation-enabled`,
  `spring.rabbitmq.template.observation-enabled`). Gotcha: a hand-built `new
  RabbitTemplate(...)` bean does NOT pick up the ObservationRegistry, so its publishes
  carry no context; rely on Boot's auto-configured template (define only a
  `MessageConverter` bean). Publish from within the consumer's scope so the producer span
  is a child of the consumer span.

Dashboard:

- Ship a Grafana dashboard as a ConfigMap labeled `grafana_dashboard: "1"`, titled exactly
  `Make the Grade: test day`, in folder `Make the Grade`, with these panels in this order:
  `student-answer queue depth` as a time series with a constant threshold line at the
  ADL's 100; `graded answers per second`; `Auto Grader replicas` (desired and available from kube-state-metrics; any "scraped" series counts only the application's own target, never the `istio-proxy` sidecar's, so 8 pods read 8, not 16); `answers-db connections
  (active, pending) vs the ADL limit (10)`; and per-service RED panels (rate, errors,
  p50/p95/p99) keyed on the `service` label, with the Test Taker's p95 against a 200 ms
  threshold line. Series from a replaced pod linger in Prometheus for a few minutes after a
  reinstall or rollout, so a panel that sums across pods double-counts until they go
  stale: aggregate over pods that are up (join on `up == 1`), and the README says how the
  panels read in the minutes after a rollout. Exercise this: reinstall, then confirm the
  connections panel shows 8 held, not 16. `up == 1` alone is not enough (a replaced pod's
  series stays up for minutes): drop pods that no longer run, for example by joining on
  kube-state-metrics' `kube_pod_status_phase{phase="Running"} == 1`, and never claim a
  number for the minutes right after a reinstall that a run did not show. The Grafana to Tempo datasource is a one-time cluster resource, not
  shipped per app.

## The static fitness functions (the build is the fitness function)

Generate a Maven module `architecture-fitness` at the repository root, depending on all
eight service modules in test scope, that turns the static half of the ADL into executable
tests, so that `./mvnw verify` IS the structural, data-ownership-by-configuration,
no-shared-library and engineering-metrics fitness function. One test per ADL `ASSERT`, and
every test's display name quotes the ASSERT it executes, so a red build names the rule.

- **ArchUnit** for the structural ADL: classes only in component packages (or the `app`
  package); no class in one service module depends on a class in another service module;
  the component dependency rules exactly as asserted; and the per-component normalized
  distance from the main sequence below 0.3, computed with ArchUnit's architecture
  metrics (`ArchitectureMetrics.componentDependencyMetrics`) over each service's component
  packages, reporting abstractness, instability and distance per component in the test
  output so the numbers can be printed.
- **PMD** in the build, failing it on any method with cyclomatic complexity of 10 or more,
  and **PMD CPD** failing it on 10 or more identical lines shared between files in
  different services (the ADL's `MAX_DUP_LINES`).
- **No shared library:** an ArchUnit test, or a build check, that fails if any module other
  than the eight services and `architecture-fitness` exists, or if any service depends on
  another module of this repository.
- **Contract versions:** a unit test per producer that the published message carries
  `contract_version`, and per consumer that an unknown version is rejected.
- **Published schemas:** a test per producer that the message it publishes validates
  against its AsyncAPI schema (a JSON Schema validator in the test scope only), and a
  compatibility test per contract that compares `contracts/asyncapi/<contract>.yaml`
  with `contracts/released/<contract>-v1.yaml` under the rules above. Prove the
  compatibility test can fail: a test fixture with a removed required field and one with a
  changed type must each be reported as breaking, and an added optional field must not.

Also ship ordinary unit tests per service, and make the generated code itself respect the
limits: keep methods under cyclomatic complexity 10 by extracting methods and dispatch
tables rather than nesting conditionals, and keep each component package close to the
main sequence (concrete leaf packages with few dependents are fine; a package many others
depend on should be interfaces).

**The build's verdict must be demonstrable, red as well as green.** Ship
`scripts/demo-red-build.sh`: it copies the tree to a temporary directory, plants ONE known
violation of one named static ASSERT there (a class in a Testing-domain service that
imports a class from an Administration-domain service, breaking the ASSERT in the
domain-services manifest, `ASSERT(each SERVICE HAS NO DEPENDENCY ON other services)`), runs `./mvnw -B -q verify -pl architecture-fitness -am`
on the copy, prints the failing build test's name and the ASSERT it quotes, removes the
copy, and exits 0 when the build failed as expected (1 if it passed). The committed tree is
never touched. The README shows how to run it next to `./mvnw verify`, and names one build
test and the ASSERT it executes as the example a reader can open. Run the script and the
green build before finishing.

## Names the fitness repository depends on (pinned)

A separate repository holds the ADL files above, the runtime fitness functions and a
read-only MCP server that observes this system. The book prints these names and the tools
read them. A regeneration is free to change anything else; these stay exactly as written.

- The generated tree is dropped into its repository as the directory `make-the-grade/`,
  beside the hand-maintained `prompts/` and `kubernetes-setup/`; name it that way wherever
  the README draws the layout, never `mtg/`.
- Namespace `mtg`; chart `charts/mtg`; scripts `scripts/build-images.sh`,
  `scripts/load-images.sh`, `scripts/walk-test-day.sh`, `scripts/simulate-students.py`,
  `scripts/check-prerequisites.sh`, `scripts/demo-red-build.sh`.
- Service and gateway names, which are also the Deployment, Service and `app` label
  values: `admin-signin-service`, `test-admin-service`, `reporting-service`,
  `student-signin-service`, `test-publisher-service`, `test-taker-service`,
  `auto-grader-service`, `answer-recorder-service`, `admin-gateway`, `testing-gateway`.
  Image names are `mtg-<name>`, ten of them.
- The build script's contract, because a GitHub Actions workflow outside this tree calls
  it: `scripts/build-images.sh` reads `REGISTRY` (a registry prefix; unset means the
  registry-less `local/`), `IMAGE_TAG` (default `latest`) and `PUSH` (`1` pushes after
  building), builds every image as `<REGISTRY or local>/mtg-<name>:<IMAGE_TAG>`, and with
  the single argument `--list` prints the ten image names, one per line, and builds
  nothing. Given one or more of exactly those printed names as arguments, it builds only
  those images (the repository's image workflow calls it once per listed name); a name it
  does not know is an error, never a silent build of nothing. A file `.java-version` at the tree root holds the pinned Java major version as
  a bare number, which the build script passes to the buildpack.
- The chart value `global.image.pullSecret` (default empty) names an existing Secret in the
  namespace that every Deployment lists under `imagePullSecrets` when it is set, so a
  private registry works without patching the service account.
- Databases: `test-db` serving database `test` as role `test`, and `answers-db` serving
  database `answers` as role `answers`, each with its own password. `DB_URL` values are
  exactly `postgresql://test-db:5432/test` and `postgresql://answers-db:5432/answers`.
  The cache is `qa-cache` and `CACHE_URL` is `redis://qa-cache:6379`. The brokers are the
  Deployments and Services `admin-broker` and `testing-broker`; `BROKER_URL` is
  `amqp://admin-broker:5672` or `amqp://testing-broker:5672`; each broker's management API
  listens on 15672 with user `mtg` (password in the Secret `<broker>-credentials`, key
  `password`), and its Prometheus plugin on 15692.
- Broker topology: on `admin-broker`, exchange `mtg.admin` and queue `scheduled-test`
  (consumer `test-publisher-service`); on `testing-broker`, exchange `mtg.testing` and
  queues `student-answer` (consumer `auto-grader-service`) and `graded-answer` (consumer
  `answer-recorder-service`); no `.q` suffix. Message header and field `contract_version`.
- Contract schemas: `contracts/asyncapi/scheduled-test.yaml`, `student-answer.yaml`,
  `graded-answer.yaml`, and their released copies under `contracts/released/`.
- The `answers-db` table of graded answers is `graded_answers` with columns
  `student_id`, `teacher_id`, `school_id`, `test_id`, `question_id`, `answer`, `correct`,
  `recorded_at`, unique on (`student_id`, `test_id`, `question_id`).
- The Auto Grader's metering variable is `GRADE_DELAY_MS` and its Helm value is
  `autoGrader.gradeDelayMs`; its replica count is `autoGrader.replicas`. The Test Taker's
  replica count is `testTaker.replicas`.
- The seeded test that is scheduled for today has `test_id` `year5-math-a`; the
  unscheduled one is `year5-science-a`.
- Time zone: a test day belongs to the education authority's calendar, not to the server's.
  The chart value `global.timeZone` (an IANA zone name, default `UTC`) is passed to every
  service as `TZ`, and every "today" the system computes (seeding the schedule, scheduling a
  test for today, the schedule's dates) uses that zone, never the container's default. The
  UIs show instants (when a test day started, when an answer was recorded) in the browser's
  own time zone with its abbreviation, and show calendar dates (a test's date) as stored. The
  README shows how to set `global.timeZone`, for example `America/New_York`, as an upgrade of
  the installed release with `--reuse-values`, so it keeps every value set earlier (a reader's
  image pull secret among them).
- Every `helm upgrade` the README prints after the first install carries `--reuse-values`,
  and the README says why once: without it an upgrade drops the values set at install.
- The REST paths the walk script and the simulator use, through the gateways:
  `POST /svc/admin-signin-service/sign-in`, `POST /svc/test-admin-service/schedule/{test_id}/start`,
  `POST /svc/student-signin-service/sign-in`, `GET /svc/test-taker-service/next`,
  `POST /svc/test-taker-service/answer`, `GET /svc/reporting-service/reports/{student|teacher|school|question}`.
- Grafana: dashboard `Make the Grade: test day`, folder `Make the Grade`, panel titles as
  listed above. Call the declared numbers thresholds everywhere, never budgets.
- Counters the consistency fitness function reads from Prometheus, one Micrometer counter
  each, labeled `service` by the PodMonitor: `mtg_answers_accepted_total` on the Test
  Taker (incremented only after the publish confirm), `mtg_answers_graded_total` on the
  Auto Grader, `mtg_answers_recorded_total` on the Answer Recorder (incremented on every
  write, a retake's replacement included, so it equals the graded answers acknowledged).
- Cache layout in `qa-cache`, which the grade check reads with `valkey-cli` inside the
  pod: one hash per question at key `mtg:test:<test_id>:q:<question_id>` with fields
  `text`, `choices` (JSON array) and `answer_key`; the ordered question list of a test at
  `mtg:test:<test_id>:questions` (a list of question ids); a student's position at
  `mtg:test:<test_id>:student:<student_id>:position`.

## Acceptance criteria

- **Every image builds with Buildpacks and Docker alone:** `scripts/build-images.sh`
  produces all ten images with no JDK, Maven or Node on the host beyond the Docker
  daemon and the `pack` CLI; `./mvnw verify` passes, which includes the unit tests, the
  ArchUnit tests, PMD and CPD.
- `helm install` brings up the eight services, the two gateways, the two PostgreSQL
  instances, Valkey and the two RabbitMQ brokers, and the whole test day works end to end, with or without
  Istio and the observability stack present. "Works end to end" means **driven through the
  two browser UIs** (sign in as an administrator, start the test day, sign in as a student,
  take the test to the finished screen, request the reports) as well as through
  `scripts/walk-test-day.sh` with 100 simulated students. A UI is reachable by
  port-forwarding only its gateway.
- **The walk script reads queue state from the broker, not its lagging statistics:** a
  message published a moment ago reads as 0 in the management API's plain queue
  statistics; read depth and consumers with `?disable_stats=true&enable_queue_totals=true`
  (or `rabbitmqctl`), so a `scheduled-test` message waiting with no Test Publisher is seen
  as waiting and the walk stops at step 2 saying so.
- **The walk script narrates a failure as plainly as a success:** while it waits for the
  queues to drain it prints each queue's depth beside its consumer count, so a queue with
  no consumer is named as such ("graded-answer: 500 ready, 0 consumers: the Answer Recorder
  is not running") instead of being waited on silently; its recorded count is this test
  day's rows, not the table total left by earlier days; `DRAIN_TIMEOUT` is documented; and
  when a step fails on an HTTP error it prints the status code and the route ("the student
  report failed: HTTP 503 from /svc/reporting-service/...").
- **The backlog is real:** 100 students times 5 questions is 500 answers per test day,
  and they arrive within seconds because a student waits only for the publish confirm,
  never for the grade. With the defaults (one Auto Grader replica, `GRADE_DELAY_MS` 200)
  one test day keeps the `student-answer` queue above the ADL's threshold of 100 for well
  over a minute, and three rounds back to back (`--rounds 3`, 1,500 answers) for several
  minutes. **The scale-out must visibly matter:** scaled to `MAX_AUTO_GRADERS` (8) when the
  depth crosses 100, the three-round backlog drains in less than half the time one grader
  takes, counting the time the new replicas take to start. Measure both drain times on the
  cluster and give them in your final report (not in the README).
- **The connection limit is real:** `answers-db` refuses an eleventh client connection
  (show the `psql` error in the README), and at 100 students the pool metrics show
  pending connections at zero and at least one connection idle.
- **Observability is verifiable, not merely wired** (on a cluster with the Prometheus
  Operator and Grafana and Tempo): every service's PodMonitor target is UP with a `service`
  label; `rabbitmq_queue_messages_ready{queue="student-answer"}` exists; `count(up{job=~
  ".*istio-proxy.*"})` and `istio_requests_total` are non-zero; the dashboard shows the
  queue climbing and draining; and one student's answer appears in Grafana's Tempo view as
  ONE trace spanning `test-taker-service -> auto-grader-service -> answer-recorder-service`
  across the broker, not three disconnected traces. Query Tempo and confirm its list of
  known service names includes every service that should be emitting before you claim
  tracing works. A correct-looking setting is not evidence.
- **The ADL holds:** every service reaches only the database and cache the ADL allows,
  and the `DB_URL`, `CACHE_URL` and `BROKER_URL` vars say so; every edge's communication
  style matches its declaration; the report forward is a real synchronous hop through
  `admin-gateway`; each quantum publishes only to its own broker and the only cross-quantum
  edges are the Test Publisher reading `admin-broker` and the Answer Recorder reading
  `testing-broker`; no module is shared between quanta; every message carries
  `contract_version` and validates against its published schema; the compatibility check
  passes on the shipped schemas and fails on a planted breaking change.
- **No answer lost:** after a full simulated test day and both brokers drained,
  `graded_answers` holds exactly students times questions rows, and the Answer Recorder,
  restarted mid-run, leaves no duplicate and no gap.
- **The prerequisite check is exercised, not just written:** on a bare cluster it reports
  tier 3 missing and exits 0; with the cluster layers installed every line reads `ok`;
  with Tempo scaled to zero it names Tempo and what that disables; with the system installed
  before the layers it reports the `PodMonitor`s missing and names the `helm upgrade`.
- **The README MUST open with a PREREQUISITES section that names every tool and links its
  install page**, and the first command in it is `scripts/check-prerequisites.sh`, so a
  reader learns what is missing before installing anything; organized in three tiers: (1) install and run, `kubectl`, Helm and a local
  Kubernetes, with an install link for each and a note that the published images mean
  nothing has to be built; (2) build your own images, Docker and the `pack` CLI, noting
  that Buildpacks mean no JDK, Maven or Node on the host; (3) only for the fitness
  functions that observe runtime behavior, the mesh and the observability stack, installed
  BEFORE the system (the mesh injects sidecars only into pods started after the namespace is
  labeled, and the chart renders its `PodMonitor`s only when the Prometheus Operator CRDs
  already exist), pointing once and prominently at `../kubernetes-setup/README.md` (a hand-maintained directory
  beside this tree, not yours to write) as the single ordered walkthrough of those installs
  with the values files the chart assumes. Say that nothing in this repository installs
  Istio, link `https://istio.io/latest/docs/setup/getting-started/#install`, name the
  `demo` profile as the one these instructions assume and say `default` also works. Close
  the section with a short "New to Kubernetes?" note for a reader who has never used
  Kubernetes, Helm or Istio: the O'Reilly book *Kubernetes: Up and Running*
  (`https://learning.oreilly.com/library/view/kubernetes-up-and/9781098110192/`), and the
  interactive O'Reilly labs on the basics (`https://www.dijure.com/labs/lab_basics/`), Helm
  (`https://www.dijure.com/labs/lab_helm/`), Istio
  (`https://www.dijure.com/labs/lab_istio-intro/`), Prometheus and Grafana
  (`https://www.dijure.com/labs/lab_prometheus-grafana/`) and the full collection
  (`https://www.dijure.com/labs/`). Name no version of any cluster layer in the README:
  `../kubernetes-setup/README.md` holds every version in one place.
- Ship it as a normal open-source repository (the repository this lands in already
  carries an Apache 2.0 `LICENSE` at its root, so do not write one) with a top-level README
  with full instructions to install from the published images, build your own, deploy,
  access both UIs, walk the test day, run the simulator, read the dashboard, and how
  observability is wired. State any count you state (services, images, queues) by counting
  what you generated; a README that says one number and lists another is a defect.
- **Every step in the README ends with a command that exits when the step is done and
  says what success looks like:** `kubectl -n mtg rollout status deploy --timeout=5m` after
  an install (and the count of Deployments it waits for, with every pod 2/2 under Istio),
  never `get pods -w`. Every `port-forward` names the port the rendered Service declares;
  before finishing, run each `port-forward` command in the README against the cluster.
  Creating the namespace is safe to run again (`kubectl get namespace mtg || kubectl
  create namespace mtg`), because `kubernetes-setup/install.sh` may have created it.
  The README states no number measured on a run (latencies, rates, queue peaks, drain
  times, connection counts, counts of tests in the build): those vary by machine and the
  book carries the measured run. It states only values the ADL or the chart pins
  (thresholds, limits, pool sizes, `GRADE_DELAY_MS`, replica bounds) and says what green
  and red look like and how to read them. Measured numbers go in your final report.
- **The README states which cluster everything acts on:** kubectl's current context, which the
  check prints; point `KUBECONFIG` or the current context at the cluster you mean before
  installing.
- **Port-forwards in the README run in the background (`&`)**, one per line, with the URL in a
  comment, and the Clean up stops them.
- **The README MUST end with a CLEAN UP section,** as a courtesy to a reader who borrowed a
  cluster for the chapter. It opens with "If you ran the fitness functions, run the fitness
  repository's Clean up first." It stops the port-forwards it started (both gateways and
  Grafana) by PID, matching only processes whose program is kubectl, never `pkill -f`, which
  kills the shell that runs it: `ps -eo pid,args | awk '$2 ~ /(^|\/)kubectl$/ &&
  /port-forward/ && /(admin-gateway|testing-gateway|kube-prometheus-stack-grafana)/ {print
  $1}' | xargs -r kill`. It says Grafana keeps an empty "Make the Grade" folder until it is
  deleted in the UI or Grafana is removed. Then `helm uninstall mtg -n mtg`,
  delete the `mtg` namespace (which removes the databases' volumes and the image pull
  secret), and remove locally built images if section "Build your own images" was used.
  Say that it leaves the cluster layers in place and point at
  `../kubernetes-setup/README.md` for removing those. Run every command in it on the test
  cluster and confirm `kubectl get all,pvc -n mtg` then finds nothing.
- Wording for readers, in the READMEs, script output and comments: call the exam a
  "student test" wherever "test" alone could be read as a software test (a unit test, an
  integration test, an ArchUnit test, a fitness function), and keep plain "test" where the
  meaning is already clear, as in "test day", "scheduled test" and the UI labels students
  and administrators see. Describe the system's users as an education authority's schools
  and school years, never a state and its grades.

Make reasonable decisions about internal structure and proceed. Do not ask clarifying
questions about code organization.
