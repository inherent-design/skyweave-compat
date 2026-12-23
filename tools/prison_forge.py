# SPDX-License-Identifier: Apache-2.0
"""Cross-check an owned Prison furnace action pair against the saved receipt."""
import argparse
import json
from pathlib import Path

from prison_journey import command_root, packed, require
from prison_landing_race import PROFILE


FIRST, SECOND = 'PrisonVisit', 'PrisonDiscover'
TARGET = '-173, 115, -188'
FURNACE = 'net.minecraft.world.inventory.FurnaceMenu'
INVENTORY = 'net.minecraft.world.inventory.InventoryMenu'
FEET = {FIRST: '-173, 115, -190', SECOND: '-172, 115, -190'}
COMMON = {'isolated-owned-world', 'paired-construction-seven', 'isolated-forge-profile',
          'upper-two-forge', 'ordinary-forge-positions', 'claimed-furnace', 'bound-forge-view'}
WRITE = {'fresh-forge', 'one-input-one-fuel', 'lit-same-menu', 'native-stone', 'invalid-peer',
         'untouched-peer', 'two-views-one-result', 'invalid-closed', 'untouched-closed',
         'paid-before-save', 'readable-action-marker'}
READ = {'matching-writer-new-process', 'same-action-scope', 'same-forge-receipt',
        'reopened-paid-result', 'one-peer-withdrawal', 'no-second-result',
        'missing-inventory-denied', 'replacement-revoked', 'replacement-refused'}


def use(row, actor, original, *, protected):
    require(row['actor'] == actor and row['actorPos'] == FEET[actor] and row['target'] == TARGET
            and row['peerInReach'] is True and row['hand'] == 'MAIN_HAND'
            and row['held'] == row['remainingHeld'] == '-' and row['sneaking'] is False, 'wrong forge interaction')
    for key in ('initial', 'final'):
        state = row[key]
        require(state['registry'] == state['type'] == 'minecraft:furnace' and state['valid'] is True
                and state['owned'] is original and state['recorded'] is original, 'wrong station claim')
    # A refusing context protects the replacement without binding a menu.
    require(row['capturable'] is (original or protected) and row['bound'] is original and row['before'] == INVENTORY
            and row['slot'] == row['remainingSlot'] and 0 <= row['slot'] < 9, 'wrong binding')
    if original:
        require(row['after'] == FURNACE and row['slots'] == 39 and row['containerId'] > 0
                and row['canceled'] is False and row['useItem'] == 'FALSE'
                and all(row['actor'+field] is True and row['peer'+field] is False
                        for field in ('Current', 'Permitted', 'Valid')), 'invalid menu access')
    else:
        if protected:
            require(row['actorCurrent'] is False and row['peerCurrent'] is False
                    and row['useBlock'] == row['useItem'] == 'FALSE' and row['result'] == 'PASS',
                    'replacement dispatched')
        require(row['before'] == row['after'] and row['containerId'] == 0 and row['canceled'] is True, 'replacement allowed')


def inventory_slots(inventory):
    """Mirror the 27 main slots and nine hotbar slots exposed by FurnaceMenu."""
    result = {}
    for key, stack in inventory.items():
        index = int(key)
        require(0 <= index <= 40 and str(index) == key and isinstance(stack, str) and stack,
                'invalid player slot')
        if index < 36:
            result[str(index+30 if index < 9 else index-6)] = stack
    return result


def menu_history(report, cold):
    # These are raw ItemStack.save strings. Compare them intact across packets,
    # including any components. The observer separately counts items by registry ID.
    actor = SECOND if cold else FIRST
    use_row = report['stationUses'][0]
    transactions = report['transactions']
    for tx in transactions:
        for who in FEET:
            view = tx[who]
            if who != actor or tx['stage'] in ('save-stone', 'retired'):
                require(view['menu'] == INVENTORY and view['id'] == 0 and 'slots' not in view,
                        'unexpected active menu at '+tx['stage'])
                continue
            require(view['menu'] == FURNACE and view['id'] == use_row['containerId']
                    and view['selected'] == use_row['slot'], 'changed furnace view at '+tx['stage'])
            expected = inventory_slots(view['inventory'])
            if tx['stage'] == 'deposit':
                supplied = transactions[0][FIRST]['inventory']
                expected.update({'0': supplied['6'], '1': supplied['7']})
            elif tx['stage'] in ('cooked', 'cold-result'):
                result = view['slots'].get('2', '')
                require('"minecraft:stone"' in result, 'wrong furnace result')
                expected['2'] = result
            require(view['slots'] == expected, 'menu and inventory disagree at '+tx['stage'])
    if cold:
        require(transactions[0][actor]['slots']['2'] == transactions[1][actor]['inventory']['6'],
                'changed output during withdrawal')
    checks = report['checks']
    require(checks.count('paid-forge-transfer') == (1 if cold else 2)
            and checks.count('bound-forge-view') == 2
            and checks.count('ordinary-block-reach') == len(report['stationUses']), 'missing or repeated furnace action')


def audit(report, cold):
    root = command_root(report)
    version, profile = {
        'prison': (7, PROFILE),
        'skyweave prison': (8, 'cc4694533591d1a2c5a436a152a46686b030147c0b486e39088955263fc1ae99'),
    }[root]
    require(report['passed'] is True and report['actualServerStopped'] is True and report['remainingPlayers'] == 0
            and report['mode'] == ('read' if cold else 'write') and report['pid'] > 0
            and report['first'] != report['second'] and report['profile'] == profile
            and report['constructionVersion'] == version, 'wrong cohort or incomplete shutdown')
    required = COMMON if version == 7 else (COMMON - {'paired-construction-seven'}) | {'wall-tank-construction-eight'}
    if cold and version == 8:
        required = required | {'missing-forge-claim', 'missing-forge-protected', 'missing-forge-no-recreation'}
    require(required.union(READ if cold else WRITE).issubset(report['checks']), 'missing action controls')
    require(report['exit'] == '-140, 73, -171' and report['entry'] == root + ' enter -1 -1',
            'unexpected signed entrance')
    forge = report['forge']
    require(forge['door'] == '-168, 115, -196' and forge['target'] == TARGET
            and forge['visitor'] == FEET[FIRST] and forge['peer'] == FEET[SECOND], 'wrong upper forge')
    if not cold:
        require(0 < forge['paidTick'] < forge['litTick'] < forge['cookedTick'] <= 400, 'invalid cook timeline')
    actors = [SECOND, FIRST, FIRST] if cold else [FIRST, SECOND]
    for i, (row, actor) in enumerate(zip(report['stationUses'], actors, strict=True)):
        use(row, actor, i < 2, protected=version == 8)
    stages = ['cold-result', 'withdrawn'] if cold else ['materials', 'deposit', 'cooked', 'save-stone']
    transactions = report['transactions']
    require([r['stage'] for r in transactions] == stages + (['retired'] if cold else []), 'transaction order')
    for stage, row in zip(stages, forge['ledger'], strict=True):
        slots = {}
        if stage == 'deposit':
            slots = {'0': 'minecraft:cobblestone*1', '1': 'minecraft:coal*1'}
        if stage in ('cooked', 'save-stone', 'cold-result'):
            slots = {'2': 'minecraft:stone*1'}
        require(row['stage'] == stage and row['slots'] == slots
                and row['lit'] is (stage not in ('materials', 'deposit')), 'invalid furnace at '+stage)
        cost = int(stage == 'materials')
        require(row[FIRST] == dict(input=cost, fuel=cost, stone=0)
                and row[SECOND] == dict(input=0, fuel=0, stone=int(stage == 'withdrawn')), 'wrong payment at '+stage)
    for row in transactions:
        require(all(row[a]['carried'] == '-' for a in FEET), 'item left on cursor')
    menu_history(report, cold)
    # Compare the raw player inventories as well as the observer's item totals.
    if cold:
        before = transactions[0][SECOND]['inventory']
        after = transactions[1][SECOND]['inventory']
        require('6' not in before and 'minecraft:stone' in after['6'] and after == {**before, '6': after['6']}
                and transactions[0][FIRST]['inventory'] == transactions[1][FIRST]['inventory'],
                'wrong cold inventory delta')
        require(all(transactions[-1][a]['inventory'] == transactions[-2][a]['inventory'] for a in FEET),
                'inventory changed after collection')
    else:
        before = transactions[0][FIRST]['inventory'].copy()
        require('"minecraft:cobblestone"' in before.pop('6') and '"minecraft:coal"' in before.pop('7'),
                'wrong fixture inputs')
        require(all(t[FIRST]['inventory'] == before and t[SECOND]['inventory'] == transactions[0][SECOND]['inventory']
                    for t in transactions[1:]), 'wrong writer inventory delta')


def verify(writer, marker, reader=None):
    audit(writer, False)
    fields = ('session', 'world', 'profile', 'first', 'second')
    expected = {k: writer[k] for k in fields}
    require(marker == dict(expected, pid=writer['pid'], exit=packed('-140, 73, -171'),
                           forge=packed(TARGET), stone=1), 'wrong saved receipt')
    if reader is None:
        return False
    audit(reader, True)
    require(reader['pid'] != writer['pid'] and all(reader[k] == writer[k] for k in fields), 'wrong cold process')
    require(writer['transactions'][2][FIRST]['slots']['2'] == reader['transactions'][0][SECOND]['slots']['2'],
            'changed output across restart')
    for actor in FEET:
        require(writer['transactions'][-1][actor]['inventory'] == reader['transactions'][0][actor]['inventory'],
                'changed inventory across restart')
    return True


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('writer', type=Path)
    parser.add_argument('marker', type=Path)
    parser.add_argument('--reader', type=Path)
    args = parser.parse_args()
    try:
        pair = verify(json.loads(args.writer.read_bytes()), json.loads(args.marker.read_bytes()),
                      json.loads(args.reader.read_bytes()) if args.reader else None)
    except (OSError, KeyError, ValueError, TypeError, IndexError, AttributeError) as error:
        print('Rejected forge evidence:', error)
        return 2
    print('Paid result collected once by peer' if pair else 'Writer only, cold withdrawal unverified')
    return 0 if pair else 1


if __name__ == '__main__':
    raise SystemExit(main())
