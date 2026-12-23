# SPDX-License-Identifier: Apache-2.0
"""Check the isolated boat lead control against its writer fixture."""
import argparse
import json
from pathlib import Path
from uuid import UUID

from prison_journey import actors, command_root, milestones, require
from prison_spawn_status import APPROACH, COMMON, EXIT, FIRST, MAIN, PRISON, PROFILE, SECOND, WORLD, controls, preparation_ticks, rows

PHASES = 'SPAWN_VISIT SPAWN_ENTRY BESIDE LEAD_HELD LEAD_CLEAR LEAD_PENDING LEAD_CANCELLED LEAD_DONE'.split()
REPLIES = 'away before_lead inside_lead held eligible beside_lead preparing inside_lead eligible'.split()
CHECKS = {'explicit-boat-lead-writer', 'clear-approach-boat', 'lead-refused-with-discovery',
          'released-lead-started-one-search', 'lead-interrupted-only-owner', 'lead-released-both-visits',
          'empty-player-directory', 'unused-writer-ledger', 'earned-at-spawn-PrisonVisit',
          'earned-at-spawn-PrisonDiscover', 'native-arrival-PrisonVisit'}


def packets(row):
    return [k.removeprefix('skyweave_prison.') for k in row['messages'].strip('[]').split(', ')
            if k.startswith(('skyweave_prison.travel.', 'skyweave_prison.status.'))]


def verify(report, fixture):
    root = command_root(report)
    current = root == 'skyweave prison'
    version = 8 if current else 7
    profile = 'cc4694533591d1a2c5a436a152a46686b030147c0b486e39088955263fc1ae99' if current else PROFILE
    replies = ['idle', *REPLIES[1:]] if current else REPLIES
    require(report['passed'] is report['actualServerStopped'] is True and report['remainingPlayers'] == 0
            and report['pid'] > 0 and not {'setup', 'error', 'arrivalTrace', 'cancelControl', 'landing'} & report.keys()
            and report['scenario'] == 'prison-boat-lead' and report['boatLead'] == 'native-v1', 'incomplete boat run')
    require(fixture['owner'] == 'prison-journey' and fixture['spawnStatus'] is fixture['boatLead'] is True
            and 'arrivalTrace' not in fixture and report['mode'] == fixture['mode'] == 'write'
            and report['session'] == str(UUID(fixture['session']))
            and report['constructionVersion'] == fixture['constructionVersion'] == version
            and report['returnHeight'] == fixture['returnHeight'] == 73 and report['pinned'] is True
            and report['profile'] == fixture['expectedProfile'] == profile and report['acceptedMain'] == MAIN
            and report['approach'] == APPROACH and report['exit'] == fixture['expectedSocket'] == EXIT
            and report['entry'] == fixture['expectedEntry'] == root + ' enter court -140 73 -171'
            and report['skyweave_compat'] == fixture['skyweave_compat']
            and report['skyweave_prison'] == fixture['skyweave_prison'], 'wrong fixture')
    require(len({UUID(report[k]) for k in ('first', 'second', 'boat')}) == 3
            and controls(report) | CHECKS <= set(report['checks']), 'missing controls')
    login = milestones(report, 'login-visitor login-discoverer', [0, 1])
    require([x.split()[1] for x in report['trace']] == PHASES and report['phase'] == PHASES[-1], 'wrong sequence')
    ticks = [int(x.split()[0]) for x in report['trace']] + [report['tick']]
    require(ticks[0] == 1 and 30 <= ticks[1]-1 <= 220 and 0 < ticks[2]-ticks[1] <= 220
            and [b-a for a, b in zip(ticks[2:], ticks[3:])] == [15, 4, 3, 1, 4, 7], 'wrong hold lengths')
    for stage, tick in zip(PHASES, ticks):
        require(all(r['tick'] == tick for r in actors(report, stage)), 'wrong stage tick')
    sampled = rows(report, 'spawn-sampled')
    require([r['actor'] for r in sampled] == [FIRST, SECOND]
            and all(r['tick'] == ticks[1] and r['phase'] == 'SPAWN_VISIT' and r['visited'] is True
                    and r['mainCenterLoaded'] is r['operator'] is r['discovered'] is False
                    and r['dimension'] == WORLD for r in sampled), 'missing native spawn visits')
    previous = 0
    for r in report['observations']:
        require(r['phase'] in PHASES and previous <= r['tick'], 'invalid observation sequence')
        stage = PHASES.index(r['phase'])
        require(ticks[stage] <= r['tick'] <= ticks[stage+1], 'observation outside stage')
        previous = r['tick']
        require(r['serverTick'] == login[0]['serverTick'] + r['tick'] - 1 and r['alive'] is True
                and r['removed'] is r['spectator'] is False and r['transfers'] == 0
                and r['actor'] in (FIRST, SECOND), 'invalid player')
        if r['actor'] == SECOND:
            require(r['operator'] is r['discovered'] is r['travel']['pending'] is False
                    and r['dimension'] == WORLD and not packets(r), 'peer affected')
        elif r['phase'].startswith('LEAD_') or r['why'].startswith('boat-'):
            require(r['dimension'] == PRISON and r['operator'] is False and r['visited'] is r['loadedExit'] is True
                    and r['discovered'] == (r['tick'] > ticks[3]), 'unexpected discovery or authority')
    boats = [r for r in report['observations'] if r['why'].startswith('boat-')]
    names = 'attached refused detached beside pending cancelled released'.split()
    require([r['why'] for r in boats] == ['boat-'+name for name in names], 'missing boat observations')
    start = ticks[3]
    for r, lead, offset in zip(boats, [True, True, False, True, True, True, False], [0, 4, 4, 7, 8, 12, 19]):
        require(r['actor'] == FIRST and r['tick'] == start + offset and r['boat'] == report['boat']
                and r['lead'] is lead and r['boatAlive'] is True and 0 <= r['distance'] < 6
                and r['block'] == (APPROACH if offset in (0, 7, 19) else EXIT), 'lost boat or leash')
    questions = rows(report, 'ask-status')
    require(report['statusReplies'] == replies == [r['expectedReply'] for r in questions]
            and report['peerReplies'] == [], 'wrong private status')
    for r, tick in zip(questions, [ticks[1]] + [start+i for i in [0, 4, 4, 7, 7, 8, 12, 15]]):
        require(r['actor'] == FIRST and r['operator'] is False and r['tick'] == tick and r['visited'] is True,
                'wrong question')
        if r['expectedReply'] != replies[0]:
            inside = r['expectedReply'] in ('inside_lead', 'held', 'preparing')
            require(r['block'] == (EXIT if inside else APPROACH) and r['dimension'] == PRISON
                    and r['travel']['contact'] == (EXIT if inside else '')
                    and r['discovered'] == (tick > start), 'wrong door facts')
    require([r['phase'] for r in questions] == [
        'SPAWN_VISIT', 'BESIDE', 'LEAD_HELD', 'LEAD_HELD', 'LEAD_CLEAR', 'LEAD_CLEAR',
        'LEAD_PENDING', 'LEAD_CANCELLED', 'LEAD_DONE'], 'wrong status stage')
    require([r['phase'] for r in boats] == [
        'BESIDE', 'LEAD_HELD', 'LEAD_HELD', 'LEAD_CLEAR', 'LEAD_PENDING', 'LEAD_CANCELLED', 'LEAD_DONE'],
        'wrong leash stage')
    for r in boats[1:3] + questions[2:4]:
        state = r['travel']
        require(state['outcome'] == 'lead' and state['pending'] is False and state['activeTrips'] == 0
                and state.get('search') is None and not state['requests'] and not state['destination'],
                'blocked contact started work')
    budget = preparation_ticks(report, actors(report, 'LEAD_PENDING')[0])
    require(fixture.get('preparationTicks', 100) == budget, 'wrong fixture budget')
    for r in (boats[4], questions[6]):
        state = r['travel']
        require(state['pending'] is True and state['activeTrips'] == 1 and state['outcome'] == 'preparing'
                and state['ticksLeft'] == budget and state['search'] is not None, 'missing fresh search')
    for r in boats[5:] + questions[7:]:
        state = r['travel']
        require(state['outcome'] == 'cancelled' and state['activeTrips'] == 0 and state['pending'] is False
                and not state['requests'] and not state['destination'], 'attachment did not retire search')
    owner, peer = rows(report, 'status-complete')
    expected = ('status.away travel.preparing travel.arrived status.before_lead travel.lead status.inside_lead '
                'status.held status.eligible status.beside_lead travel.preparing status.preparing travel.cancelled '
                'status.inside_lead status.eligible').split()
    if current:
        expected[:3] = ['status.idle', 'travel.entering', 'travel.entered']
    require(owner['actor'] == FIRST and peer['actor'] == SECOND and packets(owner) == expected
            and owner['block'] == APPROACH and owner['travel']['contact'] == ''
            and all(r['tick'] == ticks[-1] and r['visited'] is True and r['travel']['activeTrips'] == 0
                    for r in (owner, peer)), 'wrong final messages or authority')
    return dict(session=report['session'], boat=report['boat'], replies=replies, tick=ticks[-1])


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('report', type=Path)
    parser.add_argument('fixture', type=Path)
    args = parser.parse_args()
    print(json.dumps(verify(json.loads(args.report.read_bytes()), json.loads(args.fixture.read_bytes()))))
