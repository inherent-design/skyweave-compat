# SPDX-License-Identifier: Apache-2.0
"""Check delivered room directions and dedicated collision walks across a cold restart."""
import argparse
import json
from pathlib import Path


housing = {'Double-loaded cells', 'Stacked gallery', 'Split-level cells', 'Radial cells',
           'Dormitory', 'Isolation cells'}
optional = {'Intake and property', 'Infirmary', 'Visitation', 'Forge', 'Weaving room',
            'Workshop', 'Staff archive', 'Library', 'Chapel'}
# Entries are in corridor order, left wing before right.
SLOTS = [
    [(1, -41, 'Showers'), (1, -28, 'Restroom'), (1, 0, housing),
     (-1, -43, 'Checkpoint'), (-1, -31, 'Guard room'), (-1, 0, housing)],
    [(1, -35, 'Maintenance'), (1, -15, 'Laundry'), (1, 8, optional),
     (-1, -30, 'Janitorial supplies'), (-1, -10, 'Mess hall'), (-1, 11, 'Kitchen')],
    [(1, -36, optional | {'Execution chamber'}), (1, -11, optional), (1, 14, optional),
     (-1, -33, 'Administration'), (-1, 0, housing | optional)],
]

def require(value, message):
    if not value:
        raise ValueError(message)


def route(x, z, radius, turns, side, level, along):
    """Horizontal axes are measured from the exit, with forward toward the court."""
    fx, fz = [(0, 1), (-1, 0), (0, -1), (1, 0)][turns]
    points = []

    def step(across, y, forward):
        points.append((x + forward * fx + across * side * fz, y, z + forward * fz - across * side * fx))

    step(0, 49, 4)
    step(0, 49, radius + 8)
    step(radius - 4, 49, radius + 8)
    step(radius - 4, 55, radius + 16)
    step(radius + 4, 55, radius + 16)
    if level == 0:
        step(radius + 10, 55, radius + 16)
    else:
        step(radius + 4, 85, radius - 26)
        step(radius + 10, 85, radius - 26)
        if level == 2:
            step(radius + 10, 85, radius + 16)
            step(radius + 4, 85, radius + 16)
            step(radius + 4, 115, radius - 26)
            step(radius + 10, 115, radius - 26)
    for distance in (radius + 10, radius + 12):
        step(distance, 55 + 30 * level, radius + 20 + along)
    return points


def hall_path(x, height, z, turns):
    """Connect the exact operator arrival to the shared first turn of every door route."""
    fx, fz = [(0, 1), (-1, 0), (0, -1), (1, 0)][turns]
    east = 2 if x % 16 < 14 else -2
    across, forward = east * fz, east * fx
    points = [(x + east, height, z)]

    def step(u, y, v):
        points.append((x + v * fx + u * fz, y, z + v * fz - u * fx))

    if height == 49:
        if forward == -2:
            across = -2
            step(across, 49, -2)
        if across:
            step(across, 49, 2)
            step(0, 49, 2)
    else:
        if across == 2:
            forward = 2
            step(2, height, 2)
        step(-4, height, forward)
        for landing in range(height - 12, 49, -24):
            step(-4, landing, -16)
            step(4, landing, -16)
            step(4, landing - 12, 0)
            if landing > 61:
                step(-4, landing - 12, 0)
        step(4, 49, 2)
        step(0, 49, 2)
    step(0, 49, 4)
    return points


def position(point):
    return ' '.join(map(str, point))


def instructions(points):
    lines = ['Start at ' + position(points[0])]
    for (x, y, z), end in zip(points, points[1:]):
        a, b, c = end
        verb = 'Walk' if b == y else 'Climb' if b > y else 'Descend'
        direction = ('north' if c < z else 'south') if a == x else ('west' if a < x else 'east')
        lines.append(f'{verb} {direction}  {position(end)}')
    return [lines[0], *(' | '.join(lines[i:i+2]) for i in range(1, len(lines), 2))]


def hints(points):
    legs = [leg for pair in instructions(points)[1:] for leg in pair.split(' | ')]
    result = []
    for i, (start, stop) in enumerate(zip(points, points[1:])):
        following = 'End of route.' if i+1 == len(legs) else 'Then '+legs[i+1].split('  ')[0].lower()+'.'
        result.append(f'Move {i+1} of {len(legs)}\nStart at {position(start)}\nStop at {position(stop)}\n{following}')
    return result


def lower_page(body, x, z, radius, turns):
    """Read each door label from the page that supplied the hall command."""
    lines = body.split('\n')
    facing = ('south', 'west', 'north', 'east')[turns]
    require(len(lines) == 10 and lines[:2] == [f'Lower rooms at Y55. Face {facing} at Y49.',
                                               'Entry to hall  Hall to entry  Middle  Upper'],
            'wrong hall directory')
    names, labels = set(), []
    for n, (side, along, allowed) in enumerate(SLOTS[0], 1):
        points = route(x, z, radius, turns, side, 0, along)
        if n in (1, 4):
            stair = 'Left' if side == 1 else 'Right'
            require(lines[2 if n == 1 else 6] == stair+' stair at '+position(points[2])+'  Climb to Y55',
                    'wrong hall stair')
        label = lines[n+2 if n <= 3 else n+3]
        family, door = label.split('  ')
        require((family == allowed if isinstance(allowed, str) else family in allowed)
                and family not in names and door == position(points[-1]), 'wrong lower room')
        names.add(family)
        labels.append(label)
    return labels


def survey(proof, required):
    walks = proof['doorWalks']
    height = proof['returnSurvey']['entryY']
    owner = proof['returnSurvey'][str(height)]
    radius, turns = owner['radius'], owner['turns']
    require(type(walks['radius']) is type(walks['turns']) is int
            and (walks['radius'], walks['turns']) == (radius, turns), 'Wrong owner of room routes')
    required.update(('door-suggestions-no-generation', 'door-suggestions-permissions-and-reversals'))
    x, z = proof['exitX'], proof['exitZ']
    names, routes, crossed = set(), {'radius', 'turns'}, set()
    measured = any(isinstance(row, dict) and ('outHints' in row or 'backHints' in row) for row in walks.values())

    linked = any(isinstance(row, dict) and ('outNext' in row or 'backNext' in row) for row in walks.values())

    def check_text(row, outward, back):
        if linked:
            require(measured and row.get('outNext') == row['command']+' next'
                    and row.get('backNext') == row['command']+' back next', 'Wrong next move suggestion')
            for lines in (outward, back):
                lines[-2] += '  Next move'
        return row['out'].splitlines() == outward and row['back'].splitlines() == back

    def record(key, points):
        if measured:
            require(walks[key].get('outHints') == hints(points)
                    and walks[key].get('backHints') == hints(points[::-1]), 'Wrong walking hints for '+key)
        routes.add(key)
        for (a, _, b), (c, _, d) in zip(points, points[1:]):
            crossed.update((i, j) for i in range(min(a, c)//16, max(a, c)//16 + 1)
                           for j in range(min(b, d)//16, max(b, d)//16 + 1))
        required.update(('clear-origin-' + key, 'native-connected-walk-' + key + '-1',
                         'native-connected-walk-' + key + '--1'))

    if any(key.startswith('hall-') for key in walks):
        required.add('door-suggestions-hall-links')
        for y in (49, 73, 97):
            key = f'hall-{y}'
            row = walks[key]
            socket = proof['returnSurvey'][str(y)]
            a, _, b = map(int, socket['exit'].split(', '))
            command = f'skyweave prison guide rooms {a} {y} {b} lower'
            labels = lower_page(row['page'], a, b, socket['radius'], socket['turns'])
            if y == height:
                require(labels == [walks[f'door-lower-{n}']['door'] for n in range(1, 7)], 'different lower doors')
            points = hall_path(a, y, b, socket['turns'])
            outward = ['Court entry to ground hall', *instructions(points), 'Hall to entry', '/' + command]
            back = ['Ground hall to court entry', *instructions(points[::-1]), 'Entry to hall', '/' + command]
            require(row['command'] == command + ' hall' and check_text(row, outward, back), 'Wrong entry instructions for ' + key)
            record(key, points)

    for level, floor in enumerate(('lower', 'middle', 'upper')):
        command = f'skyweave prison guide rooms {x} {height} {z} {floor}'
        for index, (side, along, allowed) in enumerate(SLOTS[level], 1):
            key = f'door-{floor}-{index}'
            row = walks[key]
            points = route(x, z, radius, turns, side, level, along)
            name, at = row['door'].split('  ')
            require(name not in names and (name == allowed if isinstance(allowed, str) else name in allowed)
                    and at == position(points[-1]) and row['command'] == f'{command} {index}', 'Wrong door ' + key)
            names.add(name)
            outward = ['Ground hall to ' + name, *instructions(points), 'Show return route', '/' + command]
            back = [name + ' to ground hall', *instructions(points[::-1]), 'Show outward route', '/' + command]
            require(check_text(row, outward, back), 'Wrong room instructions for ' + key)
            record(key, points)
    require(walks.keys() == routes, 'Wrong set of room walks')
    return crossed


def compare(writer, reader, *, require_halls=False, require_hints=False, require_links=False):
    from prison_courts import observations
    for proof in (writer, reader):
        if require_halls or require_hints or require_links:
            require(all(f'hall-{y}' in proof['doorWalks'] for y in (49, 73, 97)), 'Missing court entry routes')
        if require_links:
            require('outNext' in proof['doorWalks']['hall-97'], 'Missing next move links')
        if require_hints or require_links:
            require('outHints' in proof['doorWalks']['hall-97'], 'Missing walking hints')
        require(proof['passed'] is True and proof['actualServerStopped'] is True
                and type(proof['writerPid']) is int and proof['writerPid'] > 0, 'Need stopped successful processes')
    require(writer['writerPid'] != reader['writerPid'] and type(reader['sourceWriterPid']) is int
            and reader['sourceWriterPid'] == writer['writerPid'] and reader['nativeNoiseChunks'] == 0,
            'Expected a cold reader of this writer without regeneration')
    version = writer.get('constructionVersion')
    require(version in (7, 8), 'Unsupported construction for door walks')
    first = observations(writer, writer['seed'], False, version, False, doors=True)
    second = observations(reader, writer['seed'], True, version, False, doors=True)
    require(first == second, 'Court witness changed across restart')
    return first


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('writer', type=Path)
    parser.add_argument('reader', type=Path)
    parser.add_argument('--require-wall-tanks', action='store_true', help='require construction 8 stall checks')
    parser.add_argument('--require-halls', action='store_true', help='require all three court entry walks')
    parser.add_argument('--require-move-links', action='store_true', help='require all Next move suggestions and hints')
    parser.add_argument('--require-hints', action='store_true', help='require every move tooltip and all entry walks')
    args = parser.parse_args()
    try:
        for path in (args.writer, args.reader):
            require(not path.is_symlink() and path.is_file() and path.stat().st_size <= 4*1024**2,
                    'Expected a bounded spatial proof file')
        writer = json.loads(args.writer.read_bytes())
        if args.require_wall_tanks:
            require(writer['constructionVersion'] == 8, 'Expected construction 8 wall tanks')
        print(compare(writer, json.loads(args.reader.read_bytes()), require_halls=args.require_halls,
                      require_hints=args.require_hints,
                      require_links=args.require_move_links))
        extra = ' and three entry routes' if 'hall-49' in writer['doorWalks'] else ''
        print(f'All 17 room routes{extra} agree both ways. Check process exits and custody separately.')
    except (OSError, KeyError, TypeError, ValueError, IndexError, AttributeError) as error:
        parser.error(f'room walk evidence rejected ({error})')


if __name__ == '__main__':
    main()
