# SPDX-License-Identifier: Apache-2.0
"""Check a gallery walk and optional exit feedback. No image or timing verdict."""

import argparse
import io
from itertools import groupby
import json
import math
from pathlib import Path
import re
from uuid import UUID
import zipfile

from prison_fixture import digest
from prison_courts import observations, paired_routes, point


def require(condition, reason):
    if not condition:
        raise ValueError(reason)


def trace(rows, side, low, high, returning):
    dx, dz = (high[0] - low[0]) // 22, (high[2] - low[2]) // 22
    seen, supported = set(), set()
    previous = None
    settled = 0
    for index, row in enumerate(rows):
        x, y, z, ground, tick = row[side]
        require(all(type(v) in (float, int) and math.isfinite(v) for v in (x, y, z))
                and type(ground) is bool and type(tick) is int and tick >= 0, 'invalid position')
        x, z = x - low[0] - .5, z - low[2] - .5
        d = dx*x + dz*z
        require(abs(dz*x - dx*z) <= .35 and -.55 <= d <= 22.55, side + ' left assigned lane')
        # Six rising stair blocks occupy columns 3 through 8. The leading
        # edge steps up before the center reaches a half-block boundary.
        lower = min(61, max(55, d + 52.5))
        upper = min(61, max(55, d + 54))
        require(lower - .01 <= y <= upper + .01, side + ' outside stair profile')
        if previous:
            last, height, t = previous
            require(tick == t + 1 if side == 'client' else tick >= t, side + ' tick discontinuity')
            change = last - d if returning else d - last
            require(-.1 <= change <= 1.25 and abs(height - y) <= 1.5, side + ' movement discontinuity')
        else:
            require(ground and abs(d - (22 if returning else 0)) <= .55, side + ' wrong departure')
        if side == 'client' and row['leg'] in ('ASCEND', 'DESCEND'):
            # The controller releases the key on the first tick inside the
            # braking zone. Neutral input cannot account for an entire leg.
            release = d <= .3 if returning else d >= 21.7
            require(release == (rows[index+1]['leg'] != row['leg']), 'wrong key release position')
        previous = d, y, tick
        column = math.floor(d + .5)
        seen.add(column)
        if ground and abs(y - 61) <= .01:
            supported.add(column)
        resting = row['leg'] == ('LOW' if returning else 'HIGH')
        settled = settled + 1 if resting and ground and abs(d - (0 if returning else 22)) <= .55 else 0
    if side == 'server':
        require(rows[-1][side][4] > rows[0][side][4], 'no server progress')
    require(set(range(23)) <= seen and {11, 17} <= supported, side + ' incomplete stair, glass or deck')
    require(settled >= 5, side + ' missing landing')


def inspect(report, reader):
    require(report['passed'] is True and report['reader'] is reader
            and report['layoutRevision'] == 3 and type(report['constructionVersion']) is int and report['constructionVersion'] in (7, 8)
            and type(report['pid']) is int and report['pid'] > 0
            and re.fullmatch('[0-9a-f]{64}', report['profile']), 'incomplete court tour')
    checks = report['checks']
    for name in ('native-authorized-client-and-server-arrival', 'native-gallery-round-trip',
                 'native-world-and-integrated-server-retired', 'client-ceiling-cache-retired'):
        require(checks.count(name) == 1, 'missing check ' + name)
    border = {key: report['paired' + key[0].upper() + key[1:]]
              for key in ('ground', 'lowerSide', 'alongX', 'regions')}
    low, well, high = paired_routes(border)['paired-link']
    walk = report['galleryWalk']
    poses = {'well-from-below': point(border['ground']), 'junction-stairs': low,
             'well-from-above': well, 'junction-deck': high}
    views = [v for v in report['views'] if v['name'] in poses]
    require([v['name'] for v in views] == list(poses), 'incomplete gallery views')
    for v in views:
        name = v['name']
        require(tuple(math.floor(v[k]) for k in ('x', 'feetY', 'z')) == poses[name]
                and v['nativeClientBodySamples'] >= 27
                and checks.count('completed-native-frame-' + name) == 1, 'wrong view ' + name)
    return dict(border=border, profile=report['profile'], **round_trip(walk, low, high))


def round_trip(walk, low, high):
    require(walk['complete'] is True and point(walk['low']) == low and point(walk['high']) == high
            and str(UUID(walk['actor'])) == walk['actor'], 'wrong gallery endpoints or actor')
    heading = {(22, 0): 'east', (-22, 0): 'west', (0, 22): 'south', (0, -22): 'north'}
    require(walk['clientStairFacing'] == walk['serverStairFacing'] ==
            heading[high[0] - low[0], high[2] - low[2]], 'wrong stair direction')
    rows = walk['samples']
    require(0 < len(rows) <= 400, 'sample count')
    groups = [(key, list(group)) for key, group in groupby(rows, lambda r: r['leg'])]
    require([key for key, _ in groups] == ['START', 'ASCEND', 'HIGH', 'DESCEND', 'LOW']
            and len(groups[0][1]) == 1, 'wrong input sequence')
    split = len(rows) - len(groups[-1][1]) - len(groups[-2][1])
    for side in ('client', 'server'):
        trace(rows[:split], side, low, high, False)
        trace(rows[split-1:], side, low, high, True)
    for row in rows:
        require(row['forward'] is (row['leg'] == 'ASCEND') and row['backward'] is (row['leg'] == 'DESCEND'),
                'movement key mismatch')
        require(math.dist(row['client'][:3], row['server'][:3]) <= 1.75, 'divergent positions')
    return dict(actor=walk['actor'], samples=len(rows),
                serverTicks=rows[-1]['server'][4] - rows[0]['server'][4])


def status_text(artifact):
    """Read the same English keys carried in the selected release."""
    with zipfile.ZipFile(artifact) as outer:
        metadata = json.loads(outer.read('META-INF/jarjar/metadata.json'))
        paths = [jar['path'] for jar in metadata['jars']
                 if jar['identifier']['artifact'] == 'skyweave-prison']
        require(len(paths) == 1 and outer.namelist().count(paths[0]) == 1
                and outer.getinfo(paths[0]).file_size <= 8 * 1024**2, 'missing bundled Prison')
        with zipfile.ZipFile(io.BytesIO(outer.read(paths[0]))) as inner:
            lang = 'assets/skyweave_prison/lang/en_us.json'
            require(inner.namelist().count(lang) == 1 and inner.getinfo(lang).file_size <= 65536,
                    'missing Prison translations')
            return json.loads(inner.read(lang))


def check_entry(rows, reader, corridor, entry):
    require(2 <= len(rows) <= 102, 'incomplete entry trace')
    prison = 'skyweave_prison:labyrinth'
    for age, row in enumerate(rows[:-1]):
        require(row['pending'] is True and type(row['ticksLeft']) is int and row['ticksLeft'] == 100-age
                and row['readiness'] in ('loading', 'awaiting-visible-chunk', 'awaiting-entities', 'ready')
                and point(row['target']) == entry and row['dimension'] == (prison if reader else 'minecraft:overworld')
                and (not reader or point(row['feet']) == corridor), 'entry ticket or deadline changed')
    final = rows[-1]
    require(len(rows) <= 101 and final['pending'] is False and final['ticksLeft'] == 0
            and final['dimension'] == prison and final['readiness'] == 'idle' and final['target'] == ''
            and point(final['feet']) == entry, 'entry failed or late')


def check_reply(frame, texts, key, captures, reader):
    name = frame['name']
    chat = frame['status']
    require(chat['expected'] == chat['key'] == key and chat['language'] == 'en_us'
            and chat['text'] == texts[key] and chat['text'].strip() and chat['text'] != key,
            'unexpected localized reply')
    sent, added, captured = (chat[k] for k in ('sent', 'added', 'captured'))
    require(all(type(t) is int for t in (sent, added, captured))
            and 0 <= sent <= added <= captured-2 and captured-sent <= 100, 'stale or missing reply')
    require(re.fullmatch('[0-9a-f]{64}', chat['frameSha256']), 'missing frame hash')
    if captures is not None:
        folder = captures / ('reader' if reader else 'writer') / name
        image = folder / 'frame.jpg'
        require(json.loads((folder / 'view.json').read_text()) == frame
                and 0 < image.stat().st_size <= 512*1024 and digest(image) == chat['frameSha256'],
                'status capture mismatch ' + name)


def status_frames(report, texts, captures):
    """Check native chat records and file identity. Readability needs the actual frames."""
    turns = report['quarterTurns']
    node = point(report['node'])
    require(type(turns) is int and turns in range(4) and node[1] in (49, 73, 97), 'bad entry geometry')
    dx, dz = ((0, 9), (-9, 0), (0, -9), (9, 0))[turns]
    corridor = (node[0]+dx, 49, node[2]+dz)
    entry = (node[0]+2, node[1], node[2])
    reader = report['reader']
    checks = report['checks']
    require((not reader or point(report['beforeEntry']) == corridor) and 'pendingStatus' not in report
            and checks.count('saved-corridor-before-entry' if reader else 'overworld-before-entry') == 1
            and checks.count('original-prison-entry-request') == 1
            and checks.count('entry-finished-before-camera-poses') == 1, 'incomplete entry')
    check_entry(report['entryTrace'], reader, corridor, entry)
    poses = {'status-exit': (entry, 90, 18), 'status-corridor': (corridor, 180+90*turns, 0)}
    views = report['views']
    require([v['name'] for v in views[-2:]] == list(poses)
            and not any('status' in v or v['name'].startswith('status-') for v in views[:-2]),
            'wrong status view order')
    previous = None
    for frame in views[-2:]:
        name = frame['name']
        tile, yaw, pitch = poses[name]
        chat = frame['status']
        coords = (frame['x'], frame['feetY'], frame['z'])
        require(point(chat['feet']) == tile and coords == (tile[0]+.5, tile[1], tile[2]+.5)
                and frame['yaw'] % 360 == yaw % 360 and frame['pitch'] == pitch
                and frame['nativeClientBodySamples'] >= 27 and frame['nativeRenderQueueIdleFrames'] >= 12
                and frame['completeChunkRadius'] == 4 and checks.count('native-chat-'+name) == 1
                and checks.count('completed-native-frame-'+name) == 1, 'wrong standing view ' + name)
        require(chat['actor'] == report['galleryWalk']['actor'] and str(UUID(chat['world'])) == chat['world']
                and re.fullmatch('[0-9a-f]{64}', chat['provider']) and type(chat['visited']) is bool
                and chat['unchanged'] is True, 'incorrect status owner or history')
        key = 'skyweave_prison.status.' + ('away' if tile == corridor else
                                         'visited' if chat['visited'] else 'unvisited')
        check_reply(frame, texts, key, captures, reader)
        sent = chat['sent']
        if previous is not None:
            require(sent-previous['added'] >= 200 and frame['poseTicks'] >= 205
                    and all(previous[k] == chat[k] for k in ('world', 'provider', 'visited')),
                    'overlapping replies or changed history')
        previous = chat
    return dict(node=node, turns=turns, world=previous['world'], provider=previous['provider'],
                visited=previous['visited'])


def dedicated_pair(writer, reader):
    """Bind to the measured seed-42 geometry. Process custody is checked separately."""
    version = writer.get('constructionVersion')
    require(version in (7, 8) and version == reader.get('constructionVersion'), 'different gallery construction')
    fingerprints = []
    for reading, report in enumerate((writer, reader)):
        require(report['passed'] is True and report['actualServerStopped'] is True
                and type(report['writerPid']) is int and report['writerPid'] > 0
                and (not reading or report['nativeNoiseChunks'] == 0), 'incomplete dedicated process')
        fingerprints.append(observations(report, 42, bool(reading), version, False, doors='doorWalks' in report))
    require(writer['writerPid'] != reader['writerPid'] and fingerprints[0] == fingerprints[1],
            'dedicated pair changed across restart')
    return dict(fingerprint=fingerprints[0], version=version, profile=writer['profile'], survey=writer['pairedSurvey'],
                doors=writer.get('doorWalks'),
                node=(writer['exitX'], writer['returnSurvey']['entryY'], writer['exitZ']))


LANES = {'junction-stairs': 'paired-link', 'junction-negative': 'paired-link-negative',
         'junction-positive': 'paired-link-positive'}


def lane_walks(report, center, reference, captures):
    """Three independently arranged departures, each followed by one uninterrupted round trip."""
    survey = reference['survey']
    checks = report['checks']
    require(all(report['renderProviders'][mod] not in ('', 'absent') for mod in ('sodium', 'iris', 'veil')),
            'missing render provider')
    require(report['constructionVersion'] == reference['version']
            and point(report['node']) == reference['node'] and report['profile'] == reference['profile']
            and all(survey[k] == v for k, v in center['border'].items()), 'different dedicated gallery')
    if reference['doors'] is not None:
        require((report['quarterTurns'], report['courtRadius']) ==
                (reference['doors']['turns'], reference['doors']['radius']), 'different entry court')
    require(report['reloadSchedule'] == 'none' and 'error' not in report and 'opticalControlsPassed' not in report
            and 'completed-frame-sky-controls' not in checks and 'nativeInputDistance' not in report
            and all(checks.count(k) == 1 for k in ('three-native-gallery-round-trips', 'court-seed',
                                                    'furnished-island-consumer', 'actual-version-skyweave_compat',
                                                    'actual-version-skyweave_prison')), 'wrong gallery fixture')
    sides = report['gallerySides']
    views = report['views']
    require(set(sides) == {'junction-negative', 'junction-positive'}
            and [v['name'] for v in views] == ['well-from-below', *LANES, 'well-from-above', 'junction-deck',
                                              'status-exit', 'status-corridor'], 'wrong lane coverage')
    facing = (0 if survey['alongX'] else 90) + (180 if survey['lowerSide'] < 0 else 0)
    poses = {'well-from-below': (point(survey['ground']), facing, -86),
             'well-from-above': (point(survey['paired-link'][1]), facing, 86),
             'junction-deck': (point(survey['paired-link'][2]), facing, 15)}
    legs = {}
    last_server = -1
    for index, (name, route) in enumerate(LANES.items(), 1):
        low, _, high = map(point, survey[route])
        poses[name] = (low, facing+180, -25)
        walk = report['galleryWalk'] if index == 1 else sides[name]
        legs[name] = round_trip(walk, low, high)
        require(walk['actor'] == center['actor'], 'gallery walker changed')
        require(all(row['yaw'] % 360 == (facing+180) % 360 and row['pitch'] == -25
                    for row in walk['samples']), 'walk camera changed')
        start, end = walk['samples'][0], walk['samples'][-1]
        require(views[index]['clientTick'] < start['client'][4] < end['client'][4] < views[index+1]['clientTick']
                and last_server < start['server'][4], 'overlapping or detached gallery traces')
        last_server = end['server'][4]
    ticks = [v['clientTick'] for v in views]
    require(all(type(t) is int and t > 0 for t in ticks) and ticks == sorted(set(ticks)), 'gallery frame order')
    settings = set()
    for frame in views:
        name = frame['name']
        settings.add((frame['renderDistance'], frame['simulationDistance']))
        require(frame['renderDistance'] >= 6 and frame['simulationDistance'] >= 5 and frame['fov'] == 70
                and frame['guiScale'] == 5 and frame['skyWitness'] is frame['irisActive'] is frame['irisEnabled'] is False
                and frame['irisError'] == 'Optional.empty' and frame['completeChunkRadius'] == 4
                and frame['nativeClientBodySamples'] >= 27 and frame['nativeRenderQueueIdleFrames'] >= 12
                and checks.count('actual-iris-state-'+name) == checks.count('completed-native-frame-'+name) == 1,
                'incomplete gallery capture '+name)
        if name not in poses:  # The ordinary status verifier also checks the two reply frames.
            require(frame['status']['discovered'] is False, 'gallery tour touched the exit')
            continue
        (x, y, z), yaw, pitch = poses[name]
        require((frame['x'], frame['feetY'], frame['z']) == (x+.5, y, z+.5)
                and frame['yaw'] % 360 == yaw % 360 and frame['pitch'] == pitch, 'wrong gallery camera '+name)
        folder = captures / ('reader' if report['reader'] else 'writer') / name
        image = folder / 'frame.jpg'
        require(json.loads((folder/'view.json').read_text()) == frame
                and 0 < image.stat().st_size <= 512*1024 and digest(image) == frame['frameSha256'],
                'gallery capture mismatch '+name)
    require(len(settings) == 1, 'gallery distances changed')
    return dict(legs=legs, distances=settings.pop())


def lane_writer(writer, *, status, captures, lanes):
    """Check the first process before admitting an unchanged cold reopen."""
    center = inspect(writer, False)
    reference = dedicated_pair(*lanes)
    history = status_frames(writer, status, captures)
    center['lanes'] = lane_walks(writer, center, reference, captures)
    return dict(writer=center, status=history, dedicatedGeometry=reference['fingerprint'])


def validate(writer, reader, *, status=None, captures=None, lanes=None):
    first, second = inspect(writer, False), inspect(reader, True)
    require(writer['pid'] != reader['pid'], 'same process')
    require(writer['constructionVersion'] == reader['constructionVersion'], 'different gallery construction')
    require(all(first[k] == second[k] for k in ('border', 'profile', 'actor')), 'different gallery or owner')
    result = dict(writer=first, reader=second)
    survey = any('gallerySides' in doc or 'three-native-gallery-round-trips' in doc['checks']
                 or any(v['name'] in ('junction-negative', 'junction-positive') for v in doc['views'])
                 for doc in (writer, reader))
    require(survey == (lanes is not None), 'supply --lanes for a three-lane pair only')
    if status is None:
        require(not any('status' in v or v['name'].startswith('status-')
                        for report in (writer, reader) for v in report['views']),
                'pass --status COMPAT CAPTURES for exit feedback')
    else:
        first_status = status_frames(writer, status, captures)
        require(first_status == status_frames(reader, status, captures), 'different exit, world or visit')
        result['status'] = first_status
    if survey:
        require(status is not None and captures is not None, 'three lanes require --status and captures')
        require(writer['renderProviders'] == reader['renderProviders'], 'different render providers')
        reference = dedicated_pair(*lanes)
        result['dedicatedGeometry'] = reference['fingerprint']
        first['lanes'] = lane_walks(writer, first, reference, captures)
        second['lanes'] = lane_walks(reader, second, reference, captures)
        require(first['lanes']['distances'] == second['lanes']['distances'], 'different gallery distances')
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('writer', type=Path)
    parser.add_argument('reader', type=Path, nargs='?', help='omit only for the three-lane writer check')
    parser.add_argument('--status', type=Path, nargs=2, metavar=('COMPAT', 'CAPTURES'),
                        help='require both English exit replies, matching frame files and saved corridor')
    parser.add_argument('--lanes', type=Path, nargs=2, metavar=('SERVER_WRITER', 'SERVER_READER'),
                        help='match all three gallery walks with dedicated construction 7 or 8 reports and --status')
    args = parser.parse_args()
    try:
        options = {}
        if args.status:
            options.update(status=status_text(args.status[0]), captures=args.status[1])
        if args.lanes:
            options.update(lanes=tuple(json.loads(p.read_bytes()) for p in args.lanes))
        writer = json.loads(args.writer.read_text())
        if args.reader is None:
            require(args.lanes and args.status, 'writer-only review requires --lanes and --status')
            print(json.dumps(lane_writer(writer, **options), indent=2))
            parser.exit(1, 'Writer controls only. Check process retirement before a separate reader.\n')
        result = validate(writer, json.loads(args.reader.read_text()), **options)
    except (OSError, zipfile.BadZipFile, ValueError, KeyError, IndexError, TypeError, AttributeError, OverflowError) as error:
        parser.error(f'gallery walk rejected ({error})')
    print(json.dumps(result, indent=2))


if __name__ == '__main__':
    main()
