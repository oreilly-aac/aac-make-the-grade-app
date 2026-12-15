# Make the Grade

### Architecture as Code - Specifying Architecture for Humans and Agents

Companion repository for the book *Architecture as Code* by [Neal Ford](https://nealford.com/),
[Mark Richards](https://www.developertoarchitect.com/mark-richards.html) and
[Jonathan Johnson](https://www.dijure.com/) (O'Reilly). This is **Make the Grade**, the
standardized-testing system the book's closing chapter builds from a page of requirements:
the architect decides, the decisions become ADL, an agent generates the system to that ADL,
and the same ADL then governs what runs.

**Generated code.** Everything under `make-the-grade/` was written by an AI coding agent,
[Claude Code](https://code.claude.com/) running Anthropic's Claude Opus 5.5 model, from the
single prompt in `prompts/`, with no hand edits afterwards. The authors wrote the prompt, the
ADL it embeds, this README, `kubernetes-setup/` and the image workflow. The section "About
the example instance" at the end records the run that produced the committed tree.

This repository is the **system**: the generated application, its Helm chart, and the prompt
that produced it. Its companion, [`aac-make-the-grade-fitness`](https://github.com/oreilly-aac/aac-make-the-grade-fitness),
is the **governor**: the ADL, the fitness functions, and the MCP server that lets an agent
observe this system and hold it to the architecture. The two are separate on purpose.
Fitness functions are day 2 operations; they have their own lifecycle and their own
repository.

The two Sysops Squad repositories ([`aac-ticketing-monolith`](https://github.com/oreilly-aac/aac-ticketing-monolith)
and [`aac-ticketing-distributed`](https://github.com/oreilly-aac/aac-ticketing-distributed))
are the book's sandbox, built to be broken and regenerated. Make the Grade is a complete
worked example to install, read and adapt.

## What is here

| Path | What it is | Who maintains it |
|---|---|---|
| `prompts/generate-make-the-grade.md` | the one prompt that generated the whole system, published so you can see how it was made; you are not expected to run it | the authors |
| `make-the-grade/` | the generated system: eight Java services, two gateways, the Helm umbrella chart at `charts/mtg`, the scripts, the static fitness functions in `architecture-fitness`, and its own README with the exact commands | the generator, except `make-the-grade/README.md`, which the authors maintain and the generator receives as input |
| `kubernetes-setup/` | the cluster layers the chart does not install (Istio, Prometheus and Grafana, Tempo), in order, with the values files the chart assumes | the authors |
| `.github/workflows/build-images.yaml` | builds every image with Cloud Native Buildpacks and publishes it to GHCR | the authors |

## The system in one paragraph

Two business domains, Administration and Testing, in two architecture quanta with a
database each. An administrator maintains tests and schedules them in the Test Database,
and starts a test day from a dropdown, which publishes the scheduled test to a queue on
the Administration quantum's RabbitMQ broker; each quantum has its own broker. A Test Publisher loads it into a Valkey cache. Students sign in and take the test
one question at a time, forward only; each answer is published to a queue and confirmed
durable before the next question appears, which is how no answer is ever lost. An Auto
Grader grades against the cache and publishes the graded answer; an Answer Recorder writes
it once to the Student Answers Database; a Reporting service reads that database for the
administrator's reports. The ADL that records every one of those decisions is in the
fitness repository under `adl/`, one file per intersection of the book.

The exercise runs the kata's architecture at a scale a laptop cluster can show: 100
concurrent students and an answer database that accepts 10 connections, instead of the
kata's 200,000 and 300.

## Install and run

Install the cluster layers first, then the system. The mesh and the observability stack
come from [`kubernetes-setup/`](kubernetes-setup/README.md) in one command,
`kubernetes-setup/install.sh`. The order matters: the chart creates its Prometheus
`PodMonitor`s only when the Prometheus Operator's CRDs already exist at `helm install`
time, and the mesh injects sidecars only into pods started after the namespace is labeled.
If the system went in first, run `kubernetes-setup/install.sh`, then
`helm upgrade mtg make-the-grade/charts/mtg -n mtg --reuse-values` and
`kubectl -n mtg rollout restart deployment`; a restart alone does not create the
`PodMonitor`s.

The generated [`make-the-grade/README.md`](make-the-grade/README.md) holds every command,
value and port, and this README does not repeat them. Follow its sections in order, from
Prerequisites (with the check script) and Install from the published images through the two
UIs, the test day, the simulator and Observability (the dashboard). A JDK is needed only to
run the build's static fitness functions (`./mvnw verify`), and Python 3 for the walk script
and the simulator.

### New to Kubernetes?

You do not need to know Kubernetes, Helm or Istio to read the book, but running this system
uses all three. If they are new to you, start here:

- *Kubernetes: Up and Running*, the O'Reilly book, is a good first read on what Kubernetes is
  and how `kubectl` works with it:
  https://learning.oreilly.com/library/view/kubernetes-up-and/9781098110192/
- Interactive O'Reilly labs that run in your browser, with nothing to install:
  - Kubernetes basics (clusters, pods, deployments, services, `kubectl`): https://www.dijure.com/labs/lab_basics/
  - Helm, the package manager this system installs with: https://www.dijure.com/labs/lab_helm/
  - Istio, the service mesh the fitness functions read and inject faults through: https://www.dijure.com/labs/lab_istio-intro/
  - Prometheus and Grafana, the metrics and dashboard layer: https://www.dijure.com/labs/lab_prometheus-grafana/
  - The full collection: https://www.dijure.com/labs/

### While the images are private

Until the book is published, the images on GHCR need credentials to pull. Before the
install, put a pull secret in the `mtg` namespace from a GitHub token that carries
`read:packages` (here, the GitHub CLI's), without the token reaching the command line,
and name it in the install. Every line is safe to run again:

```bash
kubectl get namespace mtg >/dev/null 2>&1 || kubectl create namespace mtg
kubectl label namespace mtg istio-injection=enabled --overwrite
gh auth token | python3 -c 'import base64,json,sys; t=sys.stdin.read().strip(); u=sys.argv[1]; print(json.dumps({"auths":{"ghcr.io":{"auth":base64.b64encode(f"{u}:{t}".encode()).decode()}}}))' "$(gh api user -q .login)" \
  | kubectl -n mtg create secret generic ghcr --type=kubernetes.io/dockerconfigjson \
      --from-file=.dockerconfigjson=/dev/stdin --dry-run=client -o yaml \
  | kubectl apply -f -
```

The token needs the `read:packages` scope, and `write:packages` includes it: `gh auth status` lists its scopes, and
`gh auth refresh -h github.com -s read:packages` adds it. Then add
`--set global.image.pullSecret=ghcr` to the first `helm upgrade --install` in
`make-the-grade/README.md`, and add `--reuse-values` to every later `helm upgrade` you run,
or the upgrade drops the secret and the pods stop pulling. Once the repository is public, the images are too, and this
section goes away.

## Run the fitness functions

The static half of the ADL is checked by the build: `./mvnw verify` inside
`make-the-grade/` runs the ArchUnit tests for structure and distance from the main
sequence, PMD for cyclomatic complexity, and CPD for duplication across services, one test
per ADL assert. The runtime half, from data ownership to the full distance-from-main
measurement, lives in the fitness repository; with the layers from `kubernetes-setup/`
already installed, follow its README.

## Clean up

Clean up in the reverse order of installing. If you ran the fitness functions, start with
the Clean up section of the fitness repository's `mcp-tools/README.md`, which puts back
anything it changed. Then the Clean up section of `make-the-grade/README.md` removes the
system and its namespace. Last, the Clean up section of
[`kubernetes-setup/README.md`](kubernetes-setup/README.md) removes Tempo, Prometheus and
Grafana, and Istio, if you installed them for this chapter and nothing else on the cluster
uses them.

## About the example instance

The tree under `make-the-grade/` is one captured run of the prompt. Two runs of the same
prompt produce two different trees, and the book describes this one. Nothing in it is
hand-edited: when the system needs to change, the prompt changes and the tree is
regenerated in an empty directory, so the prompt stays a true account of how the system
was made. The names the book and the fitness repository depend on are pinned in the
prompt's last section and survive a regeneration; everything else may differ.

The committed tree was generated on 2026-11-06 by Claude Code 2.1.318 running Claude Opus
5.5, in one autonomous session against a Docker Desktop Kubernetes cluster with Istio,
Prometheus, Grafana and Tempo, and it met the prompt's acceptance criteria in that session:
the build's fitness tests pass, including the schema compatibility check; a test day of 100
students runs end to end through both UIs; one Auto Grader falls behind and the scale-out to
the ADL's maximum drains the backlog in well under half the time; the answers database
refuses the eleventh connection; and one answer is one trace across both brokers. The book
carries the measured run; this README and the generated one state only what the ADL and the
chart pin.

Apache 2.0. See [LICENSE](LICENSE).
