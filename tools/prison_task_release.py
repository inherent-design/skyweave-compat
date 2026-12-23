# SPDX-License-Identifier: Apache-2.0
"""Follow the bounded deadline sample until the ordinary server stop."""
from collections import Counter

from prison_generation import (STAGES, check, check_fit_progress, check_usage, has_deep_counts,
                               has_tail_counts, natural, sink_counts)

ROLES = ('running', 'secondRunning', 'pending')
OPERATIONS = ('placement', 'plan', 'fit')


def follow_call(sample, role, call, elapsed):
    source = sample[role] if role in ROLES else call
    active = {k: source[k]['number'] for k in OPERATIONS if role in ROLES and k in source}
    fields = {'role', 'id', 'events', *active}
    if role not in ROLES:
        fields.update(('stage', 'x', 'z'))
    check(call.keys() == fields and call['role'] == role
          and natural(call['id']) and call['id'] == source['id']
          and all(natural(call[k]) and call[k] == n for k, n in active.items()),
          'different sampled task or operation')
    state = 'returned' if role in ('pending', 'otherPending') else 'running'
    previous = 0
    check(isinstance(call['events'], list), 'missing release events')
    for event in call['events']:
        kind, now = event['kind'], event['nanos']
        check(natural(now) and previous <= now <= elapsed, 'release outside observation')
        previous = now
        keys = {'kind', 'nanos'}
        if kind in OPERATIONS:
            check(state == 'running' and kind in active and type(event['normal']) is bool
                  and (kind != 'plan' or 'fit' not in active), 'unexpected operation exit')
            keys.add('normal')
            del active[kind]
            if kind == 'fit':
                keys.add('cavities')
                before = source[kind]['cavities']
                final = event['cavities']
                tail = has_tail_counts(before)
                deep = tail or has_deep_counts(before)
                check_usage(before, 1, True, deep, tail)
                check_usage(final, 1, True, deep, tail)
                check_fit_progress(before, final)
                if 'sinks' in source[kind]:
                    keys.add('sinks')
                    sink_counts(source[kind]['sinks'], fit=True)
                    sink_counts(event.get('sinks'), source[kind]['sinks'], finished=True, fit=True)
        else:
            check(not active and (state == 'running' and kind in ('returned', 'threw')
                                  or state == 'returned' and kind in ('completed', 'failed')),
                  'unexpected task boundary')
            if kind in ('threw', 'failed'):
                keys.add('type')
                check(isinstance(event.get('type'), str) and event['type'], 'missing task failure type')
            state = kind
        check(event.keys() == keys, 'unexpected release fields')
    result = dict(call, atStop=state, openOperations=sorted(active))
    for k in ('stage', 'x', 'z'):
        result[k] = source[k]
    return result


def follow_tasks(trace, sample, calls, elapsed):
    # Reconcile the short list against the full stage balances. The first
    # two workers and first pending future are selected before filling by ID.
    counts = Counter()
    total = 0
    for stage, t in sample['tasks'].items():
        total += t['entered']
        counts[stage, False] = t['entered'] - t['returned'] - t['threw']
        counts[stage, True] = t['returned'] - t['completed'] - t['failed']
    roles = [k for k in ROLES if k in sample]
    outstanding = counts.total()
    check(isinstance(calls, list) and len(roles) <= len(calls) == min(outstanding, 16),
          'missing or extra release task')
    result, seen = [], set()
    previous = 0
    for i, call in enumerate(calls):
        if i < len(roles):
            role = roles[i]
            stage = sample[role]['stage']
        else:
            role, stage = call['role'], call['stage']
            first = 'pending' if role == 'otherPending' else 'secondRunning'
            check(role in ('otherRunning', 'otherPending') and first in sample
                  and type(call['x']) is type(call['z']) is int
                  and max(abs(call['x'] - trace['chunkX']), abs(call['z'] - trace['chunkZ']))
                  <= trace['generation']['radius'] and call['id'] > max(previous, sample[first]['id']),
                  'extra task outside deadline sample')
            previous = call['id']
        key = stage, role in ('pending', 'otherPending')
        check(stage in STAGES and counts[key] > 0 and 0 < call['id'] <= total and call['id'] not in seen,
              'inconsistent release balance or ID')
        counts[key] -= 1
        seen.add(call['id'])
        result.append(follow_call(sample, role, call, elapsed))
    return result, counts.total()


def preview_counts(current, previous=None, *, complete=False):
    check_usage(current, 1, True)
    if previous is None:
        return
    delta = {k: current[k] - v for k, v in previous.items()}
    check(min(delta.values()) >= 0 and delta['promotions'] <= delta['matches'] <= delta['requests']
          and delta['avoided'] <= delta['reused'] <= delta['matches'] * 896
          and delta['computed'] + delta['reused'] <= delta['requests'] * 896,
          'regressed preview counters')
    check(not complete or current == previous, 'preview changed after return')


def preview_stack(row, work):
    stack = work['providerStack']
    check(row['previewStage'] == 'running' and natural(row['ticksLeft']) and row['ticksLeft'] % 10 == 0
          and 'cavities' in work and isinstance(stack, dict) and stack.keys() == {'frames', 'callers', 'omitted'},
          'misplaced preview stack')
    top, tail, omitted = stack['frames'], stack['callers'], stack['omitted']
    check(isinstance(top, list) and 1 <= len(top) <= 12 and isinstance(tail, list) and len(tail) <= 16
          and (not tail or len(top) == 12) and natural(omitted) and (not omitted or len(tail) == 16),
          'invalid preview stack length')
    frames = top + tail
    boundary = 'design.inherent.skyweavecompat.terrain.FitCavities.duringPreview'
    check(all(isinstance(f, str) and f for f in frames) and frames[-1] == boundary and frames.count(boundary) == 1,
          'different preview stack boundary')


def check_sink_clock(work, completed):
    if work['submission'] <= len(completed):
        sample = completed[work['submission']-1]
        check(sample['column'] == {k: work[k] for k in ('x', 'z')}
              and natural(sample['providerNanos']) and work['sinks']['nanos'] <= sample['providerNanos'],
              'sink duration exceeds provider time')


def preview_work(report, required=False, *, sinks=False):
    """Only the latest submission at each tick is sampled. A new submission starts empty."""
    for interval in [report] + ([report['recontact']] if 'recontact' in report else []):
        ticks = interval.get('preparation', [])
        if not required and not sinks and not any('previewWork' in row for row in ticks):
            continue
        submissions = [(row['serverTick'], row['travel']['search']['pending'])
                       for row in interval['observations'] if row['why'] == 'prediction'
                       and 'pending' in row['travel']['search']]
        traced = sinks or any('sinks' in r.get('previewWork', {}) or 'sinks' in
                              r.get('previewWork', {}).get('previous', {}) for r in ticks)
        # Completed providers publish their own time outside the sink hooks.
        # A cancelled prediction might never publish a result.
        completed = max((row['travel']['search'].get('predictions', []) for row in interval['observations']
                         if row['why'] == 'prediction'), key=len, default=[]) if traced else []
        prior_sinks = None
        number, previous, complete = 0, None, False
        for row in ticks:
            stage = row['previewStage']
            work = row.get('previewWork')
            check(isinstance(work, dict), 'missing preview work')
            if 'providerStack' in work:
                preview_stack(row, work)
            count = row['predictions'] + int(stage != 'idle')
            check(natural(work['submission']) and work['submission'] == count
                  and 1 <= count <= len(submissions) and number <= count <= number+1,
                  'different sampled preview')
            tick, column = submissions[count-1]
            check(type(work['x']) is type(work['z']) is int and {'x': work['x'], 'z': work['z']} == column,
                  'different sampled preview column')
            check(('previous' in work) == (count != number and number > 0), 'missing or extra replaced preview')
            if count != number:
                check(tick == row['serverTick'], 'different preview submission tick')
                if number:
                    old = work['previous']
                    check(natural(old['submission']) and old['submission'] == number
                          and type(old['x']) is type(old['z']) is int
                          and {'x': old['x'], 'z': old['z']} == submissions[number-1][1],
                          'different replaced preview')
                    preview_counts(old.get('cavities'), previous, complete=complete)
                    if traced:
                        sink_counts(old.get('sinks'), prior_sinks, finished=True, sealed=complete)
                        check_sink_clock(old, completed)
                prior_sinks = None
                number, previous, complete = count, None, False
            if traced:
                sink_counts(work.get('sinks'), prior_sinks, finished=stage in ('returned', 'idle'), sealed=complete)
                check_sink_clock(work, completed)
                prior_sinks = work['sinks']
                check('cavities' in work or not prior_sinks['entered'], 'sink work before provider scope')
            if 'cavities' not in work:
                check(previous is None and (stage == 'queued' or row.get('providerStep') == 'DISPATCH'),
                      'missing preview scope')
                continue
            preview_counts(work['cavities'], previous, complete=complete)
            previous = work['cavities']
            complete = stage in ('returned', 'idle')
        check(number == len(submissions) > 0, 'missing preview work')


def follow_preview(interval, last, preview, elapsed, window):
    # Only a provider *runner* exit is witnessed. Its cancelled future can
    # conceal a result or a provider failure, even after run() returns.
    stage = last['previewStage']
    check(stage in ('queued', 'running', 'returned', 'idle') and type(preview['x']) is type(preview['z']) is int,
          'invalid preview stage or column')
    pending = stage != 'idle'
    count = last['predictions'] + int(pending)
    check(natural(preview['submission']) and preview['submission'] == count > 0,
          'different preview submission')
    failures = [r for r in interval['observations'] if r['why'] == 'return-failed']
    if failures:
        end, = failures
        search = end['travel']['search']
        column = search['pending'] if pending else search['predictions'][-1]['column']
        check({k: preview[k] for k in ('x', 'z')} == column, 'different preview column')
    run = preview['run']
    timing = run.keys() - {'cavities', 'sinks'}
    check(timing in (set(), {'startOffsetNanos'}, {'startOffsetNanos', 'endOffsetNanos', 'stateAtExit'}),
          'incomplete runner times')
    if 'previewWork' in last:
        work = last['previewWork']
        check(all(work[k] == preview[k] for k in ('submission', 'x', 'z')), 'different preview at stop')
        if 'cavities' in run:
            check('startOffsetNanos' in run, 'preview scope without runner')
            preview_counts(run['cavities'], work.get('cavities'), complete=stage in ('returned', 'idle'))
        else:
            check('cavities' not in work and run.get('stateAtExit') != 'SUCCESS', 'lost preview scope')
    else:
        check('cavities' not in run, 'preview scope without tick observations')
    if 'startOffsetNanos' in run:
        start = run['startOffsetNanos']
        check(type(start) is int and -window <= start <= elapsed and (stage == 'queued' or start <= 0),
              'late preview start')
    else:
        check(stage == 'queued', 'missing preview start')
    if 'stateAtExit' in run:
        end = run['endOffsetNanos']
        check(type(end) is int and start <= end <= elapsed
              and run['stateAtExit'] in ('CANCELLED', 'SUCCESS', 'FAILED')
              and (run['stateAtExit'] == 'SUCCESS' or pending and stage != 'returned')
              and (run['stateAtExit'] != 'CANCELLED' or end >= 0), 'inconsistent preview exit')
    deadline = last.get('previewWork', {})
    check(('sinks' in deadline) == ('sinks' in run), 'changed sink instrumentation at stop')
    if 'sinks' in run:
        done = stage in ('returned', 'idle')
        sink_counts(deadline['sinks'], finished=done)
        sink_counts(run['sinks'], deadline['sinks'], finished='stateAtExit' in run or done, sealed=done)
        check('cavities' in run or not run['sinks']['entered'], 'sink work without provider scope')
        if 'startOffsetNanos' in run:
            check(run['sinks']['nanos'] <= run.get('endOffsetNanos', elapsed) - start,
                  'sink duration exceeds preview runner')
    return dict(preview, atStop='exited' if 'stateAtExit' in run else 'open' if timing else 'unobserved')


def compare_contacts(first, second):
    """Both receipts use the same generation window. The first seals slightly earlier."""
    check(first['sampleNanos'] <= second['openedNanos']
          and first['sampleNanos'] + first['elapsedNanos'] <= second['sampleNanos'] + second['elapsedNanos'],
          'reversed contact clocks')
    prior = first['lastPreview']['run']
    retry = second['lastPreview']['run']
    if 'startOffsetNanos' in prior:
        # Both submissions use the server's single-thread preview executor.
        if 'endOffsetNanos' in prior:
            ended = first['sampleNanos'] + prior['endOffsetNanos']
            first['previewExitFromRetryOpenNanos'] = ended - second['openedNanos']
            if 'startOffsetNanos' in retry:
                check(ended <= second['sampleNanos'] + retry['startOffsetNanos'], 'overlapping preview runners')
        elif 'startOffsetNanos' in retry:
            # The two stop reads are sequential. An initially queued
            # runner could enter between them, after the first seal.
            check(retry['startOffsetNanos'] >= 0, 'retry ran before first preview exit')
    later = {c['id']: c for c in second['calls']}
    for call in first['calls']:
        other = later.get(call['id'])
        if other is None:
            check(second['omitted'] or call['atStop'] in ('completed', 'failed', 'threw'),
                  'unfinished task disappeared')
            continue
        check(all(call[k] == other[k] for k in ('stage', 'x', 'z')), 'changed task across deadlines')
        pending = ('pending', 'otherPending')
        check(call['role'] not in pending or other['role'] in pending, 'pending task resumed')
        if other['role'] in pending:
            check(call['atStop'] in ('returned', 'completed', 'failed'), 'missing native return')
        if call['atStop'] in ('completed', 'failed', 'threw'):
            check(other['atStop'] == call['atStop'], 'contradictory task outcome')
        # Compare exits of the very same operations, skipping later fits and
        # any work that had already finished by the second deadline.
        exits = {e['kind']: e for e in other['events']}
        for event in call['events']:
            kind = event['kind']
            if kind in OPERATIONS and call[kind] != other.get(kind):
                continue
            if kind == 'returned' and other['role'] in pending:
                continue
            check(kind in exits and {**event, 'nanos': 0} == {**exits[kind], 'nanos': 0}
                  and second['sampleNanos'] <= first['sampleNanos'] + event['nanos']
                  <= second['sampleNanos'] + exits[kind]['nanos'],
                  'changed exit across deadlines')


def reconcile_fit_exits(first, retry):
    """A fit observed at expiry can finish before the next deadline, even on a successful retry."""
    watched = {call['fit']: call for call in first['calls'] if 'fit' in call}
    for row in retry['arrivalTrace']['generation']['snapshots']:
        best = row.get('fits', {}).get('longest')
        if not best or best['number'] not in watched:
            continue
        owner = watched[best['number']]
        event = next((e for e in owner['events'] if e['kind'] == 'fit'), None)
        check(owner['id'] == best['task'] and event is not None
              and event['cavities'] == best['cavities'] and event.get('sinks') == best.get('sinks'),
              'completed fit disagrees with deadline follow-up')


def task_release(reader, required=False):
    if not required and 'taskRelease' not in reader:
        return None
    check(reader['actualServerStopped'] is True, 'release without server stop')
    intervals = [reader] + ([reader['recontact']] if 'recontact' in reader else [])
    deadlines = [i for i in intervals if i['preparation'][-1]['ticksLeft'] == 0]
    releases = reader.get('taskRelease', [])
    check(isinstance(releases, list) and len(releases) == len(deadlines), 'missing or extra deadline release')
    result = []
    for interval, release in zip(deadlines, releases):
        trace = interval['arrivalTrace']
        sample = trace['generation']['snapshots'][-1]
        last = interval['preparation'][-1]
        elapsed = release['elapsedNanos']
        opened, sampled = release['openedNanos'], release['sampleNanos']
        check(natural(opened) and natural(sampled) and opened <= sampled
              and natural(elapsed) and natural(release['serverTick'])
              and release['serverTick'] == trace['closedAt'] == last['serverTick'] == sample['serverTick'],
              'different release deadline')
        calls, omitted = follow_tasks(trace, sample, release['calls'], elapsed)
        preview = follow_preview(interval, last, release['lastPreview'], elapsed, sampled - opened)
        result.append(dict(serverTick=release['serverTick'], openedNanos=opened, sampleNanos=sampled,
                           elapsedNanos=elapsed, calls=calls, omitted=omitted, lastPreview=preview))
    if result and len(intervals) == 2 and deadlines[0] is reader:
        reconcile_fit_exits(result[0], intervals[1])
    if len(result) == 2:
        compare_contacts(*result)
    return result
