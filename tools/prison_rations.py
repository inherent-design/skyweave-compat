# SPDX-License-Identifier: Apache-2.0
"""Check a maintenance writer's native consumables and water-impact evidence."""

import argparse
import json
from pathlib import Path
from uuid import UUID

from prison_breaks import require, targets


def integer(row, key, low, high):
    value = row[key]
    require(type(value) is int and low <= value <= high, f'{key} outside {low}..{high}')
    return value


def water_impact(writer):
    wall, mark, _ = targets(writer['panel'], writer['cache'])
    row = writer['waterSplash']
    require(writer['protectedWall'] == wall and writer['mark'] == row['candle'] == mark,
            'wrong protected wall or candle')
    x, y, z = (2*m-w for m, w in zip(map(int, mark.split(', ')), map(int, wall.split(', '))))
    require(row['feet'] == f'{x}, {y}, {z}' and row['hit'] == f'{x}, {y-1}, {z}' and row['face'] == 'UP',
            'impact missed the candle neighbourhood')
    require(row['actor'] == writer['second'] != writer['first'] and row['hand'] == 'OFF_HAND'
            and row['potion'] == 'minecraft:water', 'wrong water throw')
    integer(row, 'projectiles', 1, 1)
    integer(row, 'remaining', 0, 0)
    integer(row, 'impacts', 1, 1)
    require(row['canceled'] is False and row['removed'] is True, 'incomplete water collision')
    require(row['litAtImpact'] is True and row['litAfter'] is True and row['restored'] is True,
            'candle extinguished or fixture left behind')
    integer(row, 'fireAtImpact', 17, 80)
    require(type(row['fireAfter']) is int and row['fireAfter'] <= 0, 'player still burning')
    return integer(row, 'start', 1, 400) + integer(row, 'elapsed', 1, 16)


def verify(writer):
    require(writer['mode'] == 'write' and writer['passed'] is True and writer['actualServerStopped'] is True
            and 'error' not in writer, 'incomplete writer')
    integer(writer, 'remainingPlayers', 0, 0)
    require(writer['placementControls'] is True and writer['cooldownControl'] is True, 'missing negative controls')
    end = water_impact(writer)
    ids = {UUID(writer['first']), UUID(writer['second']), UUID(writer['waterSplash']['projectile'])}
    require(len(ids) == 3, 'water or player identity reused')
    meals = ('minecraft:bread', 'minecraft:mushroom_stew', 'minecraft:carrot', 'kaleidoscope_cookery:dumpling')
    potions = ('fire_resistance', 'water_breathing', 'night_vision', 'swiftness')
    rows = writer['consumables']
    require(len(rows) == 12, 'incomplete consumable matrix')
    for index, row in enumerate(rows):
        start = integer(row, 'start', 1, 400)
        require(start == end+1 and row['passed'] is True, f'action order at {index}')
        hand = 'OFF_HAND' if index & 1 else 'MAIN_HAND'
        target = 'wall' if index & 2 else 'air'
        require((row['hand'], row['target']) == (hand, target), f'wrong hand or aim at {index}')
        for attempt in ('MAIN_HAND', 'OFF_HAND'):
            if target == 'wall' and (attempt == 'MAIN_HAND' or hand == 'OFF_HAND'):
                require(row[attempt] == 'PASS', 'missing block fallback')
            else:
                require(attempt not in row, 'extra block attempt')
        item = meals[index] if index < 4 else 'minecraft:potion' if index < 8 else 'minecraft:splash_potion'
        require(row['item'] == item, f'wrong item at {index}')
        if index in (0, 3) or 4 <= index < 8:
            table = 'food' if index < 4 else 'medical'
            require(row['loot'] == 'skyweave_prison:rooms/' + table, 'wrong native loot source')
            integer(row, 'seed', 42, 105)
        remainder = 'minecraft:bowl' if index == 1 else 'minecraft:glass_bottle' if 4 <= index < 8 else None
        count = int(remainder is not None)
        integer(row, 'returnCount', count, count)
        require(row.get('returnItem') == remainder, 'wrong remainder')
        if index < 8:
            duration = integer(row, 'duration', 1, 400)
            end = start + integer(row, 'elapsed', duration, duration)
            integer(row, 'remaining', 0, 0)
            if index < 4:
                integer(row, 'hunger', 5, 20)
            else:
                require(10 <= row['health'] <= 20, 'missing healing')
        else:
            end = start + integer(row, 'elapsed', 1, 16)
            projectile = UUID(row['projectile'])
            require(projectile not in ids, 'reused projectile')
            ids.add(projectile)
            require(row['potion'] == 'minecraft:' + potions[index-8], 'wrong splash')
            require(type(row['effectTicks']) is int and row['effectTicks'] > 0, 'missing effect')
    require(end <= 400 and end <= writer['tick'], 'writer ended before impact or exceeded action budget')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('writer', type=Path)
    args = parser.parse_args()
    try:
        verify(json.loads(args.writer.read_bytes()))
    except (OSError, ValueError, KeyError, TypeError, AttributeError) as error:
        parser.error(f'incomplete or inconsistent consumable evidence ({error})')
    print('Water impact and twelve hand-use records agree. Verify process exit and loaded artifacts separately.')
