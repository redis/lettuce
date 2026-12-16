# Observability benchmark

This branch holds the benchmark gate for `feature/observability`: the harness (`harness/`), the
results (`data.js`) and the page that shows them (`charts.html`). The feature branch keeps only the
trigger, `.github/workflows/observability-benchmark.yml`, which checks out this branch and runs
`harness/gate.sh`.

## What we measure

The cost of Lettuce's observability per command: time and bytes allocated for one GET.

- **`CommandPathBenchmark`** (in memory): Lettuce's own work, with no network. A real
  `CommandHandler` gets a canned reply on the calling thread, so even small costs show and bytes are
  exact.
- **`LocalhostCommandBenchmark`** (through localhost): a whole command. A real `RedisClient` sends
  the GET over a localhost socket to `LocalhostRedis`, a stand-in for Redis in the same JVM. It shows
  how big a cost is next to a command's full time.

Each benchmark runs with every `Setting`: `OFF` (nothing observes the command) and `TRACING` (Brave,
spans dropped). A new constant in `Setting` is a new measurement, with no other change.

## How one run works

```
JOB ── one GitHub runner
│
├─ round 1
│   ├─ side: main·OFF ──── java … jmh.Main  (host process)
│   │     ├─ child JVM #1 ── CommandPathBenchmark
│   │     │     setup     fake connection, canned reply
│   │     │     warm-up   10 × 1 s   (thrown away: the JIT compiles)
│   │     │     measure    3 × 1 s   (kept: ns per GET, B per GET)
│   │     │     exit
│   │     ├─ child JVM #2 ── LocalhostCommandBenchmark
│   │     │     setup     stand-in Redis + real client, connect
│   │     │     warm-up   5 × 1 s 
│   │     │     measure    3 × 1 s
│   │     │     exit
│   │     └─ writes base-OFF-1.json
│   ├─ side: feature·OFF ────── same ───▶ cand-OFF-1.json
│   └─ side: feature·TRACING ── same ───▶ cand-TRACING-1.json
│
├─ round 2 ── same sides, starting one later: feature·OFF → feature·TRACING → main·OFF
│   …
└─ round 15
      │
      ▼
summary.py
   per benchmark and side:  15 files → 15 samples (each the mean of its 3 iterations)
   per comparison:          15 vs 15 → difference, range, verdict
```

Only one JVM measures at a time. All sides run on the same runner, taking turns, so the runner's
speed affects them alike and cancels out of every comparison.

## What we compare

| comparison | question | limit |
|---|---|---|
| main OFF vs feature OFF | does the feature's code cost anything when nothing is turned on? | time 3%, judged through localhost; 0 extra bytes, judged in memory |
| feature OFF vs feature *setting* | what does turning the setting on cost? | none set yet: reported only |

The **range** next to a time difference is where the real difference very likely is (95% of 10,000
resamples of the forks). If it includes 0, the difference is noise. The narrower it is, the more
reliable the result. Bytes are exact, so they are compared directly.

## Files

| file | role |
|---|---|
| `harness/CommandPathBenchmark.java` | the in-memory benchmark |
| `harness/LocalhostCommandBenchmark.java`, `harness/LocalhostRedis.java` | the localhost benchmark and its stand-in Redis |
| `harness/Setting.java` | the settings both benchmarks run with; built by main and the feature, so main's API only |
| `harness/candidate/` | optional: files that replace their copies in the feature tree only, for settings main cannot build |
| `harness/gate.sh` | the whole gate the workflow calls: machine, build, settings, rounds, summary |
| `harness/run-sides.sh` | runs every side, round by round, in rotated order |
| `harness/summary.py` | turns the result files into the run's summary and the chart data |
| `charts.html` | the page: latest run (verdicts, bars) and history per benchmark |
| `data.js` | every stored run, written by the workflow's store step |

Push runs on `feature/observability`, and manual runs of main against it, store a point here. Pull
request runs show their summary in the run only. Each point records the harness version it ran with: the ID of the `harness/` folder's content.
