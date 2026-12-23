# SPDX-License-Identifier: Apache-2.0
"""Synthetic signed coordinates and event boundaries. No saved player data."""

from copy import deepcopy
import unittest

from test_prison_generation import traced
from test_prison_journey import pair
import prison_journey as journey
import prison_landing_race as race


def search(alternate=False):
    reasons = dict(BOUNDS=256, READY=1)
    if alternate:
        reasons.update(OCCUPIED=1, COLLISION=1)
    return dict(centers=[dict(x=-1115, z=-1361), dict(x=-1051, z=-1297)], chunks=2,
                originalSize=33, original=dict(BOUNDS=33), total=reasons, examined=259 if alternate else 257,
                previews=3, batches=20, maxBatchSize=16, totalNanos=400, maxBatchNanos=50,
                selected=dict(x=-1051, z=-1298 if alternate else -1297), feetY=408)


def messages(*outcomes):
    keys = ['skyweave_prison.authoring.result']
    for outcome in outcomes:
        keys.extend(['skyweave_prison.travel.preparing', 'skyweave_prison.travel.' + outcome])
    return '[' + ', '.join(keys) + ']'


def reports():
    writer, reader, marker = pair()
    visit, high = '-1115, 520, -1361', '-1115, 600, -1361'
    first, second = '-1051, 408, -1297', '-1051, 408, -1298'
    door, approach, waiting = '-140, 73, -171', '-138, 73, -171', '-142, 73, -171'
    positions = {writer['visitPosition']: visit, writer['overflightPosition']: high, writer['firstLanding']: first,
                 writer['exit']: door, writer['approach']: approach, writer['waiting']: waiting,
                 '214, 97, 726': '-139, 73, -171', '1710, 918, 5813': '-1051, 520, -1297'}
    main = dict(key=dict(cellX=-1, cellZ=-1, seed=42), x=-1115, y=390, z=-1361,
                minX=-1215, maxX=-1015, minZ=-1461, maxZ=-1261, minY=300, maxY=500)
    for data in (writer, reader, marker):
        data.update(profile=race.PROFILE, scenario=race.SCENARIO, acceptedMain=deepcopy(main),
                    entry='prison enter court -140 73 -171')
    marker.update(exit=journey.packed(door), landing=journey.packed(first), waiting=journey.packed(waiting))
    for data in (writer, reader):
        data.update(regions=2, returnHeight=73, exit=door, approach=approach, waiting=waiting,
                    visitPosition=visit, overflightPosition=high)
        data['checks'].extend(['signed-middle-island', 'pack-landing-policy', 'both-native-mock-channels',
                               'arrived-at-approved-column'])
        for row in data['milestones'] + data['observations']:
            for key in ('block', 'visitor', 'discoverer'):
                if key in row:
                    row[key] = positions.get(row[key], row[key])
    writer.update(firstLanding=first, listing='prison courts -1 -1 housing',
                  suggestion='/' + marker['entry'], courtFeedback='/' + marker['entry'])
    writer['setup'].update(visit=visit, overflight=high, chunkX=-70, chunkZ=-86)
    journey.actors(writer, 'REFUSAL')[0].update(occupied=2, occupiedReturns=0, arrived=0, preparing=2,
                                               messages=messages('occupied', 'occupied'))
    traced(writer)
    writer['setup']['generation']['runningLimit'] = 2
    writer['checks'].extend(['readable-journey-marker', 'supported-main-landing-PrisonVisit'])
    reader['checks'].extend(['same-signed-landing-race', 'visitor-occupied-approved-box-without-redirection',
                             'occupied-return-refused-after-event', 'no-held-return-after-occupation',
                             'occupied-return-rearmed-away-from-trigger', 'fresh-search-rejected-occupied-column',
                             'supported-main-landing-PrisonDiscover', 'discovery-before-visit-joined-after-reopen',
                             'both-native-players-reopened-with-gear'])
    reader['secondLanding'] = second
    for row in reader['milestones'][-2:]:
        row.update(discoverer=door)

    def contact(row, tick):
        return dict(why='phase', actor=row['actor'], phase=row['phase'], operator=False,
                    serverTick=tick, block=door, travel=dict(pending=False))

    def update(row, tick, alternate):
        arrival = row['why'] == 'landing'
        row.update(alive=True, spectator=False, removed=False, loadedExit=True, atTrigger=not arrival,
                   serverTick=tick, occupied=0, occupiedReturns=int(alternate), preparing=4 if alternate else 3,
                   transfers=int(arrival), arrived=3 if arrival else 2, landingEvents=int(alternate),
                   target=f'-1050.5 408.0 {-1297.5 if alternate else -1296.5}',
                   block=(second if alternate else first) if arrival else door)
        row['travel'].update(search=search(alternate), activeTrips=int(not arrival),
                             ticksLeft=0 if arrival else 67, readiness='idle' if arrival else 'ready',
                             destination='' if arrival else second if alternate else first,
                             policy=dict(reach=64, additionalChunks=3), contact=door)
        return row

    events = []
    for tick, row in zip((140, 177, 232), writer['observations'][-6:-3], strict=True):
        events.extend([contact(row, tick - 34), update(row, tick, False)])
    arrival = update(writer['observations'][-3], 232, False)
    arrival.update(occupied=2, preparing=6, arrived=2,
                   messages=messages('occupied', 'occupied', 'arrived', 'denied', 'cancelled', 'arrived'))
    writer['observations'][-6:-3] = events
    retry, arrived = reader['observations'][-2:]
    event = update(deepcopy(retry), 110, False)
    event.update(phase='LANDING_RACE', playersBefore=0, playersAfter=1)
    held = deepcopy(event)
    held.update(why='phase', phase='OCCUPIED_HOLD', occupiedReturns=1, landingEvents=1,
                messages=messages('arrived', 'arrived', 'return_occupied'))
    held['travel'].update(outcome='occupied', pending=False, activeTrips=0, readiness='idle',
                          ticksLeft=0, destination='')
    visitor = dict(held, actor='PrisonVisit', block=first, dimension='minecraft:overworld')
    last = dict(held, why='end-occupied-hold', serverTick=128)
    away = dict(last, why='rearmed-return', serverTick=131, block=approach, phase='STEP_OUT',
                travel=dict(last['travel'], contact=''))
    reader['observations'][-2:] = [contact(event, 76), event, visitor, held, last, away, contact(retry, 131),
                                   update(retry, 165, True), update(arrived, 175, True)]
    arrived.update(messages=messages('arrived', 'arrived', 'return_occupied', 'arrived'))
    return writer, reader, marker


class LandingRace(unittest.TestCase):
    def test_extended_ticket_matches_the_consumed_provider_result(self):
        main = reports()[0]['acceptedMain']
        trail = [dict(column=dict(x=x, z=z), dry=i == 2, queueNanos=1, providerNanos=7)
                 for i, (x, z) in enumerate([(-1099, -1361), (-1115, -1329), (-1051, -1297)])]
        result = dict(search(), predictions=trail)
        self.assertEqual(race.search_path(main, result)[-1], (-1051, -1297))
        trail[0]['lastStep'] = 'OWNER'
        trail[1]['lastStep'] = 'OCEAN'
        with self.assertRaisesRegex(ValueError, 'incomplete outward'):
            race.search_path(main, result)
        for step in ('EXTERIOR', 'COLUMN', 'OCEAN'):
            trail[-1]['lastStep'] = step
            with self.subTest(step=step), self.assertRaisesRegex(ValueError, 'incomplete outward'):
                race.search_path(main, result)
        trail[-1]['lastStep'] = 'RIVER'
        self.assertEqual(race.search_path(main, result)[-1], (-1051, -1297))
        for change in (dict(predictions=trail[:-1]), dict(predictions=trail[::-1]),
                       dict(predictions=[dict(trail[0], dry=True), *trail[1:]]),
                       dict(predictions=trail[:2]+[dict(trail[2], dry=False)]),
                       dict(predictions=trail[:2]+[dict(trail[2], providerNanos=0)]),
                       dict(pending=trail[-1]['column'])):
            with self.subTest(change=change), self.assertRaises(ValueError):
                race.search_path(main, dict(result, **change))

    def test_cold_prefix_and_modified_center_recovery(self):
        main = reports()[0]['acceptedMain']
        home, far = search()['centers']
        hints = [dict(column=c, dry=c == far)
                 for c in (home, dict(x=-1099, z=-1361), dict(x=-1115, z=-1329), far)]
        first = dict(search(), priority=hints, previews=4, centers=[far], chunks=1, examined=1,
                     batches=5, maxBatchSize=1, totalNanos=200, total=dict(READY=1), original={})
        self.assertEqual(race.search_path(main, first), [(-1051, -1297)])
        # The far chunk starts at -1056,-1312. Reach 64 clips both axes.
        size = 6*16
        restored = dict(first, centers=[far, home], chunks=2, examined=size+1, selected=home,
                        maxBatchSize=16, batches=4+size//16+1, total=dict(WET=size, READY=1),
                        original=dict(READY=1))
        path = race.search_path(main, restored)
        self.assertEqual(path[-1], (-1115, -1361))
        self.assertEqual(len(path), size+1)
        for change in (dict(batches=5), dict(previews=3), dict(original={}),
                       dict(centers=[far, dict(x=-1131, z=-1361)])):
            with self.assertRaises(ValueError):
                race.search_path(main, dict(restored, **change))

    def test_negative_first_sweep_preserves_remaining_ray_order(self):
        main = reports()[0]['acceptedMain']
        home = search()['centers'][0]
        hints = [dict(column=dict(x=x, z=z), dry=False)
                 for x, z in [(-1115, -1361), (-1099, -1361), (-1115, -1329), (-1051, -1297)]]
        west = dict(x=-1131, z=-1361)
        found = dict(search(), priority=hints, previews=5, centers=[home, west], selected=west, batches=22)
        self.assertEqual(race.search_path(main, found)[-1], (-1131, -1361))
        trail = [dict(h, queueNanos=1, providerNanos=3) for h in hints+[dict(column=west, dry=True)]]
        self.assertEqual(race.search_path(main, dict(found, predictions=trail))[-1], (-1131, -1361))
        with self.assertRaises(ValueError):
            race.search_path(main, dict(found, predictions=trail[:-1]))
        for change in (dict(priority=hints[:-1]), dict(previews=4), dict(batches=25),
                       dict(priority=[dict(hints[0], dry=True), *hints[1:]])):
            with self.assertRaises(ValueError):
                race.search_path(main, dict(found, **change))

    def test_signed_control_cannot_substitute_for_upper_pair(self):
        data = reports()
        race.validate(*data)
        with self.assertRaisesRegex(ValueError, 'upper chamber'):
            journey.validate(*data)
        with self.assertRaisesRegex(ValueError, 'middle chamber'):
            race.validate(*pair())

    def test_signed_ticket_order_and_clipped_candidates(self):
        main = reports()[0]['acceptedMain']
        path = race.search_path(main, search(True))
        self.assertEqual(path[0], (-1115, -1361))
        self.assertEqual(path[-3:], [(-1051, -1297), (-1052, -1297), (-1051, -1298)])
        self.assertEqual(len(set(path)), 259)
        for change in (dict(originalSize=34), dict(examined=257), dict(previews=4),
                       dict(centers=[dict(x=-1115, z=-1361), dict(x=-1050, z=-1297)]),
                       dict(maxBatchSize=15), dict(batches=9), dict(batches=19), dict(batches=21),
                       dict(maxBatchNanos=19), dict(total=dict(BOUNDS=257, READY=1)),
                       dict(feetY=502), dict(original=dict(WET=33))):
            with self.subTest(change=change), self.assertRaises(ValueError):
                race.search_path(main, dict(search(True), **change))

    def test_clipped_preview_does_not_cost_a_batch(self):
        # Clip the south and southeast previews at the edge of the home
        # chunk. Only the east preview needs to yield before going west.
        main = dict(reports()[0]['acceptedMain'], maxZ=-1361)
        west = dict(x=-1131, z=-1361)
        east = dict(x=-1099, z=-1361)
        one = search()
        one.update(previews=1, selected=east, centers=[one['centers'][0], east], batches=18)
        race.search_path(main, one)
        one.update(previews=4, selected=west, centers=[one['centers'][0], west], batches=19)
        race.search_path(main, one)
        with self.assertRaises(ValueError):
            race.search_path(main, dict(one, batches=21))

    def test_instant_center_and_all_three_extra_tickets(self):
        main = reports()[0]['acceptedMain']
        home, last = search()['centers']
        instant = dict(search(), selected=home, centers=[home], previews=0, chunks=1, examined=1,
                       original=dict(READY=1), total=dict(READY=1), maxBatchSize=1, batches=1, totalNanos=50)
        self.assertEqual(race.search_path(main, instant), [(-1115, -1361)])
        all_centers = [home, dict(x=-1099, z=-1361), dict(x=-1115, z=-1329), last]
        full = dict(search(), centers=all_centers, chunks=4, examined=769,
                    batches=50, total=dict(BOUNDS=768, READY=1))
        self.assertEqual(len(race.search_path(main, full)), 769)
        with self.assertRaises(ValueError):
            race.search_path(main, dict(full, batches=52))

    def test_one_deadline_across_all_search_tickets(self):
        for change in (dict(ticksLeft=100), dict(ticksLeft=66), dict(destination='-1051, 408, -1297')):
            data = reports()
            data[1]['observations'][-2]['travel'].update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                race.validate(*data)
        data = reports()
        data[1]['observations'][-2]['travel']['ticksLeft'] = 82
        data[1]['observations'][-2]['serverTick'] = 150
        with self.assertRaisesRegex(ValueError, 'cadence'):
            race.validate(*data)
        data = reports()
        data[1]['observations'][-3]['serverTick'] = 130
        data[1]['observations'][-2]['travel']['ticksLeft'] = 66
        with self.assertRaisesRegex(ValueError, 'release interval'):
            race.validate(*data)

    def test_packet_history_must_agree_with_server_counts(self):
        for index, outcomes in [(-1, ('arrived', 'arrived', 'arrived', 'return_occupied')),
                                (-5, ('arrived', 'arrived', 'occupied')),
                                (-6, ('arrived', 'arrived', 'return_occupied', 'return_timeout'))]:
            data = reports()
            data[1]['observations'][index]['messages'] = messages(*outcomes)
            with self.subTest(index=index), self.assertRaisesRegex(ValueError, 'feedback order'):
                race.validate(*data)
        data = reports()
        data[0]['observations'][-3]['arrived'] = 3
        with self.assertRaisesRegex(ValueError, 'feedback counters'):
            race.validate(*data)

    def test_bad_markers_or_setup_cannot_pass(self):
        for change in (lambda w, r, m: m['acceptedMain']['key'].update(seed=43),
                       lambda w, r, m: w['setup'].update(chunkZ=-85),
                       lambda w, r, m: w['setup'].pop('generation'),
                       lambda w, r, m: w.update(listing='prison courts 0 0 housing'),
                       lambda w, r, m: r['milestones'][-1].update(serverTick=111)):
            data = reports()
            change(*data)
            with self.assertRaises(ValueError):
                race.validate(*data)

    def test_event_occupancy_hold_release_and_fresh_search_are_all_required(self):
        for index, fields in ((-8, dict(playersBefore=1)), (-8, dict(playersAfter=0)),
                              (-7, dict(block='-1051, 520, -1297')), (-6, dict(occupied=1)),
                              (-6, dict(occupiedReturns=0)),
                              (-5, dict(preparing=4)), (-5, dict(serverTick=127)),
                              (-4, dict(block='-140, 73, -171')), (-2, dict(operator=True)),
                              (-1, dict(transfers=2))):
            data = reports()
            data[1]['observations'][index].update(fields)
            with self.subTest(index=index, fields=fields), self.assertRaises(ValueError):
                race.validate(*data)
        # Both account for 259 columns. Only the pair knows that one
        # particular candidate was occupied throughout the second search.
        for reasons in (dict(BOUNDS=258, READY=1), dict(BOUNDS=256, COLLISION=2, READY=1)):
            data = reports()
            for row in data[1]['observations'][-2:]:
                row['travel']['search']['total'] = reasons
            with self.assertRaisesRegex(ValueError, 'fresh search'):
                race.validate(*data)
