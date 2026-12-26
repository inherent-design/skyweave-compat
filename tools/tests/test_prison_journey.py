# SPDX-License-Identifier: Apache-2.0
"""Synthetic paired evidence only. No native server or saved data."""

from pathlib import Path
import sys
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from prison_journey import command_root, guide_root, describe_stage, packed, setup_timeline, validate


def pair():
    entry = 'prison enter court 213 97 726'
    visit, high = '1709, 918, 5813', '1709, 998, 5813'
    exit_pos, waiting, approach = '213, 97, 726', '211, 97, 726', '215, 97, 726'
    first, second = '1710, 891, 5813', '1711, 891, 5813'
    ids = dict(session='s', profile='p', world='w', first='a', second='b', entry=entry)
    common = dict(**ids, passed=True, actualServerStopped=True, remainingPlayers=0, pinned=True,
                  skyweave_compat='0.56.0', skyweave_prison='0.2.0', main='main', regions=23,
                  constructionVersion=7, returnHeight=97, exit=exit_pos, approach=approach, waiting=waiting,
                  visitPosition=visit, overflightPosition=high)
    marker = dict(**ids, pid=4, exit=packed(exit_pos), waiting=packed(waiting), landing=packed(first))

    def boundaries(names, counts, ticks, positions):
        return [dict(name=n, tick=t, serverTick=10 + t, elapsedMs=t * 50, players=c, visitor=p, discoverer=high)
                for n, c, t, p in zip(names.split(), counts, ticks, positions, strict=True)]

    def event(x, actor, phase, arrival=False):
        search = dict(selected=dict(x=x, z=5813), feetY=891, chunks=2, examined=50, maxBatchSize=16, previews=1)
        travel = dict(search=search, pending=not arrival, outcome='arrived' if arrival else 'event',
                      readiness='ready', ticksLeft=10, contact=exit_pos)
        return dict(actor=actor, visited=True, discovered=True, operator=False, phase=phase, travel=travel,
                    why='landing' if arrival else 'teleport-event', target=f'{x}.5 891.0 5813.5',
                    dimension='minecraft:overworld' if arrival else 'skyweave_prison:labyrinth',
                    block=f'{x}, 891, 5813' if arrival else exit_pos, alreadyCancelled=False)

    samples = [dict(serverTick=i, players=0, visible=9 if i > 12 else 8, visibleMask=511 if i > 12 else 510,
                    entityTicking=True, entitiesLoaded=True,
                    elapsedMs=(i - 11) * 50, future='succeeded', center='minecraft:full',
                    ticketLevel=31, fullStatus='ENTITY_TICKING') for i in (12, 13, 14)]
    setup = dict(visit=visit, overflight=high, chunkX=106, chunkZ=363, radius=2, released=True,
                 request='worker-full', dispatchedMs=3, returnedMs=8, abandoned=False,
                 requestedAt=11, releasedAt=14, samples=samples)
    race = [dict(why=w, block=b, phase='ENTRY_RACE', serverTick=80, entryEvents=1, refusedEntries=1,
                 actor='PrisonVisit' if w == 'entry-event' else 'PrisonDiscover')
            for w, b in [('entry-event', visit), ('before-occupying', '214, 97, 726'), ('now-occupying', approach)]]
    writer = dict(**common, pid=4, mode='write', setup=setup, firstLanding=first, trace=['1 STAGE', '4 VISIT'],
                  listing='prison courts 0 2 housing', suggestion='/' + entry, courtFeedback='/' + entry,
                  milestones=boundaries('request-setup ticket-held setup-ready login-visitor login-discoverer '
                                        'position-visitor position-discoverer both-positioned ticket-released',
                                        [0] * 4 + [1] + [2] * 4, [1, 1] + [4] * 7, [visit] * 9),
                  checks=['court-entry-requires-operator', 'wrong-floor-and-adjacent-position-refused-without-progress',
                          'entry-suggested-without-execution', 'held-unvisited-refused-once',
                          'no-setup-progress-or-owner-change', 'staged-positions-without-credit',
                          'occupied-entry-refused-before-event', 'new-occupant-rechecked-after-entry-event',
                          'no-retry-while-held', 'one-return-after-fresh-contact'],
                  observations=[event(1710, 'PrisonVisit', p) for p in ('VETO', 'CORRECTION', 'ARRIVAL')]
                  + [event(1710, 'PrisonVisit', 'ARRIVAL', True)])
    lift = '1710, 918, 5813'
    reader = dict(**common, pid=5, mode='read', secondLanding=second,
                  milestones=boundaries('login-visitor login-discoverer lift-at-landing landing-clear '
                                        'occupy-landing landing-occupied', [0, 1, 2, 2, 2, 2],
                                        [1, 1, 11, 11, 100, 100], [first] * 3 + [lift, lift, first]),
                  checks=['independent-cold-records-before-login', 'occupied-landing-excluded', 'both-orders-returned'],
                  observations=[event(1711, 'PrisonDiscover', 'SETTLE', value) for value in (False, True)])
    def phase(name, a, b):
        return [dict(why='phase', phase=name, block=pos, actor=actor, serverTick=14, operator=False,
                     visited=actor == 'PrisonVisit' and name != 'VISIT', discovered=name in ('SETTLE', 'REOPEN'),
                     refusedEntries=2, entryEvents=1, travel=dict(pending=False))
                for actor, pos in [('PrisonVisit', a), ('PrisonDiscover', b)]]

    writer['observations'] = (phase('VISIT', visit, high) + race + phase('REFUSAL', visit, exit_pos)
                              + writer['observations'] + phase('SETTLE', first, waiting))
    reader['observations'] = phase('REOPEN', first, waiting) + reader['observations']
    return writer, reader, marker


def stalled():
    """Synthetic 220-tick stall with the new request, no players and no visible ring."""
    writer = pair()[0]
    rows = [dict(serverTick=i, elapsedMs=(i - 11) * 50, future='pending', center='minecraft:structure_starts',
                 ticketLevel=31, fullStatus='ENTITY_TICKING', visible=0, visibleMask=0, entitiesLoaded=False,
                 entityTicking=False, players=0) for i in range(12, 232)]
    writer['setup'].update(samples=rows, releasedAt=232, abandoned=True)
    writer.update(passed=False, observations=[], trace=['1 STAGE'], error='Timed out in STAGE',
                  milestones=writer['milestones'][:2] + [dict(name='ticket-released')])
    return writer


class JourneyReports(unittest.TestCase):
    def test_guide_paths_do_not_relabel_historical_reports(self):
        current = dict(skyweave_compat='0.59.0-prison-dev.30', skyweave_prison='0.2.2-prison-dev.23')
        self.assertEqual('skyweave prison', command_root(current))
        self.assertEqual('skyweave prison guide', guide_root(current))
        self.assertEqual('prison', guide_root(pair()[0]))
        with self.assertRaisesRegex(ValueError, 'unexpected journey versions'):
            guide_root(dict(current, skyweave_prison='0.2.2-prison-dev.22'))

    def test_joined_intake_keeps_the_exact_prison_pair(self):
        for version in ('0.59.1-worldgen-intake.9-prison-dev.31', '0.59.1-worldgen-intake.10'):
            report = dict(skyweave_compat=version, skyweave_prison='0.2.2-prison-dev.24')
            self.assertEqual('skyweave prison guide', guide_root(report))
            with self.assertRaisesRegex(ValueError, 'unexpected journey versions'):
                command_root(dict(report, skyweave_prison='0.2.2-prison-dev.23'))

    def test_live_preview_keeps_the_joined_command(self):
        report = dict(skyweave_compat='0.59.1-worldgen-intake.11', skyweave_prison='0.2.2-prison-dev.25')
        self.assertEqual('skyweave prison guide', guide_root(report))
        with self.assertRaisesRegex(ValueError, 'unexpected journey versions'):
            command_root(dict(report, skyweave_prison='0.2.2-prison-dev.24'))

    def test_island_evolution_retains_the_command_and_rejects_previous_prison(self):
        report = dict(skyweave_compat='0.59.1-worldgen-intake.12', skyweave_prison='0.2.2-prison-dev.26')
        self.assertEqual('skyweave prison guide', guide_root(dict(report, skyweave_compat='0.59.1-worldgen-intake.13')))
        self.assertEqual('skyweave prison guide', guide_root(report))
        with self.assertRaisesRegex(ValueError, 'unexpected journey versions'):
            command_root(dict(report, skyweave_prison='0.2.2-prison-dev.25'))

    def test_command_roots_match_exact_native_cohort(self):
        current = dict(skyweave_compat='0.59.0-prison-dev.1', skyweave_prison='0.2.2-prison-dev.1')
        for number in (1, 2, 3, 4, 5, 6, 7, 8):
            admitted = dict(skyweave_compat=f'0.59.0-prison-dev.{number}', skyweave_prison=f'0.2.2-prison-dev.{number}')
            self.assertEqual('skyweave prison', command_root(admitted))
        mixed = dict(current, skyweave_prison='0.2.2-prison-dev.3')
        with self.assertRaisesRegex(ValueError, 'unexpected journey versions'):
            command_root(mixed)
        self.assertEqual('prison', command_root(pair()[0]))
        for key in current:
            wrong = dict(current)
            wrong[key] = '0.2.1'
            with self.assertRaisesRegex(ValueError, 'unexpected journey versions'):
                command_root(wrong)

    def test_pending_full_cannot_admit_an_otherwise_ready_writer(self):
        reports = pair()
        setup = reports[0]['setup']
        setup['samples'][1]['future'] = 'pending'
        setup['samples'][0]['future'] = 'pending'
        self.assertIsNone(setup_timeline(setup))
        with self.assertRaisesRegex(ValueError, 'stable FULL'):
            validate(*reports)

    def test_dispatch_can_lag_visibility_and_complete_before_worker_returns(self):
        reports = pair()
        setup = reports[0]['setup']
        setup['samples'][0].update(future='dispatching', visible=9, visibleMask=511)
        setup.pop('returnedMs')
        validate(*reports)
        setup['samples'][0]['future'] = 'pending'
        with self.assertRaisesRegex(ValueError, 'native future'):
            validate(*reports)

    def test_bad_timing_failed_request_and_abandoned_observation(self):
        for change in (dict(abandoned=True), dict(request='ticket-only'),
                       dict(dispatchedMs=60), dict(returnedMs=2)):
            writer, reader, marker = pair()
            writer['setup'].update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                validate(writer, reader, marker)
        for change in (dict(future='pending'), dict(future='failed'), dict(future='other'),
                       dict(elapsedMs=5), dict(center=''), dict(fullStatus=None)):
            writer, reader, marker = pair()
            writer['setup']['samples'][1].update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                validate(writer, reader, marker)

    def test_timeout_remains_distinct_from_failed_result_or_completed_journey(self):
        writer = stalled()
        summary = describe_stage(writer)
        self.assertIsNone(summary['readyAt'])
        self.assertEqual(220, summary['samples'])
        self.assertEqual(1, len(summary['changes']))
        self.assertEqual('pending', summary['changes'][0]['future'])
        self.assertEqual('minecraft:structure_starts', summary['changes'][0]['center'])
        self.assertTrue(summary['abandoned'])
        with self.assertRaisesRegex(ValueError, 'incomplete write'):
            validate(writer, *pair()[1:])
        writer['setup']['samples'][-1]['future'] = 'failed'
        self.assertEqual('failed', describe_stage(writer)['changes'][-1]['future'])

    def test_missing_neighbors_use_world_coordinates_across_zero(self):
        writer = stalled()
        writer['setup'].update(chunkX=-1, chunkZ=0)
        sample = writer['setup']['samples'][-1]
        sample.update(visibleMask=511 - 1 - 32, visible=7)
        self.assertEqual([(-2, -1), (0, 0)], describe_stage(writer)['missingAtLastPoll'])
        for mask in (-1, 511, 512):
            sample['visibleMask'] = mask
            with self.assertRaisesRegex(ValueError, 'ring mismatch'):
                describe_stage(writer)

    def test_absent_holder_then_visible_center_is_retained(self):
        writer = pair()[0]
        sample = writer['setup']['samples'][0]
        sample.update(center='absent', visible=0, visibleMask=0, future='queued', entityTicking=False, entitiesLoaded=False)
        sample.pop('ticketLevel')
        sample.pop('fullStatus')
        writer['setup'].update(dispatchedMs=51, returnedMs=55)
        summary = describe_stage(writer)
        self.assertEqual(['absent', 'minecraft:full'], [s['center'] for s in summary['changes']])
        self.assertEqual(14, summary['readyAt'])

    def test_complete_pair_and_signed_marker(self):
        validate(*pair())
        self.assertEqual(-1, packed('-1, -1, -1'))

    def test_stale_marker_or_unpinned_source(self):
        for index, change in ((0, dict(pinned=False)), (1, dict(main='other')), (1, dict(skyweave_prison='old')),
                              (2, dict(landing=0)), (2, dict(waiting=0)), (2, dict(session='other'))):
            reports = pair()
            reports[index].update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                validate(*reports)

    def test_incomplete_or_stale_process(self):
        for change in (dict(actualServerStopped=False), dict(pid=4), dict(world='new'), dict(first='b'),
                       dict(remainingPlayers=1), dict(setup={}), dict(secondLanding='1710, 892, 5813')):
            writer, reader, marker = pair()
            reader.update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                validate(writer, reader, marker)

    def test_cold_reader_left_saved_column(self):
        writer, reader, marker = pair()
        reader['milestones'][3]['visitor'] = writer['visitPosition']
        with self.assertRaisesRegex(ValueError, 'saved landing'):
            validate(writer, reader, marker)

    def test_setup_cannot_skip_or_extend_readiness(self):
        for index, change in ((1, dict(entityTicking=False)), (1, dict(entitiesLoaded=False)),
                              (0, dict(visible=9, visibleMask=511)), (0, dict(players=1)), (2, dict(serverTick=15))):
            writer, reader, marker = pair()
            writer['setup']['samples'][index].update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                validate(writer, reader, marker)

    def test_no_lingering_ticket_or_partial_login(self):
        for change in (dict(released=False), dict(releasedAt=15), dict(radius=3), dict(chunkZ=106)):
            writer, reader, marker = pair()
            writer['setup'].update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                validate(writer, reader, marker)
        writer, reader, marker = pair()
        del writer['milestones'][5:]
        with self.assertRaisesRegex(ValueError, 'boundary'):
            validate(writer, reader, marker)

    def test_early_shared_or_missing_credit(self):
        for mode, index, change in ((0, 0, dict(visited=True)), (0, 5, dict(refusedEntries=1)),
                                    (1, 0, dict(discovered=False)), (1, 1, dict(visited=True))):
            reports = pair()
            reports[mode]['observations'][index].update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                validate(*reports)

    def test_wrong_event_or_authority(self):
        for index, change in ((2, dict(refusedEntries=2)), (4, dict(block='214, 97, 726')),
                              (7, dict(alreadyCancelled=True)), (8, dict(visited=False)),
                              (9, dict(target='1711.5 891 5813.5')), (10, dict(operator=True))):
            writer, reader, marker = pair()
            writer['observations'][index].update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                validate(writer, reader, marker)

    def test_budget_and_column_mismatch(self):
        for change in (dict(chunks=5), dict(maxBatchSize=17), dict(feetY=890)):
            writer, reader, marker = pair()
            reader['observations'][-1]['travel']['search'].update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                validate(writer, reader, marker)
