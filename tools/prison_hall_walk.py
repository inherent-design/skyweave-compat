# SPDX-License-Identifier: Apache-2.0
"""Compare a continuous Survival descent and ascent to the delivered hall directions."""

from itertools import groupby
import math
import re

from prison_doors import compare, hall_path, hints, instructions, lower_page, route
from prison_fixture import digest
from prison_gallery import require


SCENES = {2: 'descent', 5: 'middle', 12: 'ground', 15: 'ascent'}
EXTENDED_SCENES = {2: 'descent', 5: 'middle', 12: 'court', 14: 'court-stair', 19: 'restroom',
                   20: 'stall', 21: 'wash', 30: 'ground', 33: 'ascent'}
PAGES = ('page', 'out', 'back')
EXTENDED_PAGES = PAGES + ('rooms', 'room-out', 'room-back')
RESTROOM = 'Restroom  249 55 742'
STALL = dict(block='refurbished_furniture:white_toilet', at='252, 55, 739', facing='south')
COUNTER = [dict(at=f'{x}, 55, 745', block='minecraft:'+material) for x, material in enumerate(
    ('smooth_quartz', 'water_cauldron', 'smooth_quartz', 'water_cauldron', 'smooth_quartz', 'smooth_quartz'), 252)]
PAGE = '/skyweave prison guide rooms 213 97 726 lower'
RESULT = 'skyweave_prison.authoring.result'  # archived guides
GUIDE = 'skyweave_prison.authoring.guide'


def failure_detail(report):
    """Locate the last recorded step even if the controller failed before writing a new row."""
    legs = report['hallWalk']['legs']
    reason = str(report.get('error', 'incomplete'))[:200]
    if not legs:
        guide = report['hallWalk'].get('guide', [])
        where = f'hall walk failed before departure after {len(guide)} guide requests'
        if guide:
            page = guide[-1]
            action = page.get('interaction', {})
            milestones = (
                (action, 'closed', 'closed chat'), (action, 'clicked', 'clicked link'),
                (action, 'opened', 'opened chat'), (page, 'frameSha256', 'captured reply'),
                (page, 'added', 'received reply'), (page, 'sent', 'requested reply'))
            stage = next((label for record, key, label in milestones if key in record), 'no timing')
            where += f", last page {str(page.get('name', '?'))[:24]} ({stage})"
        return f'{where} ({reason})'
    leg = legs[-1]
    where = f"hall leg {len(legs)-1} from {leg['from']} to {leg['to']}"
    rows = leg['samples']
    if rows:
        row = rows[-1]
        where += f' after {len(rows)} samples, client {row[1:4]} at {row[4]}, server {row[6:9]} at {row[9]}'
        if len(legs) == 28 and report['hallWalk'].get('detour') == 'lower-2':
            descent = court_descent(report['hallWalk'])
            if descent:
                where += f', recorded descent {descent}'
    return f'{where} ({reason})'


def room_path():
    # Lower room 2 on the dedicated upper chamber page. The dedicated
    # 17-door trial uses another chamber, so project this specific walk.
    return route(213, 726, 24, 0, 1, 0, -28)


def reference(report, proofs, restroom=False):
    writer, reader = proofs
    compare(writer, reader, require_halls=True)
    for proof in proofs:
        socket = proof['returnSurvey']['97']
        require(proof.get('constructionVersion', 7) == report['constructionVersion']
                and proof['seed'] == 42 and proof['profile'] == report['profile'] and socket['radius'] == 24
                and socket['exit'] == report['node'] == '213, 97, 726' and socket['turns'] == 0,
                'different dedicated chamber')
    points = hall_path(213, 97, 726, 0)
    if restroom:
        room = room_path()
        require(points[-1] == room[0] and room[-1] == (249, 55, 742), 'wrong room junction')
        points.extend(room[1:] + [(252, 55, 742), (252, 55, 740)])
    return points + points[-2::-1]


def near(sample, point):
    x, y, z, _, grounded = sample
    return grounded and abs(x-point[0]-.5) < .35 and abs(y-point[1]) < .01 and abs(z-point[2]-.5) < .35


def check_position(sample, old, client, start, end, dx, dz, length):
    x, y, z, tick, grounded = sample
    require(all(type(v) in (int, float) and math.isfinite(v) for v in (x, y, z))
            and type(grounded) is bool and type(tick) is int and tick > 0, 'invalid hall position')
    along = (x-start[0]-.5)*dx + (z-start[2]-.5)*dz
    across = (x-start[0]-.5)*dz - (z-start[2]-.5)*dx
    require(-.4 < along < length+.4 and abs(across) < .4, 'left hall lane')
    if old:
        u, h, v, prior, _ = old
        require((tick == prior+1 if client else tick >= prior)
                and math.hypot(x-u, z-v) <= (.36 if client else 1.25)
                and (x-u)*dx + (z-v)*dz >= -.03 and abs(y-h) <= 1.5,
                'hall movement discontinuity')
    if start[1] == end[1]:
        require(grounded and abs(y-start[1]) < .01, 'left landing floor')
    else:
        # Each column of a straight stair rises in half steps. The leading
        # edge climbs first and walking downhill includes brief airborne rows.
        low = min(start[1], end[1])
        rise = abs(start[1]-end[1])
        first = 1 if rise == 6 else 2 if start[0] == 209 else 3
        run = (along if start[1] == low else length-along) - first
        floor = low + min(rise, max(0, run+.5))
        ceiling = low + min(rise, max(0, run+2))
        require(floor-.01 <= y <= ceiling+.01, 'missed hall stair profile')
    return along


def leg_samples(rows, start, end, previous, *, unfinished=False, brake=.3, scene=False):
    length = abs(start[0]-end[0]) + abs(start[2]-end[2])
    require(1 <= len(rows) <= (200 if length > 20 else 160) and all(isinstance(r, list) and len(r) == 11
            and type(r[0]) is bool for r in rows), 'invalid hall samples')
    groups = [(state, len(list(g))) for state, g in groupby(rows, lambda r: r[0])]
    states = [s for s, _ in groups]
    idle = groups[0][1]
    if unfinished:
        require(states in ([False], [False, True], [False, True, False])
                and (len(states) == 1 or idle >= 5), 'wrong input on interrupted leg')
    else:
        require(states == [False, True, False] and idle >= 5 and groups[2][1] >= 10, 'missing stop at hall turn')
    # Without a camera stop, input starts immediately after five idle ticks.
    if not scene:
        require(idle == min(len(rows), 5), 'wrong hall departure tick')
    release = len(rows)-groups[2][1]-1 if len(groups) == 3 else None
    stable = 0
    dx, dz = (end[0]-start[0])//length, (end[2]-start[2])//length
    seen = [set(), set()]
    for i, row in enumerate(rows):
        for side, sample in enumerate((row[1:6], row[6:])):
            along = check_position(sample, previous[side], side == 0, start, end, dx, dz, length)
            previous[side] = sample
            if i < idle:
                require(near(sample, start), 'hall start moved')
            if row[0] and side == 0 and i+1 < len(rows):
                # The sample records the key before step() decides the next tick.
                remaining = dx*(end[0]+.5-sample[0]) + dz*(end[2]+.5-sample[2])
                require((remaining <= brake) == (i == release), 'wrong hall braking point')
            if not unfinished and i >= len(rows)-5:
                require(near(sample, end), 'unsettled hall turn')
            seen[side].add(round(along))
        require(math.dist(row[1:4], row[6:9]) < 1.75, 'hall sides diverged')
        if release is not None and i > release:
            # PrisonHallWalk.step turns immediately after ten coasting ticks
            # and five consecutive samples where both sides are at the target.
            stable = stable+1 if all(near(sample, end) for sample in previous) else 0
            if i-release >= 10 and stable >= 5:
                require(not unfinished and i == len(rows)-1, 'recording continued after hall turn')
    if unfinished:
        return idle
    require(all(s == set(range(length+1)) for s in seen), 'missing hall column')
    require(rows[idle-1][9] < rows[release][9] < rows[-1][9], 'stale server at hall turn')
    return idle


def capture(frame, name, hashes, captures, fov):
    sha = frame['frameSha256']
    require(frame['name'] == name and frame['irisActive'] is frame['irisEnabled'] is False
            and frame['irisError'] == 'Optional.empty' and frame['fov'] == fov and frame['guiScale'] == 5
            and re.fullmatch('[a-f0-9]{64}', sha) and sha not in hashes, 'invalid hall view')
    hashes.add(sha)
    if captures is not None:
        path = captures / 'writer' / ('hall-'+name) / 'frame.jpg'
        require(path.is_file() and not path.is_symlink() and 0 < path.stat().st_size <= 512*1024
                and digest(path) == sha, 'hall capture mismatch')


def directory(frame, links):
    for n, label in enumerate(lower_page(frame['body'], 213, 726, 24, 0), 1):
        links[label] = f'{PAGE} {n}'
    links.update({floor.capitalize(): PAGE.replace('lower', floor) for floor in ('middle', 'upper')})


def closed_chat(frame):
    # The client compares each wrapped line with this translated message at
    # capture. A complete string in the unwrapped history alone is insufficient.
    height, width, scroll = (frame.get(k) for k in ('visibleLines', 'chatWidth', 'scroll'))
    pixels = frame.get('lineWidths')
    require(type(height) is int and type(width) is int and type(scroll) is int and scroll == 0
            and isinstance(pixels, list) and 0 < len(pixels) == len(frame['text'].splitlines()) <= min(10, height)
            and all(type(n) is int and 0 < n <= width for n in pixels), 'guide clipped in closed chat')


def interaction(frame, next_frame, *, move_links=False):
    action = frame.get('interaction')
    require(isinstance(action, dict), 'missing native hall interaction')
    opened, clicked, closed = (action[k] for k in ('opened', 'clicked', 'closed'))
    require(all(type(n) is int for n in (opened, clicked, closed))
            and frame['captured'] < opened < clicked < closed <= frame['sent']+100,
            'invalid hall chat times')
    width, height, scale, step = (action[k] for k in ('width', 'height', 'scale', 'lineHeight'))
    require(type(width) is type(height) is type(step) is int and 9 <= step <= 18
            and type(scale) in (float, int) and 0 < scale <= 1
            and 0 < width <= 4096 and 0 < height <= 4096, 'invalid chat geometry')

    def hit(sample, row):
        x, y = sample['x'], sample['y']
        require(type(sample['row']) is int and sample['row'] == row
                and all(type(n) in (float, int) and math.isfinite(n) for n in (x, y))
                and 4 < x < width and x <= 4 + scale*frame['lineWidths'][row]
                and 0 < y < height and abs(y - (height-40-scale*step*(row+.5))) < .01,
                'wrong chat hit position')

    name = frame['name']
    label, row = {'page': ('Entry to hall', 8), 'out': ('Hall to entry', 1), 'back': (PAGE, 0),
                  'rooms': (RESTROOM, 5), 'room-out': ('Show return route', 1), 'room-back': (PAGE, 0)}[name]
    hit(action, row)
    require(action['label'] == label and action['draft'] == frame['links'][label],
            'wrong suggested command')
    offer = move_links and name not in ('page', 'rooms')
    require(('nextMove' in action) == offer, 'missing or unexpected Next move draft')
    if offer:
        draft = action['nextMove']
        hit(draft, 1)
        require(type(draft['clicked']) is int and opened < draft['clicked'] < clicked
                and draft['label'] == 'Next move' and draft['draft'] == frame['links']['Next move']
                and (row != 1 or draft['x'] > action['x']), 'wrong Next move draft')
    if next_frame is None:
        require(action['key'] == 'escape', 'final suggestion submitted')
    else:
        require(action['key'] == 'enter' and closed == next_frame['sent']
                and action['draft'] == '/'+next_frame['command'], 'guide did not use suggestion')
    if name in ('page', 'rooms'):
        require('moves' not in action, 'unexpected directory movements')
        return
    points = room_path() if name.startswith('room-') else hall_path(213, 97, 726, 0)
    if name.endswith('back'):
        points = points[::-1]
    moves = action['moves']
    require(len(moves) == len(points)-1, 'missing walking hints')
    for i, (move, expected) in enumerate(zip(moves, hints(points), strict=True)):
        hit(move, len(frame['lineWidths'])-3-i//2)
        if i % 2:
            require(move['x'] > moves[i-1]['x'], 'reversed chat hits')
        require(move['hint'] == expected, 'wrong walking hint')


def guide_draws(frame, prior, observe):
    # Only inspect the prior page where it still fits. An absent draw counts
    # as retirement only if the same history rows draw when chat is opened.
    for key, focused in (('closedGuide', False), ('openGuide', True)):
        require((key in frame) == observe, 'inconsistent guide chat evidence')
        if not observe:
            continue
        draw = frame[key]
        action = frame['interaction']
        first_click = action.get('nextMove', action)['clicked']
        require(isinstance(draw, dict) and set(draw) == {'tick', 'capacity', 'focused', 'current', 'previous'}
                and draw['focused'] is focused, 'wrong guide chat pass')
        tick, capacity = draw['tick'], draw['capacity']
        count = len(frame['lineWidths'])
        require(type(tick) is type(capacity) is int and count <= capacity <= 100
                and 0 <= tick-frame['added'] < 180
                and (action['opened'] <= tick < first_click if focused
                     else tick == frame['captured'] and capacity == frame['visibleLines']),
                'wrong guide draw timing or capacity')
        retained = min(capacity-count, len(prior['lineWidths'])) if prior else 0
        require((not prior or 0 <= tick-prior['added'] < 180)
                and (not frame['name'].startswith('room-') or retained >= 2), 'missing prior guide controls')
        for group, length, expected in (('current', count, 1), ('previous', retained, int(focused))):
            calls = draw[group]
            require(isinstance(calls, list) and len(calls) == length
                    and all(type(n) is int and n == expected for n in calls), 'wrong '+group+' guide draws')


def directions(report, proofs, texts, hashes, captures, restroom=False):
    walk = report['hallWalk']
    pages = walk['guide']
    translation = walk.get('guideKey', RESULT)
    observe = 'guideChat' in walk
    linked = 'moveLinks' in walk
    require(not linked or walk['moveLinks'] == 'draft-v1' and translation == GUIDE, 'unknown move link protocol')
    require('guideKey' not in walk or translation == GUIDE, 'unknown guide translation')
    require(not observe or (walk['guideChat'] == 'draws-v1' and translation == GUIDE),
            'unknown guide chat format')
    require([p['name'] for p in pages] == list(EXTENDED_PAGES if restroom else PAGES), 'incomplete hall guide')
    after = report['views'][1]
    previous, tick = after['status']['captured'], after['clientTick']
    out, back = PAGE+' hall', PAGE+' hall back'
    commands = [PAGE, out, back]
    if restroom:
        commands += [PAGE, PAGE+' 2', PAGE+' 2 back']
    for frame, command in zip(pages, commands, strict=True):
        name = frame['name']
        sent, added, captured, client = (frame[k] for k in ('sent', 'added', 'captured', 'clientTick'))
        require(all(type(t) is int for t in (sent, added, captured, client))
                and previous < sent <= added <= captured-2 and captured-sent <= 100
                and tick < client and client-tick == captured-previous, 'stale hall guide')
        previous, tick = captured, client
        require(all(abs(frame[key]-after[key]) < .01 for key in ('x', 'feetY', 'z', 'yaw', 'pitch')),
                'guide left the discovery approach')
        require('/'+frame['command'] == command and frame['text'] == texts[translation] % frame['body'],
                'wrong hall command or translation')
        if name.startswith('room-'):
            reverse = name == 'room-back'
            path = room_path()[::-1] if reverse else room_path()
            title = 'Restroom to ground hall' if reverse else 'Ground hall to Restroom'
            link = 'Show outward route' if reverse else 'Show return route'
            links = {link: PAGE+(' 2' if reverse else ' 2 back'), PAGE: PAGE}
            if linked:
                link += '  Next move'
            require(frame['body'].splitlines() == [title, *instructions(path), link, PAGE],
                    'wrong restroom directions')
        else:
            key = 'page' if name == 'rooms' else name
            if key == 'page':
                links = {'Entry to hall': out, 'Hall to entry': back}
                directory(frame, links)
                if restroom:
                    require(links.get(RESTROOM) == PAGE+' 2', 'missing restroom link')
            else:
                links = {'Hall to entry': back} if name == 'out' else {'Entry to hall': out}
                links[PAGE] = PAGE
            for proof in proofs:
                route = proof['doorWalks']['hall-97']
                expected = route[key]
                # A prior spatial pair can still witness the identical walk.
                # Only the new suggestion on the reverse line may differ.
                if linked and key != 'page' and 'outNext' not in route:
                    lines = expected.split('\n')
                    lines[-2] += '  Next move'
                    expected = '\n'.join(lines)
                require(frame['body'] == expected, 'client and dedicated directions differ')
        if linked and name not in ('page', 'rooms'):
            links['Next move'] = command+' next'
        require(frame['links'] == links, 'changed hall suggestion')
        closed_chat(frame)
        # Reopening an unchanged directory can render identical pixels.
        if name == 'rooms':
            hashes.discard(pages[0]['frameSha256'])
        capture(frame, name, hashes, captures, report['views'][0]['fov'])
        hashes.add(pages[0]['frameSha256'])
    prior = None
    for frame, following in zip(pages, pages[1:]+[None]):
        interaction(frame, following, move_links=linked)
        guide_draws(frame, prior, observe)
        prior = frame
    first_step = report['hallWalk']['legs'][0]['samples'][0][4]
    age = previous - pages[-1]['added'] + first_step - tick
    require(first_step > tick and age >= 205 and previous+first_step-tick > pages[-1]['interaction']['closed'],
            'walk began before guide faded')


def court_descent(walk):
    """Summarize the observed northbound turn, including incomplete runs.

    The last forward tick only establishes a release when the next sample
    actually reads the key up. Signed distances are relative to the turn
    center, so a negative number means the walker went past it.
    """
    if walk.get('detour') != 'lower-2' or len(walk['legs']) <= 27:
        return None
    leg = walk['legs'][27]
    rows = leg['samples']
    if (leg.get('from'), leg.get('to')) != ('233, 55, 766', '233, 49, 758') or not rows:
        return None
    # On failure the trace has not necessarily passed leg_samples. Avoid
    # obscuring the original controller error with a malformed reading.
    if not all(isinstance(r, list) and len(r) == 11 and type(r[0]) is bool
               and all(type(v) in (int, float) and math.isfinite(v) for v in r[1:5]+r[6:10])
               and type(r[5]) is type(r[10]) is bool for r in rows):
        return None
    last = rows[-1]
    result = dict(clientRemaining=last[3]-758.5, serverRemaining=last[8]-758.5)
    transitions = [i for i in range(1, len(rows)) if rows[i-1][0] and not rows[i][0]]
    if len(transitions) == 1:
        first = transitions[0]
        if not any(row[0] for row in rows[first:]):
            trigger = rows[first-1]
            target = (233, 49, 758)
            stable = 0
            for row in rows[first:]:
                stable = stable+1 if near(row[1:6], target) and near(row[6:], target) else 0
            result.update(lastForwardTick=trigger[4], releaseRemaining=trigger[3]-758.5,
                          coastSamples=len(rows)-first, stableSamples=stable)
    return result


def stall_profiles(walk):
    # Report only measurements associated with an actual stop image.
    for leg in walk['legs']:
        if leg.get('view', {}).get('name') == 'stall' and 'clientSurvey' in leg:
            return [{key: row[key] for key in ('at', 'outline', 'firstHit', 'face', 'depth', 'height',
                                                'northOutline', 'southOutline', 'unchanged') if key in row}
                    for row in leg['clientSurvey']['stalls']]
    return []


def check_survey(leg, control=False, wall_tank=False):
    client, server = leg.get('clientSurvey'), leg.get('serverSurvey')
    require(isinstance(client, dict) and client == server, 'different restroom surveys')
    approaches = []
    for x, z, dx, dz, length in [(252, 742, 1, 0, 4), (252, 742, 0, -1, 2), (256, 742, 0, -1, 2)]:
        approaches.append({'from': f'{x}, 55, {z}', 'to': f'{x+length*dx}, 55, {z+length*dz}',
                           'clear': True,
                           'drySupport': [f'{x+i*dx}, 54, {z+i*dz}' for i in range(length+1)]})
    partitions = [f'{x}, {y}, {z}' for x in (251, 255, 258) for y in range(55, 58) for z in range(739, 742)]
    for side in (client, server):
        require(side.get('approaches') == approaches and all(a['clear'] is True for a in side['approaches'])
                and side.get('partitions') == partitions, 'blocked stall approach or changed partitions')
        stalls = side['stalls']
        require(len(stalls) == 2 and stalls[0]['outline'] == stalls[1]['outline'], 'missing or different stall outlines')
        # Both rays use the same Z interval and a constant X through each
        # fixture's center. These identical states must give the same hit.
        require(all(stalls[0][key] == stalls[1][key] for key in ('face', 'depth', 'height')),
                'different first contacts on matching stall outlines')
        for x, row in zip((252, 256), stalls):
            pos = f'{x}, 55, 739'
            require(row['block'] == STALL['block'] and row['facing'] == ('north' if wall_tank else 'south')
                    and row.get('firstHit') == row['at'] == pos, 'wrong stall or obstructed sightline')
            outline = row['outline']
            require(len(outline) == 3 and all(type(y) in (int, float) and (y == -1 or 0 < y <= 2) for y in outline)
                    and max(outline) > 0, 'invalid toilet outline')
            if wall_tank:
                require(control and outline == [1.1875, .625, .625], 'tank faces aisle')
            if control:
                opposite = 'southOutline' if wall_tank else 'northOutline'
                require(('northOutline' if wall_tank else 'southOutline') not in row
                        and row.get('unchanged') is True and row.get(opposite) == outline[::-1]
                        and all(type(y) in (int, float) for y in row[opposite]),
                        'opposite stall control changed the fixture or failed to mirror the outline')
            else:
                require(not {'northOutline', 'southOutline', 'unchanged'} & row.keys(), 'unmarked stall control')
            depth, height = row['depth'], row['height']
            require(row['face'] in ('south', 'up') and all(type(v) in (int, float) and 0 <= v <= 1
                    for v in (depth, height)) and abs(height - (1.62 - (3.5-depth)*math.tan(math.radians(22)))) < 1e-5,
                    'invalid stall ray')


def turn_check(leg, index, points, *, move_links=False):
    """Compare with the dedicated chamber and fixed restroom projection."""
    if index < 12:
        start, end, suffix, title = 0, 12, 'hall', 'Court entry to ground hall'
    elif index <= 19:
        start, end, suffix, title = 12, 19, '2', 'Ground hall to Restroom'
    elif index < 30:
        start, end, suffix, title = 23, 30, '2 back', 'Restroom to ground hall'
    else:
        start, end, suffix, title = 30, 42, 'hall back', 'Ground hall to court entry'
    path = points[start:end+1]
    command = PAGE+' '+suffix
    links = {'Full route': command, PAGE: PAGE}
    lines = [title]
    if index == end:
        lines.append('Arrived at 249 55 742')
        label = 'Show return route'
        links[label] = PAGE+' 2 back'
    else:
        label = 'Check again'
        links[label] = command+' next'
        if index < start:
            lines.append('Off the planned line. Check the full route.')
        else:
            moves = [part for pair in instructions(path)[1:] for part in pair.split(' | ')]
            number = index-start
            lines.extend([f'Move {number+1} of {len(moves)}', moves[number],
                          hints(path)[number].splitlines()[-1]])
    reverse = move_links and start < index < end
    if reverse:
        opposite = suffix.removesuffix(' back') if suffix.endswith(' back') else suffix+' back'
        other = PAGE+' '+opposite
        links['Turn back'] = other+' next'
        label += '  Turn back'
    lines.extend([label+'  Full route', PAGE])
    first = leg['samples'][0]
    check = leg['turnCheck']
    require(('reverse' in check) == reverse, f'missing or misplaced reverse turn check at leg {index}')
    if reverse:
        reply = check['reverse']
        # The same corner is counted from the other end. Use the native
        # opposite route, with its own stairs, following move and numbering.
        number = end-index
        moves = [part for pair in instructions(path[::-1])[1:] for part in pair.split(' | ')]
        opposite_title = {'hall': 'Court entry to ground hall', 'hall back': 'Ground hall to court entry',
                          '2': 'Ground hall to Restroom', '2 back': 'Restroom to ground hall'}[opposite]
        expected = [opposite_title, f'Move {number+1} of {len(moves)}', moves[number],
                    hints(path[::-1])[number].splitlines()[-1], 'Check again  Turn back  Full route', PAGE]
        require(type(reply['tick']) is int and reply['tick'] == check['tick'] and reply['key'] == GUIDE
                and reply['command'] == other[1:]+' next' and reply['body'] == '\n'.join(expected)
                and reply['links'] == {'Check again': other+' next', 'Turn back': command+' next',
                                       'Full route': other, PAGE: PAGE} and 'reverse' not in reply,
                f'wrong reverse turn check at leg {index}')
    require(type(check['tick']) is int and check['tick'] == first[9] and near(first[6:], points[index])
            and check['key'] == GUIDE and check['command'] == command[1:]+' next'
            and check['body'] == '\n'.join(lines) and check['links'] == links,
            f'wrong guide turn check at leg {index}')


def verify(report, proofs, captures, texts, restroom=False, *, require_stalls=False, progress=False):
    points = reference(report, proofs, restroom)
    walk = report['hallWalk']
    require(walk.get('detour') == 'lower-2' if restroom else 'detour' not in walk, 'wrong hall detour')
    scenes = EXTENDED_SCENES if restroom else SCENES
    pages = EXTENDED_PAGES if restroom else PAGES
    status = report['views'][1]['status']
    survey = 'stallSurvey' in walk
    require(not survey or restroom and walk['stallSurvey'] is True, 'invalid stall survey scope')
    require(not require_stalls or survey, 'missing stall survey')
    control = 'stallControl' in walk
    wall_tank = report['constructionVersion'] == 8
    if wall_tank and restroom:
        require(control and survey, 'construction 8 needs opposite stall profiles')
    require(not control or survey and walk['stallControl'] == ('south-v1' if wall_tank else 'north-v1'),
            'invalid stall control')
    turns = 'turnChecks' in walk
    require(not turns or restroom and walk['turnChecks'] == 'feet-v1' and walk.get('guideKey') == GUIDE,
            'invalid guide turn format')
    court_brake = 'courtBrake' in walk
    require(not court_brake or survey and walk['courtBrake'] == 'last-tread-v1', 'invalid court brake')
    legs = walk['legs']
    count = len(points)-1
    require(walk['complete'] is (not progress) and all(walk[k] == status[k] for k in ('actor', 'world', 'provider'))
            and count == (42 if restroom else 24) and 0 < len(legs) <= count and (progress or len(legs) == count),
            'incomplete hall walk or changed actor')
    stops = [s for i, s in scenes.items() if i < len(legs) and 'view' in legs[i]]
    checks = ['completed-native-frame-after-discovery', *('actual-iris-state-hall-'+s for s in pages),
              'native-hall-directions', *('actual-iris-state-hall-'+s for s in stops)]
    retirement = ['native-hall-round-trip', 'client-ceiling-cache-retired',
                  'native-world-and-integrated-server-retired', 'native-contact-views']
    expected = checks if progress else checks + retirement
    require([k for k in report['checks'] if k in checks + retirement or k.startswith('actual-iris-state-hall-')]
            == expected, 'wrong hall control order')
    require(all(report['renderProviders'][mod] not in ('', 'absent') for mod in ('sodium', 'iris', 'veil')),
            'missing hall render provider')
    previous = [None, None]
    before = report['views'][0]
    require(type(before['clientTick']) is int and 0 < before['clientTick'] < report['contactSteps'][0]['client'][3],
            'hall discovery out of order')
    total = 0
    hashes = {v['status']['frameSha256'] for v in report['views']}
    for index, (leg, a, b) in enumerate(zip(walk['legs'], points, points[1:])):
        yaw = -90 if b[0] > a[0] else 90 if b[0] < a[0] else 180 if b[2] < a[2] else 0
        pitch = 22 if scenes.get(index) == 'stall' else -23 if b[1] > a[1] else 35 if b[1] < a[1] else 10
        require(leg['from'] == ', '.join(map(str, a)) and leg['to'] == ', '.join(map(str, b))
                and leg['yaw'] == yaw and leg['pitch'] == pitch, 'changed hall waypoint or heading')
        rows = leg['samples']
        total += len(rows)
        interrupted = progress and index == len(legs)-1
        if interrupted and not rows and index > 0:
            require(set(leg) == {'from', 'to', 'yaw', 'pitch', 'samples'}, 'evidence before hall departure')
            break
        try:
            brake = .61 if court_brake and index == 27 else .3
            idle = leg_samples(rows, a, b, previous, unfinished=interrupted, brake=brake, scene=index in scenes)
        except ValueError as error:
            raise ValueError(f'hall leg {index} from {a} to {b} failed ({error})') from error
        require(('turnCheck' in leg) == turns, 'missing or misplaced guide turn check')
        if turns:
            turn_check(leg, index, points, move_links='moveLinks' in walk)
        if index == 0:
            last = report['contactSteps'][-1]
            after = report['views'][1]
            require(type(after['clientTick']) is int and last['client'][3] < after['clientTick'] < rows[0][4]
                    and rows[0][9] > last['server'][3], 'hall before release')
            require(math.dist(rows[0][1:4], (after['x'], after['feetY'], after['z'])) < .01,
                    'hall walk changed approach after discovery')
        name = scenes.get(index)
        waiting = interrupted and idle == len(rows)
        if name is None:
            require('view' not in leg, 'wrong hall stops')
        elif not waiting:
            require('view' in leg, 'wrong hall stops')
        for key, scene in [('clientCounter', 'wash'), ('serverCounter', 'wash'),
                           ('clientFixture', 'stall'), ('serverFixture', 'stall')]:
            require((key in leg) == (name == scene), 'misplaced hall fixture reading')
        for key in ('clientSurvey', 'serverSurvey'):
            require((key in leg) == (survey and name == 'stall'), 'missing or misplaced stall survey')
        if name == 'wash':
            require(leg['clientCounter'] == leg['serverCounter'] == COUNTER,
                    'wrong wash counter across district boundary')
        if name == 'stall':
            expected_fixture = dict(STALL, facing='north') if wall_tank else STALL
            require(leg['clientFixture'] == leg['serverFixture'] == expected_fixture, 'wrong first stall')
            if survey:
                check_survey(leg, control, wall_tank)
        if 'view' in leg:
            frame = leg['view']
            if name == 'stall':
                require(frame.get('target') == STALL['at'], 'wrong first stall or client target')
            # A render checkpoint ends on the capture sample. The next tick
            # may also checkpoint, after arming forward but before reading it.
            sample = frame['sample']
            require(type(sample) is int and 5 <= sample and (sample == idle-1 or waiting and sample == idle)
                    and frame['clientTick'] == rows[sample-1][4]
                    and abs(frame['yaw']-yaw) < .1 and abs(frame['pitch']-pitch) < .1, 'invalid hall view')
            capture(frame, name, hashes, captures, report['views'][0]['fov'])
    directions(report, proofs, texts, hashes, captures, restroom)
    require(total < (2900 if restroom else 1700) and previous[0][3] <= report['ticks'] < 4800, 'hall clock exceeded')
    if progress:
        require(report['phaseTicks'] in (total, total+1), 'hall checkpoint clock differs from samples')
        return dict(complete=False, settled=len(legs)-1, planned=count, lastLeg=legs[-1]['to'],
                    lastSamples=len(legs[-1]['samples']), lastClient=previous[0], lastServer=previous[1],
                    views=stops, missingViews=[s for s in scenes.values() if s not in stops],
                    surveyed=survey and 'stall' in stops, stalls=stall_profiles(walk),
                    courtDescent=court_descent(walk))
