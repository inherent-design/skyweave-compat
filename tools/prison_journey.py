# SPDX-License-Identifier: Apache-2.0
"""Cross-check the two pinned seed-42 upper chamber reports and their cold marker."""

import argparse
import json
from pathlib import Path

from prison_generation import describe_generation


def require(condition, message):
    if not condition:
        raise ValueError(message)


def command_root(report):
    """Current generated links are canonical; dated 0.56 fixtures retain their alias."""
    cohort = report.get('skyweave_compat'), report.get('skyweave_prison')
    roots = {('0.59.1-worldgen-intake.21', '0.2.2-prison-dev.27'): 'skyweave prison',
             ('0.59.1-worldgen-intake.13', '0.2.2-prison-dev.26'): 'skyweave prison',
             ('0.59.1-worldgen-intake.12', '0.2.2-prison-dev.26'): 'skyweave prison',
             ('0.59.1-worldgen-intake.11', '0.2.2-prison-dev.25'): 'skyweave prison',
             ('0.59.1-worldgen-intake.10', '0.2.2-prison-dev.24'): 'skyweave prison',
             ('0.59.1-worldgen-intake.9-prison-dev.31', '0.2.2-prison-dev.24'): 'skyweave prison',
             ('0.59.0-prison-dev.30', '0.2.2-prison-dev.23'): 'skyweave prison',
             ('0.56.0', '0.2.0'): 'prison',
             ('0.59.0-prison-dev.1', '0.2.2-prison-dev.1'): 'skyweave prison',
             ('0.59.0-prison-dev.2', '0.2.2-prison-dev.2'): 'skyweave prison',
             ('0.59.0-prison-dev.3', '0.2.2-prison-dev.3'): 'skyweave prison',
             ('0.59.0-prison-dev.4', '0.2.2-prison-dev.4'): 'skyweave prison',
             ('0.59.0-prison-dev.5', '0.2.2-prison-dev.5'): 'skyweave prison',
             ('0.59.0-prison-dev.6', '0.2.2-prison-dev.6'): 'skyweave prison',
             ('0.59.0-prison-dev.7', '0.2.2-prison-dev.7'): 'skyweave prison',
             ('0.59.0-prison-dev.8', '0.2.2-prison-dev.8'): 'skyweave prison',
             ('0.59.0-prison-dev.10', '0.2.2-prison-dev.10'): 'skyweave prison',
             ('0.59.0-prison-dev.9', '0.2.2-prison-dev.9'): 'skyweave prison'}
    require(cohort in roots, 'unexpected journey versions')
    return roots[cohort]


def guide_root(report):
    root = command_root(report)
    return root + ' guide' if report['skyweave_prison'] in ('0.2.2-prison-dev.23', '0.2.2-prison-dev.24', '0.2.2-prison-dev.25', '0.2.2-prison-dev.26', '0.2.2-prison-dev.27') else root


def xyz(position):
    x, y, z = map(int, position.split(', '))
    require(-(1 << 25) <= x < 1 << 25 and -(1 << 25) <= z < 1 << 25 and -2048 <= y < 2048,
            'position outside BlockPos')
    return x, y, z


def packed(position):
    x, y, z = xyz(position)
    return (x << 38) | ((z & 0x3ffffff) << 12) | (y & 0xfff)


def milestones(report, names, counts):
    rows = report['milestones']
    require([r['name'] for r in rows] == names.split(), 'missing or reordered boundary')
    require([r['players'] for r in rows] == counts, 'unexpected player during setup')
    for field in ('elapsedMs', 'tick', 'serverTick'):
        values = [r[field] for r in rows]
        require(values == sorted(values) and values[0] >= 0, f'inconsistent {field}')
    return rows


HOLDER_FUTURES = ('fullFuture', 'blockFuture', 'entityFuture')
INNER_BITS = (6, 7, 8, 11, 12, 13, 16, 17, 18)


def check_promotions(setup, sample):
    keys = set(HOLDER_FUTURES).intersection(sample)
    if 'entityRadius' not in setup:
        require(not keys and 'fullMask' not in sample, 'orphaned promotion observations')
        return
    require(setup['entityRadius'] == setup['radius'] == 2, 'wrong entity radius')
    full = sample['fullMask']
    require(type(full) is int and 0 <= full < 1 << 25, 'invalid full mask')
    inner = sum(1 << bit for bit, index in enumerate(INNER_BITS) if full & (1 << index))
    require(inner == sample['visibleMask'], 'inner and outer masks disagree')
    if sample['center'] == 'absent':
        require(not keys, 'future without visible holder')
    else:
        require(keys == set(HOLDER_FUTURES) and all(sample[k] in
                ('pending', 'failed', 'cancelled', 'available', 'unavailable') for k in keys),
                'incomplete holder futures')


def promotions(setup):
    """First observations and final holes. An unloaded sentinel can later be replaced."""
    first, changes = {}, []
    previous = None
    for sample in setup['samples']:
        tick = sample['serverTick']
        state = tuple(sample.get(k) for k in HOLDER_FUTURES)
        if state != previous:
            changes.append(dict(serverTick=tick, elapsedMs=sample['elapsedMs'], **dict(zip(HOLDER_FUTURES, state))))
            previous = state
        reached = dict(request=sample['future'] == 'succeeded', inner=sample['visibleMask'] == 511,
                       outer=sample['fullMask'] == (1 << 25) - 1, entitiesLoaded=sample['entitiesLoaded'],
                       entityTicking=sample['entityTicking'])
        reached.update({key: sample.get(key) == 'available' for key in HOLDER_FUTURES})
        for key, hit in reached.items():
            if hit:
                first.setdefault(key, tick)
    final = setup['samples'][-1]
    missing = [(setup['chunkX'] + i % 5 - 2, setup['chunkZ'] + i // 5 - 2)
               for i in range(25) if not final['fullMask'] & (1 << i)]
    return dict(firstObserved=first, futureChanges=changes, missingFullAtLastPoll=missing,
                finalEntityTicking=final['entityTicking'])


def setup_timeline(setup):
    """Audit the nonblocking request separately from login and travel."""
    require(setup['request'] == 'worker-full', 'missing worker request')
    samples = setup['samples']
    limit = setup.get('limitTicks', 220)
    require(type(limit) is int and limit in (220, 800), 'unknown setup budget')
    require(0 < len(samples) <= limit, 'invalid setup duration')
    phases = ('queued', 'dispatching', 'pending', 'succeeded', 'failed')
    previous, elapsed, stable, ready_tick = 0, 0, 0, None
    dispatched, returned = setup.get('dispatchedMs'), setup.get('returnedMs')
    if dispatched is not None:
        require(type(dispatched) is int and dispatched >= 0, 'invalid dispatch time')
    if returned is not None:
        require(type(returned) is int and dispatched is not None and returned >= dispatched, 'worker timing')
    for offset, sample in enumerate(samples, 1):
        require(sample['serverTick'] == setup['requestedAt'] + offset, 'poll gap')
        require(type(sample['elapsedMs']) is int and sample['elapsedMs'] >= elapsed, 'sample timing')
        elapsed = sample['elapsedMs']
        phase = sample['future']
        require(phase in phases and phases.index(phase) >= previous and
                (previous < 3 or phase == 'succeeded'), 'request went backwards')
        previous = phases.index(phase)
        if phase != 'queued':
            require(dispatched is not None and dispatched <= elapsed, 'missing dispatch')
        if phase == 'pending':
            require(returned is not None and returned <= elapsed, 'missing native future')
        if phase == 'failed':
            require(offset == len(samples), 'continued after native failure')
        center = sample['center']
        require(isinstance(center, str) and center, 'missing center observation')
        if center != 'absent':
            require(type(sample['ticketLevel']) is int and sample['fullStatus'], 'incomplete holder')
        mask = sample['visibleMask']
        require(type(mask) is int and 0 <= mask < 512 and mask.bit_count() == sample['visible'], 'visible ring mismatch')
        require(center != 'absent' or not mask & 16, 'visible center without holder')
        check_promotions(setup, sample)
        require(sample['players'] == 0, 'player joined before readiness')
        require(type(sample['entitiesLoaded']) is bool and type(sample['entityTicking']) is bool, 'entity flags')
        ready = (phase == 'succeeded' and sample['visible'] == 9
                 and sample['entitiesLoaded'] and sample['entityTicking'])
        stable = stable + 1 if ready else 0
        if stable == 2:
            require(offset == len(samples), 'delayed stable pair')
            ready_tick = sample['serverTick']
    return ready_tick


def describe_stage(writer, *, require_generation=False, require_readiness=False):
    """Read a partial writer without treating it as a qualified pair."""
    setup = writer['setup']
    require(writer['mode'] == 'write', 'expected writer')
    ready = setup_timeline(setup)
    changes = []
    last = None
    for sample in setup['samples']:
        state = (sample['future'], sample['center'], sample.get('ticketLevel'), sample.get('fullStatus'),
                 sample['visibleMask'], sample['entitiesLoaded'], sample['entityTicking'])
        if state != last:
            changes.append(dict(tick=sample['serverTick'], ms=sample['elapsedMs'], future=state[0], center=state[1],
                                ticket=state[2], fullStatus=state[3], visibleMask=state[4], entitiesLoaded=state[5],
                                entityTicking=state[6]))
            last = state
    final = setup['samples'][-1]
    missing = [(setup['chunkX'] + bit % 3 - 1, setup['chunkZ'] + bit // 3 - 1)
               for bit in range(9) if not final['visibleMask'] & (1 << bit)]
    result = dict(samples=len(setup['samples']), readyAt=ready, released=setup['released'],
                  lastTick=final['serverTick'], elapsedMs=final['elapsedMs'], missingAtLastPoll=missing,
                  releasedAt=setup.get('releasedAt'), abandoned=setup.get('abandoned'),
                  dispatchedMs=setup.get('dispatchedMs'), returnedMs=setup.get('returnedMs'),
                  lastBoundary=writer['milestones'][-1]['name'], error=writer.get('error'), changes=changes)
    require(not require_generation or 'generation' in setup, 'missing generation trace')
    if 'generation' in setup:
        result['generation'] = describe_generation(setup, ready)
    require(not require_readiness or 'entityRadius' in setup, 'missing readiness trace')
    if 'entityRadius' in setup:
        result['promotions'] = promotions(setup)
    return result


def staging(writer, reader, require_generation):
    rows = milestones(writer, 'request-setup ticket-held setup-ready login-visitor login-discoverer '
                      'position-visitor position-discoverer both-positioned ticket-released',
                      [0, 0, 0, 0, 1, 2, 2, 2, 2])
    setup = writer['setup']
    visit, high = writer['visitPosition'], writer['overflightPosition']
    x, y, z = xyz(visit)
    require(setup['visit'] == visit and setup['overflight'] == high and xyz(high) == (x, y + 80, z)
            and (setup['chunkX'], setup['chunkZ'], setup['radius']) == (x // 16, z // 16, 2),
            'wrong setup region')
    start, end = setup['requestedAt'], setup['releasedAt']
    require(setup['released'] is True and 2 <= end - start <= setup.get('limitTicks', 220) and
            [r['serverTick'] for r in rows] == [start] * 2 + [end] * 7, 'setup ticket lifetime')
    require(setup['abandoned'] is False and setup_timeline(setup) == end, 'missing stable FULL pair')
    require(not require_generation or 'generation' in setup, 'missing generation trace')
    if 'generation' in setup:
        trace = describe_generation(setup, end)
        if require_generation:
            require('firstFailure' not in trace['timeline'][-1], 'observed generation failure')
            require(not trace['withoutCompletion'], f"incomplete generation evidence {trace['withoutCompletion']}")
    require(all(r['visitor'] == visit for r in rows[-3:]) and
            all(r['discoverer'] == high for r in rows[-2:]), 'wrong writer placement')
    require(writer['trace'][:2] == [f"{rows[0]['tick']} STAGE", f"{rows[-1]['tick']} VISIT"]
            and rows[-1]['tick'] - rows[0]['tick'] == end - start, 'setup outside STAGE')
    cold = milestones(reader, 'login-visitor login-discoverer lift-at-landing landing-clear '
                      'occupy-landing landing-occupied', [0, 1, 2, 2, 2, 2])
    landing = writer['firstLanding']
    lx, _, lz = xyz(landing)
    require('setup' not in reader and cold[2]['visitor'] == cold[5]['visitor'] == landing
            and xyz(cold[3]['visitor']) == xyz(cold[4]['visitor']) == (lx, y, lz),
            'cold reader moved away from saved landing column')


def actors(report, phase):
    pair = [r for r in report['observations'] if r['why'] == 'phase' and r['phase'] == phase]
    require([r['actor'] for r in pair] == ['PrisonVisit', 'PrisonDiscover'], f'missing {phase} actors')
    return pair


def verify_progress(writer, reader):
    start = actors(writer, 'VISIT')
    require(all(r['serverTick'] == writer['setup']['releasedAt'] and r['visited'] is False
                and r['discovered'] is False and r['operator'] is False for r in start), 'credit during setup')
    visitor, other = actors(writer, 'REFUSAL')
    require(visitor['refusedEntries'] == 2 and visitor['entryEvents'] == 1
            and visitor['block'] == writer['visitPosition'] and visitor['visited'] is True
            and visitor['discovered'] is False and visitor['travel']['pending'] is False
            and other['visited'] is False and other['block'] == writer['exit'], 'unsafe occupied entry')
    for report, phase in ((writer, 'SETTLE'), (reader, 'REOPEN')):
        visitor, other = actors(report, phase)
        require(visitor['visited'] is True and visitor['discovered'] is True and other['visited'] is False
                and other['discovered'] is True and visitor['block'] == writer['firstLanding']
                and other['block'] == writer['waiting'], f'personal state at {phase}')


def returns(report, phases, actor, landing):
    observations = report['observations']
    events = [row for row in observations if row['why'] in ('teleport-event', 'landing')]
    require([row['why'] for row in events] == ['teleport-event'] * len(phases) + ['landing']
            and [row['phase'] for row in events] == phases + phases[-1:], 'missing or extra return')
    approved = None
    for row in events:
        require(row['actor'] == actor and row['operator'] is False and row['visited'] is True
                and row['discovered'] is True, 'unearned or privileged return')
        travel = row['travel']
        search = travel['search']
        require(1 <= search['chunks'] <= 4 and 1 <= search['examined'] <= 1024
                and 1 <= search['maxBatchSize'] <= 16 and 0 <= search['previews'] <= 24, 'landing budget')
        selected = search['selected']
        target = selected['x'], search['feetY'], selected['z']
        if row['why'] == 'teleport-event':
            x, y, z = target
            require(row['alreadyCancelled'] is False and row['dimension'] == 'skyweave_prison:labyrinth'
                    and row['block'] == travel['contact'] == report['exit'] and travel['pending'] is True
                    and travel['outcome'] == 'event' and travel['readiness'] == 'ready' and travel['ticksLeft'] >= 0
                    and tuple(map(float, row['target'].split())) == (x + .5, y, z + .5), 'unauthorized target')
            approved = target
        else:
            require(row['dimension'] == 'minecraft:overworld' and row['block'] == landing
                    and target == approved == xyz(landing) and travel['pending'] is False
                    and travel['outcome'] == 'arrived', 'arrival differs from authorization')


def upper_chamber(report, *, version=7):
    require(report['pinned'] is True and type(report['constructionVersion']) is int
            and report['constructionVersion'] == version and report['returnHeight'] == 97
            and report['exit'] == '213, 97, 726' and report['approach'] == '215, 97, 726'
            and report['waiting'] == '211, 97, 726' and report['entry'] == command_root(report) + ' enter court 213 97 726'
            and report['visitPosition'] == '1709, 918, 5813', 'wrong upper chamber')


def identity(writer, reader, marker, chamber=upper_chamber):
    for report, mode in ((writer, 'write'), (reader, 'read')):
        require(report['mode'] == mode and report['passed'] is True and report['actualServerStopped'] is True
                and report['remainingPlayers'] == 0 and 'error' not in report, f'incomplete {mode}')
        command_root(report)
        chamber(report)
        for field in ('world', 'session', 'profile', 'first', 'second', 'entry'):
            require(report[field] == marker[field] and marker[field], f'inconsistent {field}')
    require(writer['main'] == reader['main'] and writer['regions'] == reader['regions']
            and 1 <= writer['regions'] <= 49, 'different island selection')
    require(writer['pid'] == marker['pid'] != reader['pid'] and marker['first'] != marker['second']
            and writer['overflightPosition'] == reader['overflightPosition'], 'actor or process mismatch')


def entry_race(writer, origin):
    x, y, z = xyz(writer['exit'])
    race = [row for row in writer['observations'] if row['why'] in
            ('entry-event', 'before-occupying', 'now-occupying')]
    require([r['why'] for r in race] == ['entry-event', 'before-occupying', 'now-occupying']
            and [r['actor'] for r in race] == ['PrisonVisit', 'PrisonDiscover', 'PrisonDiscover']
            and all(r['phase'] == 'ENTRY_RACE' and r['entryEvents'] == r['refusedEntries'] == 1
                    and r['serverTick'] == race[0]['serverTick'] for r in race)
            and race[0]['block'] == origin and race[1]['block'] == f'{x + 1}, {y}, {z}'
            and race[2]['block'] == writer['approach'], 'missing entry race')


def validate(writer, reader, marker, *, require_generation=False):
    compare_journey(writer, reader, marker, upper_chamber, ['SETTLE'], require_generation)


def compare_journey(writer, reader, marker, chamber, reader_phases, require_generation):
    identity(writer, reader, marker, chamber)
    for field, source in (('exit', 'exit'), ('waiting', 'waiting'), ('landing', 'firstLanding')):
        require(marker[field] == packed(writer[source]), f'stale {field}')
    require(xyz(writer['firstLanding'])[::2] != xyz(reader['secondLanding'])[::2], 'occupied column reused')
    staging(writer, reader, require_generation)
    verify_progress(writer, reader)
    x, _, z = xyz(writer['exit'])
    require(writer['listing'] == f'{guide_root(writer)} courts {x // 256} {z // 256} housing'
            and writer['suggestion'] == '/' + marker['entry']
            and writer['courtFeedback'].count(writer['suggestion']) == 1, 'wrong command link')
    require({'court-entry-requires-operator', 'wrong-floor-and-adjacent-position-refused-without-progress',
             'entry-suggested-without-execution', 'held-unvisited-refused-once',
             'no-setup-progress-or-owner-change', 'staged-positions-without-credit',
             'occupied-entry-refused-before-event', 'new-occupant-rechecked-after-entry-event',
             'no-retry-while-held', 'one-return-after-fresh-contact'} <= set(writer['checks'])
            and {'independent-cold-records-before-login', 'occupied-landing-excluded',
                 'both-orders-returned'} <= set(reader['checks']), 'missing journey checks')
    entry_race(writer, writer["visitPosition"])
    returns(writer, ['VETO', 'CORRECTION', 'ARRIVAL'], 'PrisonVisit', writer['firstLanding'])
    returns(reader, reader_phases, 'PrisonDiscover', reader['secondLanding'])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--require-generation', action='store_true', help='require writer generation snapshots')
    parser.add_argument('--stage-only', action='store_true', help='describe one writer and exit 1 without qualification')
    parser.add_argument('--require-readiness', action='store_true', help='require holder observations in stage-only mode')
    parser.add_argument('writer', type=Path)
    parser.add_argument('reader', type=Path, nargs='?')
    parser.add_argument('marker', type=Path, nargs='?')
    args = parser.parse_args()
    try:
        if args.stage_only:
            require(args.reader is None and args.marker is None, 'stage-only takes one writer')
            stage = describe_stage(json.loads(args.writer.read_text()), require_generation=args.require_generation,
                                   require_readiness=args.require_readiness)
            print(json.dumps(stage, indent=2))
            parser.exit(1, 'Setup diagnostics only. Journey evidence incomplete.\n')
        require(not args.require_readiness, 'use --stage-only for holder diagnostics or the landing race checker')
        require(args.reader is not None and args.marker is not None, 'expected writer, reader and marker')
        validate(*(json.loads(path.read_text()) for path in (args.writer, args.reader, args.marker)),
                 require_generation=args.require_generation)
    except (ValueError, KeyError, IndexError, TypeError, AttributeError, OSError) as error:
        parser.error(f'journey evidence rejected ({error})')
    print('Pinned upper chamber reports agree. Check process exits and logs separately.')


if __name__ == '__main__':
    main()
