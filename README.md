# Observability benchmark results

Written by the "Observability benchmark" workflow on feature/observability: one entry per push,
comparing CommandPathBenchmark (one async GET in memory) on main and on the pushed commit, time and
bytes per operation, 10 forks per side alternated in one job. Open charts.html to see main and the feature on the same charts, with their limits (index.html is the action's default page);
data.js holds the measurements. This branch holds results only, no code.
