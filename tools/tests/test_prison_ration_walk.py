# SPDX-License-Identifier: Apache-2.0
"""Synthetic contact extension. No game process or real images."""

from copy import deepcopy
import hashlib
import unittest
from unittest.mock import patch
from pathlib import Path

from test_prison_contact import ACTOR, TEXT, chalk_walk, contact, walk


def ration_walk():
    report = walk()
    before, after = report['views']
    first, last = [{k: frame['status'][k] for k in ('key', 'added')} for frame in (before, after)]
    before['exitReplies'] = [first]
    after['exitReplies'] = [first, dict(key='skyweave_prison.travel.unvisited', added=263), last]
    checks = report['checks']
    for name in ('client-ceiling-cache-retired', 'native-world-and-integrated-server-retired'):
        checks.remove(name)
    trace = report['rationWalk'] = dict(actor=ACTOR, world=after['status']['world'], provider='b'*64,
                                       wall='minecraft:smooth_quartz', floor='create:cut_andesite_bricks',
                                       phase='splash', slots=[1, 2, 4, 5], actions=[], waitTicks=38)
    report['ticks'] = 790
    events, used = [], [0, 1, 0, 0]
    for i, (name, item, pre, post) in enumerate([
            ('deny', 'stone', 'SBPT-', 'SBPT-'), ('eat', 'bread', 'SBPT-', 'S-PT-'),
            ('drink', 'potion', 'S-PT-', 'S-GT-'), ('splash', 'splash_potion', 'S-G-T', 'S-G--')]):
        checks.append('actual-iris-state-ration-' + name)
        t = 500 + i*70
        ticks = 52 if i in (1, 2) else 20
        click = dict(action=name, at=t, finished=t+ticks, captured=t+ticks-1,
                     frameSha256=hashlib.sha256(name.encode()).hexdigest(),
                     irisError='Optional.empty', irisActive=False, irisEnabled=False)
        trace['actions'].append(click)
        attempt = dict(item='minecraft:' + item, hand='MAIN_HAND', face='NORTH', pos='215, 97, 729',
                       sneaking=i == 2, canceled=i == 0, block='FALSE', use='FALSE')
        click['attempts'] = [attempt]
        if i == 3:
            attempt.update(hand='OFF_HAND', face='UP', pos='215, 96, 728')
            click['attempts'].insert(0, dict(attempt, hand='MAIN_HAND', item='minecraft:air', canceled=True))

        def state(tick, items, completed):
            return dict(tick=tick, items=items, slot=trace['slots'][i], food=5 if completed < 2 else 13,
                        using=False, fire=completed >= 3, breathing=completed == 4, sneaking=i == 2)

        click['client'] = state(t, pre, i)
        click['server'] = dict(click['client'], impacts=[], used=used.copy(), consumption=deepcopy(events))
        if i in (1, 2):
            click.update(serverUsing=True, remaining=31, released=t+33)
            for phase, offset, duration in [('start', 1, 32), ('finish', 33, 0)]:
                events.append(dict(phase=phase, tick=t+offset, duration=duration, canceled=False,
                                   item='minecraft:' + item, sneaking=i == 2))
        if i:
            used[i] += 1
        click['afterClient'] = state(t+ticks, post, i+1)
        click['afterServer'] = dict(click['afterClient'], impacts=[], used=used.copy(), consumption=deepcopy(events))
        if i == 3:
            trace.update(swapAt=t-3, beforeSwap=dict(click['server'], tick=t-3, items='S-GT-'))
            click['afterServer']['impacts'].append(dict(projectile='9da28db3-315c-43ed-b9da-3fd0c9f2fe92',
                    tick=t+5, distance=2.5, face='NORTH', pos='215, 98, 729', matching=True, canceled=False))
        trace.update(client=deepcopy(click['afterClient']), server=deepcopy(click['afterServer']))
    checks.extend(('native-ration-use', 'client-ceiling-cache-retired', 'native-world-and-integrated-server-retired'))
    return report


class RationWalkTest(unittest.TestCase):
    def test_connected_walk_and_two_denied_hands(self):
        report = ration_walk()
        contact.validate(report, TEXT, require_rations=True)
        attempts = report['rationWalk']['actions'][0]['attempts']
        attempts.append(dict(attempts[0], item='minecraft:air', hand='OFF_HAND'))
        contact.validate(report, TEXT)

    def test_requires_unmixed_discovery_controls_and_same_player(self):
        with self.assertRaisesRegex(ValueError, 'separate Chalk'):
            contact.validate(chalk_walk(), TEXT, require_rations=True)
        feedback = walk()
        feedback['views'] = ration_walk()['views']
        contact.validate(feedback, TEXT, require_feedback=True)
        with self.assertRaisesRegex(ValueError, 'missing ration'):
            contact.validate(feedback, TEXT, require_rations=True)
        for change in (lambda r: r['rationWalk'].update(actor='other'),
                       lambda r: r['rationWalk'].update(world='other'),
                       lambda r: r['rationWalk'].update(provider='a'*64),
                       lambda r: r['rationWalk'].update(slots=[1, 1, 4, 5]),
                       lambda r: r['views'][1]['exitReplies'].pop(),
                       lambda r: r['checks'].remove('native-ration-use'),
                       lambda r: r['checks'].reverse(),
                       lambda r: r.pop('rationWalk'),
                       lambda r: r.update(ticks=610)):
            report = ration_walk()
            change(report)
            with self.subTest(change=change), self.assertRaises(ValueError):
                contact.validate(report, TEXT)

    def test_rejects_extra_inputs_substitution_wrong_hand_and_partial_effects(self):
        for change in (lambda a: a[0]['attempts'][0].update(canceled=False),
                       lambda a: a[0]['afterServer'].update(items='-BPT-'),
                       lambda a: a[1]['attempts'][0].update(use='DEFAULT'),
                       lambda a: a[1]['attempts'].append(a[1]['attempts'][0]),
                       lambda a: a[1]['afterClient'].update(food=6),
                       lambda a: a[1]['afterServer']['consumption'][1].update(tick=590),
                       lambda a: a[1]['afterServer']['consumption'][0].update(canceled=True),
                       lambda a: a[1].update(remaining=True),
                       lambda a: a[1].update(released=580),
                       lambda a: a[1]['afterServer']['used'].__setitem__(1, 3),
                       lambda a: a[2]['server']['consumption'][1].update(tick=530),
                       lambda a: a[2]['afterClient'].update(items='S--T-'),
                       lambda a: a[2]['afterServer'].update(fire=False),
                       lambda a: a[2]['attempts'][0].update(sneaking=False),
                       lambda a: a[2].update(serverUsing=False),
                       lambda a: a[3]['attempts'].reverse(),
                       lambda a: a[3]['attempts'][1].update(pos='215, 97, 729'),
                       lambda a: a[3]['client'].update(items='S-GT-'),
                       lambda a: a[3]['afterClient'].update(breathing=False),
                       lambda a: a[3]['afterServer']['impacts'].clear(),
                       lambda a: a[3]['afterServer']['impacts'][0].update(projectile=ACTOR),
                       lambda a: a[3]['afterServer']['impacts'][0].update(canceled=True),
                       lambda a: a[3]['afterServer']['impacts'][0].update(matching=False),
                       lambda a: a[3]['afterServer']['impacts'][0].update(distance=8.0),
                       lambda a: a[3]['afterServer']['impacts'][0].update(pos='0, 0, 0')):
            report = ration_walk()
            change(report['rationWalk']['actions'])
            with self.subTest(change=change), self.assertRaises(ValueError):
                contact.validate(report, TEXT)

    def test_stale_frames_and_invalid_hand_swap(self):
        for change in (lambda r: r.update(swapAt=710),
                       lambda r: r.update(waitTicks=10),
                       lambda r: r['beforeSwap'].update(items='S-G-T'),
                       lambda r: r['beforeSwap'].update(used=[False, 2, 1, 0]),
                       lambda r: r['actions'][0].update(irisActive=True),
                       lambda r: r['actions'][1].update(finished=621),
                       lambda r: r['actions'][1].update(frameSha256='1'*64),
                       lambda r: r['actions'][1].update(captured=575),
                       lambda r: r['actions'][2].update(frameSha256=r['actions'][0]['frameSha256']),
                       lambda r: r['client'].update(slot=3)):
            report = ration_walk()
            change(report['rationWalk'])
            with self.subTest(change=change), self.assertRaises(ValueError):
                contact.validate(report, TEXT)

    def test_match_only_the_named_writer_images(self):
        def image_digest(path):
            self.assertEqual(path.name, 'frame.jpg')
            self.assertEqual(path.parent.parent.name, 'writer')
            return hashlib.sha256(path.parent.name.removeprefix('ration-').encode()).hexdigest()

        with patch.object(Path, 'is_file', return_value=True), patch.object(Path, 'is_symlink', return_value=False), \
                patch.object(Path, 'stat') as stat, patch.object(contact.prison_ration_walk, 'digest', image_digest):
            stat.return_value.st_size = 100
            report = ration_walk()
            contact.prison_ration_walk.verify(report, Path('captures'))
            report['rationWalk']['actions'][2]['frameSha256'] = '5'*64
            with self.assertRaisesRegex(ValueError, 'image mismatch'):
                contact.prison_ration_walk.verify(report, Path('captures'))
