# SPDX-License-Identifier: Apache-2.0
"""Synthetic maintenance evidence only."""

from pathlib import Path
import sys
import unittest
from uuid import UUID

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from prison_rations import verify


def writer():
    actor = str(UUID(int=2))
    water = dict(actor=actor, feet='-181, 85, -173', hit='-181, 84, -173', face='UP',
                 hand='OFF_HAND', potion='minecraft:water', candle='-182, 85, -173',
                 projectile=str(UUID(int=3)), projectiles=1, impacts=1, canceled=False, remaining=0,
                 litAtImpact=True, litAfter=True, restored=True, fireAtImpact=77, fireAfter=-20,
                 removed=True, start=30, elapsed=4)
    rows = []
    tick = 35
    items = ['minecraft:bread', 'minecraft:mushroom_stew', 'minecraft:carrot', 'kaleidoscope_cookery:dumpling']
    items += ['minecraft:potion']*4 + ['minecraft:splash_potion']*4
    for i, item in enumerate(items):
        hand, target = [('MAIN_HAND', 'air'), ('OFF_HAND', 'air'),
                        ('MAIN_HAND', 'wall'), ('OFF_HAND', 'wall')][i % 4]
        row = dict(hand=hand, target=target, item=item, passed=True, start=tick, returnCount=0)
        if target == 'wall':
            row.update(MAIN_HAND='PASS')
            row[hand] = 'PASS'
        if i < 8:
            row.update(hunger=7, health=10, duration=32, remaining=0, elapsed=32)
            if i in (0, 3):
                row.update(loot='skyweave_prison:rooms/food', seed=43)
            if i == 1:
                row.update(returnCount=1, returnItem='minecraft:bowl')
            if i >= 4:
                row.update(loot='skyweave_prison:rooms/medical', seed=42, returnCount=1,
                           returnItem='minecraft:glass_bottle')
        else:
            kind = ['fire_resistance', 'water_breathing', 'night_vision', 'swiftness'][i-8]
            row.update(projectile=str(UUID(int=i)), potion='minecraft:'+kind, effectTicks=400, elapsed=5)
        rows.append(row)
        tick += row['elapsed'] + 1
    return dict(mode='write', actualServerStopped=True, passed=True, remainingPlayers=0, tick=tick,
                first=str(UUID(int=1)), second=actor, panel='-183, 85, -172', cache='-186, 85, -172',
                protectedWall='-183, 85, -173', mark='-182, 85, -173', waterSplash=water,
                cooldownControl=True, placementControls=True, consumables=rows)


class Rations(unittest.TestCase):
    def test_maintenance_writer(self):
        verify(writer())

    def test_miss_or_extinguished_candle_is_not_a_pass(self):
        for key, value in dict(hit='-181, 84, -174', face='NORTH', feet='-180, 85, -173',
                               candle='-182, 85, -172', impacts=0, canceled=True, removed=False,
                               litAtImpact=False, litAfter=False, restored=False).items():
            with self.subTest(key=key), self.assertRaises(ValueError):
                report = writer()
                report['waterSplash'][key] = value
                verify(report)

    def test_native_entity_effect_and_payment_required(self):
        for key, value in dict(actor=str(UUID(int=1)), hand='MAIN_HAND', potion='minecraft:mundane',
                               fireAtImpact=0, fireAfter=4, projectiles=True, remaining=1, elapsed=80).items():
            with self.subTest(key=key), self.assertRaises(ValueError):
                report = writer()
                report['waterSplash'][key] = value
                verify(report)

    def test_deny_bad_fallback_debit_or_effect(self):
        for i, update in [(0, dict(hunger=4)), (1, dict(returnItem='minecraft:bread')),
                          (2, dict(elapsed=1)), (3, dict(MAIN_HAND='FAIL')), (3, dict(OFF_HAND='SUCCESS')),
                          (4, dict(health=6)), (5, dict(returnCount=2)), (6, dict(loot='wrong')),
                          (7, dict(start=35)), (8, dict(projectile=str(UUID(int=3)))),
                          (9, dict(effectTicks=0)), (10, dict(potion='minecraft:water')),
                          (11, dict(projectile=str(UUID(int=10))))]:
            with self.subTest(i=i, update=update), self.assertRaises(ValueError):
                report = writer()
                report['consumables'][i].update(update)
                verify(report)

    def test_require_completed_run_and_controls(self):
        for key, value in dict(tick=20, mode='read', actualServerStopped=False, passed=False,
                               placementControls=False, cooldownControl=False, consumables=[]).items():
            with self.subTest(key=key), self.assertRaises(ValueError):
                report = writer()
                report[key] = value
                verify(report)
