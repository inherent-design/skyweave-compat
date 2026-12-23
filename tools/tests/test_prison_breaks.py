# SPDX-License-Identifier: Apache-2.0
"""Synthetic report checks. No world data or provider execution."""

from copy import deepcopy
from pathlib import Path
import sys
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import prison_breaks as breaks


def pocket():
    def drops(first=0, second=0, loose=0):
        return dict(first={'1': first} if first else {}, second={'0': second} if second else {},
                    loose=loose, total=first + second + loose)

    # The peer already collected one brick in slot zero before restart.
    saved = drops(second=1, loose=1)
    picked = drops(first=1, second=1)
    identity = dict(first='a', second='b', world='w', session='s', profile='p',
                    expectedWorkbench='21.1.2', expectedStorage='lootr:lootr_barrel')
    shared = dict(**identity, actualServerStopped=True, passed=True, remainingPlayers=0, constructionVersion=5,
                  table='-173, 85, -166', panel='-183, 85, -172', cache='-186, 85, -172',
                  replacementPanel='32, 85, 10', intactTable='22, 85, 4')
    marks = dict(markData='two', directData='one', directServerMark=True)
    cache = dict(target='-185, 85, -172', selected=5, selectedAfter=5, held='chalk', remaining='chalk',
                 expectedDigest='personal', actualDigest='personal', before='Block{minecraft:air}', after='Block{minecraft:air}')
    marker = dict(**identity, **marks, pid=1, selectedStack='chalk', selectedSlot=5, panelDrops=deepcopy(saved),
                  other='personal')
    writer = dict(**shared, **marks, pid=1, mode='write', mark='-182, 85, -173',
                  panelDrops={'before': drops(), '1': drops(loose=1), '2': drops(loose=2), 'saved': saved})
    writer['chalkCache'] = dict(cache, cold=False)
    slots = {'0': 'brick', '5': 'chalk', '10': 'bowl'}
    reader = dict(**shared, pid=2, mode='read', loginSlot=5, loginStack='chalk',
                  markHand=dict(before=slots, after=slots.copy(), previous=5, requested=1, selected=1),
                  panelDrops=dict(reopened=picked, afterRemoval=picked))

    reader['chalkCache'] = dict(cache, cold=True)

    def attempt(name, target, state, peer=False, remove=False):
        far = name.startswith('distant')
        inventory = slots.copy() if peer else {'0': 'pick'}
        before = dict(state=state, floor='stone', recorded=name == 'distant-panel')
        if state in ('one', 'two'):
            before.update(mark=state, entity='mark')
        after = dict(state='Block{minecraft:air}', floor='stone') if remove else before.copy()
        return dict(name=name, actor='PrisonDiscover' if peer else 'PrisonVisit', target=target,
                    expected='REMOVE_MARK' if remove else 'TOO_FAR' if far else 'PROTECTED',
                    withinReach=not far, attempted=True, result=remove, earlyCancellations=[False], cancellations=[not remove],
                    before=before, after=after, slot=int(peer), inventory=inventory, remaining=inventory.copy())

    wall = '-183, 85, -173'
    brick = 'Block{minecraft:cracked_stone_bricks}'
    spare = attempt('replacement-panel', shared['replacementPanel'], brick)
    writer['breakTrials'] = [attempt('distant-panel', shared['panel'], brick),
                             attempt('ordinary-wall', wall, 'wall'), spare]
    reader['breakTrials'] = [attempt('distant-mark', writer['mark'], 'two'),
                             attempt('marked-wall', wall, 'wall', True),
                             attempt('two-face-mark', writer['mark'], 'two', True, True),
                             attempt('direct-mark', '-181, 85, -174', 'one', True, True), deepcopy(spare)]
    return writer, reader, marker


def navigation(erased=False):
    writer, reader, marker = pocket()
    for item in (writer, reader, marker):
        item['expectedChalk'] = '2.0.6'
    for item in (writer, reader):
        item.update(constructionVersion=7, actionProviders=dict(chalk='2.0.6'),
                    markAccessBeforeLogout=True, markAccessAfterLogout=False)
    writer['chalkPackets'] = {'DrawMarkServerboundPacket.class': ['handle']}
    writer['checks'] = ['draw-preserved-personal-progress']
    reader['checks'] = ['removal-and-offhand-preserved-personal-progress']
    mark = writer['mark']
    local = dict(target=mark, reach=True, events=[False], block='DEFAULT', item='FALSE')
    actor = {'5': 'tool', '7': 'plank'}
    reader['markFaces'] = dict(actor='PrisonDiscover', support='-183, 85, -173', target=mark, aimedAt=mark,
                               ledgerIntact=True, supportsIntact=True, inventory=actor, remaining=actor.copy(),
                               damageBefore=4, damageAfter=6, single='floor', both='floor-wall',
                               interactions=[dict(target=mark, reach=False, events=[True]), local],
                               outcome='unchanged', afterWall='floor-wall', after='floor-wall')
    if erased:
        reader['markFaces'].update(outcome='two-then-one-then-air', afterWall='floor', after='air')
        reader['markFaces']['interactions'].append(deepcopy(local))
    return writer, reader, marker


def packet_navigation():
    writer, reader, marker = navigation()
    writer['chalkPackets']['DestroyMarkServerboundPacket.class'] = [
        '<init>(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)V',
        'handle(Lnet/minecraft/network/protocol/PacketFlow;Lnet/minecraft/world/entity/player/Player;)Z']
    face = reader['markFaces']
    face.update(hitFace='east', removalPackets=[])
    face['interactions'][0]['feet'] = '-173, 85, -168'
    face['interactions'][1]['feet'] = '-181, 85, -173'
    reader['checks'].extend(['reader-first-debit', 'reader-second-debit', 'face-empty-hand',
                             'erase-outline-wall', 'erase-outline-floor', 'mark-support-inventory-and-ledger-preserved'])
    mark = face['target']
    two, one = face['both'], face['single']
    keys = {two: ['east', 'up'], one: ['up'], 'air': []}
    for name, before, after in [('distant', two, two), ('support', two, two), ('wall', two, one),
                                ('floor', one, 'air'), ('stale', 'air', 'air')]:
        allowed = name in ('wall', 'floor')
        row = dict(name=name, target=face['support'] if name == 'support' else mark,
                   feet='-173, 85, -168' if name == 'distant' else '-181, 85, -173',
                   face='up' if name in ('floor', 'stale') else 'east', reach=name != 'distant',
                   permitted=allowed, handled=allowed, reverseFlow=False, before=before, after=after,
                   facesBefore=keys[before], facesAfter=keys[after],
                   inventoryIntact=True, ledgerIntact=True, supportIntact=True)
        if allowed:
            row.update(outline=mark, hitFace=row['face'])
        face['removalPackets'].append(row)
        reader['checks'].extend(f'erase-{stage}-{name}' for stage in ('input', 'permission', 'result'))
    return writer, reader, marker


class ChalkRemoval(unittest.TestCase):
    def test_removal_uses_the_rotated_wall_and_approach(self):
        # Fixed coordinates from rotating the maintenance pocket about the panel.
        for side, cache, wall, mark, near, far in [
                ('east', (-3, 0), (0, -1), (1, -1), (2, -1), (10, 4)),
                ('south', (0, -3), (1, 0), (1, 1), (1, 2), (-4, 10)),
                ('west', (3, 0), (0, 1), (-1, 1), (-2, 1), (-10, -4)),
                ('north', (0, 3), (-1, 0), (-1, -1), (-1, -2), (4, -10))]:
            def pos(point):
                return f'{point[0]}, 85, {point[1]}'

            writer, reader, _ = packet_navigation()
            writer.update(panel=pos((0, 0)), cache=pos(cache))
            face = reader['markFaces']
            face.update(support=pos(wall), target=pos(mark), aimedAt=pos(mark), hitFace=side)
            for click, feet in zip(face['interactions'], (far, near), strict=True):
                click.update(target=pos(mark), feet=pos(feet))
            rows = face['removalPackets']
            for row in rows:
                name = row['name']
                row.update(target=pos(wall if name == 'support' else mark),
                           feet=pos(far if name == 'distant' else near))
                if row['face'] == 'east':
                    row['face'] = side
                if 'outline' in row:
                    row.update(outline=pos(mark), hitFace=row['face'])
                for key in ('facesBefore', 'facesAfter'):
                    if 'east' in row[key]:
                        row[key] = sorted([side, 'up'])
            with self.subTest(side=side):
                breaks.removal_packets(writer, reader)
                rows[2]['face'] = 'up'
                with self.assertRaises(ValueError):
                    breaks.removal_packets(writer, reader)

    def test_require_matching_position_and_complete_live_checks(self):
        for mutation in ('feet', 'repeat', 'outline', 'payment', 'final'):
            writer, reader, marker = packet_navigation()
            if mutation == 'feet':
                reader['markFaces']['interactions'][0]['feet'] = '-181, 85, -173'
            elif mutation == 'repeat':
                reader['checks'].append('erase-input-floor')
            else:
                reader['checks'].remove({'outline': 'erase-outline-floor', 'payment': 'reader-second-debit',
                                         'final': 'mark-support-inventory-and-ledger-preserved'}[mutation])
            with self.subTest(mutation=mutation), self.assertRaises(ValueError):
                breaks.verify(writer, reader, marker, require_packet_erasure=True)

    def test_block_use_and_handler_are_separate_observations(self):
        reports = packet_navigation()
        self.assertEqual(1, breaks.verify(*reports, require_packet_erasure=True))
        with self.assertRaisesRegex(ValueError, 'individual erasure'):
            breaks.verify(*reports, require_erasure=True)
        for previous in (navigation(), navigation(True), pocket()):
            with self.assertRaises((ValueError, KeyError)):
                breaks.verify(*previous, require_packet_erasure=True)

    def test_reject_partial_erasure_wrong_face_and_missing_snapshot(self):
        for index, change in [(2, dict(after='air')), (2, dict(facesAfter=['east'])),
                              (2, dict(outline='-183, 85, -173')), (3, dict(hitFace='east')),
                              (3, dict(before='floor-wall')), (3, dict(after='floor')),
                              (4, dict(facesBefore=['up']))]:
            reports = packet_navigation()
            reports[1]['markFaces']['removalPackets'][index].update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                breaks.verify(*reports)

    def test_reject_bad_target_privileges_and_side_effects(self):
        for index, change in [(0, dict(reach=True)), (0, dict(permitted=True)), (1, dict(handled=True)),
                              (1, dict(target='-182, 85, -173')), (1, dict(supportIntact=False)),
                              (2, dict(reverseFlow=True)), (3, dict(inventoryIntact=False)),
                              (4, dict(ledgerIntact=False)), (4, dict(handled=True))]:
            reports = packet_navigation()
            reports[1]['markFaces']['removalPackets'][index].update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                breaks.verify(*reports, require_packet_erasure=True)

    def test_reject_incomplete_or_changed_handler(self):
        for omit in ('handler', 'trial', 'check'):
            writer, reader, marker = packet_navigation()
            if omit == 'handler':
                writer['chalkPackets']['DestroyMarkServerboundPacket.class'].pop()
            elif omit == 'trial':
                reader['markFaces']['removalPackets'].pop()
            else:
                reader['checks'].remove('erase-permission-support')
            with self.subTest(omit=omit), self.assertRaises(ValueError):
                breaks.verify(writer, reader, marker)


class BreakRecords(unittest.TestCase):
    def test_empty_use_is_not_face_erasure(self):
        reports = navigation()
        breaks.verify(*reports)
        with self.assertRaisesRegex(ValueError, 'individual erasure'):
            breaks.verify(*reports, require_erasure=True)
        breaks.verify(*navigation(True), require_erasure=True)

    def test_outline_can_hit_the_protected_support(self):
        reports = navigation()
        faces = reports[1]['markFaces']
        faces['aimedAt'] = faces['support']
        local = faces['interactions'][1]
        local.update(target=faces['support'], events=[True])
        breaks.verify(*reports)
        local.update(events=[False])
        with self.assertRaises(ValueError):
            breaks.verify(*reports)

    def test_refuse_stale_session_changed_payment_or_wrong_provider(self):
        for index, change in ((0, dict(markAccessAfterLogout=True)), (1, dict(markAccessBeforeLogout=False)),
                              (1, dict(checks=[])), (2, dict(expectedChalk='2.0.4')), (0, dict(chalkPackets={}))):
            reports = navigation()
            reports[index].update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                breaks.verify(*reports)

    def test_refuse_changed_ledger_missing_floor_and_unauthorized_face_use(self):
        for change in (dict(ledgerIntact=False), dict(supportsIntact=False), dict(remaining={}),
                       dict(damageAfter=5), dict(afterWall='air'), dict(after='floor')):
            reports = navigation(True)
            reports[1]['markFaces'].update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                breaks.verify(*reports)
        for index, change in ((0, dict(events=[False])), (1, dict(item='DEFAULT')),
                              (2, dict(reach=False)), (1, dict(block='FALSE'))):
            reports = navigation(True)
            reports[1]['markFaces']['interactions'][index].update(change)
            with self.subTest(change=change), self.assertRaises(ValueError):
                breaks.verify(*reports)

    def test_collect_loose_drop_and_keep_occupied_slot_zero(self):
        self.assertEqual(1, breaks.verify(*pocket()))

    def test_all_rotations(self):
        for dx, dz in ((1, 0), (0, 1), (-1, 0), (0, -1)):
            cache = f'{3*dx}, 85, {3*dz}'
            wall, mark, direct = breaks.targets('0, 85, 0', cache)
            self.assertEqual(wall, f'{-dz}, 85, {dx}')
            self.assertEqual(mark, f'{-dx-dz}, 85, {dx-dz}')
            self.assertEqual(direct, f'{-2*(dx+dz)}, 85, {2*(dx-dz)}')

    def test_cache_must_precede_clear_hand_with_the_same_paid_chalk(self):
        for update in (dict(selected=1), dict(remaining=''), dict(after='mark'), dict(actualDigest='other')):
            writer, reader, marker = pocket()
            reader['chalkCache'].update(update)
            with self.assertRaises(ValueError):
                breaks.verify(writer, reader, marker)

    def test_refuse_occupied_full_and_rearranged_hotbar(self):
        for update in (dict(requested=0, selected=0), dict(before={str(i): 'chalk' for i in range(9)}),
                       dict(after={'5': 'chalk'})):
            writer, reader, marker = pocket()
            reader['markHand'].update(update)
            with self.assertRaises(ValueError):
                breaks.verify(writer, reader, marker)

    def test_refuse_skipped_cancelled_and_partial_removals(self):
        for update in (dict(attempted=False), dict(result=False), dict(earlyCancellations=[True]), dict(cancellations=[]),
                       dict(cancellations=[True]), dict(cancellations=[False, False]), dict(remaining={}),
                       dict(after=dict(state='Block{minecraft:air}', floor='stone', entity='mark')),
                       dict(after=dict(state='Block{minecraft:air}', floor='missing'))):
            writer, reader, marker = pocket()
            reader['breakTrials'][2].update(update)
            with self.assertRaises(ValueError):
                breaks.verify(writer, reader, marker)

    def test_refuse_lost_duplicated_and_transferred_bricks(self):
        for update in (dict(first={}), dict(loose=1), dict(first={'1': 2}, second={})):
            writer, reader, marker = pocket()
            reader['panelDrops']['reopened'].update(update)
            with self.assertRaises(ValueError):
                breaks.verify(writer, reader, marker)

    def test_refuse_regranted_panel_wrong_world_or_unpaid_mark(self):
        writer, reader, marker = pocket()
        for field, value in (('world', 'other'), ('pid', reader['pid']), ('markData', 'different'), ('directServerMark', False)):
            with self.assertRaises(ValueError):
                breaks.verify(writer, reader, dict(marker, **{field: value}))
        for side in ('before', 'after'):
            reader['breakTrials'][-1][side]['recorded'] = True
        with self.assertRaises(ValueError):
            breaks.verify(writer, reader, marker)
