# SPDX-License-Identifier: Apache-2.0
"""Inspect bounded observations of terrain work during setup or personal return."""

from collections import Counter
import re

STAGES = {f'minecraft:{name}' for name in ('structure_starts', 'structure_references', 'biomes', 'noise')}
COUNTS = {'entered', 'returned', 'completed', 'failed', 'threw'}
CODES = '-?esrbnf'


def check(condition, reason):
    if not condition:
        raise ValueError(f'generation trace ({reason})')


def natural(value):
    return type(value) is int and value >= 0


def check_tasks(row, previous, cx, cz, radius, limit):
    tasks = row['tasks']
    prior = previous.get('tasks', {})
    check(row['overflow'] is False, 'observation limit exceeded')
    check(prior.keys() <= tasks.keys() <= STAGES, 'missing or unexpected task stage')
    outstanding = {'running': {}, 'pending': {}}
    total = failures = 0
    for stage, values in tasks.items():
        check(values.keys() == COUNTS and all(natural(value) and value >= prior.get(stage, {}).get(key, 0)
                                              for key, value in values.items()), 'task counters')
        running = values['entered'] - values['returned'] - values['threw']
        pending = values['returned'] - values['completed'] - values['failed']
        check(values['entered'] and min(running, pending) >= 0, 'task balance')
        outstanding['running'][stage] = running
        outstanding['pending'][stage] = pending
        total += values['entered']
        failures += values['failed'] + values['threw']

    seen = set()
    for key in ('running', 'secondRunning', 'pending', 'firstFailure'):
        kind = 'running' if key == 'secondRunning' else key
        present = failures if kind == 'firstFailure' else sum(outstanding[kind].values())
        if key == 'secondRunning':
            present = limit == 2 and present >= 2
        check((key in row) == bool(present), f'inconsistent {key}')
        if not present:
            continue
        call = row[key]
        ident, stage = call['id'], call['stage']
        check(stage in tasks and natural(ident) and 1 <= ident <= total and ident not in seen
              and natural(call['ageMs']),
              'task identity or age')
        seen.add(ident)
        check(type(call['x']) is int and type(call['z']) is int
              and max(abs(call['x'] - cx), abs(call['z'] - cz)) <= radius, 'task outside watch')
        if key == 'firstFailure':
            check(type(call['synchronous']) is bool and tasks[stage]['threw' if call['synchronous'] else 'failed']
                  and isinstance(call['type'], str) and call['type'] and previous.get(key, call) == call,
                  'first failure changed or unaccounted')
        else:
            needed = 1
            if key == 'secondRunning':
                check(ident > row['running']['id'], 'out-of-order workers')
                if row['running']['stage'] == stage:
                    needed += 1
            check(outstanding[kind][stage] >= needed, 'wrong outstanding stage')
            for old in ('running', 'secondRunning', 'pending'):
                prior_call = previous.get(old)
                if prior_call and ident == prior_call['id']:
                    check((old, kind) != ('pending', 'running') and call['ageMs'] >= prior_call['ageMs']
                          and all(call[k] == prior_call[k] for k in ('stage', 'x', 'z')), 'task changed')
        if 'frames' in call:
            check(kind == 'running' and isinstance(call['frames'], list) and len(call['frames']) <= 12
                  and all(isinstance(f, str) and f for f in call['frames']), 'invalid worker stack')
        if 'callers' in call or 'omitted' in call or (limit == 2 and 'frames' in call):
            check(limit == 2 and 'frames' in call and isinstance(call.get('callers'), list)
                  and len(call['callers']) <= 16 and all(isinstance(f, str) and f for f in call['callers'])
                  and natural(call.get('omitted')) and (not call['callers'] or len(call['frames']) == 12)
                  and (not call['omitted'] or len(call['callers']) == 16), 'invalid caller stack')


def check_return_times(row, previous, cx, cz, radius):
    slowest = row['slowestReturn']
    check(slowest.keys() == {k for k, v in row['tasks'].items() if v['returned']}, 'missing return times')
    total = sum(v['entered'] for v in row['tasks'].values())
    seen = {row[k]['id'] for k in ('running', 'secondRunning') if k in row}
    for stage, call in slowest.items():
        prior = previous.get('slowestReturn', {}).get(stage)
        check(natural(call['id']) and 1 <= call['id'] <= total and call['id'] not in seen
              and type(call['x']) is type(call['z']) is int
              and max(abs(call['x']-cx), abs(call['z']-cz)) <= radius and natural(call['nanos']),
              'wrong native return sample')
        seen.add(call['id'])
        if prior and prior != call:
            check(call['nanos'] > prior['nanos'] and call['id'] != prior['id']
                  and row['tasks'][stage]['returned'] > previous['tasks'][stage]['returned'],
                  'changed native return without a slower call')


def check_placements(row, previous, cx, cz, radius):
    """Only attempts inside a synchronous structure-start call can be identified."""
    stats = row['placements']
    before = previous.get('placements', dict(entered=0, finished=0))
    entered, finished = stats['entered'], stats['finished']
    stage = 'minecraft:structure_starts'
    starts = row['tasks'].get(stage, {})
    running = starts.get('entered', 0) - starts.get('returned', 0) - starts.get('threw', 0)
    total = sum(s['entered'] for s in row['tasks'].values())
    check(natural(entered) and natural(finished) and entered >= before['entered']
          and finished >= before['finished'] and 0 <= entered-finished <= running
          and (not entered or starts) and ('longest' in stats) == bool(finished), 'placement counters')

    def identity(sample):
        check(natural(sample['number']) and 1 <= sample['number'] <= entered
              and natural(sample['task']) and 1 <= sample['task'] <= total
              and type(sample['x']) is type(sample['z']) is int
              and max(abs(sample['x']-cx), abs(sample['z']-cz)) <= radius
              and isinstance(sample['structure'], str)
              and re.fullmatch(r'[a-z0-9_.-]+:[a-z0-9_./-]+', sample['structure']), 'placement identity')
        return tuple(sample[k] for k in ('number', 'task', 'x', 'z', 'structure'))

    active = set()
    for key in ('running', 'secondRunning', 'pending', 'firstFailure'):
        call = row.get(key, {})
        if 'placement' not in call:
            continue
        item = call['placement']
        number, task, x, z, _ = identity(item)
        check(key in ('running', 'secondRunning') and call['stage'] == stage
              and (task, x, z) == (call['id'], call['x'], call['z'])
              and natural(item['ageMs']) and item['ageMs'] <= call['ageMs']
              and number not in active and number != stats.get('longest', {}).get('number')
              and number != before.get('longest', {}).get('number'),
              'placement outside start call')
        active.add(number)
        for prior in ('running', 'secondRunning'):
            old = previous.get(prior, {}).get('placement')
            if old and old['number'] == number:
                check(identity(old) == identity(item) and item['ageMs'] >= old['ageMs'], 'changed placement')
    check(len(active) <= entered-finished, 'too many active placements')
    if finished:
        sample = stats['longest']
        identity(sample)
        check(natural(sample['nanos']), 'placement duration')
        for key in ('running', 'secondRunning'):
            old = previous.get(key, {}).get('placement')
            if old and old['number'] == sample['number']:
                check(identity(sample) == identity(old) and sample['nanos'] >= old['ageMs'] * 1_000_000,
                      'finished placement differs from active attempt')
        prior = before.get('longest')
        if prior and prior != sample:
            check(finished > before['finished'] and prior['number'] != sample['number']
                  and sample['nanos'] > prior['nanos'], 'invalid longest placement')


FAMILIES = ('portals', 'villages', 'outposts', 'shipwrecks', 'desert_temples', 'jungle_temples',
            'swamp_huts', 'igloos', 'mansions', 'ancient_cities', 'mineshafts', 'trial_chambers', 'trail_ruins')


CAVITY_BASE = ('requests', 'matches', 'computed', 'reused', 'compared', 'differences')
CAVITY_COLLISIONS = ('promotions', 'avoided')
CAVITY_DEEP = ('deepPromotions', 'extraAvoided')
CAVITY_TAIL = ('tailPromotions', 'tailAvoided')
CAVITY_SHAPE = ('hollow', 'bounded', 'freshCompared', 'freshDifferences')
CAVITY_ORDER = ('preparedColumns', 'passages', 'chamberFirst', 'chamberStops', 'bFirst', 'noiseCalls',
                'noiseSamples', 'orderedCalls', 'originalCalls')
CAVITY_SUPPORT = ('supportColumns', 'supportRange', 'supportScanned', 'supportComputed', 'supportReused',
                  'supportCompared', 'supportDifferences')
CAVITY_OCTAVES = ('octaveTests', 'twoOctaves', 'threeOctaves', 'nearThreshold',
                  'octaveCompared', 'octaveDifferences')


def check_octaves(usage, families=None):
    tests, two, three, close, compared, differences = (usage[k] for k in CAVITY_OCTAVES)
    check(tests == usage['noiseCalls'], 'incomplete octave coverage')
    check(two + three + close <= tests, 'impossible octave decisions')
    # Each fit compares its first query and every 257th query thereafter.
    # An interval inside one fit may start partway through a stride.
    minimum = tests // 257 if families is None else (tests + 256) // 257
    maximum = min(tests, (tests + 256 * (1 if families is None else families)) // 257)
    check(minimum <= compared <= maximum, 'missing native octave comparisons')
    check(differences == 0, 'octave decision differs from native field')


def check_support(usage, families=None):
    columns, span, scanned, computed, reused, compared, differences = (usage[k] for k in CAVITY_SUPPORT)
    full = usage['requests'] - columns
    check(full >= 0 and columns <= span <= columns * 896 and scanned <= span,
          'impossible river support scan')
    check(computed <= usage['computed'] and reused <= usage['reused'] and computed + reused <= scanned
          and usage['computed'] + usage['reused'] - computed - reused <= full * 896,
          'inconsistent river support decisions')
    # A completed total may include several independent 257-column strides.
    # A delta within one active fit can start in the middle of its stride.
    minimum = columns // 257 if families is None else (columns + 256) // 257
    maximum = min(columns, (columns + 256 * (1 if families is None else families)) // 257)
    check(minimum <= compared <= maximum, 'missing river support comparisons')
    check(differences == 0, 'river support differs from full interior')


def has_tail_counts(usage):
    return isinstance(usage, dict) and any(k in usage for k in CAVITY_TAIL)


def has_deep_counts(usage):
    return isinstance(usage, dict) and any(k in usage for k in CAVITY_DEEP)


def check_passages(usage, families=None):
    """Each fresh non-hollow decision uses zero to three native noise reads.
    One read requires a successful chamber-first check. A sample can cost
    more than the scalar order and the observation must keep that result."""
    prepared, cells, chamber, stops, reverse, calls, samples, actual, original = (usage[k] for k in CAVITY_ORDER)
    check(prepared <= usage['requests'] and prepared <= usage['computed'] <= prepared * 896,
          'impossible column preparations')
    check(stops <= chamber <= cells <= usage['computed'] - usage['hollow'] and reverse <= cells - stops
          and 2*cells-stops <= calls <= 3*cells-2*stops, 'impossible passage calls')
    if families is not None:
        check((cells+256)//257 <= samples <= min(cells, (cells+256*families)//257)
              and (not cells or max(chamber, reverse) < cells), 'missing passage cost comparison')
        # Every fit starts in scalar order. Only later samples can
        # add a third call or save one or two calls.
        if samples:
            check(2 <= actual and -(samples-1) <= original-actual <= 2*(samples-1),
                  'invalid first passage sample')
    # Active progress may start part way through a 257-cell period.
    else:
        check(cells//257 <= samples <= (cells+256)//257, 'impossible passage sample progress')
    check(2*samples <= original <= 3*samples, 'invalid scalar passage cost')
    for n, cost in ((samples, actual), (cells-samples, calls-actual)):
        check(2*n-min(n, stops) <= cost <= 3*n-2*max(0, stops-(cells-n)),
              'invalid ordered passage cost')


def check_usage(usage, families, collisions, deep=False, tail=False):
    keys = CAVITY_BASE + (CAVITY_COLLISIONS if collisions else ()) + (CAVITY_DEEP if deep else ())
    if tail:
        keys += CAVITY_TAIL
    prepared = tail and isinstance(usage, dict) and any(k in usage for k in CAVITY_SHAPE)
    if prepared:
        keys += CAVITY_SHAPE
        if any(k in usage for k in CAVITY_ORDER):
            keys += CAVITY_ORDER
            if any(k in usage for k in CAVITY_SUPPORT):
                keys += CAVITY_SUPPORT
                if any(k in usage for k in CAVITY_OCTAVES):
                    keys += CAVITY_OCTAVES
    empty = dict.fromkeys(keys, 0)
    check(isinstance(usage, dict) and usage.keys() == empty.keys()
          and all(natural(n) for n in usage.values()), 'invalid cavity counters')
    check(families > 0 or usage == empty, 'unattributed cavity work')
    requests, matches, computed, reused, compared, differences = (usage[k] for k in CAVITY_BASE)
    # The published island envelope spans [-128, 768). Each miss can
    # populate at most one entire column, even over multiple masked reads.
    check((matches < requests or requests == matches == 0)
          and computed <= (requests-matches)*896 and reused <= matches*896
          and (not reused or computed), 'impossible cavity counts')
    minimum = (reused + 256)//257
    check(minimum <= compared <= min(reused, minimum + max(0, families-1)), 'missing direct cavity checks')
    check(differences == 0, 'cached cavity differs from direct sample')
    if prepared:
        minimum = (computed + 256)//257
        check(usage['bounded'] <= usage['hollow'] <= computed, 'impossible hollow bounds')
        check(minimum <= usage['freshCompared'] <= min(computed, minimum + max(0, families-1)),
              'missing fresh cavity checks')
        check(usage['freshDifferences'] == 0, 'fresh cavity differs from direct sample')
        if 'passages' in usage:
            check_passages(usage, families)
            if 'supportColumns' in usage:
                check_support(usage, families)
                if 'octaveTests' in usage:
                    check_octaves(usage, families)
    if collisions:
        promotions, avoided = (usage[k] for k in CAVITY_COLLISIONS)
        # A promotion would have been a direct miss. Heights read again
        # since that promotion are ordinary direct hits, never savings.
        check(promotions <= matches and (not promotions or requests-matches >= 2)
              and avoided <= min(reused, promotions*896)
              and reused-avoided <= (matches-promotions)*896,
              'impossible direct slot comparison')
        if deep:
            # Positions five and later would miss in the old LRU. An
            # actual benefit requires a height still unknown to that LRU.
            displaced, extra = (usage[k] for k in CAVITY_DEEP)
            check(displaced <= promotions and (not displaced or requests-matches >= 5)
                  and extra <= min(avoided, displaced*896)
                  and reused-extra <= (matches-displaced)*896,
                  'impossible four-way comparison')
            if tail:
                recovered, saved = (usage[k] for k in CAVITY_TAIL)
                check(recovered <= displaced and (not recovered or requests-matches >= 9)
                      and saved <= min(extra, recovered*896)
                      and reused-saved <= (matches-recovered)*896,
                      'impossible eight-way comparison')


def check_fit_progress(before, current):
    """Same active fit, including its eventual exit. A comparison cannot
    gain height savings while the actual cache served no further reads."""
    check(before.keys() == current.keys(), 'changed cavity schema')
    delta = {k: current[k] - v for k, v in before.items()}
    check(min(delta.values()) >= 0, 'cavity samples moved backwards')
    if 'hollow' in current:
        check(delta['bounded'] <= delta['hollow'] <= delta['computed'], 'inconsistent hollow progress')
    if 'passages' in current:
        check_passages(delta)
        if 'supportColumns' in current:
            check_support(delta)
            if 'octaveTests' in current:
                check_octaves(delta)
    if has_deep_counts(current):
        check(delta['deepPromotions'] <= delta['promotions'] <= delta['matches'] <= delta['requests']
              and delta['extraAvoided'] <= delta['avoided'] <= delta['reused'] <= delta['matches'] * 896
              and delta['computed'] + delta['reused'] <= delta['requests'] * 896,
              'inconsistent four-way progress')
        if has_tail_counts(current):
            check(delta['tailPromotions'] <= delta['deepPromotions']
                  and delta['tailAvoided'] <= delta['extraAvoided'],
                  'inconsistent eight-way progress')


def climate_counts(value, previous=None, *, fits=1):
    fields = ('mouths', 'reads', 'skipped', 'hits', 'compared', 'differences')
    check(isinstance(value, dict) and value.keys() == set(fields)
          and all(natural(value[k]) for k in fields), 'invalid sink climate counts')
    mouths, reads, skipped, hits, compared, differences = (value[k] for k in fields)
    # The comparison stride restarts on each fit, including short fits.
    check((fits > 0 or mouths == 0) and hits+skipped <= reads <= mouths
          and (not hits or hits+skipped < reads) and differences == 0
          and (hits+256)//257 <= compared <= min(hits, (hits+256*fits)//257),
          'inconsistent sink climate reuse')
    if previous is not None:
        calls, points, bypass, reused, checks, _ = (value[k]-previous[k] for k in fields)
        check(min(bypass, reused, checks) >= 0 and bypass+reused <= points <= calls,
              'inconsistent sink climate progress')


def sink_counts(value, previous=None, *, finished=False, sealed=False, fit=False):
    fields = ('entered', 'returned', 'cells', 'nanos', 'longestNanos')
    drainage = isinstance(value, dict) and 'drainage' in value
    climate = isinstance(value, dict) and 'climate' in value
    keys = {*fields, 'overlap'} | ({'drainage'} if drainage else set()) | ({'climate'} if climate else set())
    check(isinstance(value, dict) and value.keys() == keys
          and value['overlap'] is False and all(natural(value[k]) for k in fields),
          'invalid sink counts')
    entered, returned, cells, nanos, longest = (value[k] for k in fields)
    check(entered-returned in (0, 1) and (not finished or entered == returned)
          and entered <= cells <= entered * (2**31-1)
          and longest <= nanos <= returned * longest, 'inconsistent sink totals')
    check(previous is None or ('drainage' in previous) == drainage, 'changed drainage observation')
    check(previous is None or ('climate' in previous) == climate, 'changed sink climate observation')
    if climate:
        check(fit and drainage and isinstance(value['drainage'], dict) and 'gained' in value['drainage'], 'sink climate outside a measured window')
        climate_counts(value['climate'], previous['climate'] if previous else None)
    if drainage:
        check(fit, 'drainage outside a family fit')
        grid = value['drainage']
        metrics = ('reads', 'hits', 'heightHits', 'compared', 'differences')
        check(isinstance(grid, dict) and grid.keys() in (set(metrics), {*metrics, 'gained', 'lost'})
              and all(natural(count) for count in grid.values()),
              'invalid drainage counts')
        reads, hits, heights, compared, differences = (grid[k] for k in metrics)
        check(heights <= hits <= reads <= cells and (not finished or reads == cells)
              and compared == (hits + 256) // 257 and differences == 0, 'inconsistent drainage reuse')
        if 'gained' in grid:
            check(grid['gained'] <= hits and grid['lost'] <= reads-hits,
                  'impossible drainage window comparison')
        if previous is not None:
            old = previous['drainage']
            check(old.keys() == grid.keys(), 'changed drainage counters')
            if 'gained' in grid:
                more_hits = hits-old['hits']
                check(0 <= grid['gained']-old['gained'] <= more_hits
                      and 0 <= grid['lost']-old['lost'] <= reads-old['reads']-more_hits,
                      'inconsistent drainage window progress')
            check(0 <= heights-old['heightHits'] <= hits-old['hits'] <= reads-old['reads']
                  and compared >= old['compared'],
                  'inconsistent drainage progress')
    if previous is not None:
        starts, ends, size, time, peak = (value[k]-previous[k] for k in fields)
        check(min(starts, ends, size, time, peak) >= 0
              and starts <= size <= starts * (2**31-1)
              and time <= ends * longest and (not peak or time >= longest)
              and (not sealed or previous == value), 'inconsistent sink progress')


def check_cavities(row, previous):
    """Only finished fits contribute to totals. Active samples lag by up to 64 column requests."""
    fields = row['fits'].get('cavities', {})
    tail = has_tail_counts(fields)
    deep = tail or has_deep_counts(fields)
    collisions = deep or isinstance(fields, dict) and any(k in fields for k in CAVITY_COLLISIONS)
    keys = CAVITY_BASE + (CAVITY_COLLISIONS if collisions else ()) + (CAVITY_DEEP if deep else ())
    if tail:
        keys += CAVITY_TAIL
        if isinstance(fields, dict) and 'hollow' in fields:
            keys += CAVITY_SHAPE
            if 'passages' in fields:
                keys += CAVITY_ORDER
                if 'supportColumns' in fields:
                    keys += CAVITY_SUPPORT
                    if 'octaveTests' in fields:
                        keys += CAVITY_OCTAVES
    empty = dict.fromkeys(keys, 0)

    def counts(value, families=1):
        check('cavities' in value, 'missing cavity usage')
        usage = value['cavities']
        check_usage(usage, families, collisions, deep, tail)
        check(usage.keys() == empty.keys(), 'changed family cavity schema')
        return usage

    fits = row['fits']
    prior = previous.get('fits', {})
    trace = fits.get('traceSinks', False)
    check(type(trace) is bool and (not prior or prior.get('traceSinks') is fits.get('traceSinks')),
          'changed fit sink observation')
    drainage = fits.get('traceDrainage', False)
    check(type(drainage) is bool and (not drainage or trace)
          and (not prior or prior.get('traceDrainage') is fits.get('traceDrainage')),
          'changed fit drainage observation')
    window = 'drainageWindow' in fits
    check((not window or drainage and natural(fits['drainageWindow']) and fits['drainageWindow'] == 512)
          and (not prior or ('drainageWindow' in prior) == window), 'changed drainage window')
    climate = 'sinkClimate' in fits
    check((not climate or window and fits['sinkClimate'] == 'native-inputs-v1')
          and (not prior or ('sinkClimate' in prior) == climate), 'changed sink climate protocol')
    aggregate = {'sinkFits', 'drainageDifferences', 'climateTotal'}
    check(aggregate.intersection(fits) == (aggregate if climate else set()), 'missing or unexpected sink totals')
    if climate:
        check(natural(fits['sinkFits']) and fits['sinkFits'] == fits['finished']
              and natural(fits['drainageDifferences']) and fits['drainageDifferences'] == 0,
              'missing fit or drainage difference')
        readings = fits['climateTotal']
        climate_counts(readings, fits=fits['finished'])
        samples_delta = {k: v-prior.get('climateTotal', {}).get(k, 0) for k, v in readings.items()}
        climate_counts(samples_delta, fits=fits['finished']-prior.get('finished', 0))
    total = counts(fits, fits['finished'])
    before = counts(prior, prior['finished']) if prior else empty
    check(natural(fits.get('measured')) and fits['measured'] == fits['finished']
          and all(total[k] >= before[k] for k in keys)
          and (fits['finished'] > prior.get('finished', 0) or total == before),
          'unmeasured fit or changed cavity totals')
    # A new longest fit is one of the completions since the last sample.
    # Its contribution must leave plausible totals for just the other fits.
    remaining = fits['finished'] - prior.get('finished', 0)
    delta = {k: total[k]-before[k] for k in keys}
    longest = fits.get('longest')
    samples = [row.get(key, {}).get('fit') for key in ('running', 'secondRunning')]
    for fit in [*samples, longest]:
        if not fit:
            continue
        usage = counts(fit)
        check(('sinks' in fit) == trace, 'missing or unexpected fit sinks')
        if trace:
            sink_counts(fit['sinks'], finished=fit is longest, fit=True)
            check(('drainage' in fit['sinks']) == drainage, 'missing or unexpected fit drainage')
            check(('gained' in fit['sinks'].get('drainage', {})) == window,
                  'missing or unexpected drainage window comparison')
            check(('climate' in fit['sinks']) == climate, 'missing or unexpected sink climate counts')
            if fit is longest:
                check(fit['sinks']['nanos'] <= fit['nanos'], 'sink duration exceeds family fit')
        if fit is longest:
            check(all(usage[k] <= total[k] for k in keys), 'longest fit exceeds cavity totals')
            if prior.get('longest') != fit:
                check(all(usage[k] <= delta[k] for k in keys), 'missing completed cavity work')
                delta = {k: delta[k]-usage[k] for k in keys}
                remaining -= 1
                if climate:
                    observations = fit['sinks']['climate']
                    climate_counts({k: v-observations[k] for k, v in samples_delta.items()}, fits=remaining)
        else:
            check(usage['requests'] % 64 == 0, 'incomplete cavity sampling interval')
        for slot in ('running', 'secondRunning'):
            old = previous.get(slot, {}).get('fit')
            if old and old['number'] == fit['number']:
                check_fit_progress(old['cavities'], usage)
                if trace:
                    sink_counts(fit['sinks'], old['sinks'], fit=True)
    check_usage(delta, remaining, collisions, deep, tail)


def check_planning(row, previous):
    """A synchronous structure start can own one plan request and one nested family step."""
    stage = 'minecraft:structure_starts'
    starts = row['tasks'].get(stage, {})
    running = starts.get('entered', 0) - starts.get('returned', 0) - starts.get('threw', 0)
    total = sum(s['entered'] for s in row['tasks'].values())
    check('plans' in row and 'fits' in row, 'missing plan observation')
    limit = running
    for key in ('plan', 'fit'):
        stats = row[key+'s']
        prior = previous.get(key+'s', dict(entered=0, finished=0))
        entered, finished = stats['entered'], stats['finished']
        check(natural(entered) and natural(finished) and entered >= prior['entered']
              and finished >= prior['finished'] and 0 <= entered-finished <= limit
              and (not entered or starts) and ('longest' in stats) == bool(finished), key+' counters')
        limit = entered-finished

        def identity(item):
            check(natural(item['number']) and 1 <= item['number'] <= entered
                  and natural(item['task']) and 1 <= item['task'] <= total
                  and type(item['cellX']) is type(item['cellZ']) is int and item['family'] in FAMILIES
                  and ('request' in item) == (key == 'fit'), key+' identity')
            if key == 'fit':
                check(natural(item['request']) and 1 <= item['request'] <= row['plans']['entered'], 'fit parent')
            return tuple(item.get(k) for k in ('number', 'task', 'cellX', 'cellZ', 'family', 'request'))

        active = set()
        for slot in ('running', 'secondRunning', 'pending', 'firstFailure'):
            call = row.get(slot, {})
            if key not in call:
                continue
            item = call[key]
            number, task, x, z, family, request = identity(item)
            check(slot in ('running', 'secondRunning') and call['stage'] == stage and task == call['id']
                  and natural(item['ageMs']) and item['ageMs'] <= call['ageMs'] and number not in active
                  and number != stats.get('longest', {}).get('number')
                  and number != prior.get('longest', {}).get('number'), key+' outside start call')
            active.add(number)
            if key == 'fit':
                parent = call.get('plan')
                check(parent and (request, x, z) == (parent['number'], parent['cellX'], parent['cellZ'])
                      and FAMILIES.index(family) <= FAMILIES.index(parent['family'])
                      and item['ageMs'] <= parent['ageMs'], 'fit outside requested prefix')
            for old_slot in ('running', 'secondRunning'):
                old = previous.get(old_slot, {}).get(key)
                if old and old['number'] == number:
                    check(identity(old) == identity(item) and item['ageMs'] >= old['ageMs'], 'changed '+key)
        check(len(active) <= limit, 'too many active '+key+'s')
        if finished:
            record = stats['longest']
            identity(record)
            check(natural(record['nanos']), key+' duration')
            for old_slot in ('running', 'secondRunning'):
                old = previous.get(old_slot, {}).get(key)
                if old and old['number'] == record['number']:
                    check(identity(old) == identity(record) and record['nanos'] >= old['ageMs']*1_000_000,
                          'finished '+key+' changed')
            best = prior.get('longest')
            if best and best != record:
                check(finished > prior['finished'] and best['number'] != record['number']
                      and record['nanos'] > best['nanos'], 'changed longest '+key)

    # A completed step can still belong to an active request. Only compare
    # durations when the parent is also visible in this snapshot.
    fit = row['fits'].get('longest')
    if fit:
        for parent in (row['plans'].get('longest'), row.get('running', {}).get('plan'),
                       row.get('secondRunning', {}).get('plan')):
            if not parent or parent['number'] != fit['request']:
                continue
            check(all(parent[field] == fit[field] for field in ('task', 'cellX', 'cellZ'))
                  and FAMILIES.index(fit['family']) <= FAMILIES.index(parent['family']),
                  'completed fit outside requested prefix')
            if 'ageMs' in parent:
                check(fit['nanos']//1_000_000 <= parent['ageMs'], 'fit longer than active request')
            else:
                check(fit['nanos'] <= parent['nanos'], 'fit longer than finished request')


def arrival_dependencies(window, checkpoints, *, require_placements=False, previous=None):
    """Recenter the fixed main grid on each ticket. Holder and task reads are sequential."""
    trace = window['generation']
    cx, cz = window['chunkX'], window['chunkZ']
    direct, full, radius = (trace[k] for k in ('referenceRadius', 'fullRadius', 'radius'))
    check(all(type(n) is int for n in (cx, cz, direct, full, radius, window['reach']))
          and window['reach'] == 64 and trace['runningLimit'] == 2 and 1 <= direct <= full
          and radius == full + 1 + window['reach']//16 <= 16, 'arrival dependency radii')
    snapshots = trace['snapshots']
    placements = require_placements or any('placements' in s or any('placement' in s.get(k, {})
        for k in ('running', 'secondRunning', 'pending', 'firstFailure')) for s in snapshots)
    check([s['serverTick'] for s in snapshots] == list(checkpoints)
          and window['closedAt'] == snapshots[-1]['serverTick'], 'arrival snapshot cadence or closure')
    width = radius*2 + 1
    previous = previous or {}
    planning = any('plans' in s or 'fits' in s or any('plan' in s.get(k, {}) or 'fit' in s.get(k, {})
                   for k in ('running', 'secondRunning', 'pending', 'firstFailure')) for s in [previous, *snapshots])
    cavities = any('cavities' in s.get('fits', {}) or 'measured' in s.get('fits', {})
                   or 'cavities' in s.get('fits', {}).get('longest', {})
                   or any('cavities' in s.get(k, {}).get('fit', {}) for k in ('running', 'secondRunning'))
                   for s in [previous, *snapshots])
    timeline = []
    gaps = []
    for row in snapshots:
        tick = row['serverTick']
        cells = row['cells']
        check(natural(tick) and isinstance(cells, str) and len(cells) == width**2 and set(cells) <= set(CODES),
              'arrival holder grid')
        check_tasks(row, previous, cx, cz, radius, 2)
        check_return_times(row, previous, cx, cz, radius)
        if placements:
            check('placements' in row, 'missing placement observations')
            check_placements(row, previous, cx, cz, radius)
        if planning:
            check(placements, 'planning without placement observation')
            check_planning(row, previous)
            if cavities:
                check_cavities(row, previous)
        previous = row
        target = checkpoints[tick]
        if target is None:
            continue
        x, z = target
        check(max(abs(x-cx), abs(z-cz)) + full + 1 <= radius, 'arrival outside dependency grid')
        gaps = []
        for dz in range(-full-1, full+2):
            for dx in range(-full-1, full+2):
                status = cells[(radius+z-cz+dz)*width + radius+x-cx+dx]
                if status in '-?e':
                    gaps.append((max(abs(dx), abs(dz)), x+dx, z+dz, status))
        timeline.append(dict(tick=tick, chunk=target, directGaps=sum(g[0] <= direct for g in gaps),
                             fullGaps=sum(g[0] <= full for g in gaps), ringGaps=len(gaps)))
    # Report proximity to missing starts without inferring which task blocked another.
    nearby = {(x, z) for _, x, z, _ in gaps}
    outstanding = []
    for key in ('running', 'secondRunning', 'pending'):
        if key in previous:
            task = previous[key]
            outstanding.append(dict(kind=key, inFinalGaps=(task['x'], task['z']) in nearby,
                                    **{k: task[k] for k in ('id', 'x', 'z', 'stage', 'ageMs')}))
            if 'placement' in task:
                outstanding[-1]['placement'] = task['placement']
            if 'plan' in task:
                outstanding[-1]['plan'] = task['plan']
                if 'fit' in task:
                    outstanding[-1]['fit'] = task['fit']
                frames = task.get('frames', [])
                outstanding[-1]['sampledWait'] = (
                    'design.inherent.skyweavecompat.terrain.structure.OrderedPlan.claim' in frames
                    and any(name in frames for name in ('java.lang.Object.wait', 'java.lang.Object.wait0')))
    return dict(timeline=timeline, finalTasks=previous['tasks'], slowestReturn=previous['slowestReturn'],
                outstanding=outstanding, placements=previous.get('placements'),
                plans=previous.get('plans'), fits=previous.get('fits'),
                first16FinalGaps=[g[1:] for g in sorted(gaps)[:16]], firstFailure=previous.get('firstFailure'))


def describe_generation(setup, ready):
    """Report observed gaps only. The grid and task counters are sampled sequentially."""
    trace = setup['generation']
    limit = trace.get('runningLimit', 1)
    check(type(limit) is int and limit in (1, 2), 'worker count')
    direct, full, radius = (trace[k] for k in ('referenceRadius', 'fullRadius', 'radius'))
    check(all(natural(n) for n in (direct, full, radius)) and 1 <= direct <= full < radius <= 16
          and setup['radius'] == 2 and radius == full + 2, 'dependency radii')
    cx, cz = setup['chunkX'], setup['chunkZ']
    check(type(cx) is int and type(cz) is int, 'chunk coordinates')
    rows = trace['snapshots']
    ticks = [s['serverTick'] for i, s in enumerate(setup['samples'], 1)
             if i == 1 or i % 20 == 0 or s['serverTick'] == ready or s['future'] == 'failed']
    check([r['serverTick'] for r in rows] == ticks, 'snapshot cadence')
    width = radius * 2 + 1
    timeline = []
    previous = {}
    for row in rows:
        cells = row['cells']
        check(isinstance(cells, str) and len(cells) == width ** 2 and set(cells) <= set(CODES), 'holder grid')
        check_tasks(row, previous, cx, cz, radius, limit)
        gaps = []
        full_missing = 0
        for i, status in enumerate(cells):
            if status not in '-?e':
                continue
            dx, dz = i % width - radius, i // width - radius
            distance = max(abs(dx), abs(dz))
            if distance <= full:
                full_missing += 1
            if distance <= direct:
                gaps.append((cx + dx, cz + dz, status))
        point = dict(tick=row['serverTick'], center=cells[len(cells) // 2], counts=dict(Counter(cells)),
                     startsMissingForReferences=len(gaps), startsMissingForFull=full_missing,
                     tasks=row['tasks'])
        if previous:
            point['changedCells'] = sum(a != b for a, b in zip(cells, previous['cells'], strict=True))
        point.update({k: row[k] for k in ('running', 'secondRunning', 'pending', 'firstFailure') if k in row})
        timeline.append(point)
        previous = row
    completed = {stage for stage, values in previous['tasks'].items() if values['completed']}
    return dict(referenceRadius=direct, fullRadius=full, radius=radius, timeline=timeline,
                withoutCompletion=sorted(STAGES - completed),
                observedStages=sorted(previous['tasks']), first16FinalReferenceGaps=gaps[:16])
