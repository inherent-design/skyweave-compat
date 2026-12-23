# SPDX-License-Identifier: Apache-2.0
"""Verify personal exit status, ordinary cancellation and one cold return from native spawn."""
import argparse
import json
from pathlib import Path

from prison_generation import CAVITY_OCTAVES, CAVITY_ORDER, CAVITY_SUPPORT, arrival_dependencies
from prison_task_release import preview_work, task_release
from prison_journey import HOLDER_FUTURES, actors, command_root, milestones, packed, require, xyz
from prison_landing_race import PROFILE, column, priority_choice, search_path


SCENARIO = 'prison-spawn-status'
EXIT, APPROACH, WAITING = '-140, 73, -171', '-138, 73, -171', '-142, 73, -171'
PRISON, WORLD = 'skyweave_prison:labyrinth', 'minecraft:overworld'
FIRST, SECOND = 'PrisonVisit', 'PrisonDiscover'
MAIN = dict(key=dict(cellX=-1, cellZ=-1, seed=-8873030937532691034), x=-1115, y=375, z=-1361,
            minX=-2344, minY=-34, minZ=-2587, maxX=114, maxY=784, maxZ=-135)
WRITE = 'SPAWN_VISIT SPAWN_ENTRY BESIDE CANCEL_PENDING CANCEL_HELD CANCEL_RELEASE'
READ = 'BESIDE SPAWN_RETURN SPAWN_LANDED'
COMMON = {'signed-native-spawn-control', 'native-spawn-without-staging', 'personal-status-before-contact',
          'private-status-packets-and-clean-retirement', 'both-native-mock-channels', 'pack-landing-policy',
          'original-seed-42-socket', 'seed-42-furnished-islands', 'paired-construction-seven'}


def rows(report, why):
    return [r for r in report['observations'] if r['why'] == why]


def wall_profile(writer, proofs):
    if proofs is None:
        return PROFILE
    from prison_doors import compare
    require(len(proofs) == 2 and all(p['seed'] == 42 and p['constructionVersion'] == 8
            and p['construction7Profile'] == PROFILE and p['profile'] == writer['profile'] != PROFILE
            and p['returnSurvey']['73']['exit'] == EXIT for p in proofs), 'wrong wall tank spawn pair')
    compare(*proofs, require_hints=True)
    return writer['profile']


def controls(report):
    if report['constructionVersion'] == 8:
        return (COMMON - {'paired-construction-seven'}) | {'wall-tank-construction-eight'}
    return COMMON


def preparation_ticks(report, contact):
    """The original spawn fixture predates the longer unloaded-center budget."""
    command_root(report)
    if report['skyweave_compat'] in ('0.56.0', '0.59.0-prison-dev.1'):
        return 100
    require(type(contact.get('mainCenterLoaded')) is bool, 'missing center observation')
    expected = 100 if contact['mainCenterLoaded'] else 600
    require(report.get('preparationTicks') == expected, 'wrong contact budget')
    return expected


def timeline(report, marker, reading, *, profile=PROFILE):
    require(report['passed'] is report['actualServerStopped'] is True and report['remainingPlayers'] == 0
            and 'error' not in report and report['mode'] == ('read' if reading else 'write')
            and not {'setup', 'overflightPosition', 'visitPosition'} & report.keys(), 'incomplete or staged run')
    require(report['profile'] == profile and report['scenario'] == SCENARIO and report['acceptedMain'] == MAIN
            and report['returnHeight'] == 73 and report['constructionVersion'] == (7 if profile == PROFILE else 8)
            and report['pinned'] is True
            and report['regions'] == 2 and report['entry'] == command_root(report) + ' enter court -140 73 -171'
            , 'wrong socket')
    for key, pos in [('exit', EXIT), ('approach', APPROACH), ('waiting', WAITING)]:
        require(report[key] == pos and marker[key] == packed(pos), 'wrong chamber position')
    for key in ('profile', 'scenario', 'acceptedMain', 'world', 'session', 'entry', 'first', 'second'):
        require(marker[key] and report[key] == marker[key], 'identity mismatch for ' + key)
    require(marker['first'] != marker['second'] and 'landing' not in marker
            and type(report['pid']) is int and report['pid'] > 0
            and (marker['pid'] != report['pid']) == reading, 'wrong player or process')
    login = milestones(report, 'login-visitor login-discoverer', [0, 1])
    phases = (READ if reading else WRITE).split()
    trace = report['trace']
    require([s.split()[1] for s in trace] == phases and report['phase'] == phases[-1], 'wrong phases')
    ticks = [int(s.split()[0]) for s in trace] + [report['tick']]
    crossing = max(220, preparation_ticks(report, actors(report, 'SPAWN_RETURN')[0]) + 20) if reading else 220
    require(ticks[0] == 1 and ticks[-1] <= 1600
            and all(0 < b-a <= (crossing if phase == 'SPAWN_RETURN' else 220)
                    for phase, a, b in zip(phases, ticks, ticks[1:])),
            'phase bounds')
    for phase, tick in zip(phases, ticks):
        pair = actors(report, phase)
        require(all(row['tick'] == tick and row['serverTick'] == login[0]['serverTick'] + tick - 1
                    for row in pair), 'phase timing mismatch')
    require(controls(report) <= set(report['checks']), 'missing personal controls')
    for row in report['observations']:
        require(row['phase'] in phases and row['alive'] is True and row['spectator'] is False
                and row['removed'] is False and row['actor'] in (FIRST, SECOND), 'invalid actor')
        if row['actor'] == SECOND:
            require(row['discovered'] is row['operator'] is False and row['dimension'] == WORLD
                    and row['travel']['pending'] is False, 'peer gained discovery or crossing')
    complete = rows(report, 'status-complete')
    require([row['actor'] for row in complete] == [FIRST, SECOND]
            and all(row['visited'] is True and row['travel']['activeTrips'] == 0 and row['operator'] is False
                    for row in complete) and complete[0]['discovered'] is True, 'incomplete final authority')
    outside = 'idle' if command_root(report) == 'skyweave prison' else 'away'
    replies = ['eligible'] if reading else [outside, 'visited', 'preparing', 'held', 'eligible']
    questions = rows(report, 'ask-status')
    require(report['peerReplies'] == [] and report['statusReplies'] == replies
            and [r['expectedReply'] for r in questions] == replies, 'private reply mismatch')
    for actor, expected in zip(complete, [replies, []]):
        keys = [k.removeprefix('skyweave_prison.status.') for k in actor['messages'].strip('[]').split(', ')
                if k.startswith('skyweave_prison.status.')]
        require(keys == expected, 'personal packet history mismatch')
    for row in questions:
        require(row['actor'] == FIRST and row['operator'] is False and row['visited'] is True,
                'query actor changed')
        if row['expectedReply'] != outside:
            require(row['dimension'] == PRISON and row['loadedExit'] is True
                    and row['block'] == (EXIT if row['expectedReply'] in ('held', 'preparing') else APPROACH)
                    and row['discovered'] == (row['expectedReply'] != 'visited'), 'wrong local facts')
    return dict(zip(phases, ticks))


def priority_trace(report):
    """Separate metadata-only ticks from work authorized by a live ticket."""
    phase = 'SPAWN_RETURN' if report['mode'] == 'read' else 'CANCEL_PENDING'
    start = actors(report, phase)[0]
    hints = []
    ticket = None
    evidence = rows(report, 'priority')
    window = preparation_ticks(report, start) + 1
    require(start.get('mainCenterLoaded') is False and 1 <= len(evidence) <= 4, 'missing cold priority trace')
    for age, row in enumerate(evidence, 1):
        state = row['travel']
        search = state['search']
        require(ticket is None and row['phase'] == phase and row['actor'] == FIRST
                and row['tick'] == start['tick']+age and row['serverTick'] == start['serverTick']+age
                and row['visited'] is row['discovered'] is True and row['operator'] is False
                and row['block'] == state['contact'] == EXIT and row['dimension'] == PRISON
                and state['pending'] is True and state['activeTrips'] == 1 and state['ticksLeft'] == window-age
                and state['policy'] == {'additionalChunks': 3, 'reach': 64}, 'priority outside contact budget')
        require(search['batches'] == search['previews'] == len(search['priority']) == age
                and search['priority'][:-1] == hints and search['originalSize'] == 33
                and search['original'] == search['total'] == {}
                and search['examined'] == search['maxBatchSize'] == search['feetY'] == 0
                and search.get('selected') is None, 'premature inspection or changed prediction')
        hints = search['priority']
        ticket = priority_choice(MAIN, hints)
        if ticket is None:
            require(state['readiness'] == 'previewing' and state['destination'] == ''
                    and search['chunks'] == 0 and search['centers'] == [], 'premature ticket')
        else:
            x, z = ticket
            require(state['readiness'] in ('loading', 'awaiting-visible-chunk', 'awaiting-entities', 'ready')
                    and xyz(state['destination']) == (x, MAIN['y'], z)
                    and search['chunks'] == 1 and search['centers'] == [dict(x=x, z=z)], 'wrong first ticket')
    require(ticket is not None, 'missing first ticket')
    final = rows(report, 'teleport-event')[0] if phase == 'SPAWN_RETURN' else actors(report, 'CANCEL_HELD')[0]
    state = final['travel']
    require(state['search']['priority'] == hints and state['search']['centers'][0] == dict(x=ticket[0], z=ticket[1]),
            'changed priority at retirement')
    if phase == 'CANCEL_PENDING':
        require(state['outcome'] == 'cancelled' and state['pending'] is False and state['activeTrips'] == 0
                and rows(report, 'ask-status')[3]['travel']['search'] == state['search'],
                'search changed after cancellation')


def request_sample(state):
    """Read the dispatch clock without treating a native future as live approval."""
    sample, = state['requests']
    phase = sample['phase']
    fields = [sample[k] for k in ('started', 'returned', 'settled')]
    n = ['queued', 'dispatching', 'native', 'full'].index(phase)
    require(all(type(v) is int and v >= 0 for v in fields[:n]) and sorted(fields[:n]) == fields[:n]
            and fields[n:] == [-1]*(3-n), 'invalid chunk dispatch timing')
    require(state['readiness'] == 'loading' or phase == 'full', 'readiness before native completion')


def preparation_trace(report, start, finish, evidence, *, timeout=False):
    """Check every pending tick, including quiet waits between provider calls."""
    samples = report['preparation']
    reading = report['mode'] == 'read'
    expected = finish['serverTick'] - start['serverTick'] - int(reading)
    window = preparation_ticks(report, start) + 1
    require(len(samples) == expected and 1 <= expected <= window, 'incomplete preparation timeline')
    boundaries = {row['serverTick']: row['travel']['search'] for row in evidence}
    last = None
    elapsed = chunks = examined = completed = 0
    cursor = None
    dispatch = on_miss(report)
    returned = False
    for age, row in enumerate(samples, 1):
        require(row['serverTick'] == start['serverTick']+age and row['ticksLeft'] == window-age
                and type(row['elapsedMs']) is int and row['elapsedMs'] >= elapsed,
                'changed deadline or sample order')
        require(0 <= row['predictions']-completed <= 1 and row['predictions'] <= 24
                and 0 <= row['chunks']-chunks <= 1 and row['chunks'] <= 4
                and 0 <= row['examined']-examined <= 16 and row['examined'] <= 1024,
                'preparation budget exceeded')
        if returned:
            require(row['predictions'] == completed+1, 'returned prediction left idle')
        # After selection, visibility or entity readiness can postpone a
        # later preview even though its worker has already finished.
        returned = dispatch and row['chunks'] == 0 and row['previewStage'] == 'returned'
        elapsed, examined, completed = row['elapsedMs'], row['examined'], row['predictions']
        if not chunks:
            cursor = boundaries.get(row['serverTick'], cursor)
            require(cursor is not None and row['chunks'] == cursor['chunks'] and examined == 0
                    and completed == len(cursor['predictions'])
                    and (row['previewStage'] == 'idle') == (cursor.get('pending') is None),
                    'preparation disagrees with cold prediction')
        require(row['previewStage'] in ('idle', 'queued', 'running', 'returned'), 'failed or unknown prediction')
        if row['chunks'] == 0:
            require(row['readiness'] == 'previewing' and row['requests'] == [], 'request before decision')
            continue
        require(row['readiness'] in ('loading', 'awaiting-visible-chunk', 'awaiting-entities', 'ready'),
                'missing terrain readiness')
        request_sample(row)
        current, = row['requests']
        if chunks == row['chunks']:
            require(all(last[k] == -1 or last[k] == current[k] for k in ('started', 'returned', 'settled')),
                    'native request changed within one area')
        last, chunks = current, row['chunks']
    search = finish['travel']['search']
    require(chunks == search['chunks'] and completed == len(search['predictions'])
            and 0 <= search['examined']-examined <= (16 if reading else 0), 'changed final area or budget')
    if timeout:
        require(reading and expected == window and finish['why'] == 'return-failed' and search['examined'] == examined
                and not search.get('selected') and search['total'].get('READY', 0) == 0,
                'timeout contains an approved or unobserved landing')
    elif reading:
        full, = finish['travel']['requests']
        require(last and all(last[k] == -1 or last[k] == full[k] for k in ('started', 'returned', 'settled')),
                'approval belongs to a different request')


def has_window(report):
    return any('ticketRadius' in r or 'arrival' in r for r in report.get('preparation', []))


def arrival_window(row, center, ready):
    """The requested radius belongs to Prison. Other tickets can affect the holder."""
    radius = row['ticketRadius']
    require(type(radius) is int and radius == int(center is not None), 'wrong retained radius')
    if center is None:
        require('arrival' not in row, 'holder window before a ticket')
        return
    window = row['arrival']
    require(type(window['chunkX']) is type(window['chunkZ']) is int
            and (window['chunkX'], window['chunkZ']) == (center['x']//16, center['z']//16),
            'observed the wrong arrival chunk')
    cells = window['cells']
    require(isinstance(cells, str) and len(cells) == 25 and set(cells) <= set('-?esrbnf')
            and all(type(window[k]) is int and 0 <= window[k] < 1 << 25 for k in ('visibleMask', 'entityMask')),
            'invalid arrival window')
    require(isinstance(window['center'], str) and window['center'], 'missing center status')
    if window['center'] == 'absent':
        require(not ready and not set((*HOLDER_FUTURES, 'ticketLevel', 'fullStatus')).intersection(window),
                'missing holder at approval or orphaned promotions')
    else:
        require(type(window['ticketLevel']) is int and window['ticketLevel'] >= 0
                and window['fullStatus'] in ('INACCESSIBLE', 'FULL', 'BLOCK_TICKING', 'ENTITY_TICKING')
                and all(window.get(k) in ('pending', 'failed', 'cancelled', 'available', 'unavailable')
                        for k in HOLDER_FUTURES), 'incomplete arrival holder')
    if ready:
        require(window['visibleMask'] & window['entityMask'] & (1 << 12),
                'approval without visible terrain and saved entities')


def window_trace(report):
    reading = report['mode'] == 'read'
    finish = rows(report, 'teleport-event')[0] if reading else actors(report, 'CANCEL_HELD')[0]
    state = finish['travel']
    centers = state['search']['centers']
    require(type(state.get('ticketRadius')) is int and state['ticketRadius'] == int(reading),
            'wrong radius at retirement or approval')
    for r in rows(report, 'prediction'):
        travel = r['travel']
        require(type(travel['ticketRadius']) is int and travel['ticketRadius'] == travel['search']['chunks'],
                'wrong radius during first decision')
    for row in report['preparation']:
        i = row['chunks']
        arrival_window(row, centers[i-1] if i else None, row['readiness'] == 'ready')
    if reading:
        arrival_window(finish, centers[-1], True)
        released = rows(report, 'landing')[0]['travel']['ticketRadius']
        require(type(released) is int and released == 0, 'ticket after arrival')


def dependency_trace(report, *, timeout=False, prior=None):
    """Match the observer's bounded main-centered grid to independently sampled ticket changes."""
    reading = report['mode'] == 'read'
    phase = 'RETRY_RETURN' if prior else 'SPAWN_RETURN' if reading else 'CANCEL_PENDING'
    start = actors(report, phase)[0]['serverTick']
    trace = report['arrivalTrace']
    window = preparation_ticks(report, actors(report, phase)[0]) + 1
    require('arrival-trace-only' in report['checks'] and report['acceptedMain'] == MAIN
            and (trace['chunkX'], trace['chunkZ']) == (MAIN['x']//16, MAIN['z']//16),
            'unmatched arrival observer')
    if reading:
        end, = rows(report, 'return-failed' if timeout else 'teleport-event')
    else:
        end = actors(report, 'CANCEL_HELD')[0]
    centers = end['travel']['search']['centers']
    samples = report['preparation']
    require(1 <= len(samples) <= window and len(centers) <= 4
            and end['serverTick'] == start + len(samples) + int(reading)
            and (not timeout or len(samples) == window), 'arrival trace duration')
    checkpoints = {start: None}
    previous = 0
    for age, sample in enumerate(samples, 1):
        count = sample['chunks']
        require(type(count) is int and previous <= count <= min(previous+1, len(centers))
                and sample['serverTick'] == start+age and sample['ticksLeft'] == window-age,
                'arrival trace countdown or area order')
        center = centers[count-1] if count else None
        arrival_window(sample, center, sample['readiness'] == 'ready')
        if sample['ticksLeft'] % 10 == 0 or count != previous or not reading and age == 4:
            checkpoints[start+age] = (center['x']//16, center['z']//16) if center else None
        previous = count
    require(previous == len(centers), 'missing final arrival area')
    if reading and not timeout:
        checkpoints[end['serverTick']] = (centers[-1]['x']//16, centers[-1]['z']//16)
    previous = None
    if prior:
        previous = prior['generation']['snapshots'][-1]
        require(previous['serverTick'] == prior['closedAt'] == start-27
                and all(trace['generation'][k] == prior['generation'][k]
                        for k in ('referenceRadius', 'fullRadius', 'radius', 'runningLimit')),
                'changed generation window across contacts')
    result = arrival_dependencies(trace, checkpoints, require_placements=on_miss(report), previous=previous)
    if not timeout:
        require(result['firstFailure'] is None, 'native terrain task failed')
    return result


def cancel_protocol(writer, marker, *readers, required=False):
    controls = {'peer-cancel-left-owner-pending', 'private-idle-and-owner-cancel-packets'}
    if not (required or any('cancelControl' in r for r in (writer, marker, *readers))
            or controls.intersection(writer['checks']) or rows(writer, 'cancel-command')):
        return False
    require(all(r.get('cancelControl') == 'personal-v1' for r in (writer, marker, *readers))
            and controls <= set(writer['checks']), 'missing personal cancellation controls')
    require(not any(rows(r, 'cancel-command') for r in readers), 'unexpected reader cancellation')
    return True


def personal_cancellation(writer):
    """Compare server-owned fields only. A native future can finish during a command."""
    def state(travel):
        return tuple(travel[k] for k in ('contact', 'outcome', 'pending', 'activeTrips', 'ticksLeft',
                                         'destination', 'policy', 'ticketRadius', 'search'))

    def packets(row):
        return [key.removeprefix('skyweave_prison.') for key in row['messages'].strip('[]').split(', ')
                if key.startswith(('skyweave_prison.travel.', 'skyweave_prison.status.'))]

    peer, owner, repeat = rows(writer, 'cancel-command')
    start = actors(writer, 'CANCEL_PENDING')[0]
    retired, witness = actors(writer, 'CANCEL_HELD')
    pending, held = rows(writer, 'ask-status')[2:4]
    for row, actor, offset, result in [(peer, SECOND, 2, 0), (owner, FIRST, 4, 1), (repeat, FIRST, 7, 0)]:
        require(row['actor'] == actor and row['operator'] is False and row['visited'] is True
                and row['phase'] == ('CANCEL_HELD' if offset == 7 else 'CANCEL_PENDING')
                and row['tick'] == start['tick'] + offset and row['serverTick'] == start['serverTick'] + offset
                and type(row['result']) is int and row['result'] == result, 'wrong cancellation command')
        if actor == FIRST:
            require(row['discovered'] is True and row['dimension'] == PRISON and row['block'] == EXIT
                    and state(row['travel']) == state(row['ownerAfter']), 'owner left the held exit')
    live = owner['ownerBefore']
    require(peer['travel']['activeTrips'] == 1 and peer['travel']['pending'] is False
            and state(peer['ownerBefore']) == state(peer['ownerAfter']) == state(pending['travel'])
            and pending['travel']['activeTrips'] == 1 and pending['travel']['outcome'] == 'preparing'
            and live['contact'] == EXIT and live['activeTrips'] == 1 and live['pending'] is True
            and live['outcome'] == 'preparing' and live['ticksLeft'] == preparation_ticks(writer, start) - 3, 'peer changed pending crossing')
    end = owner['ownerAfter']
    require(end['contact'] == EXIT and end['outcome'] == 'cancelled' and end['pending'] is False
            and end['ticksLeft'] == end['activeTrips'] == end['ticketRadius'] == 0
            and end['requests'] == [] and end['destination'] == '' and end['policy'] == live['policy']
            and end['search'] == live['search']
            and state(end) == state(retired['travel']) == state(repeat['ownerBefore'])
            == state(repeat['ownerAfter']) == state(held['travel']), 'repeat changed retired crossing')
    final, other = rows(writer, 'status-complete')
    current = command_root(writer) == 'skyweave prison'
    idle = 'travel.idle' if current else 'travel.no_pending'
    entry = (['status.idle', 'travel.entering', 'travel.entered'] if current else
             ['status.away', 'travel.preparing', 'travel.arrived'])
    prefix = entry + ['status.visited', 'travel.preparing', 'status.preparing']
    require(packets(peer) == [] and packets(witness) == packets(other) == [idle]
            and packets(owner) == prefix and packets(repeat) == prefix + ['travel.cancelled']
            and packets(final) == prefix + ['travel.cancelled', idle, 'status.held', 'status.eligible'],
            'incorrect private cancellation packets')


def advice_protocol(*reports, required=False):
    """Do not infer new advice from a legacy timeout or mix observer revisions."""
    if not required and not any('timeoutAdvice' in doc for doc in reports):
        return False
    require(all(doc.get('timeoutAdvice') == 'private-v1' for doc in reports), 'different timeout advice observers')
    return True


def timeout_replies(report):
    """An uninterrupted hold followed by a nearby release within the preference lifetime."""
    if not advice_protocol(report):
        return 'held_timeout', 'eligible'
    failed, = rows(report, 'return-failed')
    search = failed['travel']['search']
    if search['examined']:
        return 'held_timeout', 'eligible'
    if search['chunks'] == 0:
        return 'held_preview_timeout', 'eligible'
    if search['chunks'] == 1 and search['priority']:
        prior, = search['centers']
        last = search['priority'][-1]
        if last['dry'] is True and column(last['column']) == column(prior) != column(MAIN):
            return 'held_retry', 'retry'
    return 'held_loading_timeout', 'eligible'


def timeout_controls(report, *, recontact=False, second_timeout=False):
    """Check the held player's private reply and retirement. A timeout always fails the crossing."""
    failed, = rows(report, 'return-failed')
    start = failed['serverTick']
    initial, query = rows(report, 'ask-status')
    held, _ = timeout_replies(report)
    final, peer = rows(report, 'status-complete')
    preparation_trace(report, actors(report, 'SPAWN_RETURN')[0], failed, rows(report, 'prediction'), timeout=True)
    require(report['passed'] is False and report['actualServerStopped'] is True and report['remainingPlayers'] == 0
            and query['phase'] == final['phase'] == 'SPAWN_TIMEOUT'
            and final['tick'] == failed['tick']+18 and failed['phase'] == 'SPAWN_RETURN'
            and controls(report) <= set(report['checks']) and 'one-spawn-return' not in report['checks']
            and {'original-return-deadline', 'no-held-retry-after-timeout',
                 'private-status-packets-and-clean-retirement'} <= set(report['checks'])
            and initial['expectedReply'] == 'eligible' and query['expectedReply'] == held
            and report['statusReplies'] == ['eligible', held] and report['peerReplies'] == []
            and query['serverTick'] == start+3 and final['serverTick'] == peer['serverTick'] == start+18
            and peer['actor'] == SECOND and peer['returnTimeouts'] == 0 and peer['discovered'] is False
            and peer['visited'] is True and peer['dimension'] == WORLD and peer['travel']['pending'] is False
            and not rows(report, 'teleport-event') and not rows(report, 'landing'), 'timeout reply or retirement')
    if recontact:
        phase = 'RETRY_RETURN' if second_timeout else 'RETRY_LANDED'
        require(report['coldFailure'] == 'timeout' and report['phase'] == phase
                and report['tick'] > final['tick'], 'missing separate retry')
    else:
        require(report['phase'] == final['phase'] and report['tick'] == final['tick']
                and 'recontact' not in report, 'extra steps after timeout')
    state = failed['travel']
    require(state['outcome'] == 'timeout' and state['pending'] is False and state['contact'] == EXIT
            and state['readiness'] == 'idle' and state['destination'] == '' and state['ticksLeft'] == 0
            and state['ticketRadius'] == state['activeTrips'] == 0 and state['requests'] == [],
            'timeout retained authority')
    for row in (failed, query, final):
        require(row['actor'] == FIRST and row['visited'] is row['discovered'] is True
                and row['operator'] is False and row['dimension'] == PRISON and row['block'] == EXIT
                and row['travel'] == state and row['returnTimeouts'] == row['preparing'] == 1
                and row['arrived'] == row['transfers'] == 0, 'timeout changed while held')


def on_miss(*reports, required=False):
    """Retain the older two-tick protocol only for unmarked evidence."""
    if required or any('previewDispatch' in r for r in reports):
        require(all(r.get('previewDispatch') == 'on-miss' for r in reports), 'different preview dispatch')
        return True
    return False


PROVIDER_STEPS = ('DISPATCH', 'EXTERIOR', 'OWNER', 'COLUMN', 'OCEAN', 'RIVER')


def provider_steps(*reports, required=False):
    """Check per-submission observations. A step may finish between server ticks."""
    intervals = [interval for report in reports if 'preparation' in report
                 for interval in (report, report.get('recontact')) if interval is not None]
    if not required and not any('previewSteps' in report for report in reports):
        require(not any('providerStep' in row for interval in intervals for row in interval['preparation']),
                'unmarked provider observations')
        return
    require(all(report.get('previewSteps') == 'operations-v1' for report in reports), 'different provider observers')
    for interval in intervals:
        last = {}
        for sample in interval['preparation']:
            stage = sample['previewStage']
            require(('providerStep' in sample) == (stage == 'running'), 'missing or orphaned provider step')
            if stage == 'idle':
                continue
            if stage == 'running':
                step = sample['providerStep']
                require(step in PROVIDER_STEPS, 'unknown provider step')
                current = PROVIDER_STEPS.index(step)
            else:
                require(stage in ('queued', 'returned'), 'unexpected provider state')
                current = -1 if stage == 'queued' else len(PROVIDER_STEPS)
            index = sample['predictions']
            if last.get(index) == PROVIDER_STEPS.index('EXTERIOR'):
                require(current in (last[index], len(PROVIDER_STEPS)), 'mixed exterior and completed provider')
            require(last.get(index, -1) <= current, 'provider moved backwards')
            last[index] = current


def exterior_previews(report):
    """Check the initial jobs, including answers consumed between tick samples."""
    def no_generation(work):
        require(work['sinks']['entered'] == 0 and not any(work.get('cavities', {}).values()),
                'terrain generation observed during exterior preview')

    intervals = [report] + ([report['recontact']] if 'recontact' in report else [])
    for index, interval in enumerate(intervals):
        seen = False
        opening = rows(interval, 'prediction')
        require(opening, 'missing opening submissions')
        count = opening[-1]['travel']['search']['previews']
        for row in opening:
            for answer in row['travel']['search']['predictions']:
                require(answer.get('lastStep') == 'EXTERIOR', 'missing exterior result')
                seen = True
        for sample in interval['preparation']:
            step = sample.get('providerStep')
            if sample['chunks'] == 0:
                require(step in (None, 'DISPATCH', 'EXTERIOR'), 'completed provider before first ticket')
                seen |= step == 'EXTERIOR'
            else:
                require(step != 'EXTERIOR', 'exterior provider after first ticket')
            work = sample['previewWork']
            # After live rejection the server may need completed terrain again.
            if 'previous' in work and work['previous']['submission'] <= count:
                no_generation(work['previous'])
            if work['submission'] <= count:
                no_generation(work)
        require(seen, 'no observed exterior operation')
        releases = report.get('taskRelease', [])
        if index < len(releases):
            last = releases[index]['lastPreview']
            if last['submission'] <= count:
                no_generation(last['run'])


def worker_trace(report, *, promoted=None, timeout=False, preview_timeout=False, retry=False):
    """Bind both halves of each cold preview to the same authorized contact."""
    reading = report['mode'] == 'read'
    phase = 'RETRY_RETURN' if retry else 'SPAWN_RETURN' if reading else 'CANCEL_PENDING'
    immediate = on_miss(report)
    start = actors(report, phase)[0]
    evidence = rows(report, 'prediction')
    window = preparation_ticks(report, start) + 1
    require(start.get('mainCenterLoaded') is False and 1 <= len(evidence) <= 8
            and not rows(report, 'priority'), 'missing or mixed worker evidence')
    age = 0
    hints, completed = [], []
    pending = ticket = None
    for row in evidence:
        previous, age = age, row['tick'] - start['tick']
        state = row['travel']
        search = state['search']
        require(ticket is None and row['phase'] == phase and row['actor'] == FIRST
                and previous < age <= (window if reading else 4) and row['serverTick'] == start['serverTick']+age
                and row['visited'] is row['discovered'] is True and row['operator'] is False
                and row['block'] == state['contact'] == EXIT and row['dimension'] == PRISON
                and state['pending'] is True and state['activeTrips'] == 1 and state['ticksLeft'] == window-age
                and state['policy'] == {'additionalChunks': 3, 'reach': 64}, 'worker outside contact budget')
        require(search['originalSize'] == 33
                and search['original'] == search['total'] == {}
                and search['examined'] == search['maxBatchSize'] == search['feetY'] == 0
                and search.get('selected') is None, 'premature worker inspection')
        if pending is None:
            pending = search['pending']
            require(age == previous+1 and search['priority'] == hints and search['predictions'] == completed,
                    'missing submission or early result')
            priority_choice(MAIN, hints+[dict(column=pending, dry=False)], promoted=promoted)
        else:
            require(len(search['predictions']) == len(completed)+1
                    and search['predictions'][:-1] == completed, 'missing result or changed worker history')
            completed = search['predictions']
            sample = completed[-1]
            require(sample['column'] == pending and type(sample['queueNanos']) is int and sample['queueNanos'] >= 0
                    and type(sample['providerNanos']) is int and sample['providerNanos'] > 0, 'invalid provider timing')
            hints.append(dict(column=pending, dry=sample['dry']))
            require(search['priority'] == hints, 'worker prediction differs from applied result')
            ticket = priority_choice(MAIN, hints, promoted=promoted)
            pending = search.get('pending')
            if immediate and ticket is None:
                require(pending is not None, 'idle tick after rejected preview')
                priority_choice(MAIN, hints+[dict(column=pending, dry=False)], promoted=promoted)
            else:
                require(pending is None, 'unexpected extra preview')
        require(search['batches'] == search['previews'] == len(hints) + int(pending is not None),
                'submission count differs from worker history')
        if ticket is None:
            require(state['readiness'] == 'previewing' and state['destination'] == ''
                    and state['requests'] == [] and search['chunks'] == 0 and search['centers'] == [],
                    'ticket before worker decision')
        else:
            x, z = ticket
            require(state['readiness'] in ('loading', 'awaiting-visible-chunk', 'awaiting-entities', 'ready')
                    and xyz(state['destination']) == (x, MAIN['y'], z)
                    and search['chunks'] == 1 and search['centers'] == [dict(x=x, z=z)], 'wrong worker ticket')
            request_sample(state)
    if preview_timeout:
        # A pending submission supplies no dry hint for a subsequent contact.
        failed, = rows(report, 'return-failed')
        require(timeout and reading and ticket is None and pending is not None
                and search == failed['travel']['search'] and search['chunks'] == 0
                and all(row['travel']['ticketRadius'] == 0 for row in evidence)
                and all(row['travel']['search'] == search for row in rows(report, 'waiting')
                        if row['phase'] == phase and row['actor'] == FIRST
                        and row['serverTick'] >= evidence[-1]['serverTick']),
                'changed prediction before timeout')
        preparation_trace(report, start, failed, evidence, timeout=True)
    elif timeout:
        failed, = rows(report, 'return-failed')
        recorded = failed['travel']['search']
        require(reading and ticket is not None and pending is None
                and recorded['priority'] == hints and recorded['predictions'] == completed
                and recorded['centers'] == search['centers'] and recorded.get('pending') is None,
                'changed first ticket before timeout')
        preparation_trace(report, start, failed, evidence, timeout=True)
    elif reading:
        event, = rows(report, 'teleport-event')
        live = event['travel']
        require(ticket is not None and event['serverTick'] > start['serverTick']+age
                and live['search']['priority'] == hints and live['search']['predictions'][:len(hints)] == completed
                and live['search'].get('pending') is None, 'missing worker decision before approval')
        request_sample(live)
        preparation_trace(report, start, event, evidence)
    else:
        held = actors(report, 'CANCEL_HELD')[0]['travel']
        require((age == 4 or pending is not None or ticket is not None)
                and held['outcome'] == 'cancelled' and held['pending'] is False and held['activeTrips'] == 0
                and held['requests'] == [] and held['search'] == search == rows(report, 'ask-status')[3]['travel']['search'],
                'worker changed search after cancellation')
        preparation_trace(report, start, actors(report, 'CANCEL_HELD')[0], evidence)


def writer_checks(writer, marker, *, require_priority=False, require_worker=False, require_window=False,
                  require_trace=False, wall_tanks=None):
    advice_protocol(writer, marker)
    provider_steps(writer, marker)
    require_worker = on_miss(writer, marker) or require_worker
    trace = require_trace or 'arrivalTrace' in marker or 'arrivalTrace' in writer
    require_window = require_window or trace
    steps = timeline(writer, marker, False, profile=wall_profile(writer, wall_tanks))
    if cancel_protocol(writer, marker):
        personal_cancellation(writer)
    require({'unused-writer-ledger', 'earned-at-spawn-' + FIRST, 'earned-at-spawn-' + SECOND,
             'ordinary-cancel-after-discovery', 'no-held-retry-after-cancel', 'readable-spawn-marker',
             'cancel-release-preserved-both-visits'} <= set(writer['checks']), 'missing writer controls')
    require(not rows(writer, 'teleport-event') and not rows(writer, 'landing')
            and all(r['transfers'] == 0 for r in writer['observations']), 'writer transferred')
    start = actors(writer, 'SPAWN_VISIT')
    spawn = rows(writer, 'spawn-sampled')
    require(all(r['visited'] is r['discovered'] is False for r in start)
            and [r['actor'] for r in spawn] == [FIRST, SECOND] and steps['SPAWN_ENTRY'] >= 31, 'preexisting visit')
    for r in spawn:
        q = r['queue']
        x, y, z = xyz(r['block'])
        require(r['dimension'] == WORLD and r['visited'] is True and r['discovered'] is r['operator'] is False
                and r['mainCenterLoaded'] is False and r['tick'] == steps['SPAWN_ENTRY']
                and MAIN['minX'] <= x <= MAIN['maxX'] and MAIN['minY'] <= y <= MAIN['maxY']
                and MAIN['minZ'] <= z <= MAIN['maxZ'] and q['samples'] > 0 and 0 < q['batches'] <= q['cells']
                <= 16*q['batches'] and 1 <= q['peakQueue'] <= 8 and q['refused'] == 0, 'invalid native visit')
    away, beside, pending, held, released = rows(writer, 'ask-status')
    require(away['block'] == spawn[0]['block'] and away['dimension'] == WORLD
            and away['phase'] == 'SPAWN_VISIT' and beside['phase'] == 'BESIDE'
            and beside['tick'] == steps['CANCEL_PENDING'] == steps['BESIDE'] + 15, 'wrong approach')
    require(pending['phase'] == 'CANCEL_PENDING' and pending['tick'] == steps['CANCEL_PENDING'] + 2
            and pending['travel']['pending'] is True and pending['travel']['ticksLeft'] == preparation_ticks(writer, actors(writer, 'CANCEL_PENDING')[0]) - 1
            and pending['travel']['contact'] == EXIT and steps['CANCEL_HELD'] == pending['tick'] + 2,
            'missing pending crossing')
    require(held['phase'] == 'CANCEL_HELD' and held['tick'] == steps['CANCEL_HELD'] + 3
            and held['travel']['contact'] == EXIT and held['travel']['outcome'] == 'cancelled'
            and held['travel']['pending'] is False and steps['CANCEL_RELEASE'] == steps['CANCEL_HELD'] + 18
            and released['phase'] == 'CANCEL_RELEASE' and released['tick'] == steps['CANCEL_RELEASE'] + 3
            and released['travel']['contact'] == '' and writer['tick'] == steps['CANCEL_RELEASE'] + 8,
            'incorrect hold or release')
    final = rows(writer, 'status-complete')[0]
    require(final['cancelled'] == final['arrived'] == 1 and final['preparing'] == 2
            and final['block'] == APPROACH and final['dimension'] == PRISON, 'held retry or lost position')
    if require_priority or rows(writer, 'priority'):
        priority_trace(writer)
    if require_worker or require_window or has_window(writer) or rows(writer, 'prediction'):
        worker_trace(writer)
    if require_window or has_window(writer):
        window_trace(writer)
    if trace:
        require(marker.get('arrivalTrace') is True, 'missing writer arrival marker')
        dependency_trace(writer)


def validate(writer, reader, marker, *, require_priority=False, require_worker=False, require_window=False,
             require_trace=False, wall_tanks=None):
    advice_protocol(writer, reader, marker)
    cancel_protocol(writer, marker, reader)
    provider_steps(writer, reader, marker)
    require_worker = on_miss(writer, reader, marker) or require_worker
    require('recontact' not in reader and 'coldFailure' not in reader, 'retry cannot qualify first contact')
    trace = require_trace or any('arrivalTrace' in doc for doc in (writer, reader, marker))
    window = require_window or trace or has_window(writer) or has_window(reader)
    worker = require_worker or window or bool(rows(writer, 'prediction') or rows(reader, 'prediction'))
    writer_checks(writer, marker, require_priority=require_priority, require_worker=worker, require_window=window,
                  require_trace=trace, wall_tanks=wall_tanks)
    steps = timeline(reader, marker, True, profile=writer['profile'])
    require({'spawn-facts-before-login', 'matching-writer-new-process', 'one-spawn-return',
             'arrived-at-approved-column', 'supported-main-landing-' + FIRST,
             'stable-spawn-return'} <= set(reader['checks']), 'missing reader controls')
    first, other = actors(reader, 'BESIDE')
    require(first['block'] == APPROACH and first['visited'] is first['discovered'] is other['visited'] is True
            and steps['SPAWN_RETURN'] == rows(reader, 'ask-status')[0]['tick'] == 16
            and reader['tick'] == steps['SPAWN_LANDED'] + 20, 'cold contact or settlement mismatch')
    event, = rows(reader, 'teleport-event')
    dependencies = None
    if worker:
        worker_trace(reader)
        if window:
            window_trace(reader)
        if trace:
            dependencies = dependency_trace(reader)
    elif require_priority or rows(writer, 'priority') or rows(reader, 'priority') or event['travel']['search'].get('priority'):
        priority_trace(reader)
    approval(reader, event)
    return dependencies


def approval(reader, event, *, promoted=None, retry=False):
    phase = 'RETRY_RETURN' if retry else 'SPAWN_RETURN'
    landing, = rows(reader, 'landing')
    state, dest = event['travel'], event['destinationState']
    elapsed = event['serverTick'] - actors(reader, phase)[0]['serverTick']
    path = search_path(MAIN, state['search'], promoted=promoted)
    x, y, z = xyz(dest['feet'])
    window = preparation_ticks(reader, actors(reader, phase)[0]) + 1
    require(event['actor'] == FIRST and event['phase'] == phase and event['block'] == EXIT
            and event['operator'] is event['alreadyCancelled'] is False and event['discovered'] is event['visited'] is True
            and state['pending'] is True and state['outcome'] == 'event' and state['readiness'] == 'ready'
            and state['contact'] == EXIT and state['activeTrips'] == 1 and state['ticksLeft'] == window - elapsed
            and state['search']['batches'] <= elapsed <= window and dest['visible'] is dest['entitiesLoaded'] is True
            and dest['dimension'] == WORLD and (dest['chunkX'], dest['chunkZ']) == (x//16, z//16)
            and path[-1] == (x, z) and state['search']['feetY'] == y
            and tuple(map(float, event['target'].split())) == (x+.5, y, z+.5), 'invalid approval')
    final = rows(reader, 'status-complete')[0]
    require(dest['feet'] == state['destination'] == landing['block'] == final['block']
            and landing['actor'] == FIRST and landing['dimension'] == final['dimension'] == WORLD
            and landing['travel']['search'] == state['search'] and landing['travel']['outcome'] == 'arrived'
            and final['preparing'] == (2 if phase == 'RETRY_RETURN' else 1)
            and final['arrived'] == final['transfers'] == 1 and final['cancelled'] == 0,
            'changed or repeated arrival')


def retry_report(reader):
    retry = dict(reader['recontact'], mode=reader['mode'], checks=reader['checks'], acceptedMain=reader['acceptedMain'],
                 skyweave_compat=reader['skyweave_compat'], skyweave_prison=reader['skyweave_prison'],
                 preparationTicks=reader.get('preparationTicks'))
    if 'previewSteps' in reader:
        retry['previewSteps'] = reader['previewSteps']
    if on_miss(reader):
        retry['previewDispatch'] = reader['previewDispatch']
        require('arrivalTrace' in retry, 'missing fresh contact trace')
    return retry


def retry_priority(reader, *, preview):
    """Reconstruct the only permitted promotion from the retired search."""
    failed, = rows(reader, 'return-failed')
    search = failed['travel']['search']
    checks = set(reader['checks'])
    worker_trace(reader, timeout=True, preview_timeout=preview)
    if preview:
        require(on_miss(reader) and {'explicit-preview-recontact', 'unresolved-preview-at-timeout'} <= checks
                and 'uninspected-dry-area-at-timeout' not in checks and not search['centers']
                and search['examined'] == 0 and search['pending'] is not None
                and not any(hint['dry'] for hint in search['priority']), 'no unresolved opening prediction')
        return None
    prior, = search['centers']
    promoted = column(prior)
    require('uninspected-dry-area-at-timeout' in checks and 'unresolved-preview-at-timeout' not in checks
            and search['examined'] == 0 and search['chunks'] == 1 and promoted != column(MAIN)
            and priority_choice(MAIN, search['priority']) == promoted
            and search['priority'][-1]['dry'] is True, 'no delayed dry area')
    return promoted


def released_contact(reader, retry, *, second_timeout=False):
    failed, = rows(reader, 'return-failed')
    require({'explicit-recontact-reader', 'fresh-approach-after-timeout'} <= set(reader['checks']),
            'missing separate contact controls')
    release, _ = actors(retry, 'RETRY_RELEASE')
    start, _ = actors(retry, 'RETRY_RETURN')
    query, = rows(retry, 'ask-status')
    held, released = timeout_replies(reader)
    if advice_protocol(reader):
        require(retry.get('releaseReplies') == ['eligible', held, released]
                and retry.get('releasePeerReplies') == []
                and query['travel'] == start['travel'] == dict(failed['travel'], contact='')
                and query['operator'] is False and query['visited'] is query['discovered'] is True,
                'wrong private release advice or changed search')
    else:
        require(not {'releaseReplies', 'releasePeerReplies'} & retry.keys(), 'unmarked release advice')
    phases = ['1 BESIDE', '16 SPAWN_RETURN', '118 SPAWN_TIMEOUT', '136 RETRY_RELEASE', '144 RETRY_RETURN']
    if not second_timeout:
        landed, _ = actors(retry, 'RETRY_LANDED')
        phases.append(f"{landed['tick']} RETRY_LANDED")
    require(reader['trace'] == phases
            and release['serverTick'] == failed['serverTick']+18 and release['tick'] == 136
            and start['serverTick'] == release['serverTick']+8 and start['tick'] == 144
            and query['serverTick'] == release['serverTick']+3 and query['actor'] == FIRST
            and query['phase'] == 'RETRY_RELEASE' and query['expectedReply'] == released
            and release['block'] == query['block'] == APPROACH and start['block'] == EXIT
            and start['travel']['contact'] == query['travel']['contact'] == ''
            and query['travel']['pending'] is start['travel']['pending'] is False
            and query['travel']['activeTrips'] == start['travel']['activeTrips'] == 0
            and query['travel']['ticketRadius'] == start['travel']['ticketRadius'] == 0
            and query['travel']['requests'] == start['travel']['requests'] == []
            and start['preparing'] == 1 and start['transfers'] == 0, 'no separate released contact')


def double_timeout(reader, *, preview=False):
    """Explain a second failure without ever qualifying the reader."""
    provider_steps(reader, required=preview)
    promoted = retry_priority(reader, preview=preview)
    first = dependency_trace(reader, timeout=True)
    timeout_controls(reader, recontact=True, second_timeout=True)
    original, = rows(reader, 'return-failed')
    retry = retry_report(reader)
    released_contact(reader, retry, second_timeout=True)
    failed, = rows(retry, 'return-failed')
    state = failed['travel']
    worker_trace(retry, promoted=promoted, retry=True, timeout=True, preview_timeout=state['search']['chunks'] == 0)
    require(reader['passed'] is False and reader['coldFailure'] == retry['outcome'] == state['outcome'] == 'timeout'
            and failed['serverTick'] == original['serverTick'] + 128 and failed['block'] == EXIT
            and failed['tick'] == reader['tick'] == 246 and failed['actor'] == FIRST
            and failed['phase'] == 'RETRY_RETURN' and not rows(retry, 'teleport-event') and not rows(retry, 'landing')
            and failed['dimension'] == PRISON and failed['transfers'] == 0
            and failed['returnTimeouts'] == failed['preparing'] == 2 and state['pending'] is False
            and state['activeTrips'] == state['ticketRadius'] == 0 and state['requests'] == [],
            'inconsistent retry timeout')
    detail = dict(first=first['outstanding'], retryExamined=state['search']['examined'],
                  finalArrival=retry['preparation'][-1].get('arrival'))
    if advice_protocol(reader):
        detail['privateReplies'] = retry['releaseReplies']
    for key, interval in (('firstPreview', reader), ('retryPreview', retry)):
        end, = rows(interval, 'return-failed')
        if end['travel']['search']['chunks'] == 0:
            detail[key] = pending_prediction(interval, end)
    if 'arrivalTrace' in retry:
        second = dependency_trace(retry, timeout=True, prior=reader['arrivalTrace'])
        detail.update(second=second['outstanding'], placements=second['placements'],
                      plans=second['plans'], fits=second['fits'],
                      gaps=second['first16FinalGaps'])
    return detail


def matching_reader(writer, reader):
    """Keep failed-contact measurements bound to the same disposable save."""
    require(reader['mode'] == 'read' and type(reader['pid']) is int and reader['pid'] > 0
            and reader['pid'] != writer['pid']
            and reader['pinned'] is True and not {'setup', 'overflightPosition', 'visitPosition'} & reader.keys(),
            'wrong or staged reader')
    for key in ('world', 'session', 'first', 'second', 'profile', 'scenario', 'entry', 'acceptedMain', 'exit',
                'approach', 'waiting', 'regions', 'constructionVersion', 'skyweave_compat', 'skyweave_prison', 'returnHeight'):
        require(reader[key] == writer[key], 'reader mismatch for '+key)


def verify_recontact(writer, reader, marker, *, preview=False, wall_tanks=None):
    """Qualify a deliberate second attempt only. The first deadline still failed."""
    advice_protocol(writer, reader, marker)
    cancel_protocol(writer, marker, reader)
    provider_steps(writer, reader, marker, required=preview)
    on_miss(writer, reader, marker)
    writer_checks(writer, marker, require_trace=True, wall_tanks=wall_tanks)
    matching_reader(writer, reader)
    require('error' not in reader, 'failed reader')
    require({'explicit-recontact-reader', 'spawn-facts-before-login', 'matching-writer-new-process',
             'fresh-approach-after-timeout', 'one-fresh-contact-return',
             'arrived-at-approved-column', 'supported-main-landing-'+FIRST, 'stable-fresh-contact-return'}
            <= set(reader['checks']), 'missing recontact controls')
    timeout_controls(reader, recontact=True)
    promoted = retry_priority(reader, preview=preview)
    dependency_trace(reader, timeout=True)
    retry = retry_report(reader)
    require(retry['outcome'] == 'arrived' and retry['peerReplies'] == []
            and retry['statusReplies'] == ['eligible', *timeout_replies(reader)], 'missing fresh reply or arrival')
    released_contact(reader, retry)
    landed, _ = actors(retry, 'RETRY_LANDED')
    for row in retry['observations']:
        require(row['alive'] is True and row['visited'] is True and row['removed'] is row['spectator'] is False
                and row['operator'] is False and row['actor'] in (FIRST, SECOND), 'retry actor')
        if row['actor'] == FIRST:
            require(row['discovered'] is True and row['returnTimeouts'] == 1, 'lost discovery or timeout')
        else:
            require(row['discovered'] is False and row['dimension'] == WORLD
                    and row['travel']['pending'] is False, 'peer gained authority')
    event, = rows(retry, 'teleport-event')
    final, peer = rows(retry, 'status-complete')
    require(final['actor'] == FIRST and peer['actor'] == SECOND and final['travel']['activeTrips'] == 0
            and final['travel']['outcome'] == 'arrived' and final['travel']['pending'] is False
            and final['travel']['ticketRadius'] == 0 and final['travel']['requests'] == []
            and final['travel']['search'] == event['travel']['search']
            and final['tick'] == reader['tick'] == landed['tick']+20
            and final['serverTick'] == event['serverTick']+20 and landed['serverTick'] == event['serverTick']
            and event['transfers'] == 0 and event['preparing'] == 2, 'wrong retry settlement')
    worker_trace(retry, promoted=promoted, retry=True)
    window_trace(retry)
    if 'arrivalTrace' in retry:
        dependency_trace(retry, prior=reader['arrivalTrace'])
    approval(retry, event, promoted=promoted, retry=True)
    return final['block']


def observed_window(start, end):
    """Elapsed between two samples. A request may predate the first sample."""
    result = dict(firstTick=start['tick'], lastTick=end['tick'])
    if (type(start.get('elapsedMs')) is int and type(end.get('elapsedMs')) is int
            and 0 <= start['elapsedMs'] <= end['elapsedMs']):
        result['elapsedMs'] = end['elapsedMs']-start['elapsedMs']
    return result


def pending_prediction(report, end):
    search = end['travel']['search']
    last = rows(report, 'prediction')[-1]
    detail = dict(column=search['pending'], completed=len(search['predictions']),
                  observed=observed_window(last, end))
    if 'previewSteps' in report or any('providerStep' in row for row in report['preparation']):
        counts = {}
        for row in report['preparation']:
            if row['serverTick'] >= last['serverTick']:
                step = row.get('providerStep', row['previewStage'])
                counts[step] = counts.get(step, 0) + 1
        detail['sampleTicks'] = counts
    work = report['preparation'][-1].get('previewWork', {}) if report.get('preparation') else {}
    if 'sinks' in work:
        detail['sinksAtDeadline'] = work['sinks']
    return detail


def failure_detail(reader):
    """Identify the observed stopping point without crediting a failed crossing."""
    if reader.get('passed') is not False or reader.get('scenario') != SCENARIO:
        return ''
    failures = rows(reader, 'return-failed')
    if not failures:
        return ''
    end = failures[0]
    state = end['travel']
    search = state.get('search') or {}
    waiting = [r for r in reader['observations'] if r['phase'] == 'SPAWN_RETURN'
               and r['actor'] == FIRST and r['travel']['pending'] and r['tick'] < end['tick']]
    detail = dict(tick=end['tick'], outcome=state['outcome'], centers=search.get('centers'),
                  examined=search.get('examined'), reasons=search.get('total'), previews=search.get('previews'))
    if 'arrivalTrace' in reader and state['outcome'] == 'timeout':
        try:
            preview = search.get('chunks') == 0
            provider_steps(reader)
            worker_trace(reader, timeout=True, preview_timeout=preview)
            detail['dependencies'] = dependency_trace(reader, timeout=True)
            timeout_controls(reader)
            detail['heldTimeout'] = True
            if preview:
                detail['pendingPrediction'] = pending_prediction(reader, end)
        except (KeyError, TypeError, IndexError, AttributeError, ValueError) as error:
            detail['traceError'] = str(error)
    if waiting:
        last = waiting[-1]
        if 'maxBatchNanos' in search:
            detail['maxBatchNanos'] = search['maxBatchNanos']
        # Keep the metadata interval separate from the time left after
        # the first observed ticket. Ticks alone hide server catch-up.
        ticket = next((r for r in waiting if (r['travel'].get('search') or {}).get('chunks', 0) > 0), None)
        if ticket is not None:
            detail['firstTicketToFailure'] = observed_window(ticket, end)
            detail['firstTicketToFailure']['ticksLeftAtSample'] = ticket['travel']['ticksLeft']
            if waiting[0]['travel']['readiness'] == 'previewing':
                detail['previewToFirstTicket'] = observed_window(waiting[0], ticket)
        elif search.get('chunks') == 0 and all(r['travel']['readiness'] == 'previewing' for r in waiting):
            detail['previewToFailure'] = observed_window(waiting[0], end)
        if 'requests' in last['travel']:
            detail.update(requests=last['travel']['requests'], pending=search.get('pending'),
                          predictions=search.get('predictions'))
        detail.update(lastSample=last['tick'], readiness=last['travel']['readiness'],
                      ticksLeft=last['travel']['ticksLeft'])
    preparation = reader.get('preparation')
    if preparation:
        detail['pendingTicks'] = len(preparation)
        last = preparation[-1]
        detail['finalPending'] = {k: last[k] for k in ('serverTick', 'ticksLeft', 'previewStage', 'readiness', 'requests')}
        if 'arrival' in last:
            detail['finalPending'].update(ticketRadius=last['ticketRadius'], arrival=last['arrival'])
            detail['centerChanges'] = []
            prior = None
            for sample in preparation:
                if 'arrival' not in sample:
                    continue
                w = sample['arrival']
                key = (sample['chunks'], w['center'], w.get('ticketLevel'), w.get('fullStatus'))
                if key != prior:
                    detail['centerChanges'].append([sample['serverTick'], *key])
                    prior = key
        detail['phaseTicks'] = {}
        for row in preparation:
            stage = row['previewStage']
            if stage == 'idle':
                stage = row['readiness']
                if stage == 'loading' and row['requests']:
                    stage += '/' + row['requests'][0]['phase']
            detail['phaseTicks'][stage] = detail['phaseTicks'].get(stage, 0) + 1
    return ' Reported failure ' + json.dumps(detail, sort_keys=True)


def require_plans(report, *, cavities=False, collisions=False, deep=False, tail=False, fit_sinks=False,
                  drainage=False, window=False, climate=False, prepared=False, order=False, support=False, octaves=False):
    support = support or octaves
    order = order or support
    prepared = prepared or order
    window = window or climate
    drainage = drainage or window
    tail = tail or prepared
    deep = deep or tail
    collisions = collisions or deep
    for interval in [report] + ([report['recontact']] if 'recontact' in report else []):
        snapshots = interval['arrivalTrace']['generation']['snapshots']
        require(snapshots and all('plans' in row and 'fits' in row for row in snapshots),
                'missing structure plan timings')
        if cavities or collisions:
            require(all('cavities' in row['fits'] and 'measured' in row['fits'] for row in snapshots),
                    'missing family cavity counts')
        if collisions:
            require(all({'promotions', 'avoided'} <= row['fits']['cavities'].keys() for row in snapshots),
                    'missing direct slot comparisons')
        if deep:
            require(all({'deepPromotions', 'extraAvoided'} <= row['fits']['cavities'].keys() for row in snapshots),
                    'missing four-way comparisons')
        if tail:
            require(all({'tailPromotions', 'tailAvoided'} <= row['fits']['cavities'].keys() for row in snapshots),
                    'missing eight-way comparisons')
        if fit_sinks:
            require(all(row['fits'].get('traceSinks') is True for row in snapshots),
                    'missing family sink observations')
        if drainage:
            require(all(row['fits'].get('traceDrainage') is True for row in snapshots),
                    'missing fit drainage observations')
        if window:
            require(all(row['fits'].get('drainageWindow') == 512 for row in snapshots),
                    'missing drainage window comparison')
        if prepared:
            require(all({'hollow', 'bounded', 'freshCompared', 'freshDifferences'} <= row['fits']['cavities'].keys()
                        for row in snapshots), 'missing prepared cavity observations')
        if order:
            require(all(set(CAVITY_ORDER) <= row['fits']['cavities'].keys() for row in snapshots),
                    'missing ordered passage costs')
        if support:
            require(all(set(CAVITY_SUPPORT) <= row['fits']['cavities'].keys() for row in snapshots),
                    'missing river support counts')
        if octaves:
            require(all(set(CAVITY_OCTAVES) <= row['fits']['cavities'].keys() for row in snapshots),
                    'missing octave counts')
        if climate:
            require(all(row['fits'].get('sinkClimate') == 'native-inputs-v1' for row in snapshots),
                    'missing native sink climate observations')


def released_passages(releases):
    """Keep paired cost differences signed. A fit can outlive both deadlines."""
    closed = {}
    for release in releases:
        for call in release['calls']:
            for event in call['events']:
                if event['kind'] != 'fit':
                    continue
                usage = event['cavities']
                row = dict(task=call['id'], fit=call['fit'], normal=event['normal'],
                           **{k: usage[k] for k in CAVITY_ORDER},
                           skippedPreparations=usage['requests']-usage['preparedColumns'],
                           sampledSavings=usage['originalCalls']-usage['orderedCalls'])
                if 'supportColumns' in usage:
                    row.update({k: usage[k] for k in CAVITY_SUPPORT})
                    row['skippedHeightSlots'] = usage['supportRange'] - usage['supportScanned']
                if 'octaveTests' in usage:
                    row.update({k: usage[k] for k in CAVITY_OCTAVES})
                    row['skippedOctaves'] = 2 * usage['twoOctaves'] + usage['threeOctaves']
                    # A tie can also be a sampled control. Debit both for a lower bound.
                    row['minimumNetSkipped'] = row['skippedOctaves'] - 4 * (
                        usage['nearThreshold'] + usage['octaveCompared'])
                require(closed.setdefault((call['id'], call['fit']), row) == row, 'contradictory passage costs')
    return list(closed.values())


def released_drainage(releases):
    """Count each observed fit once even when it blocked both contacts."""
    closed = {}
    for release in releases:
        for call in release['calls']:
            for event in call['events']:
                if event['kind'] != 'fit':
                    continue
                identity = call['id'], call['fit']
                sinks = event['sinks']
                counts = sinks['drainage']
                row = dict(task=call['id'], fit=call['fit'], normal=event['normal'],
                           grids=sinks['returned'], **counts,
                           avoided=counts['hits']-counts['compared'])
                if 'climate' in sinks:
                    inputs = sinks['climate']
                    row['climate'] = dict(inputs, avoided=inputs['hits']-inputs['compared'])
                if 'gained' in counts:
                    prior = counts['hits']-counts['gained']+counts['lost']
                    row['priorHits'] = prior
                    row['avoidedDelta'] = row['avoided'] - (prior-(prior+256)//257)
                require(closed.setdefault(identity, row) == row, 'contradictory released drainage')
    return list(closed.values())


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('writer', type=Path)
    parser.add_argument('--wall-tanks', type=Path, nargs=2, metavar=('SPATIAL_WRITE', 'SPATIAL_READ'),
                        help='bind construction 8 to the verified seed 42 spatial pair')
    parser.add_argument('marker', type=Path)
    parser.add_argument('--reader', type=Path)
    parser.add_argument('--require-personal-cancel', action='store_true',
                        help='require separate peer, owner and repeat cancellation results and packets')
    parser.add_argument('--require-task-release', action='store_true',
                        help='require stopped reader follow-up for each deadline, including collision checks')
    parser.add_argument('--require-preview-cavities', action='store_true',
                        help='check provider steps, prediction cavity counters and stopped reader follow-up')
    parser.add_argument('--require-exterior', action='store_true',
                        help='require initial exterior queries and no observed sink or cavity work in those jobs')
    parser.add_argument('--require-timeout-advice', action='store_true',
                        help='require private replies matched to timeout stage and fresh approach')
    parser.add_argument('--require-octaves', action='store_true',
                        help='require native octave comparisons and river support on both contacts')
    parser.add_argument('--require-river-support', action='store_true',
                        help='require top interval checks and paired passage costs on both contacts')
    parser.add_argument('--require-passage-order', action='store_true',
                        help='require paired scalar and ordered noise costs on each fit trace')
    parser.add_argument('--require-prepared-cavities', action='store_true',
                        help='require first-evaluation comparisons and hollow bounds during family fits')
    parser.add_argument('--require-sink-climate', action='store_true',
                        help='require per-fit native climate input counts and the drainage window comparison')
    parser.add_argument('--require-drainage-window', action='store_true',
                        help='require gains and losses against the prior 256-cell sink window on both launches')
    parser.add_argument('--require-drainage', action='store_true',
                        help='require coarse height reuse observations for family sinks and eight-way controls')
    parser.add_argument('--require-sinks', action='store_true',
                        help='also require Dynamic Waters sink observations during each prediction')
    parser.add_argument('--require-plans', action='store_true',
                        help='require separate structure plan requests and family steps during arrival tracing')
    parser.add_argument('--require-cavities', action='store_true',
                        help='require plan timings and completed family cavity usage on both launches')
    parser.add_argument('--require-collisions', action='store_true',
                        help='also require cavity reuse compared with one column per slot on both launches')
    parser.add_argument('--require-eight-way', action='store_true',
                        help='also compare variable-height retention with eight columns per slot on both launches')
    parser.add_argument('--require-four-way', action='store_true',
                        help='also compare each fit with four columns per slot on both launches')
    parser.add_argument('--require-on-miss', action='store_true',
                        help='require a new submission on each rejected opening prediction until a ticket is chosen')
    parser.add_argument('--require-provider-steps', action='store_true',
                        help='check which provider operation was last entered on each running tick')
    controls = parser.add_mutually_exclusive_group()
    controls.add_argument('--check-recontact', action='store_true',
                          help='inspect recovery after a failed cold attempt (exit 1 for recovery alone)')
    controls.add_argument('--check-preview-recontact', action='store_true',
                          help='check a separate center-first search after expiry without a ticket')
    controls.add_argument('--require-arrival-trace', action='store_true',
                          help='require a contact generation trace and one-ring observations on both launches')
    controls.add_argument('--require-window', action='store_true',
                          help='require worker controls, one-ring ticket and native arrival observations')
    controls.add_argument('--require-worker', action='store_true',
                          help='require deferred submissions, their results and dispatch clocks')
    controls.add_argument('--require-priority', action='store_true',
                          help='require an unloaded center and the bounded first-ticket observations on both launches')
    args = parser.parse_args()
    order = args.require_passage_order or args.require_river_support or args.require_octaves
    drainage = args.require_drainage or args.require_drainage_window or args.require_sink_climate
    sinks = args.require_sinks or args.require_exterior or drainage
    tail = args.require_eight_way or drainage or args.require_prepared_cavities or order
    previews = args.require_preview_cavities or sinks
    release = args.require_task_release or previews or order
    deep = args.require_four_way or tail
    collisions = args.require_collisions or deep or release
    plans = args.require_plans or args.require_cavities or collisions
    recovery = args.check_recontact or args.check_preview_recontact
    steps = args.require_provider_steps or args.check_preview_recontact or previews
    detail = ''
    try:
        writer, marker = (json.loads(p.read_bytes()) for p in (args.writer, args.marker))
        wall_tanks = None
        if args.wall_tanks:
            require(all(not p.is_symlink() and p.is_file() and p.stat().st_size <= 4*1024**2
                        for p in args.wall_tanks), 'expected bounded spatial reports')
            wall_tanks = [json.loads(p.read_bytes()) for p in args.wall_tanks]
        cancel_protocol(writer, marker, required=args.require_personal_cancel)
        advice_protocol(writer, marker, required=args.require_timeout_advice)
        provider_steps(writer, marker, required=steps)
        preview_work(writer, required=previews, sinks=sinks)
        if args.require_exterior:
            exterior_previews(writer)
        on_miss(writer, marker, required=args.require_on_miss or plans)
        if plans:
            require_plans(writer, order=order, support=args.require_river_support, octaves=args.require_octaves,
                          cavities=args.require_cavities, collisions=collisions,
                          deep=deep, tail=tail, fit_sinks=sinks and tail, drainage=drainage,
                          window=args.require_drainage_window, climate=args.require_sink_climate,
                          prepared=args.require_prepared_cavities)
        if args.reader is None:
            writer_checks(writer, marker, require_priority=args.require_priority, require_worker=args.require_worker,
                          require_window=args.require_window,
                          require_trace=args.require_arrival_trace or recovery or plans, wall_tanks=wall_tanks)
            parser.exit(1, 'Writer controls only. Cold return still required.\n')
        reader = json.loads(args.reader.read_bytes())
        cancel_protocol(writer, marker, reader, required=args.require_personal_cancel)
        advice_protocol(writer, reader, marker, required=args.require_timeout_advice)
        provider_steps(writer, reader, marker, required=steps)
        preview_work(reader, required=previews, sinks=sinks)
        if args.require_exterior:
            exterior_previews(reader)
        on_miss(writer, reader, marker, required=args.require_on_miss or plans)
        if plans:
            require_plans(reader, order=order, support=args.require_river_support, octaves=args.require_octaves,
                          cavities=args.require_cavities, collisions=collisions,
                          deep=deep, tail=tail, fit_sinks=sinks and tail, drainage=drainage,
                          window=args.require_drainage_window, climate=args.require_sink_climate,
                          prepared=args.require_prepared_cavities)
        if recovery and reader.get('recontact', {}).get('outcome') == 'timeout':
            writer_checks(writer, marker, require_trace=True, wall_tanks=wall_tanks)
            matching_reader(writer, reader)
            summary = double_timeout(reader, preview=args.check_preview_recontact)
            # Keep both original failures visible if follow-up was interrupted
            # or the post-deadline observations turn out to be inconsistent.
            detail = ' Two failed contacts ' + json.dumps(summary, sort_keys=True)
            releases = task_release(reader, required=release)
            if releases:
                summary['taskRelease'] = releases
                if order:
                    summary['releasedPassages'] = released_passages(releases)
                if drainage:
                    summary['releasedDrainage'] = released_drainage(releases)
                detail = ' Two failed contacts ' + json.dumps(summary, sort_keys=True)
            raise ValueError('fresh contact also timed out')
        releases = task_release(reader, required=release)
        if releases:
            stopped = {'taskRelease': releases}
            if order:
                stopped['releasedPassages'] = released_passages(releases)
            if drainage:
                stopped['releasedDrainage'] = released_drainage(releases)
            print(json.dumps(stopped, sort_keys=True))
        if recovery:
            if 'recontact' not in reader and reader.get('passed') is False:
                detail = failure_detail(reader)
                raise ValueError('cold crossing failed before separate contact')
            at = verify_recontact(writer, reader, marker, preview=args.check_preview_recontact,
                                  wall_tanks=wall_tanks)
            if args.check_preview_recontact:
                failed, = rows(reader, 'return-failed')
                print(json.dumps({'pendingPrediction': pending_prediction(reader, failed)}, sort_keys=True))
            parser.exit(1, f'Cold return failed. Separate fresh contact landed at {at}. Check process seals.\n')
        detail = failure_detail(reader)
        dependencies = validate(writer, reader, marker, require_priority=args.require_priority,
                                require_worker=args.require_worker, require_window=args.require_window,
                                require_trace=args.require_arrival_trace or plans, wall_tanks=wall_tanks)
        if dependencies is not None:
            print(json.dumps({'dependencies': dependencies}, sort_keys=True))
        print('Spawn visit, private status, cancellation and cold return agree. Check process seals separately.')
    except (OSError, TypeError, KeyError, AttributeError, ValueError, IndexError) as error:
        parser.error(f'spawn status evidence rejected ({error}){detail}')


if __name__ == '__main__':
    main()
