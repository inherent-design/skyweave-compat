# SPDX-License-Identifier: Apache-2.0
"""Synthetic controls only. No embedded server or saved player."""
from copy import deepcopy
from pathlib import Path
import sys
import unittest
from uuid import uuid4

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import prison_boat_lead as boat
from test_prison_spawn_status import pair


def sample():
    report, _, _ = pair()
    for key in ('first', 'second', 'boat', 'session'):
        report[key] = str(uuid4())
    fixture = dict(owner='prison-journey', mode='write', session=report['session'], boatLead=True,
                   skyweave_compat='0.56.0', skyweave_prison='0.2.0', spawnStatus=True, constructionVersion=7,
                   expectedProfile=report['profile'], expectedSocket=report['exit'], returnHeight=73,
                   expectedEntry=report['entry'])
    report.update(boatLead='native-v1', scenario='prison-boat-lead', tick=90, phase='LEAD_DONE',
                  statusReplies=boat.REPLIES.copy(), checks=list(boat.CHECKS | boat.COMMON))
    stages = [1, 31, 56, 71, 75, 78, 79, 83]
    report['trace'] = [f'{t} {p}' for t, p in zip(stages, boat.PHASES)]
    observations = report['observations']
    observations[:] = [r for r in observations if r['tick'] < 71]
    for row in observations:
        row['messages'] = '[]'
    replies = iter(boat.REPLIES[1:])

    def emit(tick, why, inside=False, peer=False, lead=None):
        phase = boat.PHASES[sum(tick >= t if why == 'phase' else tick > t for t in stages)-1]
        pending = tick == 79 and not peer
        travel = dict(pending=pending, activeTrips=int(pending), requests=[], destination='',
                      contact=boat.EXIT if inside else '', outcome='cancelled' if tick > 79 else 'lead')
        if pending:
            travel.update(ticksLeft=100, outcome='preparing', search={})
        r = dict(tick=tick, serverTick=tick, actor=boat.SECOND if peer else boat.FIRST, messages='[]',
                 alive=True, spectator=False, removed=False, phase=phase, visited=True, operator=False, why=why,
                 loadedExit=True, dimension=boat.WORLD if peer else boat.PRISON, travel=travel, transfers=0,
                 block=boat.EXIT if inside else boat.APPROACH, discovered=tick > 71 and not peer)
        if lead is not None:
            r.update(lead=lead, boat=report['boat'], boatAlive=True, distance=2.5)
        if why == 'ask-status':
            r['expectedReply'] = next(replies)
        observations.append(r)
        return r

    for t in stages[3:]:
        emit(t, 'phase', t in (71, 78, 79))
        emit(t, 'phase', peer=True)
    for t, name, held, at_exit in [(71, 'attached', True, False), (75, 'refused', True, True),
                                   (75, 'detached', False, True), (78, 'beside', True, False),
                                   (79, 'pending', True, True), (83, 'cancelled', True, True),
                                   (90, 'released', False, False)]:
        emit(t, 'boat-'+name, at_exit, lead=held)
    for t in (71, 75, 75, 78, 78, 79, 83, 86):
        emit(t, 'ask-status', t in (75, 79, 83))
    messages = ('status.away travel.preparing travel.arrived status.before_lead travel.lead status.inside_lead '
                'status.held status.eligible status.beside_lead travel.preparing status.preparing travel.cancelled '
                'status.inside_lead status.eligible').split()
    emit(90, 'status-complete')['messages'] = str.join(', ', ['skyweave_prison.' + k for k in messages])
    emit(90, 'status-complete', peer=True)
    observations.sort(key=lambda r: r['tick'])
    return report, fixture


class BoatControlTest(unittest.TestCase):
    def test_isolated_run(self):
        report, fixture = sample()
        self.assertEqual(90, boat.verify(report, fixture)['tick'])

    def test_substitutions(self):
        report, fixture = sample()
        for name, patch in [('boat-refused', dict(lead=False)), ('boat-attached', dict(discovered=True)),
                            ('boat-detached', dict(boat=str(uuid4()))), ('boat-pending', dict(operator=True)),
                            ('boat-released', dict(boatAlive=False)), ('boat-cancelled', dict(transfers=1)),
                            ('boat-beside', dict(distance=9)), ('status-complete', dict(messages='[]'))]:
            with self.subTest(name=name), self.assertRaises(ValueError):
                altered = deepcopy(report)
                boat.rows(altered, name)[0].update(patch)
                boat.verify(altered, fixture)

    def test_missing_visit_or_wrong_phase(self):
        report, fixture = sample()
        with self.assertRaises(ValueError):
            altered = deepcopy(report)
            boat.rows(altered, 'spawn-sampled')[1]['mainCenterLoaded'] = True
            boat.verify(altered, fixture)
        with self.assertRaises(ValueError):
            boat.rows(report, 'boat-pending')[0]['phase'] = 'LEAD_CANCELLED'
            boat.verify(report, fixture)

    def test_ownership_and_search(self):
        report, fixture = sample()
        for name, patch in [('boat-refused', dict(requests=[1])), ('boat-detached', dict(search={})),
                            ('boat-pending', dict(pending=False)), ('boat-cancelled', dict(activeTrips=1))]:
            with self.subTest(name=name), self.assertRaises(ValueError):
                altered = deepcopy(report)
                boat.rows(altered, name)[0]['travel'].update(patch)
                boat.verify(altered, fixture)
        with self.assertRaises(ValueError):
            boat.verify(report, dict(fixture, session=str(uuid4())))
        with self.assertRaises(ValueError):
            boat.rows(report, 'status-complete')[1]['messages'] = '[skyweave_prison.travel.lead]'
            boat.verify(report, fixture)
