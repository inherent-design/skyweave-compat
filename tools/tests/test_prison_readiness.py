# SPDX-License-Identifier: Apache-2.0
"""Synthetic promotion timelines and independently observed event destinations."""

import unittest

from test_prison_journey import stalled
from test_prison_landing_race import reports
from prison_journey import describe_stage, xyz
from prison_landing_race import validate


FULL = (1 << 25) - 1


def late_setup():
    # Match the Y73 request, entity-load and inner-ring transition ticks.
    # The wider ring and holder futures were not observed on that run.
    writer = stalled()
    setup = writer['setup']
    setup.update(chunkX=-70, chunkZ=-86, requestedAt=1, releasedAt=222,
                 entityRadius=2, abandoned=False)
    for tick, sample in enumerate(setup['samples'], 2):
        loaded = tick >= 211
        inner = tick >= 217
        sample.update(serverTick=tick, entityTicking=False, entitiesLoaded=loaded,
                      center='minecraft:full' if loaded else 'minecraft:structure_starts',
                      future='succeeded' if loaded else 'pending',
                      visibleMask=511 if inner else 16 if loaded else 0,
                      visible=9 if inner else 1 if loaded else 0,
                      fullMask=FULL - 1 if inner else 1 << 12 if loaded else 0,
                      fullFuture='available' if loaded else 'pending',
                      blockFuture='available' if inner else 'pending', entityFuture='pending')
    return writer


def witnessed():
    writer, reader, marker = reports()
    for data in (writer, reader, marker):
        data['acceptedMain'].update(y=375, key=dict(cellX=-1, cellZ=-1, seed=-8873030937532691034))
    setup = writer['setup']
    setup['entityRadius'] = 2
    for index, sample in enumerate(setup['samples']):
        sample.update(fullMask=FULL if index else FULL ^ (1 << 6), fullFuture='available',
                      blockFuture='available' if index else 'pending',
                      entityFuture='available' if index else 'unavailable', entityTicking=bool(index))
    for report in (writer, reader):
        for row in report['observations']:
            if row['why'] not in ('entry-event', 'teleport-event'):
                continue
            entry = row['why'] == 'entry-event'
            if entry:
                row['travel'] = dict(destination=writer['approach'], pending=True, readiness='ready')
            feet = row['travel']['destination']
            x, _, z = xyz(feet)
            row['destinationState'] = dict(feet=feet, chunkX=x // 16, chunkZ=z // 16,
                                           dimension='skyweave_prison:labyrinth' if entry else 'minecraft:overworld',
                                           visible=True, entitiesLoaded=True, entityTicking=False)
    return writer, reader, marker


class Readiness(unittest.TestCase):
    def test_center_then_inner_ring_without_entity_ticking_cannot_start_login(self):
        writer = late_setup()
        result = describe_stage(writer, require_readiness=True)
        self.assertIsNone(result['readyAt'])
        self.assertEqual(result['missingAtLastPoll'], [])
        self.assertFalse(result['abandoned'])
        trace = result['promotions']
        self.assertEqual(trace['missingFullAtLastPoll'], [(-72, -88)])
        self.assertEqual(trace['firstObserved'], dict(request=211, entitiesLoaded=211, inner=217,
                                                       fullFuture=211, blockFuture=217))
        self.assertEqual([r['serverTick'] for r in trace['futureChanges']], [2, 211, 217])

    def test_future_success_and_complete_outer_ring_still_need_active_ticks(self):
        writer = late_setup()
        rows = writer['setup']['samples']
        for row in rows[-2:]:
            row.update(fullMask=FULL, entityFuture='available')
        rows[-1]['entityTicking'] = True
        result = describe_stage(writer)
        self.assertIsNone(result['readyAt'])
        self.assertEqual(result['promotions']['firstObserved']['entityFuture'], 220)
        self.assertEqual(result['promotions']['firstObserved']['entityTicking'], 221)
        rows[-2]['entityTicking'] = True
        self.assertEqual(describe_stage(writer)['readyAt'], 221)

    def test_unavailable_is_not_success_and_replacement_can_recover(self):
        writer = late_setup()
        rows = writer['setup']['samples']
        first = rows[0]
        for key in ('fullFuture', 'blockFuture', 'entityFuture'):
            first.pop(key)
        first['center'] = 'absent'
        for row, state in zip(rows[1:4], ('unavailable', 'failed', 'cancelled'), strict=True):
            row['entityFuture'] = state
        trace = describe_stage(writer)['promotions']
        self.assertNotIn('entityFuture', trace['firstObserved'])
        self.assertEqual([r['entityFuture'] for r in trace['futureChanges'][:5]],
                         [None, 'unavailable', 'failed', 'cancelled', 'pending'])

    def test_invalid_or_inconsistent_mask_and_future_observations(self):
        for change in (dict(fullMask=-1), dict(fullMask=1 << 25), dict(fullMask=True),
                       dict(fullMask=FULL ^ (1 << 6)), dict(blockFuture='ignored'), dict(entityFuture=None)):
            writer = late_setup()
            writer['setup']['samples'][-1].update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                describe_stage(writer)
        with self.assertRaisesRegex(ValueError, 'missing readiness trace'):
            describe_stage(stalled(), require_readiness=True)

    def test_new_witnesses_are_required_at_every_approval(self):
        validate(*witnessed(), require_readiness=True)
        with self.assertRaisesRegex(ValueError, 'missing readiness trace'):
            validate(*reports(), require_readiness=True)
        data = witnessed()
        data[0]['setup'].pop('entityRadius')
        with self.assertRaisesRegex(ValueError, 'orphaned'):
            validate(*data)
        data = witnessed()
        for report in data:
            report['acceptedMain']['key']['seed'] += 1
        with self.assertRaisesRegex(ValueError, 'signed island'):
            validate(*data)

    def test_approval_requires_the_actual_target_and_saved_occupants(self):
        for report_index, reason in [(0, 'entry-event'), (0, 'teleport-event'), (1, 'teleport-event')]:
            for change in (dict(visible=False), dict(entitiesLoaded=False, entityTicking=True),
                           dict(chunkZ=0), dict(chunkX=0), dict(feet='1, 2, 3'),
                           dict(dimension='minecraft:the_end'), dict(entityTicking='unknown')):
                data = witnessed()
                row = next(r for r in data[report_index]['observations'] if r['why'] == reason)
                row['destinationState'].update(change)
                with self.subTest(change=change, reason=reason), self.assertRaises(ValueError):
                    validate(*data)
