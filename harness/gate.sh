#!/usr/bin/env bash
# The whole benchmark gate, called by the workflow on feature/observability. Run from a folder holding three
# checkouts: harness/ (this branch), base/ and cand/. Everything about how we measure and report lives here, so
# changing it never touches the feature branch.
#
# Environment: BASE_NAME and CAND_NAME, the names to show; FORKS, rounds per side (default 15).
# Writes: results/ (one JMH result file per side and round), chart-data.json, and the summary to stdout and,
# on GitHub Actions, to the job summary.
set -euo pipefail

forks=${FORKS:-15}
jmh_version=1.36
# flags of every forked benchmark JVM, both sides alike: a fixed, pre-touched heap and an explicit GC.
# They replace the benchmarks' own @Fork flags, so -XX:-EliminateAllocations is repeated here.
export JVM_ARGS='-Xms2G -Xmx2G -XX:+AlwaysPreTouch -XX:+UseParallelGC -XX:-EliminateAllocations'

echo "::group::Machine"
lscpu
cpu=$(lscpu | sed -n 's/^Model name: *//p' | head -1)
cores=$(nproc)
base_sha=$(git -C base rev-parse HEAD)
cand_sha=$(git -C cand rev-parse HEAD)
# the content of harness/: the same for every run until a harness file changes
harness_id=$(git -C harness rev-parse HEAD:harness)
echo "base $base_sha, candidate $cand_sha, harness $harness_id"
echo "::endgroup::"

echo "::group::Build both sides with the same JMH version and the harness's benchmarks"
for tree in base cand; do
  perl -0pi -e "s#(<artifactId>jmh-(?:core|generator-annprocess)</artifactId>\s*<version>)[^<]+#\${1}$jmh_version#g" "$tree/pom.xml"
  cp harness/harness/*.java "$tree/src/test/jmh/io/lettuce/core/protocol/"
  # files in harness/candidate replace their copies in the candidate only, for settings main cannot build
  if [ "$tree" = cand ] && [ -d harness/harness/candidate ]; then
    cp harness/harness/candidate/*.java "$tree/src/test/jmh/io/lettuce/core/protocol/"
  fi
  (cd "$tree" && mvn -q -B -Pjmh test-compile \
    && mvn -q -B -Pjmh dependency:build-classpath -Dmdep.includeScope=test -Dmdep.outputFile=jmh-classpath.txt)
  grep -o "jmh-core-[0-9.]*\.jar" "$tree/jmh-classpath.txt"
done
echo "::endgroup::"

# JMH lists each benchmark with its parameters: param "setting" = {OFF, TRACING}
settings=$(cd cand && java -cp "target/test-classes:target/classes:$(cat jmh-classpath.txt)" org.openjdk.jmh.Main -lp CommandPathBenchmark \
  | sed -n 's/.*param "setting" = {\(.*\)}.*/\1/p' | tr -d ' ' | tr ',' '\n' | sort -u | tr '\n' ' ')
echo "candidate settings: $settings"
case " $settings " in *" OFF "*) ;; *) echo "no OFF setting in the candidate"; exit 1 ;; esac
sides="base:OFF$(for s in $settings; do printf ' cand:%s' "$s"; done)"

echo "::group::Run every side, one fork at a time, rotating the order every round"
# shellcheck disable=SC2086 # one argument per side
bash harness/harness/run-sides.sh "$forks" results $sides
echo "::endgroup::"

python3 harness/harness/summary.py --results results \
  --base-name "${BASE_NAME:-base}" --base-sha "$base_sha" --cand-name "${CAND_NAME:-candidate}" --cand-sha "$cand_sha" \
  --cpu "$cpu" --cores "$cores" --harness-sha "$harness_id" --chart-data chart-data.json \
  | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}"
