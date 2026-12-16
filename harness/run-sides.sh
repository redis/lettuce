#!/usr/bin/env bash
# Runs the benchmarks (CommandPathBenchmark, LocalhostCommandBenchmark) for every side, one JMH fork at a time, in
# rounds: each round runs every side once and starts one side later than the round before, so every side runs first,
# in the middle and last equally often.
#
# Usage: run-sides.sh <rounds> <results-dir> <side>...
#   side: <tree>:<setting>, for example base:OFF or cand:TRACING; <tree> is a built checkout in the current folder
#   writes <results-dir>/<tree>-<setting>-<round>.json: one fork of every benchmark
# Environment: JVM_ARGS, the flags of every forked JVM; JMH_RUN_ARGS, the measurement (each benchmark sets its own
# warm-up), and BENCHMARKS, the JMH benchmark pattern (defaults below)
set -euo pipefail

rounds=$1
results=$(mkdir -p "$2" && cd "$2" && pwd)
shift 2
sides=("$@")
count=${#sides[@]}
run_args=${JMH_RUN_ARGS:--i 3 -r 1}
benchmarks=${BENCHMARKS:-'(CommandPath|LocalhostCommand)Benchmark'}

for round in $(seq 1 "$rounds"); do
  for position in $(seq 0 $((count - 1))); do
    side=${sides[$(((round - 1 + position) % count))]}
    tree=${side%%:*}
    setting=${side#*:}
    echo "round $round: $tree $setting"
    # shellcheck disable=SC2086 # run_args holds several JMH options
    (cd "$tree" && java -Xmx2G -cp "target/test-classes:target/classes:$(cat jmh-classpath.txt)" \
      org.openjdk.jmh.Main "$benchmarks" -p setting="$setting" -f 1 $run_args -bm avgt -tu ns -prof gc \
      -jvmArgsAppend "$JVM_ARGS" -rf json -rff "$results/$tree-$setting-$round.json")
  done
done
