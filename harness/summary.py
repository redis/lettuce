"""Summarise rotated benchmark runs as Markdown, and optionally as chart data.

Each JMH result file holds one fork of every benchmark of the run (JMH -rf json, -prof gc, -f 1), for example
CommandPathBenchmark (in memory) and LocalhostCommandBenchmark (through a localhost socket); it is named
<tree>-<setting>-<round>.json, where <tree> is base or cand and <setting> a Setting constant. Per benchmark, two
kinds of pairs are compared:
  engine cost:          base OFF  vs cand OFF        what the candidate's code costs when nothing is turned on
  cost of a setting:    cand OFF  vs cand <setting>  what turning that setting on costs in the candidate
Per side, every fork counts as one sample: the mean of its measured iterations. For time, the difference is the
ratio of the two sides' means minus 1, with a 95% bootstrap interval that resamples whole forks; a pair with a
limit gets a verdict by the rule below. Bytes per operation are exact, so they are compared directly.

Usage: summary.py --results results --base-name main --base-sha <sha> --cand-name <name> --cand-sha <sha>
                  --cpu <model> --cores <n> [--harness-sha <sha>] [--chart-data chart-data.json]
"""

import argparse
import glob
import json
import os
import random
import statistics

# Limits per benchmark for the engine cost (main OFF vs feature OFF): (time limit in percent, extra bytes per
# operation), None where that benchmark gives no verdict. Time is judged through localhost, whose same-code runs
# stayed within about +-1%, while in memory 2 of 6 same-code runs left their range; bytes are judged in memory,
# where they are exact. A time difference counts only beyond the limit, and only if its range excludes zero.
ENGINE_LIMITS = {'CommandPathBenchmark.asyncGet': (None, 0), 'LocalhostCommandBenchmark.syncGet': (3.0, None)}
# limits for the cost of a setting (cand OFF vs cand <setting>), by setting; none are set yet
SETTING_LIMITS = {}
RESAMPLES = 10000
SEED = 1  # fixed, so the same results always give the same interval


def load(directory):
    """{benchmark: {(tree, setting): [(time, bytes), ...] in round order}}; benchmark is Class.method"""
    benchmarks = {}
    for path in glob.glob(os.path.join(directory, '*-*-*.json')):
        tree, setting, round_number = os.path.basename(path)[:-len('.json')].split('-')
        for result in json.load(open(path)):
            name = '.'.join(result['benchmark'].split('.')[-2:])
            time = statistics.mean(result['primaryMetric']['rawData'][0])
            alloc = next(v for k, v in result['secondaryMetrics'].items() if k.endswith('gc.alloc.rate.norm'))
            benchmarks.setdefault(name, {}).setdefault((tree, setting), []).append(
                (int(round_number), time, statistics.mean(alloc['rawData'][0])))
    return {name: {side: [(t, b) for _, t, b in sorted(forks)] for side, forks in sides.items()}
            for name, sides in benchmarks.items()}


def interval(base, cand):
    rng = random.Random(SEED)
    ratios = []
    for _ in range(RESAMPLES):
        b = [rng.choice(base) for _ in base]
        c = [rng.choice(cand) for _ in cand]
        ratios.append((statistics.mean(c) / statistics.mean(b) - 1) * 100)
    ratios.sort()
    return ratios[int(0.025 * RESAMPLES)], ratios[int(0.975 * RESAMPLES) - 1]


def time_verdict(estimate, low, high, limit):
    if limit is None:
        return 'no limit: ' + ('beyond the noise' if low > 0 or high < 0 else 'within the noise')
    if low > 0 and estimate > limit:
        return 'regression: slower beyond the noise and the %g%% limit' % limit
    if high < 0 and estimate < -limit:
        return 'faster beyond the noise'
    if low > 0 or high < 0:
        return 'no relevant change: a small difference, below the %g%% limit' % limit
    return 'no change: the difference is within the noise'


def bytes_verdict(extra, limit):
    if limit is None:
        return 'no limit'
    if extra > limit:
        return 'regression: %s B/op over the limit of +%d B' % (signed(extra - limit, 0), limit)
    return 'no change' if extra == 0 else ('within the limit of +%d B' % limit if extra > 0 else 'fewer bytes')


def signed(value, digits=1):
    value = round(value, digits) + 0  # + 0 turns -0.0 into 0.0
    return ('+' if value > 0 else '') + ('%.*f' % (digits, value))


def compare(name, base_label, base, cand_label, cand, limits):
    base_time, cand_time = [t for t, _ in base], [t for t, _ in cand]
    base_bytes, cand_bytes = round(statistics.mean(b for _, b in base)), round(statistics.mean(b for _, b in cand))
    estimate = (statistics.mean(cand_time) / statistics.mean(base_time) - 1) * 100
    low, high = interval(base_time, cand_time)
    time_limit, bytes_limit = limits if limits else (None, None)
    record = {'name': name, 'ratio': 1 + estimate / 100, 'low': 1 + low / 100, 'high': 1 + high / 100,
              'extra_bytes': cand_bytes - base_bytes, 'time_limit': time_limit, 'bytes_limit': bytes_limit,
              'time_verdict': time_verdict(estimate, low, high, time_limit),
              'bytes_verdict': bytes_verdict(cand_bytes - base_bytes, bytes_limit)}
    return record, [
        '#### %s: %s vs %s' % (name, base_label, cand_label),
        '',
        '| | %s | %s | difference | verdict |' % (base_label, cand_label),
        '|---|---|---|---|---|',
        '| time | %.1f ns/op | %.1f ns/op | %s%% (95%% interval %s%% to %s%%) | %s |'
        % (statistics.mean(base_time), statistics.mean(cand_time), signed(estimate), signed(low), signed(high),
           time_verdict(estimate, low, high, time_limit)),
        '| bytes | %d B/op | %d B/op | %s B/op | %s |'
        % (base_bytes, cand_bytes, signed(cand_bytes - base_bytes, 0), bytes_verdict(cand_bytes - base_bytes, bytes_limit)),
        '',
    ]


def show(values):
    return ' / '.join('%g' % round(v, 1) for v in values)


def series(name, unit, forks, index, sha, machine, versus):
    values = [f[index] for f in forks]
    extra = 'commit: %s\n%s\nper fork: %s %s' % (sha[:9], machine, show(values), unit)
    return {'name': name, 'value': statistics.mean(values), 'unit': unit, 'extra': extra + (versus or '')}


def comparison_series(benchmark, record, machine):
    """One point per comparison: the time ratio (candidate / base, so never 0 or negative), its interval as the
    range, and the verdict, the extra bytes and the limits as text the charts page reads."""
    limits = ['time limit: %g%%' % record['time_limit']] if record['time_limit'] is not None else []
    limits += ['bytes limit: %d B' % record['bytes_limit']] if record['bytes_limit'] is not None else []
    limit_text = '\n'.join(limits) or 'no limit'
    extra = 'time verdict: %s\nextra bytes: %s B/op\nbytes verdict: %s\n%s\n%s' % (
        record['time_verdict'], signed(record['extra_bytes'], 0), record['bytes_verdict'], limit_text, machine)
    return {'name': '%s %s' % (benchmark, record['name'][0].lower() + record['name'][1:]), 'value': record['ratio'],
            'unit': 'ratio', 'range': '%.4f..%.4f' % (record['low'], record['high']), 'extra': extra}


def chart_data(benchmark, sides, settings, args, records):
    """github-action-benchmark's custom format. CommandPathBenchmark's OFF names are the ones earlier runs stored,
    so their charts go on."""
    machine = 'cpu: %s (%s cores)\nforks: %d per side, rotated in one job, same JMH version\nharness: %s' % (
        args.cpu, args.cores, len(sides[('base', 'OFF')]), args.harness_sha[:9] or 'unknown')
    base, off = sides[('base', 'OFF')], sides[('cand', 'OFF')]

    def vs(label, reference, forks):
        time = (statistics.mean(t for t, _ in forks) / statistics.mean(t for t, _ in reference) - 1) * 100
        extra = round(statistics.mean(b for _, b in forks)) - round(statistics.mean(b for _, b in reference))
        return '\nvs %s: %s%%' % (label, signed(time)), '\nvs %s: %s B/op' % (label, signed(extra, 0))

    off_time, off_bytes = vs('main', base, off)
    data = [
        series(benchmark + ' time (main)', 'ns/op', base, 0, args.base_sha, machine, None),
        series(benchmark + ' time (feature)', 'ns/op', off, 0, args.cand_sha, machine, off_time),
        series(benchmark + ' allocation (main)', 'B/op', base, 1, args.base_sha, machine, None),
        series(benchmark + ' allocation (feature)', 'B/op', off, 1, args.cand_sha, machine, off_bytes),
    ]
    for setting in settings:
        forks = sides[('cand', setting)]
        time, extra = vs('feature OFF', off, forks)
        data.append(series(benchmark + ' time (feature, %s)' % setting, 'ns/op', forks, 0,
                           args.cand_sha, machine, time))
        data.append(series(benchmark + ' allocation (feature, %s)' % setting, 'B/op', forks, 1,
                           args.cand_sha, machine, extra))
    data += [comparison_series(benchmark, record, machine) for record in records]
    return data


def main():
    parser = argparse.ArgumentParser()
    for name in ('results', 'base-name', 'base-sha', 'cand-name', 'cand-sha', 'cpu', 'cores'):
        parser.add_argument('--' + name, required=True)
    parser.add_argument('--harness-sha', default='')
    parser.add_argument('--chart-data')
    args = parser.parse_args()

    lines, data = [], []
    benchmarks = load(args.results)
    # the in-memory benchmark first, then the others by name
    for benchmark in sorted(benchmarks, key=lambda n: (not n.startswith('CommandPathBenchmark.'), n)):
        sides = benchmarks[benchmark]
        table, records, settings = summarise(benchmark, sides, args)
        lines += table
        data += chart_data(benchmark, sides, settings, args, records)
    print('\n'.join(lines))

    if args.chart_data:
        with open(args.chart_data, 'w') as out:
            json.dump(data, out, indent=2)


def summarise(benchmark, sides, args):
    base, off = sides[('base', 'OFF')], sides[('cand', 'OFF')]
    settings = sorted(s for t, s in sides if t == 'cand' and s != 'OFF')
    base_label = '`%s` (`%s`) OFF' % (args.base_name, args.base_sha[:9])
    cand_label = '`%s` (`%s`)' % (args.cand_name, args.cand_sha[:9])

    lines = ['### %s' % benchmark, '']
    records = []
    pairs = [('Engine cost', base_label, base, cand_label + ' OFF', off, ENGINE_LIMITS.get(benchmark))]
    pairs += [('Cost of %s' % setting, cand_label + ' OFF', off, cand_label + ' ' + setting, sides[('cand', setting)],
               SETTING_LIMITS.get(setting)) for setting in settings]
    for pair in pairs:
        record, table = compare(*pair)
        records.append(record)
        lines += table

    lines += [
        '%d forks per side, rotated in one job, on %s (%s cores), harness `%s`. Each fork is one sample; the interval '
        'comes from %d bootstrap resamples of whole forks. A time difference is a regression only if the interval is '
        'above 0 and the difference is above the limit; bytes only if the extra bytes are above the limit. Time is '
        'judged through localhost, bytes in memory.'
        % (len(base), args.cpu, args.cores, args.harness_sha[:9] or 'unknown', RESAMPLES),
        '',
    ]
    for (tree, setting) in [('base', 'OFF'), ('cand', 'OFF')] + [('cand', s) for s in settings]:
        forks = sides[(tree, setting)]
        lines.append('Per fork, %s %s: %s ns/op; %s B/op.'
                     % ('base' if tree == 'base' else 'candidate', setting,
                        ' / '.join('%.1f' % t for t, _ in forks), ' / '.join('%d' % round(b) for _, b in forks)))
        lines.append('')
    return lines, records, settings


if __name__ == '__main__':
    main()
