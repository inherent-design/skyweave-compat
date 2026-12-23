# SPDX-License-Identifier: Apache-2.0
"""Verify refusal and discovery at an unvisited upper chamber. No return verdict."""

import argparse
import json
from pathlib import Path

from prison_doors import SLOTS, compare
from prison_journey import actors, command_root, entry_race, identity, milestones, packed, require, upper_chamber, xyz


PROFILE_7 = 'cd3fc71a679b3d354ae9bf8dd61efac059591b2f25cd332a7cb877e185ab1396'
WRITE = 'LISTING FIRST_ENTRY BLOCKED_ENTRY ENTRY_RACE REFUSAL SECOND_ENTRY DISCOVERY_SAVE'
READ = 'DISCOVERY_REOPEN HELD REARM HELD_AGAIN RELEASE SPAWN_RECOVERY HOME'
WRITER_CHECKS = {
    'both-at-spawn-without-target-progress', 'both-visit-detectors-active-at-spawn', 'court-entry-requires-operator',
    'wrong-floor-and-adjacent-position-refused-without-progress', 'chamber-listing-preserved-ledger',
    'unique-entry-in-court-feedback', 'entry-suggested-without-execution',
    'occupied-entry-refused-before-event', 'new-occupant-rechecked-after-entry-event',
    'held-unvisited-refused-once', 'no-search-for-unvisited-exit', 'clear-entry-without-discovery',
    'stable-opposite-sides-with-gear', 'readable-discovery-marker', 'supported-spawn-before-entry',
}
READER_CHECKS = {
    'only-second-discovered-before-login', 'reopened-opposite-sides-with-gear',
    'first-personal-discovery-after-reopen', 'leaving-cleared-contact',
    'one-fresh-refusal', 'repeated-discovery-kept-ledger', 'recovery-requires-operator-after-release',
    'one-authorized-spawn-recovery', 'stable-recovery-without-island-visit',
}
PRISON = 'skyweave_prison:labyrinth'


def timeline(report, stages, checks):
    watch = report['remoteWatch']
    start, end = watch['firstTick'], watch['lastTick']
    require(report['scenario'] == 'prison-discovery' and 'setup' not in report
            and 'firstLanding' not in report and 'secondLanding' not in report, 'mixed journey evidence')
    require((watch['chunkX'], watch['chunkZ']) == (106, 363) and watch['holderMask'] == 0
            and watch['polls'] == end - start + 1 == report['tick'] and 0 < report['tick'] <= 1600,
            'incomplete target observation')
    require(checks | {'pinned-discovery-control', 'both-native-mock-channels', 'pack-landing-policy'}
            <= set(report['checks']), 'missing discovery checks')
    login = milestones(report, 'login-visitor login-discoverer', [0, 1])
    require(all(m['serverTick'] == start for m in login), 'missing pre-login observation')
    phases = stages.split()
    steps = report['trace']
    require([s.split()[1] for s in steps] == phases and report['phase'] == phases[-1], 'phase order')
    ticks = [int(s.split()[0]) for s in steps] + [report['tick']]
    require(ticks[0] == 1 and all(0 < b-a <= 220 for a, b in zip(ticks, ticks[1:])), 'phase bounds')
    for phase, tick in zip(phases, ticks):
        pair = actors(report, phase)
        require(all(row['tick'] == tick and row['serverTick'] == start+tick-1 for row in pair),
                'inconsistent actor observations')
    for row in report['observations']:
        require(row['phase'] in phases and start <= row['serverTick'] <= end and row['visited'] is False
                and row['mainCenterLoaded'] is False and row['transfers'] == 0
                and row['why'] not in ('landing', 'teleport-event') and row['travel'].get('search') is None,
                'unexpected target access')
    return dict(zip(phases, ticks))


def refusal(report, steps, phases, actor):
    rows = [row for row in report['observations'] if row['why'] == 'unvisited-held']
    require([row['phase'] for row in rows] == phases, 'missing held observation')
    for count, row in enumerate(rows, 1):
        travel = row['travel']
        require(row['actor'] == actor and row['dimension'] == PRISON and row['operator'] is False
                and row['tick'] == steps[row['phase']] + 18 and row['discovered'] is True
                and row['unvisited'] == count and row['atTrigger'] is True and row['loadedExit'] is True
                and row['block'] == travel['contact'] == report['exit'] and travel['outcome'] == 'unvisited'
                and travel['pending'] is False and travel['activeTrips'] == 0,
                'invalid refusal or repeated message')


def feedback(report, steps, phases, actor):
    """Check packets drained from the two connections before and after each private query."""
    events = [r for r in report['observations'] if r['why'] in ('ask-status', 'unvisited-held', 'feedback-complete')]
    require([r['why'] for r in events] == ['ask-status', 'unvisited-held'] * len(phases) + ['feedback-complete'],
            'missing or duplicate feedback observation')
    expected = []
    for index, row in enumerate(events):
        require(row['actor'] == actor and row['peerExitReplies'] == [] and row['operator'] is False
                and row['discovered'] is True and row['travel']['pending'] is False
                and row['travel']['activeTrips'] == 0
                and row['serverTick'] == report['remoteWatch']['firstTick'] + row['tick'] - 1,
                'wrong feedback owner, authority or clock')
        if row['why'] == 'feedback-complete':
            require(row['phase'] == report['phase'] and row['tick'] == report['tick']
                    and row['travel']['contact'] == '', 'missing feedback after release')
        elif row['why'] == 'ask-status':
            phase = phases[index // 2]
            require(row['phase'] == phase and row['tick'] == steps[phase]+10
                    and row['expectedReply'] == 'discovered' and row['dimension'] == PRISON
                    and row['block'] == row['travel']['contact'] == report['exit']
                    and row['loadedExit'] is row['atTrigger'] is True and row['travel']['outcome'] == 'unvisited',
                    'status outside the held refusal')
            expected.append('travel.unvisited' if index == 0 else 'travel.visit_required')
        else:
            expected.append('status.discovered')
        require(row['exitReplies'] == expected and row['unvisited'] == (len(expected)+1)//2,
                'wrong refusal or query reply sequence')


def directory(writer, reader, marker, profile=PROFILE_7):
    """Reconstruct the fixed door slots independently of the server's signed transforms."""
    require(marker.get('roomDirectory') is True
            and writer['profile'] == profile,
            'missing directory marker or wrong profile')
    for field in ('courtRadius', 'courtTurns', 'roomPages'):
        require(writer[field] == reader[field], 'directory changed across restart')
    for report in (writer, reader):
        require({'pinned-directory-review', 'three-read-only-directory-pages', 'chamber-listing-preserved-ledger'}
                <= set(report['checks']), 'incomplete command controls')
    radius, turns = writer['courtRadius'], writer['courtTurns']
    require(radius in (16, 24, 32) and turns in range(4), 'invalid court dimensions')
    facing = ['south', 'west', 'north', 'east'][turns]
    fx, fz = [(0, 1), (-1, 0), (0, -1), (1, 0)][turns]
    x, _, z = xyz(writer['exit'])

    def point(side, distance, y, along):
        forward = 20 + radius + along
        return f'{x + forward * fx + distance * side * fz} {y} {z + forward * fz - distance * side * fx}'

    commands = ['/' + command_root(writer) + ' rooms 213 97 726 ' + level for level in ('lower', 'middle', 'upper')]
    require(writer['courtFeedback'].splitlines().count(commands[0]) == 1, 'missing room suggestion')
    require(len(writer['roomPages']) == 3, 'wrong number of directory pages')
    seen = set()
    for index, page in enumerate(writer['roomPages']):
        links = [command for command in commands if command != commands[index]]
        lines = page['text'].splitlines()
        floor = ('Lower', 'Middle', 'Upper')[index]
        header = f'{floor} rooms at Y{55 + 30 * index}. Face {facing} at Y49.'
        labels = '  '.join(c.split()[-1].capitalize() for c in links)
        require(page['command'] == commands[index] and page['links'] == links and len(lines) <= 10
                and lines[:2] == [header, 'Entry to hall  Hall to entry  ' + labels],
                'wrong direction or page suggestion')
        expected = []
        previous = 0
        require(len(page['doors']) == len(SLOTS[index]), 'missing door')
        for door, (side, along, allowed) in zip(page['doors'], SLOTS[index]):
            if side != previous:
                climb = ', '.join(f'Y{55 + 30 * i}' for i in range(index + 1))
                expected.append(('Left' if side > 0 else 'Right') + ' stair at '
                                + point(side, radius - 4, 49, -12) + '  Climb to ' + climb)
                previous = side
            name, coordinates = door.split('  ')
            require(name not in seen and (name == allowed if isinstance(allowed, str) else name in allowed)
                    and coordinates == point(side, radius + 12, 55 + 30 * index, along), 'wrong room or doorway')
            seen.add(name)
            expected.append(door)
        require(lines[2:] == expected, 'delivered directions differ from plan')


def crossing_controls(report, specs, receipt):
    rows = [row for row in report['observations'] if row['why'] == 'crossing-control']
    require({'pinned-crossing-control', receipt} <= set(report['checks']) and len(rows) == len(specs),
            'missing or extra native crossing')
    for row, (before, after, slot, target) in zip(rows, specs, strict=True):
        source = actors(report, before)[slot]
        arrived = actors(report, after)[slot]
        origin, destination = ('minecraft:overworld', PRISON)
        if before == 'SPAWN_RECOVERY':
            origin, destination = destination, origin
        require(row['phase'] == before and row['actor'] == source['actor'] == arrived['actor']
                and source['serverTick'] < row['serverTick'] == arrived['serverTick']
                and row['tick'] == arrived['tick']-1 and row['operator'] is source['operator'] is True
                and arrived['operator'] is False and row['alive'] is True
                and row['passenger'] is row['vehicle'] is row['removed'] is row['spectator'] is False
                and row['travel']['pending'] is False and row['travel']['activeTrips'] == 0
                and row['dimension'] == source['dimension'] == row['after'] == origin
                and row['block'] == source['block'] and row['position'] and row['position'] == row['afterPosition']
                and row['discovered'] is (before == 'SPAWN_RECOVERY')
                and row['repeatDenied'] is row['directDenied'] is row['voidAttempted'] is True
                and row['to'] == arrived['dimension'] == destination and row['target'] == arrived['block'] == target,
                'wrong crossing authority, nested transfer or changed destination')


def late_entry(writer, reader, marker):
    """Observe command approval, retired trip, native event, intrusion and refusal in order."""
    require(marker.get('lateOccupant') is True and 'pinned-late-occupant' in reader['checks']
            and {'pinned-late-occupant', 'new-occupant-rechecked-after-native-travel',
                 'no-respawn-or-position-on-late-refusal', 'fresh-entry-after-late-refusal'} <= set(writer['checks']),
            'missing late occupant control')
    for doc in (writer, reader):
        require(doc['guidePackets'] == 3 and doc['peerGuidePackets'] == 0
                and 'three-private-guides' in doc['checks'], 'wrong private guide delivery')
    events = [row for row in writer['observations'] if row['why'].startswith('late-')]
    require([row['why'] for row in events] == ['late-command', 'late-travel', 'late-before', 'late-occupant']
            and not any(row['why'].startswith('late-') for row in reader['observations']),
            'missing, repeated or misplaced late event')
    command, travel, before, occupant = events
    actor, peer = actors(writer, 'TRAVEL_RACE')
    refused = actors(writer, 'REFUSAL')[0]
    approach = writer['approach']
    require(actor['serverTick'] < refused['serverTick'] and actor['travel']['pending'] is True
            and peer['block'] == before['block'] == '214, 97, 726'
            and occupant['block'] == approach and peer['dimension'] == PRISON
            and actor['entryEvents'] == 1 and actor['refusedEntries'] == 2,
            'invalid late race setup')
    for index, row in enumerate(events):
        visitor = index < 2
        require(row['phase'] == 'TRAVEL_RACE' and row['serverTick'] == refused['serverTick']
                and row['tick'] == refused['tick']-1 and row['refusedEntries'] == row['entryEvents'] == 2
                and row['actor'] == ('PrisonVisit' if visitor else 'PrisonDiscover')
                and row['dimension'] == ('minecraft:overworld' if visitor else PRISON)
                and row['operator'] is visitor and row['alive'] is True
                and row['discovered'] is row['passenger'] is row['vehicle'] is row['removed'] is row['spectator'] is False
                and row['travel']['pending'] is (index == 0)
                and row['travel']['activeTrips'] == int(index == 0), 'invalid late event sequence')
    for row in (command, travel):
        state = row['destinationState']
        require(state['dimension'] == PRISON and state['feet'] == approach
                and (state['chunkX'], state['chunkZ']) == (13, 45)
                and state['visible'] is state['entitiesLoaded'] is True,
                'late destination not prepared')
    require(command['travel']['destination'] == approach and command['travel']['readiness'] == 'ready'
            and travel['cancelled'] is False and travel['to'] == PRISON
            and command['occupied'] == travel['occupied'] == 2
            and refused['travel']['activeTrips'] == 0 and refused['operator'] is False
            and all(row['block'] == writer['spawnOrigin'] and row['position'] == actor['position']
                    and type(row['acks']) is type(row['respawns']) is int
                    and row['acks'] == actor['acks'] >= 0 and row['respawns'] == actor['respawns'] >= 0
                    and row['changingDimension'] is False
                    for row in (actor, command, travel, refused)), 'late transfer or veto')
    arrived = actors(writer, 'DISCOVERY_SAVE')[0]
    require(type(arrived['respawns']) is type(arrived['acks']) is int
            and arrived['respawns'] == actor['respawns'] + 1 and arrived['acks'] > actor['acks']
            and arrived['occupied'] == 3 and arrived['arrived'] == 1 and arrived['preparing'] == 4,
            'wrong fresh entry after late refusal')


def wall_profile(writer, reader, proofs):
    require(len(proofs) == 2 and all(p['seed'] == 42 and p['constructionVersion'] == 8
            and p['construction7Profile'] == PROFILE_7 and p['profile'] == writer['profile'] != PROFILE_7
            for p in proofs), 'wrong wall tank pair')
    compare(*proofs, require_hints=True)
    for report in (writer, reader):
        chamber = proofs[0]['returnSurvey']['97']
        require('wall-tank-construction-eight' in report['checks'] and report['exit'] == chamber['exit']
                and report['courtTurns'] == chamber['turns'] and report['courtRadius'] == chamber['radius']
                and report['roomPages'][0]['text'] == proofs[0]['doorWalks']['hall-97']['page'],
                'different construction 8 court')
    return writer['profile']


def validate(writer, reader, marker, *, require_rooms=False, require_crossings=False, require_feedback=False,
             require_late=False, wall_tanks=None):
    profile = PROFILE_7
    if wall_tanks is not None:
        profile = wall_profile(writer, reader, wall_tanks)
        require_rooms = True
    identity(writer, reader, marker, lambda report: upper_chamber(report, version=8 if wall_tanks else 7))
    require(marker['scenario'] == 'prison-discovery' and 'landing' not in marker
            and all(marker[k] == packed(writer[k]) for k in ('exit', 'approach', 'waiting')),
            'wrong discovery marker')
    late = require_late or 'lateOccupant' in marker or any(
        'pinned-late-occupant' in r['checks'] or any(row['why'].startswith('late-') for row in r['observations'])
        for r in (writer, reader))
    if late:
        late_entry(writer, reader, marker)
        require_crossings = True
    write = timeline(writer, WRITE.replace('REFUSAL', 'TRAVEL_RACE REFUSAL') if late else WRITE, WRITER_CHECKS)
    read = timeline(reader, READ, READER_CHECKS)
    require(writer['listing'] == command_root(writer) + ' courts 0 2 housing' and writer['suggestion'] == '/' + marker['entry']
            and writer['courtFeedback'].count(writer['suggestion']) == 1, 'wrong chamber suggestion')
    controls = require_crossings or 'crossingControl' in marker or any(
        'pinned-crossing-control' in r['checks'] or any(o['why'] == 'crossing-control' for o in r['observations'])
        for r in (writer, reader))
    if require_rooms or controls or 'roomDirectory' in marker or 'roomPages' in writer or 'roomPages' in reader:
        directory(writer, reader, marker, profile)
    require(all(row['dimension'] == 'minecraft:overworld' and row['operator'] is False
                and row['discovered'] is False for row in actors(writer, 'LISTING')), 'unexpected spawn state')
    origin = writer['spawnOrigin']
    if controls:
        require(marker.get('crossingControl') is True, 'wrong crossing marker')
        crossing_controls(writer, [('FIRST_ENTRY', 'BLOCKED_ENTRY', 1, writer['approach']),
                                   ('SECOND_ENTRY', 'DISCOVERY_SAVE', 0, writer['approach'])],
                          'two-single-use-entries')
        crossing_controls(reader, [('SPAWN_RECOVERY', 'HOME', 0, origin)], 'single-use-recovery')
    sampled = [r for r in writer['observations'] if r['why'] == 'spawn-sampled']
    require([r['actor'] for r in sampled] == ['PrisonVisit', 'PrisonDiscover']
            and sampled[0]['block'] == origin, 'missing spawn witnesses')
    for row in sampled:
        metrics = row['queue']
        require(row['phase'] == 'LISTING' and row['tick'] == write['FIRST_ENTRY']
                and row['operator'] is row['discovered'] is False and row['dimension'] == 'minecraft:overworld'
                and metrics['samples'] > 0 and 0 < metrics['batches'] <= metrics['cells'] <= 16 * metrics['batches']
                and 1 <= metrics['peakQueue'] <= 8 and metrics['refused'] == 0, 'inactive or overloaded detector')
    x, _, z = xyz(origin)
    require((x//16, z//16) != (106, 363), 'spawn on remote target')
    entry_race(writer, origin)
    first, other = actors(writer, 'REFUSAL')
    require(first['block'] == origin and first['dimension'] == 'minecraft:overworld'
            and first['refusedEntries'] == first['occupied'] == first['preparing'] == 2 + late
            and first['entryEvents'] == 1 + late and first['arrived'] == 0 and first['travel']['pending'] is False
            and first['discovered'] is other['discovered'] is False and other['block'] == writer['exit'],
            'occupied landing advanced progress')
    for report, phase in ((writer, 'DISCOVERY_SAVE'), (reader, 'DISCOVERY_REOPEN')):
        first, other = actors(report, phase)
        require(first['dimension'] == other['dimension'] == PRISON
                and first['block'] == writer['approach'] and other['block'] == writer['waiting']
                and first['discovered'] is False and other['discovered'] is True
                and first['operator'] is other['operator'] is False, 'lost personal state')
    require(write['FIRST_ENTRY'] - write['LISTING'] == 30 and write['SECOND_ENTRY'] - write['REFUSAL'] == 18
            and writer['tick'] - write['DISCOVERY_SAVE'] == 20 and read['HELD'] - read['DISCOVERY_REOPEN'] == 20
            and read['REARM'] - read['HELD'] == read['RELEASE'] - read['HELD_AGAIN'] == 18
            and read['SPAWN_RECOVERY'] - read['RELEASE'] == 3 and reader['tick'] - read['HOME'] == 20,
            'incorrect hold interval')
    require(read['HELD_AGAIN'] - read['REARM'] == 3 and actors(reader, 'REARM')[0]['block'] == writer['approach'],
            'no release before recontact')
    refusal(writer, write, ['REFUSAL'], 'PrisonDiscover')
    refusal(reader, read, ['HELD', 'HELD_AGAIN'], 'PrisonVisit')
    if require_feedback or any(r['why'] in ('ask-status', 'feedback-complete') or 'exitReplies' in r
                               or 'peerExitReplies' in r for doc in (writer, reader) for r in doc['observations']):
        feedback(writer, write, ['REFUSAL'], 'PrisonDiscover')
        feedback(reader, read, ['HELD', 'HELD_AGAIN'], 'PrisonVisit')
    require(reader['spawnOrigin'] == origin and marker['spawn'] == packed(origin)
            and reader['recovery'] == 'prison test-return ' + origin.replace(',', ''), 'wrong recovery command')
    events = [r for r in reader['observations'] if r['why'] == 'spawn-recovery-event']
    require(len(events) == 1 and all(r['why'] != 'spawn-recovery-event' for r in writer['observations']),
            'missing or extra recovery')
    event = events[0]
    require(event['actor'] == 'PrisonVisit' and event['phase'] == 'SPAWN_RECOVERY'
            and event['operator'] is event['discovered'] is True and event['block'] == writer['approach']
            and event['dimension'] == PRISON and event['travel']['contact'] == ''
            and event['travel']['pending'] is True and event['travel']['destination'] == origin
            and event['travel']['readiness'] == 'ready'
            and tuple(map(float, event['target'].split())) == tuple(v + (.5 if i != 1 else 0)
                                                                  for i, v in enumerate(xyz(origin))),
            'unauthorized recovery event')
    home, waiting = actors(reader, 'HOME')
    require(home['block'] == origin and home['dimension'] == 'minecraft:overworld'
            and home['operator'] is home['travel']['pending'] is False and home['discovered'] is True
            and home['unvisited'] == 2 and home['preparing'] == home['arrived'] == 1
            and waiting['dimension'] == PRISON and waiting['block'] == writer['waiting']
            and waiting['discovered'] is True, 'wrong recovery or authority')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--require-rooms', action='store_true', help='Require all three delivered room pages twice')
    parser.add_argument('--require-crossings', action='store_true',
                        help='Require the room review and three nested crossing refusals')
    parser.add_argument('--require-feedback', action='store_true',
                        help='Require separate first, repeat and private status packets on both connections')
    parser.add_argument('--require-late-occupant', action='store_true',
                        help='Also require a refusal after the native travel event and subsequent clear entry')
    parser.add_argument('--wall-tanks', nargs=2, type=Path, metavar=('WRITER', 'READER'),
                        help='Bind construction 8 to a separate, verified pair of spatial door proofs')
    for name in ('writer', 'reader', 'marker'):
        parser.add_argument(name, type=Path)
    args = parser.parse_args()
    try:
        validate(*(json.loads(path.read_text()) for path in (args.writer, args.reader, args.marker)),
                 require_rooms=args.require_rooms, require_crossings=args.require_crossings,
                 require_feedback=args.require_feedback, require_late=args.require_late_occupant,
                 wall_tanks=[json.loads(p.read_text()) for p in args.wall_tanks] if args.wall_tanks else None)
    except (OSError, TypeError, KeyError, AttributeError, IndexError, ValueError, OverflowError) as error:
        parser.error(f'discovery evidence rejected ({error})')
    print('Verified independent discovery, refusal and operator recovery. Island return remains untested by this control.')
    if args.require_late_occupant:
        print('Verified refusal after native travel listeners and a fresh clear entry.')
    if args.require_rooms or args.require_crossings or args.require_late_occupant or args.wall_tanks:
        print('Verified both sets of room directions, 17 door positions and all floor suggestions.')
    if args.require_crossings:
        print('Verified single-use travel on both entries and spawn recovery.')


if __name__ == '__main__':
    main()
