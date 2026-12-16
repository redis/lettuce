window.BENCHMARK_DATA = {
  "lastUpdate": 1797410219850,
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
      },
      {
        "commit": {
          "author": {
            "name": "aleksandar.todorov",
            "username": "a-TODO-rov",
            "email": "a_t_todorov@yahoo.com"
          },
          "committer": {
            "name": "aleksandar.todorov",
            "username": "a-TODO-rov",
            "email": "a_t_todorov@yahoo.com"
          },
          "id": "e8f85dfad4f85c0cf01d422cff6bfa06dbe74b1b",
          "message": "Add a benchmark gate for the observability feature branch\n\nRuns CommandPathBenchmark on a base and a candidate in one job, one fork at\na time with alternating order, both built with the same JMH version, and\nwrites time and bytes per operation into the job summary. Starts on pushes\nto feature/observability (against main), on pull requests into it (against\ntheir base) and by hand. Pushes and manual runs comparing main with\nfeature/observability also store their results as charts on the\nobservability-benchmark-results branch. Lives only on the feature branch.",
          "timestamp": "2026-12-15T13:03:16Z",
          "url": "https://github.com/redis/lettuce/commit/e8f85dfad4f85c0cf01d422cff6bfa06dbe74b1b"
        },
        "date": 1797341627170,
        "tool": "customSmallerIsBetter",
        "benches": [
          {
            "name": "CommandPathBenchmark.asyncGet time (main)",
            "value": 291.61744565667595,
            "unit": "ns/op",
            "extra": "commit: 70d15f507\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 10 per side, alternated in one job, same JMH version\nper fork: 296.3 / 292.4 / 298.1 / 281.1 / 287.4 / 287.1 / 296.8 / 293.6 / 294.3 / 289.1 ns/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet time (feature)",
            "value": 289.3310288279549,
            "unit": "ns/op",
            "extra": "commit: e8f85dfad\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 10 per side, alternated in one job, same JMH version\nper fork: 281.9 / 293.9 / 295.9 / 294.8 / 288.7 / 281.8 / 280.2 / 294 / 288.5 / 293.6 ns/op\nvs main: -0.8%"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (main)",
            "value": 336.00708862683905,
            "unit": "B/op",
            "extra": "commit: 70d15f507\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 10 per side, alternated in one job, same JMH version\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (feature)",
            "value": 336.00704689669624,
            "unit": "B/op",
            "extra": "commit: e8f85dfad\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 10 per side, alternated in one job, same JMH version\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op\nvs main: 0 B/op"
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
          "id": "eb782fff831731df300fb6d0e3a67aa986ef1cb2",
          "message": "Run every benchmark JVM with a fixed heap and an explicit GC\n\nBoth sides' forked JVMs get -Xms2G -Xmx2G -XX:+AlwaysPreTouch and\n-XX:+UseParallelGC, so heap growth and page faults do not vary between\nforks. Flags given on JMH's command line replace the benchmark's own, so\n-XX:-EliminateAllocations is passed again.",
          "timestamp": "2026-12-15T16:46:39+02:00",
          "tree_id": "f020a208b4cebd86d12eb7b0ddb278b1976b1f49",
          "url": "https://github.com/redis/lettuce/commit/eb782fff831731df300fb6d0e3a67aa986ef1cb2"
        },
        "date": 1797346821571,
        "tool": "customSmallerIsBetter",
        "benches": [
          {
            "name": "CommandPathBenchmark.asyncGet time (main)",
            "value": 185.16804791473157,
            "unit": "ns/op",
            "extra": "commit: 70d15f507\ncpu: AMD EPYC 9V45 96-Core Processor (4 cores)\nforks: 15 per side, alternated in one job, same JMH version\nper fork: 176.8 / 180.4 / 179.1 / 187.8 / 191.3 / 189.3 / 189.2 / 184 / 183.9 / 190.4 / 183.5 / 190.2 / 194.1 / 181.3 / 176.1 ns/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet time (feature)",
            "value": 187.91126721165523,
            "unit": "ns/op",
            "extra": "commit: eb782fff8\ncpu: AMD EPYC 9V45 96-Core Processor (4 cores)\nforks: 15 per side, alternated in one job, same JMH version\nper fork: 193.1 / 185.7 / 190.6 / 176.6 / 191.7 / 184.2 / 192.1 / 193.5 / 182.8 / 195.4 / 187.7 / 189.7 / 180.5 / 186.9 / 188.2 ns/op\nvs main: 1.5%"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (main)",
            "value": 336.0140071424817,
            "unit": "B/op",
            "extra": "commit: 70d15f507\ncpu: AMD EPYC 9V45 96-Core Processor (4 cores)\nforks: 15 per side, alternated in one job, same JMH version\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (feature)",
            "value": 336.0143514579966,
            "unit": "B/op",
            "extra": "commit: eb782fff8\ncpu: AMD EPYC 9V45 96-Core Processor (4 cores)\nforks: 15 per side, alternated in one job, same JMH version\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op\nvs main: 0 B/op"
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
          "id": "261eca65dedacdcd447f9ab109e487e64c858a8b",
          "message": "Activate the benchmark's connection as a real one does\n\nWithout channelActive the CommandHandler never caches its tracing\nendpoint, so every traced command built a new one. With it, TRACING\nallocates 2384 instead of 2480 bytes per command; OFF stays at 336.",
          "timestamp": "2026-12-16T10:18:45+02:00",
          "tree_id": "d4502a0c0821c985d71f8f75b3b9bb0cfafb91c9",
          "url": "https://github.com/redis/lettuce/commit/261eca65dedacdcd447f9ab109e487e64c858a8b"
        },
        "date": 1797410219699,
        "tool": "customSmallerIsBetter",
        "benches": [
          {
            "name": "CommandPathBenchmark.asyncGet time (main)",
            "value": 295.8763504977295,
            "unit": "ns/op",
            "extra": "commit: e862d640a\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nper fork: 287.8 / 300.5 / 292.8 / 305.8 / 309.6 / 287.2 / 263.3 / 297.4 / 297.9 / 308.9 / 299.3 / 301.3 / 291.7 / 286 / 308.7 ns/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet time (feature)",
            "value": 297.7381900252913,
            "unit": "ns/op",
            "extra": "commit: 261eca65d\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nper fork: 281.9 / 300.7 / 320.5 / 311.7 / 288.8 / 295.3 / 330.5 / 275 / 295.4 / 278.2 / 315.7 / 293.9 / 276.5 / 301.3 / 300.7 ns/op\nvs main: +0.6%"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (main)",
            "value": 336.02256991060926,
            "unit": "B/op",
            "extra": "commit: e862d640a\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (feature)",
            "value": 336.0226053227275,
            "unit": "B/op",
            "extra": "commit: 261eca65d\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op\nvs main: 0 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet time (feature, TRACING)",
            "value": 1576.8859186644743,
            "unit": "ns/op",
            "extra": "commit: 261eca65d\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nper fork: 1591.3 / 1559.1 / 1559.5 / 1572.6 / 1548.8 / 1594.7 / 1595.1 / 1582.7 / 1594.6 / 1585.1 / 1545.7 / 1568.3 / 1587.6 / 1589.3 / 1578.9 ns/op\nvs feature OFF: +429.6%"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (feature, TRACING)",
            "value": 2448.1198831425713,
            "unit": "B/op",
            "extra": "commit: 261eca65d\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nper fork: 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 B/op\nvs feature OFF: +2112 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet engine cost",
            "value": 1.00629262705326,
            "range": "0.9736..1.0420",
            "unit": "ratio",
            "extra": "time verdict: no change: the difference is within the noise\nextra bytes: 0 B/op\nbytes verdict: no change\ntime limit: 3%\nbytes limit: 0 B\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version"
          },
          {
            "name": "CommandPathBenchmark.asyncGet cost of TRACING",
            "value": 5.296216513341893,
            "range": "5.1472..5.4436",
            "unit": "ratio",
            "extra": "time verdict: no budget: beyond the noise\nextra bytes: +2112 B/op\nbytes verdict: no budget\nno budget\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version"
          }
        ]
      }
    ]
  }
}