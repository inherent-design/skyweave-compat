# SPDX-License-Identifier: Apache-2.0
"""Verify a connected Survival hand-use trial after exit discovery."""

import re
from uuid import UUID

from prison_fixture import digest
from prison_gallery import require


ACTIONS = ('deny', 'eat', 'drink', 'splash')
ITEMS = ('stone', 'bread', 'potion', 'splash_potion')
# Four supplied slots followed by the offhand. G is the returned bottle.
BEFORE = ('SBPT-', 'SBPT-', 'S-PT-', 'S-G-T')
AFTER = ('SBPT-', 'S-PT-', 'S-GT-', 'S-G--')
WALL = '215, 97, 729'
FLOOR = '215, 96, 728'


def integer(value, low=0, high=2**31-1):
    require(type(value) is int and low <= value <= high, 'invalid ration count or clock')
    return value


def usage(row):
    values = row['used']
    require(isinstance(values, list) and len(values) == 4, 'missing use statistics')
    return [integer(n) for n in values]


def target(click, index):
    attempts = click['attempts']
    hands = [('MAIN_HAND', ITEMS[index])]
    if index == 0 and len(attempts) == 2:
        hands.append(('OFF_HAND', 'air'))
    if index == 3:
        hands = [('MAIN_HAND', 'air'), ('OFF_HAND', 'splash_potion')]
    require(len(attempts) == len(hands), 'missing or repeated ration block attempt')
    for attempt, (hand, item) in zip(attempts, hands):
        require((attempt['pos'], attempt['face']) == ((FLOOR, 'UP') if index == 3 else (WALL, 'NORTH'))
                and attempt['hand'] == hand and attempt['item'] == 'minecraft:' + item
                and attempt['sneaking'] is (index == 2), 'wrong target, hand or posture')
        if item in ('stone', 'air'):
            require(attempt['canceled'] is True, 'missing protected block denial')
        else:
            require(attempt['canceled'] is False and attempt['block'] == attempt['use'] == 'FALSE',
                    'missing protected block fallback')


def state(row, slot, items, sneaking):
    require(integer(row['slot'], 0, 8) == slot and row['items'] == items and row['using'] is False
            and row['sneaking'] is sneaking and row['fire'] is ('G' in items)
            and row['breathing'] is (items == AFTER[-1]), 'wrong ration inventory or effect')
    integer(row['food'], 0, 20)
    return integer(row['tick'], 1)


def held(click, index, events):
    old, new = click['server'], click['afterServer']
    require(click['serverUsing'] is True, 'server never used held item')
    integer(click['remaining'], 1, 32)
    integer(click['released'], click['at'] + click['remaining'], click['finished'] - 12)
    pair = new['consumption'][len(events):]
    require(len(pair) == 2, 'missing or duplicate server use')
    for event, phase in zip(pair, ('start', 'finish')):
        require(event['phase'] == phase and event['item'] == 'minecraft:' + ITEMS[index]
                and event['canceled'] is False and event['sneaking'] is (index == 2),
                'interrupted or substituted server use')
        integer(event['tick'], old['tick'], new['tick'])
    start, finish = pair
    require(finish['tick'] - start['tick'] == integer(start['duration'], 32, 32),
            'server use duration changed')
    integer(finish['duration'], 0, 0)
    if index == 1:
        require(old['food'] < 20 and click['client']['food'] < 20
                and new['food'] >= old['food'] + 5 and click['afterClient']['food'] >= old['food'] + 5,
                'bread did not restore hunger')
    return events + pair


def impact(click, actor):
    old, new = click['server'], click['afterServer']
    require(len(new['impacts']) == 1, 'expected one native splash collision')
    hit = new['impacts'][0]
    require(str(UUID(hit['projectile'])) == hit['projectile'] != actor
            and hit['canceled'] is False and hit['matching'] is True
            and type(hit['distance']) in (float, int) and 0 <= hit['distance'] < 4,
            'wrong or canceled splash')
    integer(hit['tick'], old['tick'], new['tick'])
    # A thrown potion arcs above the crosshair ray and can hit the pier.
    require((hit['pos'], hit['face']) in ((WALL, 'NORTH'), ('215, 98, 729', 'NORTH'), (FLOOR, 'UP')),
            'splash missed the landing')


def verify(report, captures):
    trace = report['rationWalk']
    status = report['views'][1]['status']
    slots = trace['slots']
    require(all(trace[k] == status[k] for k in ('actor', 'world', 'provider'))
            and trace['wall'] == 'minecraft:smooth_quartz' and trace['floor'] == 'create:cut_andesite_bricks'
            and len(slots) == 4 and [integer(slot, 0, 8) for slot in slots] == sorted(set(slots)),
            'changed ration station')
    order = ['completed-native-frame-after-discovery', *('actual-iris-state-ration-' + a for a in ACTIONS),
             'native-ration-use', 'client-ceiling-cache-retired', 'native-world-and-integrated-server-retired']
    require([k for k in report['checks'] if k in order] == order, 'ration checks out of order')
    actions = trace['actions']
    require([c['action'] for c in actions] == list(ACTIONS), 'incomplete ration sequence')
    last = {side: report['contactSteps'][-1][side][3] for side in ('client', 'server')}
    finished = 0
    stats = usage(actions[0]['server'])
    events = []
    frames = {view['status']['frameSha256'] for view in report['views']}
    # These actions all run on one uninterrupted client connection. The
    # integrated server has an independent clock and can advance differently.
    client_offset = integer(actions[0]['at']) - integer(actions[0]['client']['tick'])
    for index, click in enumerate(actions):
        target(click, index)
        at = integer(click['at'], finished + 6)
        if index == 3:
            integer(trace['swapAt'], finished + 6, at - 1)
            swap = trace['beforeSwap']
            tick = state(swap, slots[3], AFTER[2], False)
            require(last['server'] <= tick <= click['server']['tick'] and usage(swap) == stats
                    and swap['consumption'] == events and swap['impacts'] == [], 'unpaid or mistimed hand swap')
        limit = finished + 150 if index else at + 144
        finished = integer(click['finished'], at + 12, min(limit, integer(report['ticks'], 1, 4799)))
        for side in ('client', 'server'):
            pre = state(click[side], slots[index], BEFORE[index], index == 2)
            post = state(click['after' + side.title()], slots[index], AFTER[index], index == 2)
            require(last[side] <= pre < post, 'reversed ration observations')
            if side == 'client':
                require(at-pre == finished-post == client_offset, 'discontinuous client ration input')
                integer(click['captured'], pre + 12, post - 1)
            last[side] = post
        old, new = click['server'], click['afterServer']
        require(usage(old) == stats and old['consumption'] == events and old['impacts'] == [],
                'unattributed action before Use')
        if index:
            stats[index] += 1
        if index in (1, 2):
            events = held(click, index, events)
        else:
            require(not {'remaining', 'released', 'serverUsing'}.intersection(click), 'unexpected held action')
        require(usage(new) == stats and new['consumption'] == events, 'wrong debit or event history')
        if index == 3:
            impact(click, trace['actor'])
        else:
            require(new['impacts'] == [], 'early splash')
        frame = click['frameSha256']
        require(click['irisActive'] is click['irisEnabled'] is False and click['irisError'] == 'Optional.empty'
                and re.fullmatch('[0-9a-f]{64}', frame) and frame not in frames, 'invalid ration capture')
        if captures is not None:
            image = captures / 'writer' / ('ration-' + ACTIONS[index]) / 'frame.jpg'
            require(not image.is_symlink() and image.is_file() and 0 < image.stat().st_size <= 512*1024
                    and digest(image) == frame, 'ration image mismatch')
        frames.add(frame)
    require(integer(trace['waitTicks'], 1, 150) == finished-actions[-2]['finished']
            and trace['phase'] == 'splash' and trace['client'] == actions[-1]['afterClient']
            and trace['server'] == actions[-1]['afterServer'], 'missing final ration state')
