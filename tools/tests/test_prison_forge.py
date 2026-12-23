# SPDX-License-Identifier: Apache-2.0
"""Synthetic event receipts for the furnace checker. No native game behavior is simulated."""
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import prison_forge as forge


ROCK = '{count:1,id:"minecraft:cobblestone"}'
COAL = '{count:1,id:"minecraft:coal"}'
STONE = '{count:1,id:"minecraft:stone"}'


def interaction(actor, original=True):
    state = dict(registry='minecraft:furnace', type='minecraft:furnace', valid=True,
                 owned=original, recorded=original)
    return dict(actor=actor, actorPos=forge.FEET[actor], target=forge.TARGET, peerInReach=True,
                hand='MAIN_HAND', held='-', remainingHeld='-', sneaking=False, initial=state, final=state.copy(), bound=original, capturable=original,
                before=forge.INVENTORY, after=forge.FURNACE if original else forge.INVENTORY,
                containerId=1 if original else 0, slot=0, remainingSlot=0,
                canceled=not original, slots=39, useItem='FALSE', actorCurrent=True, actorPermitted=True,
                actorValid=True, peerCurrent=False, peerPermitted=False, peerValid=False)


def pair():
    a, b = forge.FIRST, forge.SECOND
    identity = dict(session='s', first='a', second='b', world='w', profile=forge.PROFILE)
    marker = dict(identity, pid=13, exit=forge.packed('-140, 73, -171'), forge=forge.packed(forge.TARGET), stone=1)
    reports = []
    for cold in (False, True):
        details = dict(door='-168, 115, -196', target=forge.TARGET, visitor=forge.FEET[a], peer=forge.FEET[b],
                       paidTick=11, litTick=12, cookedTick=211, ledger=[])
        uses = [interaction(b), interaction(a), interaction(a, False)] if cold else [interaction(a), interaction(b)]
        transactions = []
        for stage in (['cold-result', 'withdrawn', 'retired'] if cold else
                      ['materials', 'deposit', 'cooked', 'save-stone']):
            raw = {'6': ROCK, '7': COAL} if stage == 'materials' else {}
            out = {'6': STONE} if stage in ('withdrawn', 'retired') else {}
            tx = {'stage': stage, a: dict(carried='-', menu=forge.INVENTORY, id=0, selected=0, inventory=raw),
                  b: dict(carried='-', menu=forge.INVENTORY, id=0, selected=0, inventory=out)}
            views = {'materials': {'36': ROCK, '37': COAL}, 'deposit': {'0': ROCK, '1': COAL},
                     'cooked': {'2': STONE}, 'cold-result': {'2': STONE}, 'withdrawn': {'36': STONE}}
            if stage in views:
                tx[b if cold else a].update(menu=forge.FURNACE, id=1, slots=views[stage])
            transactions.append(tx)
            if stage == 'retired':
                continue
            slots = {}
            if stage == 'deposit':
                slots = {'0': 'minecraft:cobblestone*1', '1': 'minecraft:coal*1'}
            elif stage in ('cold-result', 'save-stone', 'cooked'):
                slots = {'2': 'minecraft:stone*1'}
            details['ledger'].append({'stage': stage, 'slots': slots, 'lit': not raw and stage != 'deposit',
                                      a: dict(input=int(bool(raw)), fuel=int(bool(raw)), stone=0),
                                      b: dict(input=0, fuel=0, stone=len(out))})
        checks = sorted(forge.COMMON | (forge.READ if cold else forge.WRITE))
        checks += ['ordinary-block-reach'] * len(uses) + ['bound-forge-view']
        checks += ['paid-forge-transfer'] * (1 if cold else 2)
        reports.append(dict(identity, mode='read' if cold else 'write', pid=17 if cold else 13,
                            exit='-140, 73, -171', entry='prison enter -1 -1',
                            constructionVersion=7, skyweave_prison='0.2.0', skyweave_compat='0.56.0',
                            passed=True, actualServerStopped=True, remainingPlayers=0, forge=details,
                            checks=checks,
                            stationUses=uses, transactions=transactions))
    return reports[0], marker, reports[1]


class ForgeTest(unittest.TestCase):
    def test_current_forge_requires_the_current_construction_witness(self):
        writer, marker, reader = pair()
        marker['profile'] = 'cc4694533591d1a2c5a436a152a46686b030147c0b486e39088955263fc1ae99'
        for report in (writer, reader):
            report.update(profile=marker['profile'], constructionVersion=8, entry='skyweave prison enter -1 -1',
                          skyweave_prison='0.2.2-prison-dev.5', skyweave_compat='0.59.0-prison-dev.5')
            report['checks'].remove('paired-construction-seven')
            report['checks'].append('wall-tank-construction-eight')
        with self.assertRaisesRegex(ValueError, 'missing action controls'):
            forge.verify(writer, marker, reader)
        replacement = reader['stationUses'][-1]
        replacement.update(capturable=True, actorCurrent=False, useBlock='FALSE', result='PASS')
        reader['checks'].extend(['missing-forge-claim', 'missing-forge-protected', 'missing-forge-no-recreation'])
        self.assertTrue(forge.verify(writer, marker, reader))
        replacement['bound'] = True
        with self.assertRaisesRegex(ValueError, 'wrong binding'):
            forge.verify(writer, marker, reader)
        replacement['bound'] = False
        reader['checks'].remove('wall-tank-construction-eight')
        reader['checks'].append('paired-construction-seven')
        with self.assertRaisesRegex(ValueError, 'missing action controls'):
            forge.verify(writer, marker, reader)

    def test_requires_reader(self):
        writer, marker, reader = pair()
        self.assertFalse(forge.verify(writer, marker))
        self.assertTrue(forge.verify(writer, marker, reader))

    def test_main_inventory_and_equipment_do_not_alias_station_slots(self):
        self.assertEqual(forge.inventory_slots({'0': 'a', '8': 'b', '9': 'c', '35': 'd', '36': 'e', '40': 'f'}),
                         {'30': 'a', '38': 'b', '3': 'c', '29': 'd'})

    def test_component_change_between_save_and_reopen(self):
        w, m, r = pair()
        w['transactions'][2][forge.FIRST]['slots']['2'] = '{components:{x:1},count:1,id:"minecraft:stone"}'
        with self.assertRaisesRegex(ValueError, 'changed output across restart'):
            forge.verify(w, m, r)

    def test_missing_or_copied_raw_output(self):
        for slots in ({}, {'2': STONE, '36': STONE}):
            w, m, r = pair()
            r['transactions'][0][forge.SECOND]['slots'] = slots
            with self.assertRaises(ValueError):
                forge.verify(w, m, r)

    def test_rejects_contrary_evidence_even_on_pass(self):
        for change in (
            lambda w, m, r: m.update(stone=2),
            lambda w, m, r: w['transactions'][0][forge.FIRST]['slots'].update({'37': ROCK}),
            lambda w, m, r: w['transactions'][1][forge.FIRST].update(id=2),
            lambda w, m, r: w['transactions'][1][forge.FIRST]['slots'].update({'36': ROCK}),
            lambda w, m, r: w['transactions'][2][forge.FIRST].update(menu=forge.INVENTORY),
            lambda w, m, r: w['transactions'][3][forge.SECOND].update(menu=forge.FURNACE),
            lambda w, m, r: r['transactions'][0][forge.SECOND].update(selected=6),
            lambda w, m, r: r['transactions'][1][forge.SECOND]['slots'].update({'2': STONE}),
            lambda w, m, r: w['checks'].remove('paid-forge-transfer'),
            lambda w, m, r: r['stationUses'][2].update(containerId=1),
            lambda w, m, r: r.update(pid=w['pid']),
            lambda w, m, r: r.update(entry='prison enter 0 0'),
            lambda w, m, r: r['stationUses'][0].update(held='minecraft:stone'),
            lambda w, m, r: w.update(actualServerStopped=False),
            lambda w, m, r: r.update(second='c'),
            lambda w, m, r: w['forge'].update(litTick=211),
            lambda w, m, r: w['forge']['ledger'][1]['slots'].pop('1'),
            lambda w, m, r: r['forge']['ledger'][0]['slots'].update({'2': 'minecraft:stone*2'}),
            lambda w, m, r: r['forge']['ledger'][1][forge.FIRST].update(stone=1),
            lambda w, m, r: r['stationUses'][0].update(peerValid=True),
            lambda w, m, r: w['stationUses'].pop(),
            lambda w, m, r: r['stationUses'][-1]['initial'].update(owned=True),
            lambda w, m, r: w['transactions'][2][forge.FIRST].update(carried='minecraft:stone'),
            lambda w, m, r: r['transactions'][1][forge.SECOND]['inventory'].update({'7': 'minecraft:stone'}),
            lambda w, m, r: r['checks'].remove('missing-inventory-denied'),
        ):
            with self.subTest(change=change):
                reports = pair()
                change(*reports)
                with self.assertRaises(ValueError):
                    forge.verify(*reports)
