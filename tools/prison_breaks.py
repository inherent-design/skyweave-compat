# SPDX-License-Identifier: Apache-2.0
"""Cross-check paired maintenance reports without opening a world or running Minecraft."""

import argparse
import json
from pathlib import Path


def require(ok, message):
    if not ok:
        raise ValueError(message)


def drops(stage, row, expected, previous=None):
    """Count both loose items and carried stacks. Only loose drops can change owner."""
    loose = row['loose']
    require(type(loose) is int and loose >= 0, stage + ' loose count')
    total = loose
    for player in ('first', 'second'):
        slots = row[player]
        for slot, count in slots.items():
            require(slot in map(str, range(41)) and type(count) is int and count > 0, stage + ' slot')
            total += count
        if previous:
            for slot, count in previous[player].items():
                require(slots.get(slot, 0) >= count, f'{stage} lost {player} slot {slot}')
    require(type(row['total']) is int and row['total'] == total == expected, stage + ' sum')


def empty_slot(hand, paid):
    slots = hand['before']
    require(hand['previous'] == 5 and slots['5'] == paid, 'wrong initial hand')
    free = next((slot for slot in range(9) if str(slot) not in slots), None)
    require(free is not None, 'full hotbar')
    require(all(type(hand[key]) is int and hand[key] == free for key in ('requested', 'selected')),
            'wrong empty slot')
    require(slots == hand['after'], 'selection changed inventory')
    return free


def trial(row, actor, expected, target):
    name = row['name']
    remove = expected == 'REMOVE_MARK'
    require(row['actor'] == actor and row['target'] == target and row['expected'] == expected, name + ' intent')
    require(row['withinReach'] is (expected != 'TOO_FAR'), name + ' reach')
    require(row['attempted'] is True and row['result'] is remove, name + ' result')
    early = row['earlyCancellations']
    require(len(early) == 1 and early[0] is False, name + ' already cancelled')
    events = row['cancellations']
    require(len(events) == 1 and events[0] is (not remove), name + ' cancellation')
    require(row['inventory'] == row['remaining'], name + ' inventory')
    before, after = row['before'], row['after']
    if remove:
        require(before['mark'] and before['entity'] and str(row['slot']) not in row['inventory'], name + ' hand')
        require(after['state'] == 'Block{minecraft:air}' and 'entity' not in after and 'mark' not in after
                and before['floor'] == after['floor'], name + ' residue or floor')
    else:
        require(before == after, name + ' target changed')


def targets(panel, cache):
    # The pocket sits three blocks behind the wall. Rotate the test surfaces
    # with this heading so a report from another wing cannot substitute.
    x, y, z = map(int, panel.split(', '))
    cx, cy, cz = map(int, cache.split(', '))
    require(y == cy == 85 and (cx-x, cz-z) in {(3, 0), (-3, 0), (0, 3), (0, -3)}, 'pocket geometry')
    dx, dz = (cx-x)//3, (cz-z)//3

    def at(depth, across):
        return f'{x + depth*dx - across*dz}, {y}, {z + depth*dz + across*dx}'

    return at(0, 1), at(-1, 1), at(-2, 2)


def faces(writer, reader, marker, require_erasure):
    """Distinguish native block-use observations from actual face erasure."""
    require(marker['expectedChalk'] == '2.0.6' and 'DrawMarkServerboundPacket.class' in writer['chalkPackets'],
            'missing Chalk contract')
    for run in (writer, reader):
        require(run['expectedChalk'] == run['actionProviders']['chalk'] == marker['expectedChalk'],
                'different Chalk provider')
        require(run['markAccessBeforeLogout'] is True and run['markAccessAfterLogout'] is False,
                'wrong session authority')
    require('draw-preserved-personal-progress' in writer['checks']
            and 'removal-and-offhand-preserved-personal-progress' in reader['checks'], 'missing ledger comparison')
    wall, mark, _ = targets(writer['panel'], writer['cache'])
    result = reader['markFaces']
    require(result['actor'] == 'PrisonDiscover' and result['support'] == wall and result['target'] == mark,
            'different reader or mark')
    require(result['ledgerIntact'] is True and result['supportsIntact'] is True, 'mark affected progress or terrain')
    require(result['inventory'] == result['remaining'] and '5' in result['inventory']
            and result['damageBefore'] == 4 and result['damageAfter'] == 6, 'unexpected mark payment')
    single, both = result['single'], result['both']
    require(single and both and len({single, both, 'air'}) == 3, 'missing paid faces')
    erased = result['outcome'] == 'two-then-one-then-air'
    attempts = result['interactions']
    require(len(attempts) == (3 if erased else 2), 'missing or repeated face use')
    local = result['aimedAt']
    require(local in (wall, mark) and (not erased or local == mark), 'different outline')
    for i, attempt in enumerate(attempts):
        target = local if i == 1 else mark
        allowed = i > 0 and target == mark
        require(attempt['target'] == target and attempt['reach'] is (i > 0)
                and attempt['events'] == [not allowed], 'wrong reach or mark cancellation')
        if allowed:
            require(attempt['item'] == 'FALSE' and attempt['block'] in ('TRUE', 'DEFAULT'),
                    'wrong mark routing')
    if erased:
        require(result['afterWall'] == single and result['after'] == 'air', 'wrong surviving face')
    else:
        require(result['outcome'] == 'unchanged' and result['afterWall'] == result['after'] == both,
                'unexplained mark mutation')
        require(not require_erasure, 'block use left both faces unchanged, individual erasure via block use unverified')


def removal_packets(writer, reader):
    """Require the native face handler, independently of empty-hand use and mining."""
    methods = writer['chalkPackets']['DestroyMarkServerboundPacket.class']
    expected = {'<init>(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)V',
                'handle(Lnet/minecraft/network/protocol/PacketFlow;Lnet/minecraft/world/entity/player/Player;)Z'}
    require(expected <= set(methods), 'missing native face handler')
    result = reader['markFaces']
    require('removalPackets' in result, 'no face removal packet trials')
    checks = reader['checks']
    required = {'reader-first-debit', 'reader-second-debit', 'face-empty-hand',
                'erase-outline-wall', 'erase-outline-floor', 'mark-support-inventory-and-ledger-preserved'}
    require(required <= set(checks), 'missing payment, selection, outline or final preservation check')
    wall, mark, _ = targets(writer['panel'], writer['cache'])
    wx, y, wz = map(int, wall.split(', '))
    mx, _, mz = map(int, mark.split(', '))
    dx, dz = mx-wx, mz-wz
    side = {(1, 0): 'east', (-1, 0): 'west', (0, 1): 'south', (0, -1): 'north'}[dx, dz]
    near = f'{mx+dx}, {y}, {mz+dz}'
    # The observer steps from (13,1) to (5,-4) in the rotated maintenance room.
    far = f'{mx+9*dx-5*dz}, {y}, {mz+9*dz+5*dx}'
    require(result['outcome'] == 'unchanged' and result['aimedAt'] == mark and result['hitFace'] == side,
            'missing separate block-use control')
    require([trial['feet'] for trial in result['interactions']] == [far, near],
            'block and packet tests used different positions')
    one, two = result['single'], result['both']
    keys = {'air': [], one: ['up'], two: sorted([side, 'up'])}
    trials = result['removalPackets']
    plan = [('distant', mark, side, two, two), ('support', wall, side, two, two),
            ('wall', mark, side, two, one), ('floor', mark, 'up', one, 'air'),
            ('stale', mark, 'up', 'air', 'air')]
    require(len(trials) == len(plan), 'missing or extra removal attempt')
    for row, (name, target, direction, before, after) in zip(trials, plan, strict=True):
        local = name != 'distant'
        allowed = name in ('wall', 'floor')
        require(row['name'] == name and row['target'] == target and row['face'] == direction
                and row['feet'] == (near if local else far) and row['reach'] is local, 'wrong removal input '+name)
        require(row['permitted'] is allowed and row['handled'] is allowed and row['reverseFlow'] is False,
                'wrong removal authority '+name)
        require(row['before'] == before and row['after'] == after
                and row['facesBefore'] == keys[before] and row['facesAfter'] == keys[after], 'wrong faces '+name)
        require(row['supportIntact'] is row['inventoryIntact'] is row['ledgerIntact'] is True,
                'side effect during removal '+name)
        if allowed:
            require(row['outline'] == mark and row['hitFace'] == direction, 'wrong outline '+name)
        for stage in ('input', 'permission', 'result'):
            require(checks.count(f'erase-{stage}-{name}') == 1, 'missing or repeated removal check '+name)


def verify(writer, reader, marker, require_erasure=False, *, require_packet_erasure=False):
    """Current pack fixture with both optional providers selected."""
    for report, mode in ((writer, 'write'), (reader, 'read')):
        require(report['mode'] == mode and report['passed'] is True and report['actualServerStopped'] is True
                and report['remainingPlayers'] == 0, mode + ' incomplete')
    require(marker['pid'] == writer['pid'] != reader['pid'], 'process pair')
    for key in ('session', 'world', 'profile', 'first', 'second', 'expectedStorage', 'expectedWorkbench'):
        require(writer[key] == marker[key] == reader[key], 'changed ' + key)
    for key in ('table', 'panel', 'cache', 'replacementPanel', 'intactTable', 'constructionVersion'):
        require(writer[key] == reader[key], 'changed ' + key)
    require(writer['expectedStorage'] == 'lootr:lootr_barrel' and writer['expectedWorkbench'] == '21.1.2',
            'different fixture')
    require(writer['first'] != writer['second'], 'same actor')
    previous = None
    for report, stages in ((writer, [('before', 0), ('1', 1), ('2', 2), ('saved', 2)]),
                           (reader, [('reopened', 2), ('afterRemoval', 2)])):
        for stage, count in stages:
            row = report['panelDrops'][stage]
            drops(stage, row, count, previous)
            previous = row
    require(marker['panelDrops'] == writer['panelDrops']['saved'], 'wrong saved drops')
    paid = marker['selectedStack']
    require(marker['selectedSlot'] == reader['loginSlot'] == 5 and reader['loginStack'] == paid, 'login hand')
    for report, cold in ((writer, False), (reader, True)):
        cache = report['chalkCache']
        require(cache['cold'] is cold and cache['target'] == writer['chalkCache']['target'], 'different cache hit')
        require(cache['selected'] == cache['selectedAfter'] == 5 and cache['held'] == cache['remaining'] == paid,
                'changed hand at cache')
        require(cache['expectedDigest'] == cache['actualDigest'] == marker['other']
                and cache['before'] == cache['after'] == 'Block{minecraft:air}', 'changed personal cache or face')
    hand = reader['markHand']
    slot = empty_slot(hand, paid)
    for occupied in reader['panelDrops']['reopened']['second']:
        require(occupied in hand['before'], 'missing picked-up brick before selection')
    first, second = 'PrisonVisit', 'PrisonDiscover'
    spare = (first, 'PROTECTED', writer['replacementPanel'])
    warm, cold = writer['breakTrials'], reader['breakTrials']
    wall, mark, direct = targets(writer['panel'], writer['cache'])
    require(writer['mark'] == mark, 'wrong paid mark')
    require(len({wall, mark, writer['panel'], writer['replacementPanel']}) == 4, 'overlapping targets')
    required = [('distant-panel', first, 'TOO_FAR', writer['panel']),
                ('ordinary-wall', first, 'PROTECTED', wall), ('replacement-panel', *spare)]
    reopened = [('distant-mark', first, 'TOO_FAR', mark), ('marked-wall', second, 'PROTECTED', wall),
                ('two-face-mark', second, 'REMOVE_MARK', mark)]
    require(writer['directServerMark'] is marker['directServerMark'] is True, 'missing direct mark evidence')
    reopened.extend([('direct-mark', second, 'REMOVE_MARK', direct), ('replacement-panel', *spare)])
    for rows, plan in ((warm, required), (cold, reopened)):
        require(len(rows) == len(plan), 'unexpected trial count')
        for row, (name, actor, outcome, target) in zip(rows, plan):
            require(row['name'] == name, 'missing ' + name)
            trial(row, actor, outcome, target)
            if actor == second:
                require(row['slot'] == slot and row['inventory'] == hand['after'], name + ' selection')
    require(warm[0]['before']['recorded'] is True
            and warm[0]['before']['state'] == 'Block{minecraft:cracked_stone_bricks}', 'unclaimed original')
    require(warm[1]['before'] == cold[1]['before'], 'different support wall')
    require(warm[-1]['before'] == cold[-1]['before'] and cold[-1]['before']['recorded'] is False
            and warm[0]['before']['state'] == cold[-1]['before']['state'], 'replacement mismatch')
    require(cold[0]['before'] == cold[2]['before'], 'denial changed mark')
    for index, key in ((2, 'markData'), (3, 'directData')):
        require(writer[key] == marker[key] == cold[index]['before']['mark'], 'changed ' + key)
    if require_erasure or require_packet_erasure or any('expectedChalk' in item for item in (writer, reader, marker)) or 'markFaces' in reader:
        faces(writer, reader, marker, require_erasure)
    if require_packet_erasure or 'removalPackets' in reader.get('markFaces', {}):
        removal_packets(writer, reader)
    return slot


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('writer', type=Path)
    parser.add_argument('reader', type=Path)
    parser.add_argument('marker', type=Path)
    mechanism = parser.add_mutually_exclusive_group()
    mechanism.add_argument('--require-erasure', action='store_true', help='require empty-hand block use to clear each face')
    mechanism.add_argument('--require-packet-erasure', action='store_true', help='require native Chalk handler removal of each face')
    args = parser.parse_args()
    try:
        writer, reader, marker = (json.loads(path.read_bytes()) for path in (args.writer, args.reader, args.marker))
        chosen = verify(writer, reader, marker, args.require_erasure, require_packet_erasure=args.require_packet_erasure)
        if 'markFaces' in reader:
            print('Empty-hand block use observed', reader['markFaces']['outcome'])
            if 'removalPackets' in reader['markFaces']:
                print('Chalk handler removed the wall face, then the floor. Remote, support and stale requests refused.')
    except (OSError, ValueError, KeyError, IndexError, TypeError, AttributeError) as error:
        parser.error(f'incomplete or inconsistent break evidence ({error})')
    print(f'Paired break records agree. Empty hotbar index {chosen}. Check provider versions and process exits separately.')
