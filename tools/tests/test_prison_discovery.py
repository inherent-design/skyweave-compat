# SPDX-License-Identifier: Apache-2.0
"""Synthetic discovery controls. No game or world data."""
import sys
import unittest
from copy import deepcopy
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import prison_discovery as control
import prison_journey as journey


def pair():
    exit_at, approach, waiting = '213, 97, 726', '215, 97, 726', '211, 97, 726'
    spawn = '-833, 337, -909'
    entry = 'prison enter court 213 97 726'
    ids = dict(session='s', first='a', second='b', profile='p', world='w', entry=entry, scenario='prison-discovery')
    marker = dict(**ids, pid=12, spawn=journey.packed(spawn), exit=journey.packed(exit_at), approach=journey.packed(approach),
                  waiting=journey.packed(waiting))
    common = dict(**ids, main='main', regions=23, constructionVersion=7, returnHeight=97, pinned=True,
                  exit=exit_at, approach=approach, waiting=waiting, visitPosition='1709, 918, 5813',
                  overflightPosition='1709, 998, 5813', skyweave_compat='0.56.0', skyweave_prison='0.2.0',
                  passed=True, actualServerStopped=True, remainingPlayers=0)
    first, other = 'PrisonVisit', 'PrisonDiscover'

    def report(mode, steps, end, checks):
        rows = []
        for phase, tick in steps.items():
            for actor in (first, other):
                row = dict(phase=phase, tick=tick, serverTick=tick, actor=actor, why='phase',
                           visited=False, discovered=False, operator=False, mainCenterLoaded=False,
                           transfers=0, travel=dict(pending=False), dimension='minecraft:overworld', block=spawn)
                if phase in ('DISCOVERY_SAVE', 'DISCOVERY_REOPEN', 'REARM'):
                    row.update(dimension=control.PRISON, block=approach if actor == first else waiting,
                               discovered=actor == other or phase == 'REARM')
                if phase == 'REFUSAL':
                    if actor == first:
                        row.update(refusedEntries=2, occupied=2, preparing=2, entryEvents=1, arrived=0)
                    else:
                        row.update(block=exit_at, dimension=control.PRISON)
                rows.append(row)
        watch = dict(chunkX=106, chunkZ=363, firstTick=1, lastTick=end, polls=end, holderMask=0)
        login = [dict(name='login-'+name, players=i, tick=1, serverTick=1, elapsedMs=i)
                 for i, name in enumerate(('visitor', 'discoverer'))]
        return dict(**common, pid=12 if mode == 'write' else 13, mode=mode, tick=end,
                    phase=list(steps)[-1], trace=[f'{t} {p}' for p, t in steps.items()],
                    observations=rows, remoteWatch=watch, milestones=login, checks=sorted(checks | {
                        'both-native-mock-channels', 'pinned-discovery-control', 'pack-landing-policy'}))

    writer = report('write', dict(LISTING=1, FIRST_ENTRY=31, BLOCKED_ENTRY=45, ENTRY_RACE=49,
                                  REFUSAL=53, SECOND_ENTRY=71, DISCOVERY_SAVE=80), 100, control.WRITER_CHECKS)
    writer.update(spawnOrigin=spawn, listing='prison courts 0 2 housing', suggestion='/'+entry,
                  courtFeedback='Court\n/'+entry)
    reader = report('read', dict(DISCOVERY_REOPEN=1, HELD=21, REARM=39, HELD_AGAIN=42,
                                 RELEASE=60, SPAWN_RECOVERY=63, HOME=80), 100, control.READER_CHECKS)
    reader.update(spawnOrigin=spawn, recovery='prison test return -833 337 -909')
    home, peer = journey.actors(reader, 'HOME')
    home.update(discovered=True, unvisited=2, preparing=1, arrived=1)
    peer.update(discovered=True, dimension=control.PRISON, block=waiting)
    reader['observations'].append(dict(actor=first, phase='SPAWN_RECOVERY', why='spawn-recovery-event',
                                       target='-832.5 337.0 -908.5', serverTick=80, tick=79, visited=False,
                                       mainCenterLoaded=False, block=approach, transfers=0, operator=True,
                                       discovered=True, dimension=control.PRISON,
                                       travel=dict(contact='', pending=True, destination=spawn, readiness='ready')))
    for actor in (first, other):
        writer['observations'].append(dict(actor=actor, phase='LISTING', tick=31, serverTick=31, visited=False,
                                           mainCenterLoaded=False, transfers=0, travel={}, why='spawn-sampled',
                                           block=spawn, dimension='minecraft:overworld', operator=False, discovered=False,
                                           queue=dict(samples=1, batches=2, cells=25, peakQueue=1, refused=0)))
    for why, actor, pos in [('entry-event', first, spawn), ('before-occupying', other, '214, 97, 726'),
                            ('now-occupying', other, approach)]:
        writer['observations'].append(dict(phase='ENTRY_RACE', why=why, serverTick=53, entryEvents=1,
                                           refusedEntries=1, actor=actor, visited=False, mainCenterLoaded=False,
                                           transfers=0, travel={}, block=pos))
    for target, actor, phase, tick, count in [(writer, other, 'REFUSAL', 71, 1), (reader, first, 'HELD', 39, 1),
                                               (reader, first, 'HELD_AGAIN', 60, 2)]:
        target['observations'].append(dict(phase=phase, why='unvisited-held', actor=actor, serverTick=tick,
                                           tick=tick, dimension=control.PRISON, block=exit_at, operator=False,
                                           visited=False, mainCenterLoaded=False, discovered=True, transfers=0,
                                           loadedExit=True, atTrigger=True, unvisited=count,
                                           travel=dict(contact=exit_at, outcome='unvisited', pending=False, activeTrips=0)))
    return writer, reader, marker


def directory_pair():
    writer, reader, marker = pair()
    commands = ['/prison rooms 213 97 726 ' + level for level in ('lower', 'middle', 'upper')]
    for data in (writer, reader, marker):
        data['profile'] = 'cd3fc71a679b3d354ae9bf8dd61efac059591b2f25cd332a7cb877e185ab1396'
    marker['roomDirectory'] = True
    writer['courtFeedback'] += '\n' + commands[0]
    doors = [
        ['Showers  249 55 729', 'Restroom  249 55 742', 'Stacked gallery  249 55 770',
         'Checkpoint  177 55 727', 'Guard room  177 55 739', 'Dormitory  177 55 770'],
        ['Maintenance  249 85 735', 'Laundry  249 85 755', 'Infirmary  249 85 778',
         'Janitorial supplies  177 85 740', 'Mess hall  177 85 760', 'Kitchen  177 85 781'],
        ['Execution chamber  249 115 734', 'Forge  249 115 759', 'Library  249 115 784',
         'Administration  177 115 737', 'Split-level cells  177 115 770'],
    ]
    pages = []
    for command, rows, height in zip(commands, doors, (55, 85, 115), strict=True):
        links = [c for c in commands if c != command]
        floor = command.split()[-1].capitalize()
        labels = '  '.join(c.split()[-1].capitalize() for c in links)
        climb = {55: 'Y55', 85: 'Y55, Y85', 115: 'Y55, Y85, Y115'}[height]
        text = '\n'.join([f'{floor} rooms at Y{height}. Face south at Y49.',
                          'Entry to hall  Hall to entry  ' + labels,
                          'Left stair at 233 49 758  Climb to ' + climb, *rows[:3],
                          'Right stair at 193 49 758  Climb to ' + climb, *rows[3:]])
        pages.append(dict(command=command, links=links, text=text, doors=rows))
    for report in (writer, reader):
        report['checks'].extend(['pinned-directory-review', 'three-read-only-directory-pages',
                                 'chamber-listing-preserved-ledger'])
        report.update(roomPages=deepcopy(pages), courtTurns=0, courtRadius=24)
    return writer, reader, marker


def crossing_pair():
    writer, reader, marker = directory_pair()
    marker['crossingControl'] = True
    writer['checks'].extend(['pinned-crossing-control', 'two-single-use-entries'])
    reader['checks'].extend(['pinned-crossing-control', 'single-use-recovery'])
    journey.actors(writer, 'BLOCKED_ENTRY')[1].update(dimension=control.PRISON, block=writer['approach'])
    journey.actors(reader, 'SPAWN_RECOVERY')[0].update(dimension=control.PRISON, block=writer['approach'],
                                                      discovered=True)
    for report, before, after, slot in [(writer, 'FIRST_ENTRY', 'BLOCKED_ENTRY', 1),
                                         (writer, 'SECOND_ENTRY', 'DISCOVERY_SAVE', 0),
                                         (reader, 'SPAWN_RECOVERY', 'HOME', 0)]:
        origin = journey.actors(report, before)[slot]
        dest = journey.actors(report, after)[slot]
        origin['operator'] = True
        row = dict(origin, why='crossing-control', tick=dest['tick']-1, serverTick=dest['serverTick'],
                   alive=True, passenger=False, vehicle=False, removed=False, spectator=False, voidAttempted=True,
                   position=origin['block'], afterPosition=origin['block'], after=origin['dimension'],
                   repeatDenied=True, directDenied=True, to=dest['dimension'], target=dest['block'],
                   travel=dict(pending=False, activeTrips=0))
        report['observations'].append(row)
    return writer, reader, marker


def feedback_pair():
    writer, reader, marker = crossing_pair()
    for doc in (writer, reader):
        replies = []
        events = doc['observations']
        for held in [r for r in events if r['why'] == 'unvisited-held']:
            replies.append('travel.visit_required' if replies else 'travel.unvisited')
            query = dict(held, why='ask-status', expectedReply='discovered', tick=held['tick']-8,
                         serverTick=held['serverTick']-8, exitReplies=replies.copy(), peerExitReplies=[])
            events.insert(events.index(held), query)
            replies.append('status.discovered')
            held.update(exitReplies=replies.copy(), peerExitReplies=[])
        final = journey.actors(doc, doc['phase'])[int(doc is writer)]
        events.append(dict(final, why='feedback-complete', tick=doc['tick'], serverTick=doc['tick'],
                           unvisited=len(replies)//2, exitReplies=replies.copy(), peerExitReplies=[],
                           travel=dict(activeTrips=0, pending=False, contact='')))
    return writer, reader, marker


def late_pair():
    writer, reader, marker = feedback_pair()
    marker['lateOccupant'] = True
    for doc in (writer, reader):
        doc['checks'].extend(['pinned-late-occupant', 'three-private-guides'])
        doc.update(guidePackets=3, peerGuidePackets=0)
    writer['checks'].extend(['new-occupant-rechecked-after-native-travel',
                             'no-respawn-or-position-on-late-refusal', 'fresh-entry-after-late-refusal'])
    writer['trace'].insert(4, '51 TRAVEL_RACE')
    for row in writer['observations']:
        if row['why'] in ('entry-event', 'before-occupying', 'now-occupying'):
            row['serverTick'] = 51
    refused, peer = journey.actors(writer, 'REFUSAL')
    refused.update(entryEvents=2, refusedEntries=3, preparing=3, occupied=3,
                   travel=dict(pending=False, activeTrips=0), position=writer['spawnOrigin'],
                   acks=1, respawns=0, changingDimension=False)
    journey.actors(writer, 'DISCOVERY_SAVE')[0].update(preparing=4, arrived=1, occupied=3, respawns=1, acks=2)
    visitor = dict(refused, phase='TRAVEL_RACE', tick=51, serverTick=51,
                   entryEvents=1, refusedEntries=2, occupied=2, operator=True,
                   alive=True, passenger=False, vehicle=False, spectator=False, removed=False,
                   travel=dict(pending=True, activeTrips=1, readiness='ready', destination=writer['approach']))
    other = dict(visitor, actor=peer['actor'], operator=False, block='214, 97, 726', dimension=control.PRISON,
                 travel=dict(pending=False, activeTrips=0))
    row = dict(visitor, entryEvents=2, tick=52, serverTick=53,
               destinationState=dict(feet=writer['approach'], dimension=control.PRISON,
                                     visible=True, entitiesLoaded=True, chunkX=13, chunkZ=45))
    before = dict(other, tick=52, serverTick=53, entryEvents=2, why='late-before')
    writer['observations'].extend([
        visitor, other, dict(row, why='late-command'),
        dict(row, why='late-travel', to=control.PRISON, cancelled=False, travel=other['travel']),
        before, dict(before, why='late-occupant', block=writer['approach'])])
    return writer, reader, marker


class LateOccupant(unittest.TestCase):
    def test_native_event_cannot_move_the_visitor_onto_a_late_occupant(self):
        control.validate(*late_pair(), require_late=True, require_feedback=True)
        with self.assertRaisesRegex(ValueError, 'late occupant'):
            control.validate(*feedback_pair(), require_late=True)
        for i, values in [
            (-4, dict(travel=dict(pending=False, activeTrips=0))),
            (-3, dict(cancelled=True)), (-3, dict(to='minecraft:overworld')),
            (-3, dict(acks=2)), (-3, dict(respawns=1)), (-3, dict(position='moved')),
            (-3, dict(travel=dict(pending=True, activeTrips=1))),
            (-2, dict(block='215, 97, 726')), (-1, dict(block='214, 97, 726')),
            (-1, dict(actor='PrisonVisit')), (-1, dict(serverTick=54)),
        ]:
            w, r, m = late_pair()
            w['observations'][i].update(values)
            with self.subTest(values=values), self.assertRaises(ValueError):
                control.validate(w, r, m)

    def test_cannot_mix_clips_lose_readiness_or_omit_the_recovery(self):
        for change in (lambda w, r, m: m.pop('lateOccupant'),
                       lambda w, r, m: w['observations'].pop(-2),
                       lambda w, r, m: r.update(peerGuidePackets=1),
                       lambda w, r, m: w.update(guidePackets=2),
                       lambda w, r, m: r['checks'].remove('pinned-late-occupant'),
                       lambda w, r, m: w['observations'][-3]['destinationState'].update(entitiesLoaded=False),
                       lambda w, r, m: journey.actors(w, 'DISCOVERY_SAVE')[0].update(arrived=0),
                       lambda w, r, m: journey.actors(w, 'DISCOVERY_SAVE')[0].update(respawns=2),
                       lambda w, r, m: journey.actors(w, 'REFUSAL')[0].update(occupied=2)):
            data = late_pair()
            change(*data)
            with self.assertRaises(ValueError):
                control.validate(*data)

    def test_construction_eight_needs_an_independent_same_court_pair(self):
        from unittest.mock import patch
        w, r, m = late_pair()
        for doc in (w, r, m):
            doc['profile'] = '8'*64
        for doc in (w, r):
            doc['constructionVersion'] = 8
            doc['checks'].append('wall-tank-construction-eight')
        proof = dict(seed=42, constructionVersion=8, profile=w['profile'], construction7Profile=control.PROFILE_7,
                     returnSurvey={'97': dict(exit=w['exit'], turns=0, radius=24)},
                     doorWalks={'hall-97': dict(page=w['roomPages'][0]['text'])})
        pair = [proof, deepcopy(proof)]
        with self.assertRaises(ValueError):
            control.validate(w, r, m)
        with patch.object(control, 'compare') as compare:
            control.validate(w, r, m, wall_tanks=pair)
            compare.assert_called_once_with(*pair, require_hints=True)
            for field in ('profile', 'construction7Profile', 'seed'):
                with self.assertRaises(ValueError):
                    control.validate(w, r, m, wall_tanks=[proof, dict(proof, **{field: 'bad'})])
            for doc in (w, r):
                doc['courtRadius'] = 16
            with self.assertRaisesRegex(ValueError, 'different construction'):
                control.validate(w, r, m, wall_tanks=pair)


class Feedback(unittest.TestCase):
    def test_distinguishes_first_contact_repeat_and_query_on_both_launches(self):
        control.validate(*feedback_pair(), require_crossings=True, require_feedback=True)
        with self.assertRaises(ValueError):
            control.validate(*crossing_pair(), require_feedback=True)
        w, _, m = crossing_pair()
        _, r, _ = feedback_pair()
        with self.assertRaises(ValueError):
            control.validate(w, r, m)

    def test_rejects_wrong_actor_packet_or_contact(self):
        for change in (dict(unvisited=1), dict(peerExitReplies=['status.discovered']),
                       dict(exitReplies=['travel.unvisited', 'status.discovered', 'travel.unvisited']),
                       dict(exitReplies=['travel.unvisited', 'status.discovered', 'travel.visit_required_paused']),
                       dict(tick=53, serverTick=53), dict(expectedReply='eligible'), dict(atTrigger=False),
                       dict(operator=True), dict(actor='PrisonDiscover')):
            w, r, m = feedback_pair()
            query = [row for row in r['observations'] if row['why'] == 'ask-status'][-1]
            query.update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                control.validate(w, r, m)

    def test_late_reply_cannot_hide_in_recovery_or_restart(self):
        for index in (0, 1):
            data = feedback_pair()
            data[index]['observations'][-1]['exitReplies'].append('status.discovered')
            with self.assertRaises(ValueError):
                control.validate(*data)


class Crossing(unittest.TestCase):
    def test_gate_requires_both_entries_and_recovery(self):
        control.validate(*crossing_pair(), require_crossings=True)
        with self.assertRaisesRegex(ValueError, 'crossing marker'):
            control.validate(*directory_pair(), require_crossings=True)
        for change in (lambda w, r, m: w['observations'].pop(),
                       lambda w, r, m: r['observations'].append(r['observations'][-1]),
                       lambda w, r, m: r['checks'].remove('single-use-recovery'),
                       lambda w, r, m: m.pop('crossingControl')):
            data = crossing_pair()
            change(*data)
            with self.assertRaisesRegex(ValueError, 'crossing'):
                control.validate(*data)

    def test_nested_calls_cannot_move_or_borrow_another_arrival(self):
        for changes in [dict(directDenied=False), dict(repeatDenied=False), dict(operator=False),
                        dict(voidAttempted=False), dict(passenger=True), dict(removed=True),
                        dict(after=control.PRISON), dict(afterPosition='moved'), dict(target='99, 2, 1'),
                        dict(actor='PrisonDiscover'), dict(serverTick=74), dict(to='minecraft:overworld'),
                        dict(travel=dict(pending=True, activeTrips=1))]:
            data = crossing_pair()
            data[0]['observations'][-1].update(changes)
            with self.subTest(changes=changes), self.assertRaisesRegex(ValueError, 'crossing authority'):
                control.validate(*data)


class Directory(unittest.TestCase):
    def test_seventeen_doors_and_cold_links(self):
        control.validate(*directory_pair(), require_rooms=True)
        with self.assertRaisesRegex(ValueError, 'directory marker'):
            control.validate(*pair(), require_rooms=True)
        data = directory_pair()
        data[1]['roomPages'][0]['links'].reverse()
        with self.assertRaisesRegex(ValueError, 'restart'):
            control.validate(*data)

    def test_matching_reports_still_need_true_directions(self):
        for change in (lambda r: r.update(courtRadius=16), lambda r: r.update(courtTurns=2),
                       lambda r: r['checks'].remove('three-read-only-directory-pages'),
                       lambda r: r['roomPages'][1]['doors'].pop(),
                       lambda r: r['roomPages'][1].update(command='/prison enter court 213 97 726'),
                       lambda r: r['roomPages'][0]['links'].reverse(),
                       lambda r: r['roomPages'][2]['doors'].__setitem__(1, 'Infirmary  249 115 759')):
            data = directory_pair()
            for report in data[:2]:
                change(report)
            with self.subTest(change=change), self.assertRaises(ValueError):
                control.validate(*data)

    def test_same_error_in_door_and_display_is_rejected(self):
        for replacement in ('Maintenance  249 84 735', 'Maintenance  177 85 735', 'Kitchen  249 85 735'):
            data = directory_pair()
            for report in data[:2]:
                page = report['roomPages'][1]
                page['text'] = page['text'].replace(page['doors'][0], replacement)
                page['doors'][0] = replacement
            with self.assertRaisesRegex(ValueError, 'wrong room'):
                control.validate(*data)


class Discovery(unittest.TestCase):
    def test_control_cannot_qualify_island_return(self):
        reports = pair()
        control.validate(*reports)
        with self.assertRaises((KeyError, ValueError)):
            journey.validate(*reports)

    def test_remote_holders_and_missing_polls(self):
        for key, value in [('holderMask', 16), ('chunkZ', 364), ('polls', 99), ('firstTick', 2)]:
            reports = pair()
            reports[0]['remoteWatch'][key] = value
            with self.subTest(key=key), self.assertRaisesRegex(ValueError, 'target observation'):
                control.validate(*reports)

    def test_disabled_and_overloaded_visit_detection(self):
        for key, value in [('batches', 0), ('samples', 0), ('cells', 33), ('peakQueue', 9), ('refused', 1)]:
            writer, reader, marker = pair()
            sampled = [r for r in writer['observations'] if r['why'] == 'spawn-sampled']
            sampled[1]['queue'][key] = value
            with self.subTest(key=key), self.assertRaisesRegex(ValueError, 'detector'):
                control.validate(writer, reader, marker)

    def test_mixed_marker_and_fresh_process(self):
        for index, key, value in [(2, 'landing', 0), (2, 'approach', 0), (1, 'profile', 'different'),
                                  (0, 'setup', {}), (1, 'pid', 12), (1, 'remainingPlayers', 1),
                                  (1, 'actualServerStopped', False), (0, 'suggestion', '/prison enter')]:
            reports = pair()
            reports[index][key] = value
            with self.subTest(key=key), self.assertRaises(ValueError):
                control.validate(*reports)

    def test_discovery_does_not_start_search_or_leak_credits(self):
        for change in [dict(visited=True), dict(mainCenterLoaded=True), dict(transfers=1),
                       dict(discovered=False), dict(operator=True), dict(unvisited=3), dict(atTrigger=False),
                       dict(travel=dict(search={})), dict(why='teleport-event')]:
            reports = pair()
            reports[1]['observations'][-1].update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                control.validate(*reports)

    def test_recovery_needs_exact_saved_spawn_and_scoped_permission(self):
        for change in [dict(operator=False), dict(block='213, 97, 726'), dict(target='1709.5 918 5813.5')]:
            writer, reader, marker = pair()
            event = next(row for row in reader['observations'] if row['why'] == 'spawn-recovery-event')
            event.update(change)
            with self.assertRaisesRegex(ValueError, 'recovery event'):
                control.validate(writer, reader, marker)
        writer, reader, marker = pair()
        journey.actors(reader, 'HOME')[0]['operator'] = True
        with self.assertRaisesRegex(ValueError, 'authority'):
            control.validate(writer, reader, marker)

    def test_race_and_personal_state_are_required(self):
        for index, phase, change in [(0, 'REFUSAL', dict(occupied=1)),
                                     (0, 'DISCOVERY_SAVE', dict(discovered=True)),
                                     (1, 'DISCOVERY_REOPEN', dict(block='211, 97, 726')),
                                     (1, 'REARM', dict(block='213, 97, 726'))]:
            reports = pair()
            journey.actors(reports[index], phase)[0].update(change)
            with self.subTest(phase=phase), self.assertRaises(ValueError):
                control.validate(*reports)
        writer, reader, marker = pair()
        writer['observations'] = [r for r in writer['observations'] if r['why'] != 'now-occupying']
        with self.assertRaisesRegex(ValueError, 'entry race'):
            control.validate(writer, reader, marker)


if __name__ == '__main__':
    unittest.main()
