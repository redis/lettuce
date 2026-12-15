window.BENCHMARK_DATA = {
  "lastUpdate": 1797340405883,
  "repoUrl": "https://github.com/redis/lettuce",
  "entries": {
    "CommandPathBenchmark": [
      {
        "commit": {
          "author": {
            "email": "a_t_todorov@yahoo.com",
            "name": "aleksandar.todorov",
            "username": "a-TODO-rov"
          },
          "committer": {
            "email": "a_t_todorov@yahoo.com",
            "name": "aleksandar.todorov",
            "username": "a-TODO-rov"
          },
          "distinct": true,
          "id": "2a3a17395e048b249d14111b48336324e018fcde",
          "message": "Let the benchmark action clone the results branch itself\n\nThe job checks out its trees into subfolders, so the top folder is not a\ngit checkout; with gh-repository set, the action clones the results branch\ninto its own folder instead of fetching into the current one.",
          "timestamp": "2026-12-15T14:40:00+02:00",
          "tree_id": "d47fac78387b4fd25abc56712d12f1401fdb2cb2",
          "url": "https://github.com/redis/lettuce/commit/2a3a17395e048b249d14111b48336324e018fcde"
        },
        "date": 1797338990242,
        "tool": "customSmallerIsBetter",
        "benches": [
          {
            "name": "CommandPathBenchmark.asyncGet time (main)",
            "value": 227.80303631469374,
            "unit": "ns/op",
            "extra": "commit: 70d15f507\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 10 per side, alternated in one job, same JMH version\nper fork: 214.4 / 227.9 / 223.3 / 230.5 / 243.2 / 229.2 / 222.1 / 229.9 / 229.7 / 227.6 ns/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet time (feature)",
            "value": 225.74144165788425,
            "unit": "ns/op",
            "extra": "commit: 2a3a17395\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 10 per side, alternated in one job, same JMH version\nper fork: 229.4 / 227.6 / 226.6 / 220.8 / 220.2 / 226.1 / 226.9 / 231.9 / 230 / 217.9 ns/op\nvs main: -0.9%"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (main)",
            "value": 336.0054797400478,
            "unit": "B/op",
            "extra": "commit: 70d15f507\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 10 per side, alternated in one job, same JMH version\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (feature)",
            "value": 336.0054616069306,
            "unit": "B/op",
            "extra": "commit: 2a3a17395\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 10 per side, alternated in one job, same JMH version\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op\nvs main: 0 B/op"
          }
        ]
      },
      {
        "commit": {
          "author": {
            "email": "a_t_todorov@yahoo.com",
            "name": "aleksandar.todorov",
            "username": "a-TODO-rov"
          },
          "committer": {
            "email": "a_t_todorov@yahoo.com",
            "name": "aleksandar.todorov",
            "username": "a-TODO-rov"
          },
          "distinct": true,
          "id": "e8f85dfad4f85c0cf01d422cff6bfa06dbe74b1b",
          "message": "Add a benchmark gate for the observability feature branch\n\nRuns CommandPathBenchmark on a base and a candidate in one job, one fork at\na time with alternating order, both built with the same JMH version, and\nwrites time and bytes per operation into the job summary. Starts on pushes\nto feature/observability (against main), on pull requests into it (against\ntheir base) and by hand. Pushes and manual runs comparing main with\nfeature/observability also store their results as charts on the\nobservability-benchmark-results branch. Lives only on the feature branch.",
          "timestamp": "2026-12-15T15:03:16+02:00",
          "tree_id": "9bafc919881ca299e56af772e697356407913635",
          "url": "https://github.com/redis/lettuce/commit/e8f85dfad4f85c0cf01d422cff6bfa06dbe74b1b"
        },
        "date": 1797340405630,
        "tool": "customSmallerIsBetter",
        "benches": [
          {
            "name": "CommandPathBenchmark.asyncGet time (main)",
            "value": 293.300197977126,
            "unit": "ns/op",
            "extra": "commit: 70d15f507\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 10 per side, alternated in one job, same JMH version\nper fork: 279.6 / 285.8 / 305.7 / 299.8 / 298.3 / 295.5 / 295.6 / 288.4 / 292.1 / 292.1 ns/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet time (feature)",
            "value": 296.92887690278513,
            "unit": "ns/op",
            "extra": "commit: e8f85dfad\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 10 per side, alternated in one job, same JMH version\nper fork: 294.5 / 296.7 / 307.8 / 305.6 / 290.6 / 294.1 / 297.1 / 299 / 292.8 / 291.1 ns/op\nvs main: 1.2%"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (main)",
            "value": 336.0071212359443,
            "unit": "B/op",
            "extra": "commit: 70d15f507\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 10 per side, alternated in one job, same JMH version\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (feature)",
            "value": 336.0072139143162,
            "unit": "B/op",
            "extra": "commit: e8f85dfad\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 10 per side, alternated in one job, same JMH version\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op\nvs main: 0 B/op"
          }
        ]
      }
    ]
  }
}