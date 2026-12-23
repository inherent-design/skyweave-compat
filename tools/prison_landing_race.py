# SPDX-License-Identifier: Apache-2.0
"""Check the signed Y73 return with a newly occupied approved landing."""

import argparse
import json
from pathlib import Path

from prison_journey import actors, command_root, compare_journey, require, xyz


PROFILE = 'cd3fc71a679b3d354ae9bf8dd61efac059591b2f25cd332a7cb877e185ab1396'
SCENARIO = 'prison-landing-race'
REASONS = {'READY', 'NOT_LOADED', 'BOUNDS', 'UNSTABLE', 'WET', 'UNSUPPORTED', 'UNSAFE', 'MOVING',
           'COLLISION', 'OCCUPIED', 'OTHER_ISLAND', 'FOOTPRINT'}


def chamber(report):
    require(report['pinned'] is True and report['constructionVersion'] == 7 and report['returnHeight'] == 73
            and report['profile'] == PROFILE and report['regions'] == 2 and report['scenario'] == SCENARIO
            and report['exit'] == '-140, 73, -171' and report['approach'] == '-138, 73, -171'
            and report['waiting'] == '-142, 73, -171' and report['entry'] == command_root(report) + ' enter court -140 73 -171',
            'wrong middle chamber')
    main = report['acceptedMain']
    require(all(type(main[k]) is int for k in ('x', 'y', 'z', 'minX', 'minY', 'minZ', 'maxX', 'maxY', 'maxZ'))
            and all(type(main['key'][k]) is int for k in ('cellX', 'cellZ', 'seed'))
            and main['minX'] <= main['x'] == -1115 <= main['maxX']
            and main['minZ'] <= main['z'] == -1361 <= main['maxZ'] and main['minY'] <= main['maxY']
            and xyz(report['visitPosition']) == (-1115, main['maxY'] + 20, -1361), 'wrong visit center or bounds')
    require({'signed-middle-island', 'pack-landing-policy', 'both-native-mock-channels',
             'arrived-at-approved-column'} <= set(report['checks']), 'missing native landing controls')


def column(value):
    require(type(value['x']) is int and type(value['z']) is int, 'invalid search coordinate')
    return value['x'], value['z']


def priority_choice(main, hints, *, promoted=None):
    """Return the first ticket, or None while a cold sweep still has another hint."""
    x, z = column(main)
    order = [(x, z), (x+16, z), (x, z+32), (x+64, z+64)]
    if promoted is not None:
        require(promoted in order[1:], 'retry outside original sweep')
        order.insert(0, order.pop(order.index(promoted)))

    def inside(p):
        return main['minX'] <= p[0] <= main['maxX'] and main['minZ'] <= p[1] <= main['maxZ']

    require(isinstance(hints, list) and 1 <= len(hints) <= len(order), 'invalid priority length')
    for i, hint in enumerate(hints):
        require(type(hint['dry']) is bool and column(hint['column']) == order[i]
                and inside(order[i]), 'wrong priority column')
        if hint['dry'] or i == len(order)-1 or not inside(order[i+1]):
            require(i+1 == len(hints), 'preview after first decision')
            return order[i] if hint['dry'] else (x, z)
    return None


def search_path(main, search, *, promoted=None):
    """Reconstruct the exact bounded prefix from the accepted centers, without querying terrain."""
    x, z = column(main)

    def inside(a, b):
        return (max(abs(a - x), abs(b - z)) <= 64 and main['minX'] <= a <= main['maxX']
                and main['minZ'] <= b <= main['maxZ'])

    def area(cx, cz):
        points = [(a, b) for a in range(cx & ~15, (cx & ~15) + 16)
                  for b in range(cz & ~15, (cz & ~15) + 16) if inside(a, b)]
        return sorted(points, key=lambda p: ((p[0] - cx)**2 + (p[1] - cz)**2, p))

    require(all(type(search[field]) is int for field in ('originalSize', 'examined', 'previews', 'chunks', 'feetY',
                                                          'batches', 'maxBatchSize', 'maxBatchNanos', 'totalNanos')),
            'invalid search counters')
    centers = [column(center) for center in search['centers']]
    hints = search.get('priority', [])
    require(isinstance(hints, list), 'invalid priority')
    first_ticket = priority_choice(main, hints, promoted=promoted) if hints else (x, z)
    require(1 <= len(centers) == search['chunks'] <= 4 and centers[0] == first_ticket
            and len({(a // 16, b // 16) for a, b in centers}) == len(centers), 'wrong landing tickets')
    rays = [(1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (-1, -1), (-1, 1), (1, -1)]
    preview = []
    for turn in range(8):
        for ring, distance in enumerate((16, 32, 64)):
            dx, dz = rays[(turn + 2 * ring) % 8]
            preview.append((x + dx * distance, z + dz * distance))
    if promoted is not None:
        require(hints and promoted in preview[:3], 'missing fresh retry prediction')
        preview.insert(0, preview.pop(preview.index(promoted)))
    # A failed priority area must give the original center its full turn.
    after_home = 1 if first_ticket == (x, z) else 2
    if after_home == 2 and len(centers) > 1:
        require(centers[1] == (x, z), 'center bypassed after priority miss')
    start = cursor = max(0, len(hints)-1)
    for center in centers[after_home:]:
        require(inside(*center) and center in preview[cursor:], 'out-of-order or invalid preview')
        cursor = preview.index(center, cursor) + 1
    require(search['previews'] == cursor + int(bool(hints)) <= 24, 'preview count differs')
    if 'predictions' in search:
        # The initial sweep can select home on a miss. Later ticket changes
        # require a positive prediction for that exact signed column.
        candidates = [(column(h['column']), h['dry']) for h in hints]
        candidates.extend((point, point in centers[after_home:]) for point in preview[start:cursor]
                          if point != first_ticket and inside(*point))
        require(search.get('pending') is None and len(search['predictions']) == len(candidates),
                'missing or outstanding prediction at approval')
        measured = any('lastStep' in sample for sample in search['predictions'])
        for i, ((point, dry), sample) in enumerate(zip(candidates, search['predictions'], strict=True)):
            if measured and i >= len(hints):
                require(sample.get('lastStep') in ('OWNER', 'COLUMN', 'OCEAN', 'RIVER')
                        and (not dry or sample['lastStep'] == 'RIVER'), 'incomplete outward preview')
            require(column(sample['column']) == point and sample['dry'] is dry
                    and type(sample['queueNanos']) is int and sample['queueNanos'] >= 0
                    and type(sample['providerNanos']) is int and sample['providerNanos'] > 0,
                    'ticket differs from provider prediction')
    # Each ray and distance targets a distinct chunk. Clipped previews
    # skip within the same advance. A failed in-bounds preview yields, so
    # the next attempt needs another advance even if no columns remain.
    rejected = sum(point != first_ticket and inside(*point) for point in preview[start:cursor]) - len(centers[after_home:])

    home = area(x, z)
    original = [(a, b) for a, b in home if max(abs(a-x), abs(b-z)) <= 2
                or (max(abs(a-x), abs(b-z)) <= 6 and (a-x) % 2 == (b-z) % 2 == 0)]
    remaining = set(original)
    groups = []
    for center in centers:
        if center == (x, z):
            groups.extend([original, [p for p in home if p not in remaining]])
        else:
            groups.append(area(*center))
    selected = column(search['selected'])
    require(len(original) == search['originalSize'] and selected in area(*centers[-1])
            and main['minY'] <= search['feetY'] - 1 <= main['maxY'], 'invalid landing selection')
    path = []
    sizes = []
    for group in groups:
        taken = group[:group.index(selected) + 1] if selected in group else group
        path.extend(taken)
        sizes.append(len(taken))
        if selected in group:
            break
    batches = len(hints) + sum((size + 15) // 16 for size in sizes) + rejected
    require(len(path) == search['examined'] and search['maxBatchSize'] == min(16, max(sizes))
            and search['batches'] == batches <= 101
            and 0 <= search['maxBatchNanos'] <= search['totalNanos'] <= batches * search['maxBatchNanos'],
            'landing work differs')
    first, total = search['original'], search['total']
    for reasons, count in ((first, sum(p in remaining for p in path)), (total, len(path))):
        require(reasons.keys() <= REASONS and all(type(n) is int and n > 0 for n in reasons.values())
                and sum(reasons.values()) == count, 'missing or invalid landing reasons')
    require(total.get('READY') == 1 and first.get('READY', 0) == int(selected in remaining)
            and all(total.get(k, 0) >= n for k, n in first.items()), 'inconsistent landing results')
    return path


def feedback(row, outcomes):
    """Compare delivered travel keys in order, ignoring unrelated command feedback."""
    raw = row['messages']
    require(raw.startswith('[') and raw.endswith(']'), 'missing packet history')
    prefix = 'skyweave_prison.travel.'
    keys = [key.removeprefix(prefix) for key in raw[1:-1].split(', ') if key.startswith(prefix)]
    require(keys == [key for outcome in outcomes for key in ('preparing', outcome)],
            'unexpected travel feedback order')
    for field, suffix in [('occupied', 'occupied'), ('occupiedReturns', 'return_occupied'),
                          ('arrived', 'arrived'), ('preparing', 'preparing')]:
        require(row[field] == keys.count(suffix), 'feedback counters differ from packets')


def verify_searches(report):
    events = []
    starts = {}
    writer = report['mode'] == 'write'
    traveler = 'PrisonVisit' if writer else 'PrisonDiscover'
    # After the first veto the visitor leaves for three ticks. After the
    # correction and the cold occupation the trigger stays held for 18 more.
    release_delay = {'CORRECTION': 3, 'ARRIVAL': 21, 'SETTLE': 21}
    for row in report['observations']:
        if row['why'] == 'phase' and row['actor'] == traveler:
            require(row['phase'] not in starts, 'repeated journey phase')
            starts[row['phase']] = row
        if row['why'] not in ('teleport-event', 'landing'):
            continue
        state = row['travel']
        require(state['policy'] == {'additionalChunks': 3, 'reach': 64}
                and type(state['ticksLeft']) is int and 0 <= state['ticksLeft'] <= 100,
                'wrong search budget')
        search = state['search']
        path = search_path(report['acceptedMain'], search)
        if row['why'] == 'landing':
            require(row['serverTick'] >= events[-1][0]['serverTick']
                    and search == events[-1][0]['travel']['search'] and state['readiness'] == 'idle'
                    and state['activeTrips'] == state['ticksLeft'] == 0 and state['destination'] == '',
                    'search changed or trip still active after approval')
            feedback(row, ['occupied', 'occupied', 'arrived', 'denied', 'cancelled', 'arrived']
                     if writer else ['arrived', 'arrived', 'return_occupied', 'arrived'])
        else:
            # The observer walks onto the exit at the end of Post. The
            # server samples that contact on the next Post, with 100 ticks
            # left. Every subsequent batch shares the original deadline.
            start = starts[row['phase']]
            if events:
                require(start['serverTick'] - events[-1][0]['serverTick'] == release_delay[row['phase']],
                        'fresh contact outside release interval')
            elapsed = row['serverTick'] - start['serverTick']
            require(start['block'] == report['exit'] and start['operator'] is False
                    and start['travel']['pending'] is False and search['batches'] <= elapsed
                    and state['ticksLeft'] == 101 - elapsed, 'contact deadline or batch cadence differs')
            require(xyz(state['destination']) == (path[-1][0], search['feetY'], path[-1][1]),
                    'trip destination differs from search')
            require(row['atTrigger'] is True and row['loadedExit'] is True and row['alive'] is True
                    and not row['spectator'] and not row['removed'] and state['activeTrips'] == 1,
                    'invalid return actor')
            events.append((row, path))
    return events


def destination_states(writer, reader):
    """The event witness reads the actual target independently of ReturnStatus."""
    require(writer['setup'].get('entityRadius') == 2, 'missing readiness trace')
    main = writer['acceptedMain']
    require(main['y'] == 375 and main['key'] == dict(cellX=-1, cellZ=-1, seed=-8873030937532691034),
            'wrong signed island identity')
    for report in (writer, reader):
        for row in report['observations']:
            if row['why'] not in ('entry-event', 'teleport-event'):
                require('destinationState' not in row, 'unexpected destination witness')
                continue
            state = row['destinationState']
            trip = row['travel']
            target = trip['destination']
            entry = row['why'] == 'entry-event'
            x, _, z = xyz(target)
            require(trip['pending'] is True and trip['readiness'] == 'ready'
                    and state['feet'] == target and (not entry or target == report['approach'])
                    and state['dimension'] == ('skyweave_prison:labyrinth' if entry else 'minecraft:overworld')
                    and (state['chunkX'], state['chunkZ']) == (x // 16, z // 16),
                    'wrong destination witness')
            require(state['visible'] is True and state['entitiesLoaded'] is True
                    and type(state['entityTicking']) is bool, 'destination terrain or entity data missing')


def validate(writer, reader, marker, *, require_readiness=False):
    compare_journey(writer, reader, marker, chamber, ['LANDING_RACE', 'SETTLE'], True)
    if (require_readiness or 'entityRadius' in writer['setup']
            or any('destinationState' in r for report in (writer, reader) for r in report['observations'])):
        destination_states(writer, reader)
    require(writer['setup']['generation'].get('runningLimit') == 2, 'missing paired worker trace')
    require(marker['scenario'] == SCENARIO and marker['acceptedMain'] == writer['acceptedMain'] == reader['acceptedMain'],
            'landing marker belongs to a different main')
    require({'readable-journey-marker', 'supported-main-landing-PrisonVisit'} <= set(writer['checks'])
            and {'same-signed-landing-race', 'visitor-occupied-approved-box-without-redirection',
                 'occupied-return-refused-after-event', 'no-held-return-after-occupation',
                 'occupied-return-rearmed-away-from-trigger', 'fresh-search-rejected-occupied-column',
                 'supported-main-landing-PrisonDiscover', 'discovery-before-visit-joined-after-reopen',
                 'both-native-players-reopened-with-gear'} <= set(reader['checks']), 'missing race evidence')
    visitor, _ = actors(writer, 'REFUSAL')
    feedback(visitor, ['occupied', 'occupied'])
    verify_searches(writer)
    (event, first), (retry, alternate) = verify_searches(reader)
    approved = event['travel']['search']
    x, y, z = xyz(writer['firstLanding'])
    before, after = reader['milestones'][-2:]
    require((x, z) == first[-1] and y == approved['feetY'] and event['landingEvents'] == 0
            and event['playersBefore'] == 0 and event['playersAfter'] == 1
            and before['serverTick'] == after['serverTick'] == event['serverTick']
            and before['discoverer'] == after['discoverer'] == reader['exit'], 'landing occupation outside approval')
    visitor, held = actors(reader, 'OCCUPIED_HOLD')
    rows = [r for r in reader['observations'] if r['why'] in ('end-occupied-hold', 'rearmed-return', 'landing')]
    require([r['why'] for r in rows] == ['end-occupied-hold', 'rearmed-return', 'landing'], 'missing rearm boundary')
    last, away, arrived = rows
    require(visitor['block'] == writer['firstLanding'] and visitor['dimension'] == 'minecraft:overworld'
            and held['serverTick'] == event['serverTick'] == visitor['serverTick']
            and last['phase'] == 'OCCUPIED_HOLD' and last['serverTick'] - held['serverTick'] == 18
            and away['phase'] == 'STEP_OUT' and away['serverTick'] - last['serverTick'] == 3
            and away['serverTick'] < retry['serverTick'] <= arrived['serverTick'], 'wrong hold or release interval')
    for row in (held, last, away):
        state = row['travel']
        feedback(row, ['arrived', 'arrived', 'return_occupied'])
        on_exit = row is not away
        require(row['actor'] == 'PrisonDiscover' and row['dimension'] == 'skyweave_prison:labyrinth'
                and row['visited'] is True and row['discovered'] is True and row['operator'] is False
                and row['landingEvents'] == row['occupiedReturns'] == 1 and row['occupied'] == row['transfers'] == 0
                and row['arrived'] == 2 and row['preparing'] == 3 and state['pending'] is False
                and state['activeTrips'] == state['ticksLeft'] == 0 and state['destination'] == ''
                and state['readiness'] == 'idle' and state['outcome'] == 'occupied' and state['search'] == approved
                and row['block'] == (reader['exit'] if on_exit else reader['approach'])
                and state['contact'] == (reader['exit'] if on_exit else ''), 'held contact retried or redirected')
    require(first[-1] in alternate[:-1] and retry['travel']['search']['total'].get('OCCUPIED', 0) >= 1
            and retry['transfers'] == 0 and arrived['transfers'] == 1 and arrived['arrived'] == 3
            and retry['occupiedReturns'] == arrived['occupiedReturns'] == 1
            and retry['occupied'] == arrived['occupied'] == 0 and retry['preparing'] == arrived['preparing'] == 4,
            'no fresh search excluding occupied landing')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--require-readiness', action='store_true',
                        help='require setup promotion trace and destination entity observations')
    for name in ('writer', 'reader', 'marker'):
        parser.add_argument(name, type=Path)
    args = parser.parse_args()
    try:
        validate(*(json.loads(p.read_bytes()) for p in (args.writer, args.reader, args.marker)),
                 require_readiness=args.require_readiness)
    except (ValueError, OSError, KeyError, TypeError, AttributeError, IndexError) as error:
        parser.error(f'landing race evidence rejected ({error})')
    print('Y73 landing race reports agree. Check process exits and logs separately.')


if __name__ == '__main__':
    main()
