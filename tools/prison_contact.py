# SPDX-License-Identifier: Apache-2.0
"""Verify a fresh connected walk through discovery. No gallery or optical verdict."""

import argparse
from itertools import groupby
import json
from pathlib import Path
import re
from uuid import UUID
import zipfile

from prison_courts import point
from prison_fixture import COURT_PROFILE_8, digest
from prison_gallery import check_entry, check_reply, require, status_text
import prison_ration_walk
import prison_ping_walk
import prison_hall_walk


EXIT = '213, 97, 726'
START = (215, 97, 726)
# Native generation fingerprint with only construction.version changed to 7.
PACK_PREVIOUS = '14eac965ad79721ac5de5a0aa6f1fdb324c4573dacd03b8762c97e13f7ec4323'
PROFILE = 'cd3fc71a679b3d354ae9bf8dd61efac059591b2f25cd332a7cb877e185ab1396'
MAIN = dict(key=dict(cellX=0, cellZ=2, seed=1795058285171725702), x=1709, y=478, z=5813,
            minX=821, minY=58, minZ=4989, maxX=2597, maxY=898, maxZ=6637)
VIEWS = ('before-discovery', 'after-discovery')
DISCOVERY = ('court-seed', 'actual-version-skyweave_compat', 'actual-version-skyweave_prison',
             'furnished-island-consumer', 'remote-chamber-from-spawn', 'overworld-before-entry',
             'original-prison-entry-request', 'entry-finished-before-camera-poses',
             'native-authorized-client-and-server-arrival', 'walked-into-exit-and-back')
REQUIRED = DISCOVERY + ('native-contact-views', 'client-ceiling-cache-retired',
                        'native-world-and-integrated-server-retired')


def movement(rows):
    require(1 < len(rows) <= 160, 'missing or extended walk')
    legs = [(name, list(group)) for name, group in groupby(rows, lambda r: r['leg'])]
    require([k for k, _ in legs] == ['START', 'ENTER', 'HOLD', 'LEAVE', 'CLEAR']
            and len(legs[0][1]) == 1, 'unexpected movement sequence')
    for row in rows:
        require(row['forward'] is (row['leg'] == 'ENTER') and row['backward'] is (row['leg'] == 'LEAVE')
                and row['activeTrips'] == 0, 'wrong input or transfer')
    for row, following in zip(rows, rows[1:]):
        if row['leg'] in ('ENTER', 'LEAVE'):
            braking = row['client'][0] <= 213.8 if row['leg'] == 'ENTER' else row['client'][0] >= 215.2
            require(braking == (following['leg'] != row['leg']), 'wrong release point')
    for side in ('client', 'server'):
        previous = None
        seen = [set(), set()]
        for row in rows:
            x, y, z, tick, ground = row[side]
            require(ground is True and 213 <= x < 216 and abs(y-97) < .01 and abs(z-726.5) < .1
                    and type(tick) is int and tick >= 0, 'off chamber floor')
            returning = row['leg'] in ('LEAVE', 'CLEAR')
            if previous is None:
                require(x == 215.5, 'adjusted arrival')
            else:
                dx = x - previous[0]
                dt = tick - previous[3]
                require((dt == 1 if side == 'client' else dt >= 0)
                        and abs(dx) <= (.35 if side == 'client' else .85)
                        and (dx >= -.02 if returning else dx <= .02), 'movement discontinuity on '+side)
            seen[returning].add(int(x))
            previous = row[side]
        require(seen == [{213, 214, 215}, {213, 214, 215}], 'missing chamber column on '+side)
    require([key for key, _ in groupby(r['contact'] for r in rows)] == ['', EXIT, ''],
            'missing, repeated or unreleased contact')
    require(all(r['outcome'] == 'unvisited' for r in rows if r['contact']), 'unexpected contact outcome')
    for (_, group), x, contact, duration in [(legs[2], 213, EXIT, 18), (legs[4], 215, '', 5)]:
        since = None
        for row in group:
            if int(row['server'][0]) == int(row['client'][0]) == x and row['contact'] == contact:
                if since is None:
                    since = row['server'][3]
            else:
                require(since is None, 'interrupted hold')
        require(since is not None and group[-1]['server'][3]-since >= duration, 'short hold or release')


REOPEN_CHECKS = ('chalk-world-retired-with-save', 'chalk-new-integrated-server',
                 'actual-iris-state-chalk-reopen', 'chalk-both-faces-reloaded')


def chalk_frame(row, name, captures):
    frame = row['frameSha256']
    require(re.fullmatch('[0-9a-f]{64}', frame), 'missing Chalk frame digest')
    if captures is not None:
        image = captures / 'writer' / ('chalk-' + name.lower()) / 'frame.jpg'
        require(not image.is_symlink() and image.is_file() and 0 < image.stat().st_size <= 512*1024
                and digest(image) == frame, 'Chalk capture mismatch ' + name)
    return frame


def chalk_save(report, captures):
    """Bracket one integrated server restart using the uninterrupted fixture clock."""
    save = report['chalkSave']
    saved, restored = save['saved'], save['restored']
    trace = report['chalkWalk']
    clicks = trace['clicks']
    checks = report['checks']
    sequence = ('walked-into-exit-and-back', *REOPEN_CHECKS, 'chalk-native-use-and-attack', 'chalk-restored-server-stopped',
                'native-world-and-integrated-server-retired')
    require(tuple(key for key in checks if key in sequence) == sequence, 'wrong Chalk save lifecycle')
    timeline = [value for click in clicks[:2] for value in (click['at'], click['finishedAt'])]
    require(type(saved['at']) is int and timeline[-1] == saved['at'], 'save outside paid wall action')
    timeline.extend((save['retiredAt'], restored['at'], save['readyAt']))
    timeline.extend(value for click in clicks[2:] for value in (click['at'], click['finishedAt']))
    timeline.append(report['ticks'])
    require(type(save['stoppedAt']) is int and save['stoppedAt'] == report['ticks']
            and all(type(value) is int and 0 < value < 4800 for value in timeline)
            and all(a < b for a, b in zip(timeline, timeline[1:]))
            and all(55 <= click['finishedAt']-click['at'] < 100 for click in clicks)
            and save['readyAt']-restored['at'] >= 55, 'invalid Chalk restart clock')
    approach = report['views'][1]
    require(restored['irisActive'] is restored['irisEnabled'] is False, 'shader changed on reopen')
    for row in [*clicks, restored]:
        require(row['fov'] == approach['fov'] and row['guiScale'] == 5
                and abs(row['yaw']-7) < .1 and abs(row['pitch']-32) < .1
                and all(abs(row[k]-approach[k]) < .05 for k in ('x', 'feetY', 'z')), 'changed Chalk view')
    identity = approach['status']
    for row in (saved, restored):
        require(all(row[k] == identity[k] for k in ('world', 'provider', 'actor'))
                and row['profile'] == report['profile'] and row['discovered'] is True and row['visited'] is False,
                'changed Chalk world or authority')
    # Player tick counters can restart. Never bridge them across the disconnect.
    resumed = {}
    for side in ('client', 'server'):
        key = 'after'+side.title()
        before = clicks[1][key]
        samples = (saved[side], restored[side], restored[key])
        for state in samples:
            require(type(state['tick']) is int and state['tick'] >= 0
                    and type(state['selected']) is type(state['damage']) is int
                    and state == dict(before, tick=state['tick']), 'changed paid marks on '+side)
        require(before['tick'] <= saved[side]['tick'] and restored[side]['tick'] <= restored[key]['tick'],
                'reversed Chalk samples on '+side)
        resumed[side] = restored[key]['tick']
    require(restored['client']['tick'] >= 30 and type(restored['captured']) is int
            and restored['client']['tick'] + 55 <= restored['captured'] < resumed['client'],
            'missing settled Chalk view')
    # A still camera can produce the same image as the two-face draw.
    frame = chalk_frame(restored, 'reopen', captures)
    require(all(frame != clicks[index]['frameSha256'] for index in (0, 2, 3)), 'wrong restored Chalk view')
    return resumed


def chalk_trial(report, captures, *, require_reopen=False):
    """Check the native client outline and both sides of each single input."""
    trace = report['chalkWalk']
    mark = '215, 97, 728'
    tool, empty = trace['tool'], trace['empty']
    require(report['checks'].count('chalk-native-use-and-attack') == 1
            and trace['provider'] == '2.0.6' and trace['actor'] == report['contactActor']
            and trace['mark'] == mark and trace['floor'] == 'create:cut_andesite_bricks'
            and trace['wall'] == 'minecraft:smooth_quartz'
            and type(tool) is type(empty) is int and 0 <= tool < empty <= 8, 'wrong Chalk station')
    states = [('air', 0), ('up', 1), ('north,up', 2), ('up', 2), ('air', 2)]
    actions = [('DRAW_FLOOR', '215, 96, 728', 'up'), ('DRAW_WALL', '215, 97, 729', 'north'),
               ('ERASE_WALL', mark, 'north'), ('ERASE_FLOOR', mark, 'up')]
    clicks, packets = trace['clicks'], trace['packets']
    require(isinstance(clicks, list) and len(clicks) == 4 and isinstance(packets, list) and len(packets) == 2,
            'expected four Chalk inputs and two handler results')
    reopen = (require_reopen or 'chalkSave' in report or any(k in report['checks'] for k in REOPEN_CHECKS)
              or any('at' in click or 'finishedAt' in click for click in clicks))
    if reopen:
        require('chalkSave' in report, 'missing Chalk save')
    last = {'client': report['contactSteps'][-1]['client'][3], 'server': 0}
    hashes = set()
    for index, (action, target, face) in enumerate(actions):
        if index == 2 and reopen:
            last = chalk_save(report, captures)
        click = clicks[index]
        draw = index < 2
        require((click['action'], click['target'], click['face']) == (action, target, face)
                and click['mapping'] == ('key.use' if draw else 'key.attack'), 'wrong Chalk input ' + action)
        for side in ('server', 'client'):
            before, after = click[side], click['after' + side.title()]
            require(type(before['tick']) is type(after['tick']) is int
                    and last[side] <= before['tick'] < after['tick'], 'out of order Chalk state ' + side)
            last[side] = after['tick']
            for row, state in ((before, states[index]), (after, states[index + 1])):
                marks = {} if state[0] == 'air' else {
                    name: {'symbol': 'chalk:dot', 'color': 0xffffff} for name in state[0].split(',')}
                require(type(row['selected']) is type(row['damage']) is int
                        and row['selected'] == (tool if draw else empty)
                        and (row['faces'], row['damage']) == state and row['marks'] == marks,
                        'wrong Chalk state ' + action + ' ' + side)
        if not draw:
            packet = packets[index - 2]
            require(packet['actor'] == trace['actor'] and packet['server'] is packet['handled'] is True
                    and type(packet['tick']) is int and click['server']['tick'] <= packet['tick'] <= last['server']
                    and packet['target'] == mark and packet['face'] == face, 'wrong native removal ' + action)
        frame = chalk_frame(click, action, captures)
        require(type(click['captured']) is int and frame not in hashes
                and click['client']['tick'] + (55 if reopen else 10) <= click['captured'] < last['client'],
                'missing or stale Chalk frame')
        hashes.add(frame)
    require(trace['action'] == 'ERASE_FLOOR' and trace['server'] == clicks[-1]['afterServer']
            and trace['client'] == clicks[-1]['afterClient'], 'incomplete final Chalk state')


def check_exit_chat(report, before, after):
    """Match native draw submissions to the still-present history before normal fading starts."""
    require(report['checks'].count('exit-chat-history-restored') == 1, 'missing exit history control')
    wrapped = {}
    for frame, opened in ((before, False), (after, False), (after, True)):
        render = report.get('openExitChat') if opened else frame.get('closedExitChat')
        require(isinstance(render, dict) and render.get('focused') is opened, 'wrong chat focus')
        tick, limit = render['tick'], render['capacity']
        captured = frame['status']['captured']
        require(type(tick) is type(limit) is int and 1 <= limit <= 100
                and (captured < tick if opened else captured == tick), 'wrong chat frame')
        entries = render['entries']
        replies = frame['exitReplies'][::-1]
        require(isinstance(entries, list) and len(entries) == len(replies), 'missing wrapped exit answer')
        count = 0
        for entry, reply in zip(entries, replies):
            rows, draws = entry['rows'], entry['drawn']
            require(type(entry['added']) is int and type(rows) is type(draws) is int
                    and entry == dict(reply, rows=rows, drawn=draws) and 0 <= tick-entry['added'] < 180
                    and rows >= 1 and wrapped.setdefault(entry['key'], rows) == rows,
                    'changed, expired or misidentified wrapped reply')
            count += rows
            stale = not opened and frame is after and reply == before['exitReplies'][0]
            require(draws == (0 if stale else rows), 'wrong drawn exit rows')
        require(count <= limit, 'exit rows outside visible history')


def discovery(report, texts, captures, *, progress=False, hall=None):
    # Standalone walks use the exact packaged profile. The hall verifier
    # independently validates both spatial runs, their identity and geometry.
    version = report['constructionVersion']
    previous = PACK_PREVIOUS if report['profile'] == COURT_PROFILE_8 else PROFILE
    matched = (version == 7 and report['profile'] == PROFILE
               or version == 8 and hall is None and report['profile'] == COURT_PROFILE_8
               or version == 8 and report['profile'] != PROFILE and hall is not None and len(hall) == 2
               and all(p.get('constructionVersion') == 8 and p.get('construction7Profile') == previous
                       and p.get('profile') == report['profile'] for p in hall))
    require(report['passed'] is (not progress) and report['reader'] is False and report['pid'] > 0
            and matched and report['layoutRevision'] == 3 and type(version) is int
            and report['entryCommand'] == 'prison enter court 213 97 726' and report['node'] == EXIT
            and report['contactMain'] == MAIN and 'pendingStatus' not in report and 'galleryWalk' not in report
            and 'opticalControlsPassed' not in report and 'error' not in report, 'wrong contact run')
    checks = report['checks']
    controls = DISCOVERY if progress else REQUIRED
    require(all(checks.count(c) == 1 for c in controls), 'missing contact controls')
    require(point(report['beforeEntry']) == point(report['entryTrace'][0]['feet']), 'changed spawn')
    check_entry(report['entryTrace'], False, None, START)
    movement(report['contactSteps'])
    actor = report['contactActor']
    require(str(UUID(actor)) == actor and [v['name'] for v in report['views']] == list(VIEWS), 'wrong actor or views')
    before, after = report['views']
    expected_fov = 90 if report['profile'] == COURT_PROFILE_8 else 70
    for frame, discovered in [(before, False), (after, True)]:
        chat = frame['status']
        require(all(checks.count(k+frame['name']) == 1
                    for k in ('actual-iris-state-', 'completed-native-frame-', 'native-chat-'))
                and frame['irisActive'] is frame['irisEnabled'] is False and frame['skyWitness'] is False
                and frame['renderDistance'] >= 6 and frame['simulationDistance'] >= 5
                and frame['fov'] == expected_fov and frame['guiScale'] == 5
                and frame['nativeClientBodySamples'] >= 28 and frame['nativeRenderQueueIdleFrames'] >= 12
                and frame['completeChunkRadius'] == 4 and frame['refusals'] == int(discovered), 'incomplete frame')
        require(point(chat['feet']) == START and 215 <= frame['x'] < 216 and abs(frame['feetY']-97) < .01
                and abs(frame['z']-726.5) < .1 and abs(frame['yaw']-90) < .1 and abs(frame['pitch']-18) < .1
                and chat['actor'] == actor and chat['visited'] is False and chat['discovered'] is discovered
                and chat['unchanged'] is True and str(UUID(chat['world'])) == chat['world']
                and re.fullmatch('[0-9a-f]{64}', chat['provider']), 'wrong view or personal state')
        check_reply(frame, texts, 'skyweave_prison.status.'+('discovered' if discovered else 'unvisited'),
                    captures, False)
    require(before['x'] == 215.5 and before['poseTicks'] >= 205
            and all(before[k] == after[k] for k in ('renderDistance', 'simulationDistance'))
            and abs(report['contactSteps'][-1]['client'][0]-after['x']) < .05
            and all(before['status'][k] == after['status'][k] for k in ('world', 'provider'))
            and before['status']['frameSha256'] != after['status']['frameSha256']
            and before['status']['captured'] < after['refusalAdded'] <= after['status']['sent']
            and after['status']['captured'] - after['refusalAdded'] < 200
            and after['refusalText'] == texts['skyweave_prison.travel.unvisited'], 'wrong refusal or release')
    return before, after


def feedback(before, after, texts):
    initial = dict(key=before['status']['key'], added=before['status']['added'])
    refusal = dict(key='skyweave_prison.travel.unvisited', added=after['refusalAdded'])
    answer = dict(key=after['status']['key'], added=after['status']['added'])
    require(before.get('exitReplies') == [initial] and after.get('exitReplies') == [initial, refusal, answer]
            and len({texts[item['key']] for item in (initial, refusal, answer)}) == 3,
            'missing, repeated or indistinguishable exit feedback')


def hall_progress(report, texts, proofs, captures=None, *, require_stalls=False):
    """Read only a movement checkpoint. Retirement and a completed round trip are never inferred."""
    require(proofs is not None and report.get('phase') == 16 and report.get('windowActive') is True
            and report.get('screen') == report.get('overlay') == 'none'
            and report.get('clientDimension') == 'skyweave_prison:labyrinth'
            and report.get('capturePending') is False
            and not any(k in report for k in ('pingWalk', 'chalkWalk', 'rationWalk', 'openExitChat')),
            'expected a live hall movement checkpoint')
    # The archive contains flat, renamed files. Keep the normal capture
    # layout mandatory for full runs and never invent missing return views.
    flat = captures is not None and not (captures / 'writer').exists()
    native = None if flat else captures
    before, after = discovery(report, texts, native, progress=True, hall=proofs)
    feedback(before, after, texts)
    result = prison_hall_walk.verify(report, proofs, native, texts, True,
                                     require_stalls=require_stalls, progress=True)
    if flat:
        def check_frame(file, sha):
            require(file.is_file() and not file.is_symlink() and 0 < file.stat().st_size <= 512*1024
                    and digest(file) == sha, 'archived hall capture mismatch '+file.name)

        for label, frame in [('before', before), ('after', after)]:
            meta = captures / (label+'-view.json')
            require(not meta.is_symlink() and json.loads(meta.read_bytes()) == frame, 'different discovery frame')
            check_frame(captures / (label+'-frame.jpg'), frame['status']['frameSha256'])
        walk = report['hallWalk']
        for frame in [*walk['guide'], *(leg['view'] for leg in walk['legs'] if 'view' in leg)]:
            check_frame(captures / ('hall-'+frame['name']+'.jpg'), frame['frameSha256'])
    return result


def validate(report, texts, captures=None, *, require_feedback=False, require_chalk=False, require_reopen=False,
             require_rations=False, require_ping=False, hall=None, require_exit_chat=False,
             require_ping_marker=False, require_restroom=False, require_stalls=False):
    if report.get('passed') is False and 'pingWalk' in report:
        raise ValueError(prison_ping_walk.failure_detail(report, captures))
    if report.get('passed') is False and 'hallWalk' in report:
        raise ValueError(prison_hall_walk.failure_detail(report))
    before, after = discovery(report, texts, captures, hall=hall)
    checks = report['checks']
    chalk = (require_chalk or require_reopen or 'chalkWalk' in report or 'chalkSave' in report
             or any(k in checks for k in (*REOPEN_CHECKS, 'chalk-native-use-and-attack')))
    rations = (require_rations or 'rationWalk' in report or 'native-ration-use' in checks
               or any(k.startswith('actual-iris-state-ration-') for k in checks))
    require(not (chalk and rations), 'use separate Chalk and ration walks')
    ping = (require_ping_marker or require_ping or 'pingWalk' in report or 'native-ping-received' in checks
            or any(k.startswith('actual-iris-state-ping-') for k in checks))
    require(not (ping and (chalk or rations)), 'use a separate ping walk')
    walking = ('hallWalk' in report or 'native-hall-round-trip' in checks or 'native-hall-directions' in checks
               or any(k.startswith('actual-iris-state-hall-') for k in checks))
    require(walking == (hall is not None) and not (walking and (chalk or rations or ping)),
            'supply --hall SERVER_WRITER SERVER_READER for a separate hall walk')
    exit_chat = (require_exit_chat or 'openExitChat' in report or 'exit-chat-history-restored' in checks
                 or any('closedExitChat' in frame for frame in (before, after)))
    if require_feedback or exit_chat or chalk or rations or ping or walking or any('exitReplies' in frame for frame in (before, after)):
        feedback(before, after, texts)
    if exit_chat:
        require(not (walking or chalk or rations or ping), 'use a separate exit history walk')
        check_exit_chat(report, before, after)
    require(not require_stalls or require_restroom, 'stall survey requires the restroom walk')
    require(not require_restroom or walking, 'restroom requires a hall walk')
    if walking:
        prison_hall_walk.verify(report, hall, captures, texts, require_restroom, require_stalls=require_stalls)
    if chalk:
        require('chalkWalk' in report, 'missing Chalk trial')
        chalk_trial(report, captures, require_reopen=require_reopen)
    if rations:
        require('rationWalk' in report, 'missing ration trial')
        prison_ration_walk.verify(report, captures)
    if ping:
        require('pingWalk' in report, 'missing ping trial')
        return prison_ping_walk.verify(report, captures, require_marker=require_ping_marker)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--require-chalk', action='store_true', help='Require native draw, attack and ordered feedback')
    parser.add_argument('--require-reopen', action='store_true', help='Require a saved two-face mark before erasure')
    parser.add_argument('--require-rations', action='store_true', help='Require placement refusal, food, drink and splash')
    parser.add_argument('--require-ping', action='store_true', help='Require aimed G, local send, receipt and four frames')
    parser.add_argument('--require-ping-marker', action='store_true',
                        help='Require one Ping Wheel input, local receipt, marker motion and expiry across six frames')
    parser.add_argument('--hall-progress', action='store_true',
                        help='Diagnose an interrupted restroom movement checkpoint only (exit 1)')
    parser.add_argument('--require-stall-control', action='store_true',
                        help='Compare both placed toilets with the opposite facing without changing the room')
    parser.add_argument('--require-move-links', action='store_true',
                        help='Require Next move drafts and return checks along the restroom walk')
    parser.add_argument('--require-turn-checks', action='store_true',
                        help='Check the private next command at each restroom walk departure')
    parser.add_argument('--require-guide-chat', action='store_true',
                        help='Require native closed and open draw counts for each hall guide')
    parser.add_argument('--require-court-brake', action='store_true',
                        help='Require release on the final court tread during the stall survey')
    parser.add_argument('--require-stalls', action='store_true',
                        help='Require both native stall surveys on the restroom detour')
    parser.add_argument('--require-restroom', action='store_true',
                        help='Require the linked lower restroom detour during the hall round trip')
    parser.add_argument('--hall', type=Path, nargs=2, metavar=('SERVER_WRITER', 'SERVER_READER'),
                        help='Compare the four-flight round trip with both dedicated hall proofs')
    parser.add_argument('--require-exit-chat', action='store_true', help='Check wrapped exit rows in closed and open chat')
    parser.add_argument('--require-feedback', action='store_true', help='Require ordered native chat history')
    for field in ('writer', 'compat', 'captures'):
        parser.add_argument(field, type=Path)
    args = parser.parse_args()
    try:
        report = json.loads(args.writer.read_bytes())
        texts = status_text(args.compat)
        proofs = [json.loads(p.read_bytes()) for p in args.hall] if args.hall else None
        if args.require_move_links:
            require(report.get('hallWalk', {}).get('moveLinks') == 'draft-v1', 'missing next move drafts')
        if args.require_turn_checks or args.require_move_links:
            require(args.hall and args.require_restroom and report.get('hallWalk', {}).get('turnChecks') == 'feet-v1',
                    'missing guide turn checks')
        if args.require_guide_chat:
            require(args.hall and report.get('hallWalk', {}).get('guideChat') == 'draws-v1', 'missing guide chat')
        if args.require_stall_control:
            require(args.require_restroom and args.require_stalls and
                    report.get('hallWalk', {}).get('stallControl') ==
                    ('south-v1' if report.get('constructionVersion') == 8 else 'north-v1'), 'missing stall control')
        if args.require_court_brake:
            require(args.require_restroom and args.require_stalls and
                    report.get('hallWalk', {}).get('courtBrake') == 'last-tread-v1', 'missing court brake')
        if args.hall_progress:
            require(args.require_restroom and not any((args.require_chalk, args.require_reopen, args.require_ping,
                    args.require_rations, args.require_ping_marker, args.require_exit_chat)),
                    'checkpoint requires a separate restroom walk')
            progress = hall_progress(report, texts, proofs, args.captures, require_stalls=args.require_stalls)
            print(json.dumps(progress, sort_keys=True))
            parser.exit(1, 'Incomplete hall checkpoint. Full writer and retirement still required.\n')
        ping = validate(report, texts, args.captures,
                        require_ping_marker=args.require_ping_marker,
                        require_feedback=args.require_feedback, require_chalk=args.require_chalk,
                        require_exit_chat=args.require_exit_chat,
                        require_reopen=args.require_reopen, require_rations=args.require_rations,
                        require_restroom=args.require_restroom, require_ping=args.require_ping,
                        hall=proofs, require_stalls=args.require_stalls)
    except (ValueError, KeyError, AttributeError, IndexError, TypeError, OverflowError, OSError, zipfile.BadZipFile) as exc:
        parser.error(f'contact evidence rejected ({exc})')
    if ping:
        if 'markerSampling' in report['pingWalk']:
            print(json.dumps({'marker': prison_ping_walk.marker_motion(report['pingWalk'])}))
        print(f'Integrated server received {ping}. Inspect the aim and comparison frames for placement and expiry.')
    elif args.require_exit_chat:
        print('Closed chat retired the previous check. Opening chat drew all three replies.')
    elif args.require_restroom:
        if args.require_stalls:
            walk = report['hallWalk']
            print(json.dumps({'stalls': prison_hall_walk.stall_profiles(walk),
                              'courtDescent': prison_hall_walk.court_descent(walk)}))
            print('Both stall outlines, sightlines, partitions and dry approaches agree across the district boundary.')
        print('Hall, restroom and return agree. Inspect six guide and nine walk frames, including the first stall.')
    elif args.hall:
        print('Both delivered guides and all four flights agree. Inspect the three chat and four route frames.')
    elif args.require_rations:
        print('Placement refusal, meal, crouched drink and offhand splash agree. Inspect all four ration frames.')
    elif args.require_reopen:
        print('Both paid Chalk marks survived integrated world reopen. Inspect all five mark frames.')
    elif args.require_chalk:
        print('Both Chalk draws and face removals agree. Inspect all four mark frames.')
    print('Discovery, refusal and release agree. Inspect both status frames and process retirement separately.')


if __name__ == '__main__':
    main()
