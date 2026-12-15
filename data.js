window.BENCHMARK_DATA = {
  "lastUpdate": 1797338990745,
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
      }
    ]
  }
}