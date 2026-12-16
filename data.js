window.BENCHMARK_DATA = {
  "lastUpdate": 1797424443209,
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
          "id": "301e5e21d6db1ef433dcc7f0a5be2f62fad83276",
          "message": "Run the benchmark harness from the results branch\n\nThe benchmarks, settings and scripts now live on the\nobservability-benchmark-results branch, next to their results and README.\nThis branch keeps only the workflow, which checks out that harness and\nrecords its commit in the summary and in every stored point.",
          "timestamp": "2026-12-16T11:36:16+02:00",
          "tree_id": "e862b2537273f191ebe67ec2e5412994be2dc812",
          "url": "https://github.com/redis/lettuce/commit/301e5e21d6db1ef433dcc7f0a5be2f62fad83276"
        },
        "date": 1797415665786,
        "tool": "customSmallerIsBetter",
        "benches": [
          {
            "name": "CommandPathBenchmark.asyncGet time (main)",
            "value": 290.4292294613077,
            "unit": "ns/op",
            "extra": "commit: e862d640a\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 1e0204fe4\nper fork: 313.6 / 290.9 / 293.9 / 296.2 / 279 / 275.5 / 310.7 / 277.9 / 270.2 / 278.9 / 301.2 / 295.4 / 310.9 / 280.4 / 281.7 ns/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet time (feature)",
            "value": 296.30516432674654,
            "unit": "ns/op",
            "extra": "commit: 301e5e21d\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 1e0204fe4\nper fork: 302.8 / 294.9 / 312.4 / 290.7 / 304.5 / 291.6 / 296.7 / 304.6 / 284.8 / 290.9 / 298.7 / 300.3 / 292.5 / 297.1 / 282.3 ns/op\nvs main: +2.0%"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (main)",
            "value": 336.02212719966224,
            "unit": "B/op",
            "extra": "commit: e862d640a\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 1e0204fe4\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (feature)",
            "value": 336.02252600605203,
            "unit": "B/op",
            "extra": "commit: 301e5e21d\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 1e0204fe4\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op\nvs main: 0 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet time (feature, TRACING)",
            "value": 1562.7063116959912,
            "unit": "ns/op",
            "extra": "commit: 301e5e21d\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 1e0204fe4\nper fork: 1552.9 / 1525.2 / 1582.8 / 1570.6 / 1559.5 / 1551.5 / 1560 / 1594.8 / 1516.5 / 1563.6 / 1563.4 / 1559.4 / 1553.1 / 1553.9 / 1633.6 ns/op\nvs feature OFF: +427.4%"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (feature, TRACING)",
            "value": 2448.118887499454,
            "unit": "B/op",
            "extra": "commit: 301e5e21d\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 1e0204fe4\nper fork: 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 B/op\nvs feature OFF: +2112 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet engine cost",
            "value": 1.0202318990975445,
            "range": "0.9930..1.0479",
            "unit": "ratio",
            "extra": "time verdict: no change: the difference is within the noise\nextra bytes: 0 B/op\nbytes verdict: no change\ntime limit: 3%\nbytes limit: 0 B\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 1e0204fe4"
          },
          {
            "name": "CommandPathBenchmark.asyncGet cost of TRACING",
            "value": 5.273975953968652,
            "range": "5.1934..5.3593",
            "unit": "ratio",
            "extra": "time verdict: no budget: beyond the noise\nextra bytes: +2112 B/op\nbytes verdict: no budget\nno budget\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 1e0204fe4"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (main)",
            "value": 68209.02954704025,
            "unit": "ns/op",
            "extra": "commit: e862d640a\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 1e0204fe4\nper fork: 66883.8 / 66926.3 / 71131.2 / 66420.6 / 70180.3 / 69148.9 / 66389.6 / 69711.1 / 67907.7 / 68366.1 / 70927.7 / 67142.8 / 68424.1 / 67690.7 / 65884.6 ns/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (feature)",
            "value": 67631.26507748064,
            "unit": "ns/op",
            "extra": "commit: 301e5e21d\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 1e0204fe4\nper fork: 71794.5 / 67492.2 / 67484 / 67291.3 / 68582.9 / 67423.3 / 66463.3 / 68508.3 / 66366 / 64926.9 / 68283.6 / 65971.2 / 67604.9 / 68089.2 / 68187.5 ns/op\nvs main: -0.8%"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (main)",
            "value": 931.1015069581805,
            "unit": "B/op",
            "extra": "commit: e862d640a\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 1e0204fe4\nper fork: 930.5 / 930 / 931.7 / 931.1 / 931.5 / 931.8 / 931.6 / 931.7 / 930.5 / 932.1 / 931.8 / 930.8 / 931 / 930.7 / 929.8 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (feature)",
            "value": 930.8961544286494,
            "unit": "B/op",
            "extra": "commit: 301e5e21d\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 1e0204fe4\nper fork: 931.3 / 930.9 / 931.5 / 931 / 933.2 / 931.9 / 929.4 / 929.9 / 930.8 / 929.3 / 932.3 / 930.3 / 930.9 / 930.6 / 930.1 B/op\nvs main: 0 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (feature, TRACING)",
            "value": 73935.2992598149,
            "unit": "ns/op",
            "extra": "commit: 301e5e21d\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 1e0204fe4\nper fork: 71129.6 / 72759.3 / 74045.3 / 74556.4 / 73818.2 / 73473.1 / 71711.9 / 76604.3 / 73790.2 / 74017.3 / 72488.4 / 72957.8 / 76852.6 / 77182.6 / 73642.7 ns/op\nvs feature OFF: +9.3%"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (feature, TRACING)",
            "value": 2420.801720430338,
            "unit": "B/op",
            "extra": "commit: 301e5e21d\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 1e0204fe4\nper fork: 2420.2 / 2419.8 / 2419.8 / 2421.2 / 2421.6 / 2422.4 / 2419.6 / 2422.4 / 2420.6 / 2421.8 / 2419.9 / 2419.9 / 2421.1 / 2422.9 / 2418.8 B/op\nvs feature OFF: +1490 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet engine cost",
            "value": 0.9915295016891985,
            "range": "0.9754..1.0083",
            "unit": "ratio",
            "extra": "time verdict: no change: the difference is within the noise\nextra bytes: 0 B/op\nbytes verdict: no change\ntime limit: 3%\nbytes limit: 0 B\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 1e0204fe4"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet cost of TRACING",
            "value": 1.0932118329460812,
            "range": "1.0756..1.1108",
            "unit": "ratio",
            "extra": "time verdict: no budget: beyond the noise\nextra bytes: +1490 B/op\nbytes verdict: no budget\nno budget\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 1e0204fe4"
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
          "id": "7d304c74b104929ef36ea5b894dcb35db40d04b7",
          "message": "Add a benchmark gate for the observability feature branch\n\nOn every push and pull request into feature/observability, the workflow\nmeasures one GET in memory and through a localhost socket, on main and on\nthe feature, with every setting (OFF, TRACING), in rotated forks on one\nrunner. It reports each comparison with a 95% range and a verdict, and\npush runs store the results. The harness and the results live on the\nobservability-benchmark-results branch; this branch keeps only the\nworkflow.",
          "timestamp": "2026-12-16T12:08:41+02:00",
          "tree_id": "c5dd4e19651e4e604e07f3ff4e079cd0dedd9c6c",
          "url": "https://github.com/redis/lettuce/commit/7d304c74b104929ef36ea5b894dcb35db40d04b7"
        },
        "date": 1797417452307,
        "tool": "customSmallerIsBetter",
        "benches": [
          {
            "name": "CommandPathBenchmark.asyncGet time (main)",
            "value": 342.2247816641703,
            "unit": "ns/op",
            "extra": "commit: e862d640a\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 333.3 / 333.1 / 350.1 / 347.8 / 333.4 / 346.9 / 349.5 / 332.4 / 338 / 343.9 / 344.5 / 344.7 / 353 / 337.2 / 345.6 ns/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet time (feature)",
            "value": 339.4730717798708,
            "unit": "ns/op",
            "extra": "commit: 7d304c74b\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 350.6 / 331.9 / 342.3 / 348.1 / 331.6 / 348.6 / 349 / 343.6 / 323.8 / 331.5 / 337.6 / 332 / 332.9 / 348.7 / 339.8 ns/op\nvs main: -0.8%"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (main)",
            "value": 336.0260814607929,
            "unit": "B/op",
            "extra": "commit: e862d640a\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (feature)",
            "value": 336.0258556674954,
            "unit": "B/op",
            "extra": "commit: 7d304c74b\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op\nvs main: 0 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet time (feature, TRACING)",
            "value": 1668.1416662057102,
            "unit": "ns/op",
            "extra": "commit: 7d304c74b\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 1641.6 / 1681.6 / 1684 / 1644.7 / 1656.6 / 1663.7 / 1707.5 / 1652.7 / 1685.2 / 1715.5 / 1636.7 / 1645.6 / 1656.4 / 1681.5 / 1669 ns/op\nvs feature OFF: +391.4%"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (feature, TRACING)",
            "value": 2448.1264536197277,
            "unit": "B/op",
            "extra": "commit: 7d304c74b\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 B/op\nvs feature OFF: +2112 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet engine cost",
            "value": 0.9919593494342565,
            "range": "0.9761..1.0076",
            "unit": "ratio",
            "extra": "time verdict: no change: the difference is within the noise\nextra bytes: 0 B/op\nbytes verdict: no change\ntime limit: 3%\nbytes limit: 0 B\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b"
          },
          {
            "name": "CommandPathBenchmark.asyncGet cost of TRACING",
            "value": 4.913914548389883,
            "range": "4.8466..4.9860",
            "unit": "ratio",
            "extra": "time verdict: no budget: beyond the noise\nextra bytes: +2112 B/op\nbytes verdict: no budget\nno budget\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (main)",
            "value": 59498.153861117265,
            "unit": "ns/op",
            "extra": "commit: e862d640a\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 56089 / 59434.5 / 57110.5 / 58854 / 60392.2 / 61490.2 / 59846.4 / 58874.5 / 59421.3 / 61177.4 / 59324.8 / 61874.2 / 61253.2 / 59743.2 / 57586.9 ns/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (feature)",
            "value": 58836.329384575285,
            "unit": "ns/op",
            "extra": "commit: 7d304c74b\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 60183 / 58007.1 / 59881.7 / 60454.4 / 57606.3 / 57701.9 / 60680.5 / 57030.2 / 58457.9 / 61353.3 / 56644 / 54490.7 / 59202.9 / 61464.9 / 59386.1 ns/op\nvs main: -1.1%"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (main)",
            "value": 928.2341696350207,
            "unit": "B/op",
            "extra": "commit: e862d640a\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 926.8 / 927.3 / 929.3 / 928.8 / 927.9 / 928.9 / 928.6 / 928.5 / 927.5 / 929.6 / 928.3 / 929.2 / 928.2 / 927.2 / 927.3 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (feature)",
            "value": 928.0647270766949,
            "unit": "B/op",
            "extra": "commit: 7d304c74b\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 928.5 / 927.9 / 928.8 / 928.3 / 927.4 / 927.3 / 928.2 / 928.4 / 927.8 / 928.8 / 927.1 / 926.2 / 927.9 / 929.2 / 929.1 B/op\nvs main: 0 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (feature, TRACING)",
            "value": 61766.62151036556,
            "unit": "ns/op",
            "extra": "commit: 7d304c74b\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 58719.8 / 61560.4 / 63236.3 / 61717.9 / 60232 / 62844.5 / 63025.1 / 60653.1 / 60917.3 / 61485.8 / 61424.3 / 63564.7 / 63616.7 / 61756.7 / 61744.7 ns/op\nvs feature OFF: +5.0%"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (feature, TRACING)",
            "value": 2417.0276036806586,
            "unit": "B/op",
            "extra": "commit: 7d304c74b\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 2416.4 / 2416.6 / 2417 / 2416.9 / 2417.7 / 2416.8 / 2416.9 / 2417 / 2416.1 / 2419.3 / 2416.5 / 2417.6 / 2418.7 / 2416.6 / 2415.3 B/op\nvs feature OFF: +1489 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet engine cost",
            "value": 0.9888765544207164,
            "range": "0.9684..1.0101",
            "unit": "ratio",
            "extra": "time verdict: no change: the difference is within the noise\nextra bytes: 0 B/op\nbytes verdict: no change\ntime limit: 3%\nbytes limit: 0 B\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet cost of TRACING",
            "value": 1.049804128783032,
            "range": "1.0301..1.0705",
            "unit": "ratio",
            "extra": "time verdict: no budget: beyond the noise\nextra bytes: +1489 B/op\nbytes verdict: no budget\nno budget\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b"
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
          "id": "7d304c74b104929ef36ea5b894dcb35db40d04b7",
          "message": "Add a benchmark gate for the observability feature branch\n\nOn every push and pull request into feature/observability, the workflow\nmeasures one GET in memory and through a localhost socket, on main and on\nthe feature, with every setting (OFF, TRACING), in rotated forks on one\nrunner. It reports each comparison with a 95% range and a verdict, and\npush runs store the results. The harness and the results live on the\nobservability-benchmark-results branch; this branch keeps only the\nworkflow.",
          "timestamp": "2026-12-16T10:08:41Z",
          "url": "https://github.com/redis/lettuce/commit/7d304c74b104929ef36ea5b894dcb35db40d04b7"
        },
        "date": 1797417474804,
        "tool": "customSmallerIsBetter",
        "benches": [
          {
            "name": "CommandPathBenchmark.asyncGet time (main)",
            "value": 226.26512314210368,
            "unit": "ns/op",
            "extra": "commit: e862d640a\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 211.5 / 225 / 224.7 / 225.8 / 219.9 / 218 / 262.5 / 216.4 / 234.3 / 226.8 / 230.9 / 225.2 / 220.1 / 223.5 / 229.5 ns/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet time (feature)",
            "value": 219.11681543612428,
            "unit": "ns/op",
            "extra": "commit: 7d304c74b\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 223.7 / 222.2 / 213.7 / 226.9 / 218.9 / 214.7 / 212.4 / 212.2 / 225.5 / 222 / 219.3 / 230.2 / 220.1 / 210.8 / 214.2 ns/op\nvs main: -3.2%"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (main)",
            "value": 336.0172355593192,
            "unit": "B/op",
            "extra": "commit: e862d640a\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (feature)",
            "value": 336.016665492436,
            "unit": "B/op",
            "extra": "commit: 7d304c74b\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op\nvs main: 0 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet time (feature, TRACING)",
            "value": 1197.7447720454898,
            "unit": "ns/op",
            "extra": "commit: 7d304c74b\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 1168.9 / 1185 / 1218.7 / 1248.4 / 1180.1 / 1205.7 / 1201.5 / 1174.8 / 1205.7 / 1200.7 / 1197.8 / 1207.4 / 1178.2 / 1182.7 / 1210.7 ns/op\nvs feature OFF: +446.6%"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (feature, TRACING)",
            "value": 2448.091212757513,
            "unit": "B/op",
            "extra": "commit: 7d304c74b\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 B/op\nvs feature OFF: +2112 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet engine cost",
            "value": 0.9684073815411226,
            "range": "0.9387..0.9939",
            "unit": "ratio",
            "extra": "time verdict: faster beyond the noise\nextra bytes: 0 B/op\nbytes verdict: no change\ntime limit: 3%\nbytes limit: 0 B\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b"
          },
          {
            "name": "CommandPathBenchmark.asyncGet cost of TRACING",
            "value": 5.4662384977690115,
            "range": "5.3804..5.5532",
            "unit": "ratio",
            "extra": "time verdict: no budget: beyond the noise\nextra bytes: +2112 B/op\nbytes verdict: no budget\nno budget\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (main)",
            "value": 44422.61711367936,
            "unit": "ns/op",
            "extra": "commit: e862d640a\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 44267.5 / 46169.6 / 44411.3 / 42940.8 / 43882.3 / 44398.6 / 43365.2 / 44625.2 / 44930.6 / 44312.5 / 44365.5 / 44688.2 / 44338 / 44312.9 / 45331.1 ns/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (feature)",
            "value": 44486.086512610316,
            "unit": "ns/op",
            "extra": "commit: 7d304c74b\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 44430 / 44207.2 / 44263.4 / 44687.2 / 43775 / 44873.2 / 44096.5 / 44081.3 / 44394.5 / 44728.2 / 44682.5 / 45226.7 / 43620.8 / 45166.6 / 45058.2 ns/op\nvs main: +0.1%"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (main)",
            "value": 925.7784428212017,
            "unit": "B/op",
            "extra": "commit: e862d640a\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 926.3 / 926 / 926.3 / 924.9 / 926.3 / 925.4 / 925.2 / 926 / 926.1 / 924.9 / 925.4 / 926.2 / 926.7 / 925.3 / 925.6 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (feature)",
            "value": 925.8884937215652,
            "unit": "B/op",
            "extra": "commit: 7d304c74b\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 925.8 / 925.5 / 925.3 / 926.5 / 924.8 / 926.1 / 926.1 / 925.6 / 926 / 926 / 926.3 / 926.4 / 925.7 / 926.3 / 926.1 B/op\nvs main: 0 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (feature, TRACING)",
            "value": 46669.931463753266,
            "unit": "ns/op",
            "extra": "commit: 7d304c74b\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 47100.2 / 46201.4 / 47381.1 / 46582.2 / 46746.7 / 46975.1 / 46002.2 / 47251.8 / 46075.9 / 46576.6 / 46989.3 / 46699.1 / 46765 / 46812.9 / 45889.5 ns/op\nvs feature OFF: +4.9%"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (feature, TRACING)",
            "value": 2414.033442154141,
            "unit": "B/op",
            "extra": "commit: 7d304c74b\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 2414.5 / 2413.4 / 2413.7 / 2413.7 / 2414.2 / 2413.9 / 2415.1 / 2414.3 / 2414.1 / 2414.3 / 2413.6 / 2414 / 2413.6 / 2413.5 / 2414.7 B/op\nvs feature OFF: +1488 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet engine cost",
            "value": 1.0014287631628849,
            "range": "0.9915..1.0114",
            "unit": "ratio",
            "extra": "time verdict: no change: the difference is within the noise\nextra bytes: 0 B/op\nbytes verdict: no change\ntime limit: 3%\nbytes limit: 0 B\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet cost of TRACING",
            "value": 1.0490905162117128,
            "range": "1.0416..1.0568",
            "unit": "ratio",
            "extra": "time verdict: no budget: beyond the noise\nextra bytes: +1488 B/op\nbytes verdict: no budget\nno budget\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b"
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
          "id": "7d304c74b104929ef36ea5b894dcb35db40d04b7",
          "message": "Add a benchmark gate for the observability feature branch\n\nOn every push and pull request into feature/observability, the workflow\nmeasures one GET in memory and through a localhost socket, on main and on\nthe feature, with every setting (OFF, TRACING), in rotated forks on one\nrunner. It reports each comparison with a 95% range and a verdict, and\npush runs store the results. The harness and the results live on the\nobservability-benchmark-results branch; this branch keeps only the\nworkflow.",
          "timestamp": "2026-12-16T10:08:41Z",
          "url": "https://github.com/redis/lettuce/commit/7d304c74b104929ef36ea5b894dcb35db40d04b7"
        },
        "date": 1797417489605,
        "tool": "customSmallerIsBetter",
        "benches": [
          {
            "name": "CommandPathBenchmark.asyncGet time (main)",
            "value": 242.23881168980395,
            "unit": "ns/op",
            "extra": "commit: e862d640a\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 242.4 / 231.8 / 241.6 / 227.3 / 250.9 / 242.3 / 240.8 / 266 / 243.3 / 231.8 / 248.2 / 234.3 / 241.7 / 255.4 / 235.6 ns/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet time (feature)",
            "value": 242.54324836464147,
            "unit": "ns/op",
            "extra": "commit: 7d304c74b\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 244 / 244.4 / 254.9 / 243.1 / 240.2 / 246.6 / 241 / 238.5 / 250.8 / 242.6 / 226.1 / 251.8 / 229.7 / 256.2 / 228.4 ns/op\nvs main: +0.1%"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (main)",
            "value": 336.0184472189898,
            "unit": "B/op",
            "extra": "commit: e862d640a\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (feature)",
            "value": 336.0184467930126,
            "unit": "B/op",
            "extra": "commit: 7d304c74b\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op\nvs main: 0 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet time (feature, TRACING)",
            "value": 1272.6188965433885,
            "unit": "ns/op",
            "extra": "commit: 7d304c74b\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 1238.3 / 1189.1 / 1298.4 / 1273.9 / 1310.4 / 1264.5 / 1283.6 / 1268.6 / 1268 / 1243.9 / 1312.6 / 1272.4 / 1267.9 / 1306.8 / 1290.8 ns/op\nvs feature OFF: +424.7%"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (feature, TRACING)",
            "value": 2448.097268742041,
            "unit": "B/op",
            "extra": "commit: 7d304c74b\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 B/op\nvs feature OFF: +2112 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet engine cost",
            "value": 1.0012567625836415,
            "range": "0.9733..1.0290",
            "unit": "ratio",
            "extra": "time verdict: no change: the difference is within the noise\nextra bytes: 0 B/op\nbytes verdict: no change\ntime limit: 3%\nbytes limit: 0 B\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b"
          },
          {
            "name": "CommandPathBenchmark.asyncGet cost of TRACING",
            "value": 5.246977209730955,
            "range": "5.1297..5.3665",
            "unit": "ratio",
            "extra": "time verdict: no budget: beyond the noise\nextra bytes: +2112 B/op\nbytes verdict: no budget\nno budget\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (main)",
            "value": 47267.902765974,
            "unit": "ns/op",
            "extra": "commit: e862d640a\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 45280 / 47134.9 / 46767 / 45067.3 / 48246.2 / 49271.9 / 48570.5 / 47498.1 / 47077.2 / 45448.4 / 47791.6 / 48803.7 / 47285.1 / 47712.4 / 47064.3 ns/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (feature)",
            "value": 47554.3043430996,
            "unit": "ns/op",
            "extra": "commit: 7d304c74b\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 45701 / 47885.5 / 46683.9 / 46858.3 / 47076.9 / 50569.7 / 47356.8 / 47434.1 / 47822.7 / 46933.6 / 47483.2 / 49851.2 / 47406.6 / 48269.6 / 45981.3 ns/op\nvs main: +0.6%"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (main)",
            "value": 926.0416581905545,
            "unit": "B/op",
            "extra": "commit: e862d640a\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 925.1 / 925.4 / 925.7 / 926.8 / 926.5 / 926.6 / 925.9 / 926.2 / 926.5 / 926.6 / 926.6 / 926.2 / 926.2 / 925 / 925.3 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (feature)",
            "value": 925.8292381756941,
            "unit": "B/op",
            "extra": "commit: 7d304c74b\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 925.8 / 925.4 / 926.1 / 926 / 925.3 / 925 / 926.1 / 925.7 / 926.3 / 925.5 / 926 / 925.5 / 926.1 / 926.8 / 925.7 B/op\nvs main: 0 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (feature, TRACING)",
            "value": 48775.559514216395,
            "unit": "ns/op",
            "extra": "commit: 7d304c74b\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 48644 / 47538.2 / 48279.8 / 45568.4 / 47992.5 / 46934.6 / 50321.5 / 52112 / 49198.6 / 50362.7 / 48068.4 / 48916.2 / 48950.6 / 49788.4 / 48957.4 ns/op\nvs feature OFF: +2.6%"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (feature, TRACING)",
            "value": 2414.131500556734,
            "unit": "B/op",
            "extra": "commit: 7d304c74b\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 2414.2 / 2415.2 / 2414.3 / 2413.5 / 2413.8 / 2413.6 / 2413.6 / 2413.9 / 2415.3 / 2413.2 / 2414.9 / 2414 / 2414.3 / 2413.8 / 2414.5 B/op\nvs feature OFF: +1488 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet engine cost",
            "value": 1.0060591132748915,
            "range": "0.9884..1.0252",
            "unit": "ratio",
            "extra": "time verdict: no change: the difference is within the noise\nextra bytes: 0 B/op\nbytes verdict: no change\ntime limit: 3%\nbytes limit: 0 B\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet cost of TRACING",
            "value": 1.0256812750809172,
            "range": "1.0052..1.0468",
            "unit": "ratio",
            "extra": "time verdict: no budget: beyond the noise\nextra bytes: +1488 B/op\nbytes verdict: no budget\nno budget\ncpu: AMD EPYC 9V74 80-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b"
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
          "id": "7d304c74b104929ef36ea5b894dcb35db40d04b7",
          "message": "Add a benchmark gate for the observability feature branch\n\nOn every push and pull request into feature/observability, the workflow\nmeasures one GET in memory and through a localhost socket, on main and on\nthe feature, with every setting (OFF, TRACING), in rotated forks on one\nrunner. It reports each comparison with a 95% range and a verdict, and\npush runs store the results. The harness and the results live on the\nobservability-benchmark-results branch; this branch keeps only the\nworkflow.",
          "timestamp": "2026-12-16T10:08:41Z",
          "url": "https://github.com/redis/lettuce/commit/7d304c74b104929ef36ea5b894dcb35db40d04b7"
        },
        "date": 1797417522874,
        "tool": "customSmallerIsBetter",
        "benches": [
          {
            "name": "CommandPathBenchmark.asyncGet time (main)",
            "value": 356.32456623786345,
            "unit": "ns/op",
            "extra": "commit: e862d640a\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 335.7 / 365.5 / 365.9 / 361.1 / 338.8 / 357.3 / 362.1 / 359.5 / 368.6 / 365.9 / 334.1 / 370.6 / 351 / 351.8 / 356.9 ns/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet time (feature)",
            "value": 361.3874373362621,
            "unit": "ns/op",
            "extra": "commit: 7d304c74b\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 353.3 / 366 / 350.9 / 365 / 354.7 / 367.9 / 365 / 364.5 / 367.8 / 364.1 / 352.5 / 357.5 / 365.4 / 360.5 / 365.4 ns/op\nvs main: +1.4%"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (main)",
            "value": 336.0270926436893,
            "unit": "B/op",
            "extra": "commit: e862d640a\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (feature)",
            "value": 336.0274562773672,
            "unit": "B/op",
            "extra": "commit: 7d304c74b\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op\nvs main: 0 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet time (feature, TRACING)",
            "value": 1696.9796897418753,
            "unit": "ns/op",
            "extra": "commit: 7d304c74b\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 1655.1 / 1664.5 / 1713.1 / 1730.7 / 1690.2 / 1706.7 / 1694.6 / 1751 / 1675.7 / 1711.1 / 1704.2 / 1694.3 / 1697.1 / 1676.5 / 1690 ns/op\nvs feature OFF: +369.6%"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (feature, TRACING)",
            "value": 2448.1290498775343,
            "unit": "B/op",
            "extra": "commit: 7d304c74b\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 B/op\nvs feature OFF: +2112 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet engine cost",
            "value": 1.0142085940126255,
            "range": "0.9967..1.0332",
            "unit": "ratio",
            "extra": "time verdict: no change: the difference is within the noise\nextra bytes: 0 B/op\nbytes verdict: no change\ntime limit: 3%\nbytes limit: 0 B\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b"
          },
          {
            "name": "CommandPathBenchmark.asyncGet cost of TRACING",
            "value": 4.695735143009072,
            "range": "4.6468..4.7483",
            "unit": "ratio",
            "extra": "time verdict: no budget: beyond the noise\nextra bytes: +2112 B/op\nbytes verdict: no budget\nno budget\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (main)",
            "value": 55062.52002978363,
            "unit": "ns/op",
            "extra": "commit: e862d640a\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 55885.6 / 53481.2 / 54570.5 / 57330.2 / 57618.1 / 56160.9 / 56171.2 / 53892.7 / 53763 / 54423.4 / 54854.4 / 53255.6 / 55556.5 / 53717.8 / 55256.7 ns/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (feature)",
            "value": 54737.57954761935,
            "unit": "ns/op",
            "extra": "commit: 7d304c74b\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 54464.2 / 54811.1 / 53108 / 55450.1 / 54420.6 / 54513.2 / 55482.7 / 57173.6 / 53267.4 / 55146 / 53275.9 / 54483.2 / 54937.5 / 53930.2 / 56600 ns/op\nvs main: -0.6%"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (main)",
            "value": 926.8540410316416,
            "unit": "B/op",
            "extra": "commit: e862d640a\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 927 / 927.2 / 928 / 927.9 / 928.3 / 926.5 / 927.2 / 926.8 / 925.8 / 925.9 / 926 / 925.8 / 926.9 / 926.9 / 926.7 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (feature)",
            "value": 926.2111839400286,
            "unit": "B/op",
            "extra": "commit: 7d304c74b\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 925.8 / 926.9 / 926.5 / 926.1 / 926 / 926 / 925.6 / 926.7 / 925.7 / 926.6 / 926.2 / 926.2 / 926 / 926.4 / 926.4 B/op\nvs main: -1 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (feature, TRACING)",
            "value": 57673.49789855984,
            "unit": "ns/op",
            "extra": "commit: 7d304c74b\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 58848.7 / 59704.6 / 55546.8 / 59472.6 / 56247.7 / 58413 / 56716.8 / 57760 / 58256.5 / 55885.3 / 60556.6 / 55203.5 / 56664.1 / 58544 / 57282.3 ns/op\nvs feature OFF: +5.4%"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (feature, TRACING)",
            "value": 2414.9166937330583,
            "unit": "B/op",
            "extra": "commit: 7d304c74b\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 2415 / 2415.6 / 2414.3 / 2415.9 / 2415.4 / 2414.9 / 2413.7 / 2414.6 / 2415.2 / 2414.4 / 2415.9 / 2413.6 / 2414.9 / 2415.2 / 2414.9 B/op\nvs feature OFF: +1489 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet engine cost",
            "value": 0.9940986994059023,
            "range": "0.9781..1.0100",
            "unit": "ratio",
            "extra": "time verdict: no change: the difference is within the noise\nextra bytes: -1 B/op\nbytes verdict: fewer bytes\ntime limit: 3%\nbytes limit: 0 B\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet cost of TRACING",
            "value": 1.0536362472583642,
            "range": "1.0356..1.0721",
            "unit": "ratio",
            "extra": "time verdict: no budget: beyond the noise\nextra bytes: +1489 B/op\nbytes verdict: no budget\nno budget\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b"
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
          "id": "7d304c74b104929ef36ea5b894dcb35db40d04b7",
          "message": "Add a benchmark gate for the observability feature branch\n\nOn every push and pull request into feature/observability, the workflow\nmeasures one GET in memory and through a localhost socket, on main and on\nthe feature, with every setting (OFF, TRACING), in rotated forks on one\nrunner. It reports each comparison with a 95% range and a verdict, and\npush runs store the results. The harness and the results live on the\nobservability-benchmark-results branch; this branch keeps only the\nworkflow.",
          "timestamp": "2026-12-16T10:08:41Z",
          "url": "https://github.com/redis/lettuce/commit/7d304c74b104929ef36ea5b894dcb35db40d04b7"
        },
        "date": 1797417532208,
        "tool": "customSmallerIsBetter",
        "benches": [
          {
            "name": "CommandPathBenchmark.asyncGet time (main)",
            "value": 365.5327116038486,
            "unit": "ns/op",
            "extra": "commit: e862d640a\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 365.2 / 353.2 / 365.3 / 364.7 / 367.8 / 367.5 / 365.5 / 362.5 / 365.6 / 368.5 / 367 / 345.6 / 375.6 / 379.4 / 369.7 ns/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet time (feature)",
            "value": 357.9017907674417,
            "unit": "ns/op",
            "extra": "commit: 7d304c74b\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 351.5 / 357.5 / 351 / 374.1 / 372.3 / 356.8 / 352.1 / 352.2 / 353.6 / 364.8 / 350.4 / 366 / 364.1 / 348.3 / 353.9 ns/op\nvs main: -2.1%"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (main)",
            "value": 336.02781981689884,
            "unit": "B/op",
            "extra": "commit: e862d640a\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (feature)",
            "value": 336.0272103572826,
            "unit": "B/op",
            "extra": "commit: 7d304c74b\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op\nvs main: 0 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet time (feature, TRACING)",
            "value": 1687.9605274308776,
            "unit": "ns/op",
            "extra": "commit: 7d304c74b\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 1704.9 / 1702 / 1680.2 / 1741.5 / 1664.5 / 1628.5 / 1684.5 / 1663.7 / 1656.4 / 1806.2 / 1656.5 / 1679.9 / 1670.7 / 1667.7 / 1712.2 ns/op\nvs feature OFF: +371.6%"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (feature, TRACING)",
            "value": 2448.1290061645527,
            "unit": "B/op",
            "extra": "commit: 7d304c74b\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 B/op\nvs feature OFF: +2112 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet engine cost",
            "value": 0.9791238359956221,
            "range": "0.9646..0.9951",
            "unit": "ratio",
            "extra": "time verdict: no relevant change: a small difference, below the 3% limit\nextra bytes: 0 B/op\nbytes verdict: no change\ntime limit: 3%\nbytes limit: 0 B\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b"
          },
          {
            "name": "CommandPathBenchmark.asyncGet cost of TRACING",
            "value": 4.716267341975064,
            "range": "4.6411..4.7964",
            "unit": "ratio",
            "extra": "time verdict: no budget: beyond the noise\nextra bytes: +2112 B/op\nbytes verdict: no budget\nno budget\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (main)",
            "value": 59204.965059109454,
            "unit": "ns/op",
            "extra": "commit: e862d640a\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 57624.9 / 57124.9 / 58468.5 / 59331.4 / 59081.4 / 59577.9 / 57940.1 / 58659.1 / 60595.6 / 57020 / 59468.8 / 56848 / 64743.4 / 61894.6 / 59695.6 ns/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (feature)",
            "value": 59529.02182540811,
            "unit": "ns/op",
            "extra": "commit: 7d304c74b\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 58980.4 / 56570.6 / 59017.3 / 64091.3 / 57533.8 / 56436 / 60050.5 / 58200.9 / 60660.4 / 59910.4 / 61333.1 / 61863.7 / 57725.2 / 62196.8 / 58364.9 ns/op\nvs main: +0.5%"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (main)",
            "value": 927.9247253858351,
            "unit": "B/op",
            "extra": "commit: e862d640a\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 927.2 / 925.4 / 927.8 / 927.5 / 929.4 / 926.6 / 926.2 / 927.6 / 929.5 / 927 / 927.8 / 928.5 / 931.3 / 928.7 / 928.3 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (feature)",
            "value": 927.7714104044418,
            "unit": "B/op",
            "extra": "commit: 7d304c74b\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 926.6 / 926.4 / 927 / 928.3 / 928.2 / 926.9 / 928.4 / 927.5 / 929.2 / 929.5 / 928.6 / 928.7 / 927 / 927 / 927.4 B/op\nvs main: 0 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (feature, TRACING)",
            "value": 61580.023739651006,
            "unit": "ns/op",
            "extra": "commit: 7d304c74b\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 60848.6 / 60514.9 / 60833.3 / 63857.2 / 62305 / 64644.8 / 57924.2 / 61934.8 / 61906.2 / 62500.2 / 62218.9 / 61650.2 / 58853.5 / 63431.3 / 60277.4 ns/op\nvs feature OFF: +3.4%"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (feature, TRACING)",
            "value": 2416.5258030083783,
            "unit": "B/op",
            "extra": "commit: 7d304c74b\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 2417 / 2416.7 / 2416.8 / 2416.9 / 2417.4 / 2417.5 / 2415.3 / 2416.8 / 2417 / 2416.9 / 2415.3 / 2416.2 / 2416.1 / 2416.9 / 2415 B/op\nvs feature OFF: +1489 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet engine cost",
            "value": 1.005473472807139,
            "range": "0.9807..1.0304",
            "unit": "ratio",
            "extra": "time verdict: no change: the difference is within the noise\nextra bytes: 0 B/op\nbytes verdict: no change\ntime limit: 3%\nbytes limit: 0 B\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet cost of TRACING",
            "value": 1.0344538151535272,
            "range": "1.0105..1.0583",
            "unit": "ratio",
            "extra": "time verdict: no budget: beyond the noise\nextra bytes: +1489 B/op\nbytes verdict: no budget\nno budget\ncpu: Intel(R) Xeon(R) Platinum 8370C CPU @ 2.80GHz (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b"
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
          "id": "7d304c74b104929ef36ea5b894dcb35db40d04b7",
          "message": "Add a benchmark gate for the observability feature branch\n\nOn every push and pull request into feature/observability, the workflow\nmeasures one GET in memory and through a localhost socket, on main and on\nthe feature, with every setting (OFF, TRACING), in rotated forks on one\nrunner. It reports each comparison with a 95% range and a verdict, and\npush runs store the results. The harness and the results live on the\nobservability-benchmark-results branch; this branch keeps only the\nworkflow.",
          "timestamp": "2026-12-16T10:08:41Z",
          "url": "https://github.com/redis/lettuce/commit/7d304c74b104929ef36ea5b894dcb35db40d04b7"
        },
        "date": 1797417559812,
        "tool": "customSmallerIsBetter",
        "benches": [
          {
            "name": "CommandPathBenchmark.asyncGet time (main)",
            "value": 292.7221018155732,
            "unit": "ns/op",
            "extra": "commit: e862d640a\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 296.7 / 274.9 / 288.9 / 274.6 / 297.3 / 285.5 / 306.8 / 327.5 / 274.8 / 307.3 / 299.2 / 298.9 / 301 / 289.7 / 267.6 ns/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet time (feature)",
            "value": 289.278134112517,
            "unit": "ns/op",
            "extra": "commit: 7d304c74b\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 274.1 / 303.4 / 289.6 / 298.8 / 271.4 / 295.4 / 280.1 / 304 / 283 / 295.3 / 292 / 306.2 / 279.2 / 274.2 / 292.4 ns/op\nvs main: -1.2%"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (main)",
            "value": 336.02227815871464,
            "unit": "B/op",
            "extra": "commit: e862d640a\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (feature)",
            "value": 336.021939436291,
            "unit": "B/op",
            "extra": "commit: 7d304c74b\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op\nvs main: 0 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet time (feature, TRACING)",
            "value": 1570.3551173772603,
            "unit": "ns/op",
            "extra": "commit: 7d304c74b\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 1568.2 / 1586 / 1597.9 / 1567.7 / 1584 / 1576.3 / 1566.5 / 1543.2 / 1591.6 / 1558.6 / 1556.5 / 1563.5 / 1560.1 / 1581.6 / 1553.7 ns/op\nvs feature OFF: +442.9%"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (feature, TRACING)",
            "value": 2448.1196655050453,
            "unit": "B/op",
            "extra": "commit: 7d304c74b\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 B/op\nvs feature OFF: +2112 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet engine cost",
            "value": 0.9882346851102278,
            "range": "0.9570..1.0219",
            "unit": "ratio",
            "extra": "time verdict: no change: the difference is within the noise\nextra bytes: 0 B/op\nbytes verdict: no change\ntime limit: 3%\nbytes limit: 0 B\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b"
          },
          {
            "name": "CommandPathBenchmark.asyncGet cost of TRACING",
            "value": 5.428530304217388,
            "range": "5.3226..5.5396",
            "unit": "ratio",
            "extra": "time verdict: no budget: beyond the noise\nextra bytes: +2112 B/op\nbytes verdict: no budget\nno budget\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (main)",
            "value": 67718.55196422695,
            "unit": "ns/op",
            "extra": "commit: e862d640a\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 69332.9 / 68728 / 68606.9 / 65427.2 / 67120.2 / 66592 / 69378.4 / 65705.2 / 65577.3 / 69487.1 / 68700.5 / 67208.7 / 68410.6 / 68806.9 / 66696.4 ns/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (feature)",
            "value": 68268.58164334683,
            "unit": "ns/op",
            "extra": "commit: 7d304c74b\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 65895.6 / 69404.2 / 68836.7 / 67452.5 / 65770.6 / 70992.1 / 67855.8 / 67927.5 / 68145 / 69885.9 / 69360.5 / 68415 / 68791.8 / 68349.7 / 66946 ns/op\nvs main: +0.8%"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (main)",
            "value": 930.7427111817149,
            "unit": "B/op",
            "extra": "commit: e862d640a\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 929.5 / 931.8 / 930.2 / 931.2 / 931 / 930 / 931.4 / 930.6 / 930.1 / 930.5 / 930.5 / 930.7 / 931.3 / 931.8 / 930.6 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (feature)",
            "value": 931.0335063799362,
            "unit": "B/op",
            "extra": "commit: 7d304c74b\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 930.3 / 930.9 / 929.5 / 929.6 / 930.6 / 932.7 / 929.5 / 932.3 / 931.4 / 931.1 / 933.9 / 930.4 / 931.7 / 932.1 / 929.6 B/op\nvs main: 0 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (feature, TRACING)",
            "value": 73262.01619364362,
            "unit": "ns/op",
            "extra": "commit: 7d304c74b\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 73070.6 / 72065.1 / 76600.5 / 70975.1 / 76839.1 / 71924.9 / 73520.3 / 74664.2 / 71794.1 / 72798.6 / 72273.1 / 71272.9 / 70481.8 / 75026.4 / 75623.5 ns/op\nvs feature OFF: +7.3%"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (feature, TRACING)",
            "value": 2420.332190211554,
            "unit": "B/op",
            "extra": "commit: 7d304c74b\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b\nper fork: 2420.4 / 2420.6 / 2420.4 / 2419 / 2420.3 / 2420.9 / 2419.2 / 2420.7 / 2421.3 / 2421 / 2419.2 / 2418.8 / 2419.2 / 2421.4 / 2422.5 B/op\nvs feature OFF: +1489 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet engine cost",
            "value": 1.0081222894342223,
            "range": "0.9940..1.0231",
            "unit": "ratio",
            "extra": "time verdict: no change: the difference is within the noise\nextra bytes: 0 B/op\nbytes verdict: no change\ntime limit: 3%\nbytes limit: 0 B\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet cost of TRACING",
            "value": 1.073143962128638,
            "range": "1.0557..1.0915",
            "unit": "ratio",
            "extra": "time verdict: no budget: beyond the noise\nextra bytes: +1489 B/op\nbytes verdict: no budget\nno budget\ncpu: AMD EPYC 7763 64-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 160c39a9b"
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
          "id": "b085befe9cfc6a204b6d84b90d0cda9290c92a35",
          "message": "Run the benchmark gate's script from the results branch\n\nThe workflow now only chooses the sides, checks out the harness, base and\ncandidate, sets up Java, runs harness/gate.sh from the\nobservability-benchmark-results branch, keeps the raw results (also when\nthe gate fails) and stores push runs. How we measure and report lives in\nthat script, so changing it no longer touches this branch.",
          "timestamp": "2026-12-16T13:28:38+02:00",
          "tree_id": "29a4d70b1e973fa92abc92c602b0de0d812cb457",
          "url": "https://github.com/redis/lettuce/commit/b085befe9cfc6a204b6d84b90d0cda9290c92a35"
        },
        "date": 1797421870354,
        "tool": "customSmallerIsBetter",
        "benches": [
          {
            "name": "CommandPathBenchmark.asyncGet time (main)",
            "value": 303.34983440971496,
            "unit": "ns/op",
            "extra": "commit: e862d640a\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c\nper fork: 284.3 / 305.4 / 323.5 / 301.5 / 308.6 / 287.5 / 305.4 / 313.7 / 321.1 / 314.3 / 290.9 / 308.7 / 290.8 / 299 / 295.4 ns/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet time (feature)",
            "value": 307.50716092099645,
            "unit": "ns/op",
            "extra": "commit: b085befe9\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c\nper fork: 289.4 / 304.1 / 314 / 312.4 / 305.8 / 312.9 / 315.3 / 310 / 308.5 / 307.4 / 283.3 / 305.7 / 320.8 / 317.7 / 305.3 ns/op\nvs main: +1.4%"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (main)",
            "value": 336.02304282534607,
            "unit": "B/op",
            "extra": "commit: e862d640a\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (feature)",
            "value": 336.0234528610141,
            "unit": "B/op",
            "extra": "commit: b085befe9\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op\nvs main: 0 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet time (feature, TRACING)",
            "value": 1487.2447903913587,
            "unit": "ns/op",
            "extra": "commit: b085befe9\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c\nper fork: 1407.9 / 1440.6 / 1506.2 / 1498.9 / 1499.8 / 1485.2 / 1504.6 / 1487.4 / 1563.2 / 1431.9 / 1431.7 / 1427.3 / 1591 / 1528.8 / 1504 ns/op\nvs feature OFF: +383.6%"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (feature, TRACING)",
            "value": 2448.1127520348196,
            "unit": "B/op",
            "extra": "commit: b085befe9\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c\nper fork: 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 B/op\nvs feature OFF: +2112 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet engine cost",
            "value": 1.013704726489702,
            "range": "0.9882..1.0392",
            "unit": "ratio",
            "extra": "time verdict: no limit: within the noise\nextra bytes: 0 B/op\nbytes verdict: no change\nbytes limit: 0 B\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c"
          },
          {
            "name": "CommandPathBenchmark.asyncGet cost of TRACING",
            "value": 4.8364557948406794,
            "range": "4.7291..4.9540",
            "unit": "ratio",
            "extra": "time verdict: no limit: beyond the noise\nextra bytes: +2112 B/op\nbytes verdict: no limit\nno limit\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (main)",
            "value": 60729.22881432307,
            "unit": "ns/op",
            "extra": "commit: e862d640a\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c\nper fork: 63383.2 / 62322.1 / 59781.2 / 58237 / 58987.9 / 64482.6 / 61766.8 / 57426.9 / 60727.4 / 61817.4 / 59193.6 / 62586.4 / 60060 / 61645.1 / 58520.6 ns/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (feature)",
            "value": 61092.03802270882,
            "unit": "ns/op",
            "extra": "commit: b085befe9\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c\nper fork: 61087.6 / 61187.7 / 60726.3 / 60110.1 / 61580.9 / 61718.6 / 60523.5 / 60783 / 60086.4 / 60187.5 / 62114.8 / 61286 / 61516.4 / 61767 / 61704.9 ns/op\nvs main: +0.6%"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (main)",
            "value": 928.6470497703004,
            "unit": "B/op",
            "extra": "commit: e862d640a\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c\nper fork: 929.9 / 928.8 / 928.3 / 927.6 / 928 / 929.8 / 926.7 / 928.3 / 928.7 / 929.8 / 927.5 / 930.5 / 928.4 / 929.4 / 927.9 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (feature)",
            "value": 928.2075666998529,
            "unit": "B/op",
            "extra": "commit: b085befe9\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c\nper fork: 928.1 / 928 / 928 / 928.5 / 929.1 / 928.1 / 928.5 / 929.5 / 926.2 / 926.8 / 928.1 / 928.1 / 929.2 / 928.5 / 928.3 B/op\nvs main: -1 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (feature, TRACING)",
            "value": 62663.964640452825,
            "unit": "ns/op",
            "extra": "commit: b085befe9\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c\nper fork: 62003.1 / 62862.6 / 62985.4 / 61814.9 / 64193.8 / 64897.5 / 62299.3 / 61704.6 / 61434.3 / 59852.7 / 61160.3 / 60372.2 / 64897.9 / 63169.3 / 66311.6 ns/op\nvs feature OFF: +2.6%"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (feature, TRACING)",
            "value": 2417.1811211578083,
            "unit": "B/op",
            "extra": "commit: b085befe9\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c\nper fork: 2416.6 / 2417 / 2417.3 / 2417.7 / 2419.3 / 2416.9 / 2416.6 / 2416.7 / 2416.6 / 2416.3 / 2416.2 / 2416.4 / 2418 / 2417.7 / 2418.4 B/op\nvs feature OFF: +1489 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet engine cost",
            "value": 1.0059742106967144,
            "range": "0.9887..1.0238",
            "unit": "ratio",
            "extra": "time verdict: no change: the difference is within the noise\nextra bytes: -1 B/op\nbytes verdict: no limit\ntime limit: 3%\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet cost of TRACING",
            "value": 1.0257304661723627,
            "range": "1.0107..1.0417",
            "unit": "ratio",
            "extra": "time verdict: no limit: beyond the noise\nextra bytes: +1489 B/op\nbytes verdict: no limit\nno limit\ncpu: INTEL(R) XEON(R) PLATINUM 8573C (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c"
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
          "id": "f9e19f218532ea83b9edf2f2341a7e1b25b9a7c5",
          "message": "[bench] Add a benchmark gate for the observability feature branch\n\nTooling only, not part of the observability feature: remove this\nworkflow before the branch is delivered to main.\n\nOn every push and pull request into feature/observability, the workflow\nchecks out the harness from the observability-benchmark-results branch\nand runs its harness/gate.sh. That script measures one GET in memory and\nthrough a localhost socket, on main and on the feature, with every\nsetting, in rotated forks on one runner, and reports each comparison\nwith a range and a verdict. Push runs store the results on that branch.\nHow we measure and report lives there; this branch keeps only the\nworkflow.",
          "timestamp": "2026-12-16T14:13:01+02:00",
          "tree_id": "29a4d70b1e973fa92abc92c602b0de0d812cb457",
          "url": "https://github.com/redis/lettuce/commit/f9e19f218532ea83b9edf2f2341a7e1b25b9a7c5"
        },
        "date": 1797424442902,
        "tool": "customSmallerIsBetter",
        "benches": [
          {
            "name": "CommandPathBenchmark.asyncGet time (main)",
            "value": 181.24395320672087,
            "unit": "ns/op",
            "extra": "commit: e862d640a\ncpu: AMD EPYC 9V45 96-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c\nper fork: 190.2 / 178.9 / 176.9 / 173.8 / 184.9 / 174.4 / 189.4 / 171.8 / 176.5 / 173.8 / 184.8 / 183.6 / 189.1 / 184.7 / 185.8 ns/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet time (feature)",
            "value": 182.03219010356264,
            "unit": "ns/op",
            "extra": "commit: f9e19f218\ncpu: AMD EPYC 9V45 96-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c\nper fork: 189.1 / 189.6 / 184.3 / 181.9 / 185.3 / 184.3 / 182.1 / 179.1 / 176.5 / 179.7 / 182.9 / 177.5 / 183 / 177.8 / 177.6 ns/op\nvs main: +0.4%"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (main)",
            "value": 336.01373029719787,
            "unit": "B/op",
            "extra": "commit: e862d640a\ncpu: AMD EPYC 9V45 96-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (feature)",
            "value": 336.0137888730634,
            "unit": "B/op",
            "extra": "commit: f9e19f218\ncpu: AMD EPYC 9V45 96-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c\nper fork: 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 / 336 B/op\nvs main: 0 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet time (feature, TRACING)",
            "value": 996.8938456506572,
            "unit": "ns/op",
            "extra": "commit: f9e19f218\ncpu: AMD EPYC 9V45 96-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c\nper fork: 998 / 1041.4 / 1026.1 / 984.7 / 1006.2 / 984.8 / 1039 / 996.2 / 962.8 / 1018.5 / 1008.7 / 979.5 / 949.9 / 970 / 987.5 ns/op\nvs feature OFF: +447.6%"
          },
          {
            "name": "CommandPathBenchmark.asyncGet allocation (feature, TRACING)",
            "value": 2448.075980327211,
            "unit": "B/op",
            "extra": "commit: f9e19f218\ncpu: AMD EPYC 9V45 96-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c\nper fork: 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 / 2448.1 B/op\nvs feature OFF: +2112 B/op"
          },
          {
            "name": "CommandPathBenchmark.asyncGet engine cost",
            "value": 1.0043490383149098,
            "range": "0.9843..1.0247",
            "unit": "ratio",
            "extra": "time verdict: no limit: within the noise\nextra bytes: 0 B/op\nbytes verdict: no change\nbytes limit: 0 B\ncpu: AMD EPYC 9V45 96-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c"
          },
          {
            "name": "CommandPathBenchmark.asyncGet cost of TRACING",
            "value": 5.4764700962148485,
            "range": "5.3828..5.5715",
            "unit": "ratio",
            "extra": "time verdict: no limit: beyond the noise\nextra bytes: +2112 B/op\nbytes verdict: no limit\nno limit\ncpu: AMD EPYC 9V45 96-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (main)",
            "value": 39754.00413097263,
            "unit": "ns/op",
            "extra": "commit: e862d640a\ncpu: AMD EPYC 9V45 96-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c\nper fork: 39940.3 / 39759.9 / 40751.7 / 39563 / 41283.1 / 39050.5 / 39427.1 / 39496.7 / 38966.9 / 39469.4 / 38863.6 / 38828.8 / 40465.1 / 40602.6 / 39841.3 ns/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (feature)",
            "value": 39441.91134795425,
            "unit": "ns/op",
            "extra": "commit: f9e19f218\ncpu: AMD EPYC 9V45 96-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c\nper fork: 40360.6 / 39635.3 / 38577.8 / 39531.3 / 40078 / 39866.5 / 38481.4 / 39753.1 / 38206.1 / 38385.3 / 41430.4 / 39106.7 / 39808 / 39176 / 39232.2 ns/op\nvs main: -0.8%"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (main)",
            "value": 924.1155335390424,
            "unit": "B/op",
            "extra": "commit: e862d640a\ncpu: AMD EPYC 9V45 96-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c\nper fork: 923.8 / 923.7 / 925.2 / 924.4 / 925.4 / 923.5 / 924 / 923.2 / 924.1 / 923.5 / 923.7 / 924 / 924.7 / 924.3 / 924 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (feature)",
            "value": 923.9884086776608,
            "unit": "B/op",
            "extra": "commit: f9e19f218\ncpu: AMD EPYC 9V45 96-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c\nper fork: 924.3 / 924.2 / 923.3 / 924.1 / 924.2 / 924 / 923.5 / 924.7 / 923.8 / 923 / 924.1 / 923.8 / 924 / 924.4 / 924.3 B/op\nvs main: 0 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet time (feature, TRACING)",
            "value": 41139.002335014164,
            "unit": "ns/op",
            "extra": "commit: f9e19f218\ncpu: AMD EPYC 9V45 96-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c\nper fork: 41300.4 / 41212.8 / 42203.6 / 41029.3 / 40570 / 40837.7 / 41362.6 / 40263.6 / 40695.5 / 39396.7 / 41213.5 / 40965 / 41100.3 / 41262.4 / 43671.5 ns/op\nvs feature OFF: +4.3%"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet allocation (feature, TRACING)",
            "value": 2415.647706858496,
            "unit": "B/op",
            "extra": "commit: f9e19f218\ncpu: AMD EPYC 9V45 96-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c\nper fork: 2413.4 / 2412.5 / 2412.7 / 2411.9 / 2460.6 / 2413.4 / 2412.6 / 2411.9 / 2413 / 2411.3 / 2412.4 / 2412.4 / 2412.4 / 2412.2 / 2412 B/op\nvs feature OFF: +1492 B/op"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet engine cost",
            "value": 0.9921494000455862,
            "range": "0.9782..1.0058",
            "unit": "ratio",
            "extra": "time verdict: no change: the difference is within the noise\nextra bytes: 0 B/op\nbytes verdict: no limit\ntime limit: 3%\ncpu: AMD EPYC 9V45 96-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c"
          },
          {
            "name": "LocalhostCommandBenchmark.syncGet cost of TRACING",
            "value": 1.0430276051301945,
            "range": "1.0278..1.0592",
            "unit": "ratio",
            "extra": "time verdict: no limit: beyond the noise\nextra bytes: +1492 B/op\nbytes verdict: no limit\nno limit\ncpu: AMD EPYC 9V45 96-Core Processor (4 cores)\nforks: 15 per side, rotated in one job, same JMH version\nharness: 781d7180c"
          }
        ]
      }
    ]
  }
}