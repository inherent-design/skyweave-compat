# SPDX-License-Identifier: Apache-2.0
"""Synthetic connected-client evidence. No native session or image."""
import sys
from copy import deepcopy
import hashlib
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import prison_contact as contact


ACTOR = '1fd74a6b-73d2-4d0e-9e19-cb528b93f750'
TEXT = {'skyweave_prison.status.unvisited': 'Before', 'skyweave_prison.status.discovered': 'After',
        'skyweave_prison.travel.unvisited': 'Refused'}


def walk(texts=TEXT):
    checks = list(contact.REQUIRED)
    steps, views = [], []
    feet = '215, 97, 726'
    spawn = '-832, 340, -896'
    trace = [dict(pending=True, ticksLeft=100, readiness='loading', feet=spawn,
                  target=feet, dimension='minecraft:overworld'),
             dict(pending=False, ticksLeft=0, readiness='idle', feet=feet, target='',
                  dimension='skyweave_prison:labyrinth')]

    def add(leg, x):
        tick = len(steps)
        steps.append(dict(leg=leg, forward=leg == 'ENTER', backward=leg == 'LEAVE', activeTrips=0,
                          client=[x, 97, 726.5, 300+tick, True], server=[x, 97, 726.5, 200+tick, True],
                          contact=contact.EXIT if x < 214 else '', outcome='unvisited' if x < 214 else ''))

    add('START', 215.5)
    for i in range(1, 10):
        add('ENTER', 215.5-i/5)
    for _ in range(19):
        add('HOLD', 213.5)
    for i in range(1, 10):
        add('LEAVE', 213.5+i/5)
    for _ in range(6):
        add('CLEAR', 215.5)
    for i, name in enumerate(contact.VIEWS):
        key = 'skyweave_prison.status.' + ('discovered' if i else 'unvisited')
        sent = 240+100*i
        checks.extend(k+name for k in ('actual-iris-state-', 'native-chat-', 'completed-native-frame-'))
        status = dict(key=key, expected=key, language='en_us', text=texts[key], feet=feet,
                      actor=ACTOR, visited=False, discovered=bool(i), unchanged=True,
                      world='43af9ac9-e6d1-426e-a593-27db2dc5a203', provider='b'*64,
                      sent=sent, added=sent+1, captured=sent+4, frameSha256=str(i)*64)
        views.append(dict(name=name, status=status, irisActive=False, irisEnabled=False, skyWitness=False,
                          renderDistance=6, simulationDistance=5, guiScale=5, fov=70,
                          nativeClientBodySamples=28, nativeRenderQueueIdleFrames=12, completeChunkRadius=4,
                          x=215.5, feetY=97, z=726.5, yaw=90, pitch=18, poseTicks=205, refusals=i))
    views[1].update(refusalAdded=263, refusalText=texts['skyweave_prison.travel.unvisited'])
    return dict(passed=True, pid=1, reader=False, profile=contact.PROFILE, layoutRevision=3,
                constructionVersion=7, node=contact.EXIT, entryCommand='prison enter court 213 97 726',
                contactMain=dict(contact.MAIN), beforeEntry=spawn, entryTrace=trace, contactActor=ACTOR,
                checks=checks, views=views, contactSteps=steps)


def chalk_walk(captures=None):
    data = walk()
    before, after = data['views']
    initial, final = [{k: frame['status'][k] for k in ('key', 'added')} for frame in (before, after)]
    before['exitReplies'] = [initial]
    after['exitReplies'] = [initial, dict(key='skyweave_prison.travel.unvisited', added=263), final]
    data['checks'].append('chalk-native-use-and-attack')
    mark = '215, 97, 728'
    trace = data['chalkWalk'] = dict(actor=ACTOR, provider='2.0.6', tool=2, empty=5, clicks=[], packets=[],
                                     mark=mark, wall='minecraft:smooth_quartz', floor='create:cut_andesite_bricks',
                                     action='ERASE_FLOOR')
    faces = ['air', 'up', 'north,up', 'up', 'air']
    for i, (action, target, face) in enumerate([
            ('DRAW_FLOOR', '215, 96, 728', 'up'), ('DRAW_WALL', '215, 97, 729', 'north'),
            ('ERASE_WALL', mark, 'north'), ('ERASE_FLOOR', mark, 'up')]):
        tick = 500 + i*24
        content = action.encode()
        if captures:
            folder = captures / 'writer' / ('chalk-' + action.lower())
            folder.mkdir(parents=True)
            (folder / 'frame.jpg').write_bytes(content)
        row = dict(action=action, target=target, face=face, captured=tick+12,
                   frameSha256=hashlib.sha256(content).hexdigest(), mapping='key.use' if i < 2 else 'key.attack')
        trace['clicks'].append(row)
        for side in ('client', 'server'):
            slot = 2 if i < 2 else 5
            row[side] = dict(tick=tick, selected=slot, damage=min(i, 2), faces=faces[i])
            row['after' + side.title()] = dict(tick=tick+14, selected=slot, damage=min(i+1, 2), faces=faces[i+1])
            for entry in (row[side], row['after' + side.title()]):
                entry['marks'] = {name: dict(symbol='chalk:dot', color=16777215)
                                  for name in entry['faces'].split(',') if name != 'air'}
            trace[side] = row['after' + side.title()].copy()
        if i >= 2:
            trace['packets'].append(dict(actor=ACTOR, server=True, tick=tick+2, handled=True, target=mark, face=face))
    return data


def reopened(captures=None):
    report = chalk_walk(captures)
    checks = report['checks']
    checks.remove('native-world-and-integrated-server-retired')
    checks.remove('chalk-native-use-and-attack')
    checks.extend((*contact.REOPEN_CHECKS, 'chalk-native-use-and-attack', 'chalk-restored-server-stopped',
                   'native-world-and-integrated-server-retired'))
    report['ticks'] = 1200
    walk = report['chalkWalk']
    for i, click in enumerate(walk['clicks']):
        at = (600, 680, 1000, 1080)[i]
        # Local player clocks start over after disconnect.
        tick = (500, 580, 120, 200)[i]
        click.update(at=at, finishedAt=at+60, captured=tick+58)
        for side in ('client', 'server'):
            click[side]['tick'] = tick
            click['after'+side.title()]['tick'] = tick+60
            walk[side] = deepcopy(click['after'+side.title()])
        if i >= 2:
            walk['packets'][i-2]['tick'] = tick+2
    both = walk['clicks'][1]
    status = report['views'][1]['status']
    saved = dict(at=740, client=deepcopy(both['afterClient']), server=deepcopy(both['afterServer']),
                 profile=report['profile'], **{k: status[k] for k in ('actor', 'world', 'provider', 'visited', 'discovered')})
    restored = deepcopy(saved)
    restored.update(at=900, captured=95, frameSha256=hashlib.sha256(b'reopen').hexdigest())
    for side in ('client', 'server'):
        restored[side]['tick'] = 38
        restored['after'+side.title()] = dict(deepcopy(restored[side]), tick=96)
    for row in [*walk['clicks'], restored]:
        row.update(x=215.5, feetY=97, z=726.5, yaw=7, pitch=32, guiScale=5, fov=70)
    restored.update(irisActive=False, irisEnabled=False)
    report['chalkSave'] = dict(saved=saved, retiredAt=742, restored=restored, readyAt=958, stoppedAt=1200)
    if captures:
        folder = captures / 'writer/chalk-reopen'
        folder.mkdir()
        (folder / 'frame.jpg').write_bytes(b'reopen')
    return report


class ContactTest(unittest.TestCase):
    def test_current_contact_without_a_hall_tour_requires_exact_profile(self):
        report = reopened()
        report.update(constructionVersion=8, profile=contact.COURT_PROFILE_8)
        for frame in [*report['views'], *report['chalkWalk']['clicks'], report['chalkSave']['restored']]:
            frame['fov'] = 90
        for stage in ('saved', 'restored'):            report['chalkSave'][stage]['profile'] = report['profile']
        contact.validate(report, TEXT, require_reopen=True)
        report['profile'] = '0' * 64
        with self.assertRaisesRegex(ValueError, 'wrong contact run'):
            contact.validate(report, TEXT, require_reopen=True)

    def test_reopen_requires_ordered_retirement_and_two_paid_surviving_faces_before_attack(self):
        contact.validate(reopened(), TEXT, require_reopen=True)
        with self.assertRaisesRegex(ValueError, 'missing Chalk save'):
            contact.validate(chalk_walk(), TEXT, require_reopen=True)
        for change in (lambda r: r.pop('chalkSave'),
                       lambda r: r['checks'].remove('chalk-new-integrated-server'),
                       lambda r: r['checks'].remove('chalk-restored-server-stopped'),
                       lambda r: r['chalkSave'].update(stoppedAt=741),
                       lambda r: r['chalkSave']['restored'].update(irisActive=True),
                       lambda r: r['chalkSave']['restored'].update(z=727),
                       lambda r: r['chalkWalk']['clicks'][3].update(pitch=0),
                       lambda r: r['checks'].append('chalk-world-retired-with-save'),
                       lambda r: r['chalkSave'].update(retiredAt=7410),
                       lambda r: r['chalkSave'].update(readyAt=1000),
                       lambda r: r['chalkSave']['saved'].update(at=739),
                       lambda r: r['chalkSave']['saved']['server'].update(tick=639),
                       lambda r: r['chalkWalk']['clicks'][2]['client'].update(tick=90),
                       lambda r: r['chalkWalk']['clicks'][2].update(captured=130),
                       lambda r: r['chalkSave']['restored'].update(captured=45),
                       lambda r: r['chalkSave']['restored'].update(frameSha256=r['chalkWalk']['clicks'][0]['frameSha256']),
                       lambda r: r['chalkSave']['restored']['afterServer'].update(damage=1),
                       lambda r: r['chalkSave']['restored']['client']['marks'].pop('north'),
                       lambda r: r['chalkSave']['restored']['afterClient'].update(faces='air')):
            report = reopened()
            change(report)
            with self.subTest(change=change), self.assertRaises(ValueError):
                contact.validate(report, TEXT)
        for when in ('saved', 'restored'):
            for field in ('actor', 'profile', 'world', 'provider', 'visited', 'discovered'):
                report = reopened()
                report['chalkSave'][when][field] = 'changed'
                with self.subTest(when=when, field=field), self.assertRaises(ValueError):
                    contact.validate(report, TEXT)

    def test_reopened_frame_belongs_to_the_unedited_view(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            data = reopened(root)
            contact.chalk_trial(data, root, require_reopen=True)
            (root / 'writer/chalk-reopen/frame.jpg').write_bytes(b'ERASE_WALL')
            with self.assertRaisesRegex(ValueError, 'capture mismatch'):
                contact.chalk_trial(data, root)

    def test_chalk_requires_the_same_actor_and_two_native_removals(self):
        contact.validate(chalk_walk(), TEXT, require_chalk=True)
        for change in (lambda t: t['packets'].clear(), lambda t: t['packets'].reverse(),
                       lambda t: t['packets'][0].update(actor='other'),
                       lambda t: t['packets'][1].update(server=False),
                       lambda t: t['packets'][1].update(handled=False),
                       lambda t: t['packets'][0].update(tick=500),
                       lambda t: t.update(floor='minecraft:air'), lambda t: t.update(tool=5),
                       lambda t: t['clicks'][1].update(target=t['mark']),
                       lambda t: t['clicks'][2].update(mapping='key.use'),
                       lambda t: t['clicks'][2]['afterServer'].update(faces='air'),
                       lambda t: t['clicks'][2]['afterClient'].update(faces='north,up'),
                       lambda t: t['clicks'][1]['afterClient']['marks']['up'].update(color=0),
                       lambda t: t['clicks'][2]['server']['marks']['north'].update(symbol='chalk:arrow'),
                       lambda t: t['clicks'][1]['afterClient'].update(damage=1),
                       lambda t: t['clicks'][3]['client'].update(selected=2),
                       lambda t: t['clicks'][3].update(captured=501),
                       lambda t: t['server'].update(faces='up')):
            data = chalk_walk()
            change(data['chalkWalk'])
            with self.assertRaises(ValueError):
                contact.validate(data, TEXT)
        data = chalk_walk()
        del data['chalkWalk']
        data['checks'].remove('chalk-native-use-and-attack')
        contact.validate(data, TEXT)
        with self.assertRaisesRegex(ValueError, 'missing Chalk trial'):
            contact.validate(data, TEXT, require_chalk=True)

    def test_chalk_capture_hashes_are_bound_to_actions(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            data = chalk_walk(root)
            contact.chalk_trial(data, root)
            (root / 'writer/chalk-erase_wall/frame.jpg').write_bytes(b'unrelated')
            with self.assertRaisesRegex(ValueError, 'capture mismatch'):
                contact.chalk_trial(data, root)

    def test_before_and_after(self):
        contact.validate(walk(), TEXT)

    def test_wrapped_rows_retire_only_in_closed_chat_before_natural_fade(self):
        data = walk()
        data['checks'].append('exit-chat-history-restored')
        before, after = data['views']
        first, last = [dict(key=v['status']['key'], added=v['status']['added']) for v in data['views']]
        refusal = dict(key='skyweave_prison.travel.unvisited', added=after['refusalAdded'])
        before['exitReplies'] = [first]
        after['exitReplies'] = [first, refusal, last]
        before['closedExitChat'] = dict(tick=244, capacity=4, focused=False, entries=[dict(first, rows=2, drawn=2)])
        after['closedExitChat'] = dict(tick=344, capacity=4, focused=False,
                                      entries=[dict(last, rows=1, drawn=1), dict(refusal, rows=1, drawn=1),
                                               dict(first, rows=2, drawn=0)])
        history = data['openExitChat'] = deepcopy(after['closedExitChat'])
        history.update(tick=365, focused=True)
        history['entries'][2]['drawn'] = 2
        contact.validate(data, TEXT, require_exit_chat=True)
        for change in (lambda r, a: r.pop('openExitChat'),
                       lambda r, a: r['openExitChat'].update(tick=421),
                       lambda r, a: r['openExitChat'].update(focused=False),
                       lambda r, a: r['openExitChat']['entries'][2].update(drawn=1),
                       lambda r, a: r['openExitChat']['entries'].reverse(),
                       lambda r, a: a.update(capacity=3),
                       lambda r, a: a.update(tick=343),
                       lambda r, a: a['entries'][0].update(drawn=True),
                       lambda r, a: a['entries'][1].update(drawn=0),
                       lambda r, a: a['entries'][2].update(rows=1),
                       lambda r, a: a['entries'][2].update(drawn=2)):
            bad = deepcopy(data)
            change(bad, bad['views'][1]['closedExitChat'])
            with self.subTest(change=change), self.assertRaises(ValueError):
                contact.validate(bad, TEXT)
        with self.assertRaises(ValueError):
            contact.validate(walk(), TEXT, require_exit_chat=True)

    def test_native_history_keeps_one_refusal_between_distinct_replies(self):
        data = walk()
        before, after = data['views']
        with self.assertRaises(ValueError):
            contact.validate(data, TEXT, require_feedback=True)
        def status(frame):
            return {k: frame['status'][k] for k in ('key', 'added')}
        refusal = dict(key='skyweave_prison.travel.unvisited', added=after['refusalAdded'])
        before['exitReplies'] = [status(before)]
        with self.assertRaises(ValueError):
            contact.validate(data, TEXT)
        replies = [status(before), refusal, status(after)]
        after['exitReplies'] = replies
        contact.validate(data, TEXT, require_feedback=True)
        for wrong in (replies[::-1], replies[1:], replies+[refusal],
                      [status(before), dict(refusal, added=1), status(after)],
                      [status(before), dict(refusal, key='skyweave_prison.travel.visit_required'), status(after)]):
            after['exitReplies'] = wrong
            with self.assertRaises(ValueError):
                contact.validate(data, TEXT)
        after['exitReplies'] = replies
        after['refusalText'] = after['status']['text']
        with self.assertRaisesRegex(ValueError, 'indistinguishable'):
            contact.validate(data, {**TEXT, refusal['key']: after['refusalText']})

    def test_rejects_mixed_session_and_personal_state(self):
        for change in (lambda r: r.update(reader=True), lambda r: r.update(profile='0'*64),
                       lambda r: r['entryTrace'][0].update(ticksLeft=101),
                       lambda r: r['contactMain'].update(y=918), lambda r: r.update(opticalControlsPassed=True),
                       lambda r: r['views'][1]['status'].update(actor='peer'),
                       lambda r: r['views'][0]['status'].update(discovered=True),
                       lambda r: r['views'][1]['status'].update(visited=True),
                       lambda r: r['views'][1]['status'].update(text='Before')):
            data = walk()
            change(data)
            with self.assertRaises(ValueError):
                contact.validate(data, TEXT)

    def test_holds_use_server_time_and_both_players_positions(self):
        for change in (lambda r: r[2].update(forward=False), lambda r: r[9].update(leg='HOLD', forward=False),
                       lambda r: r[10]['client'].__setitem__(4, False), lambda r: r[12].update(contact=''),
                       lambda r: r[16].update(activeTrips=1), lambda r: r[20].update(outcome='preparing'),
                       lambda r: r[22]['server'].__setitem__(0, 215.5), lambda r: r.pop(),
                       lambda r: r[28]['server'].__setitem__(3, r[27]['server'][3]),
                       lambda r: r[39]['client'].__setitem__(3, 0)):
            data = walk()
            change(data['contactSteps'])
            with self.assertRaises(ValueError):
                contact.validate(data, TEXT)

    def test_requires_two_distinct_captures_and_one_fresh_refusal(self):
        for changes in (dict(refusals=0), dict(refusals=2), dict(refusalAdded=1),
                        dict(refusalText='other'), dict(nativeRenderQueueIdleFrames=11),
                        dict(renderDistance=8), dict(x=215.9), dict(irisActive=True)):
            data = walk()
            data['views'][1].update(changes)
            with self.subTest(changes=changes), self.assertRaises(ValueError):
                contact.validate(data, TEXT)
        data = walk()
        data['views'][1]['status']['frameSha256'] = data['views'][0]['status']['frameSha256']
        with self.assertRaises(ValueError):
            contact.validate(data, TEXT)
