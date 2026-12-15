#!/usr/bin/env bash
# Demonstrates that the build is the fitness function, red as well as green.
#
# Copies the tree to a temporary directory, plants ONE known violation there, runs the build on
# the copy, prints the build tests that failed with the ASSERT each one quotes, and removes the
# copy. The committed tree is never touched.
#
# The planted violation: a class in a Testing-domain service (the Test Taker) imports a class from
# an Administration-domain service (Test Administration's ScheduledTestMessage), breaking
#   ASSERT(each SERVICE HAS NO DEPENDENCY ON other services)        (domain-services ADL)
# The import only compiles with a Maven dependency from the Test Taker on test-admin-service, and
# that dependency is itself a library shared between the quanta, so the static-quantum ADL's
#   ASSERT(No library is shared between Administration Quantum and Testing Quantum)
# and the contract ADL's ASSERT(No quantum publishes a shared-library channel) fail with it.
# One mistake, caught by every rule it breaks.
#
# Exits 0 when the build failed as expected, 1 if it passed (or failed for another reason).
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
EXPECTED='ASSERT(each SERVICE HAS NO DEPENDENCY ON other services)'
COPY="$(mktemp -d "${TMPDIR:-/tmp}/mtg-red-build.XXXXXX")"
trap 'rm -rf "$COPY"' EXIT

echo "Copying the tree to $COPY (the committed tree is not touched)..."
tar -C "$ROOT" --exclude=target --exclude=node_modules --exclude=dist --exclude=.git -cf - . | tar -C "$COPY" -xf -

TAKER="$COPY/testing/test-taker-service"
mkdir -p "$TAKER/src/main/java/mtg/testing/testtaker/answers"
cat_planted() {
  printf '%s\n' \
    'package mtg.testing.testtaker.answers;' \
    '' \
    '// PLANTED by scripts/demo-red-build.sh: a Testing-domain class importing an Administration-domain class.' \
    'import mtg.admin.testadmin.scheduling.ScheduledTestMessage;' \
    '' \
    'public class PlantedShortcut {' \
    '    public int questionsIn(ScheduledTestMessage scheduled) {' \
    '        return scheduled.questions().size();' \
    '    }' \
    '}'
}
cat_planted > "$TAKER/src/main/java/mtg/testing/testtaker/answers/PlantedShortcut.java"
python3 - "$TAKER/pom.xml" <<'EOF'
import sys
path = sys.argv[1]
pom = open(path).read()
planted = ("    <!-- PLANTED by scripts/demo-red-build.sh -->\n"
           "    <dependency><groupId>mtg</groupId><artifactId>test-admin-service</artifactId>"
           "<version>${project.version}</version></dependency>\n  </dependencies>")
open(path, "w").write(pom.replace("  </dependencies>", planted, 1))
EOF
echo "Planted: testing/test-taker-service/.../answers/PlantedShortcut.java imports"
echo "         mtg.admin.testadmin.scheduling.ScheduledTestMessage (expected to break $EXPECTED)"
echo
echo "Running ./mvnw -B -q verify -pl architecture-fitness -am on the copy..."
(cd "$COPY" && ./mvnw -B -q verify -pl architecture-fitness -am) > "$COPY/build.log" 2>&1
status=$?

if [[ $status -eq 0 ]]; then
  echo "The build PASSED with the violation planted: the fitness function did not catch it."
  exit 1
fi

echo "The build FAILED, as it should. Failing build tests and the ASSERT each one executes:"
python3 - "$COPY/architecture-fitness/target/surefire-reports" "$EXPECTED" <<'EOF'
import glob, sys, xml.etree.ElementTree as ET
reports, expected = sys.argv[1], sys.argv[2]
failed = []
for path in sorted(glob.glob(reports + "/TEST-*.xml")):
    for case in ET.parse(path).getroot().iter("testcase"):
        if case.find("failure") is not None or case.find("error") is not None:
            failed.append((case.get("classname"), case.get("name")))
for suite, name in failed:
    print("  FAILED  %s" % suite)
    print("          %s" % name)
found = any(name.startswith(expected) for _, name in failed)
print()
print("The planted ASSERT %s." % ("failed, as expected" if found else "did NOT fail"))
sys.exit(0 if found else 3)
EOF
verdict=$?
if [[ $verdict -ne 0 ]]; then
  echo "The build failed for another reason; its log:"
  tail -40 "$COPY/build.log"
  exit 1
fi
echo "Removing $COPY."
exit 0
