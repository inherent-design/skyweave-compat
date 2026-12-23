# SPDX-License-Identifier: Apache-2.0
"""Synthetic Ping Wheel trials, independent of the provider and game process."""

import hashlib
import unittest
from pathlib import Path
from unittest.mock import patch

from test_prison_contact import ACTOR, TEXT, chalk_walk, contact, walk


def ping_walk():
    report = walk()
    before, after = report['views']
    first, last = [{k: v['status'][k] for k in ('key', 'added')} for v in (before, after)]
    before['exitReplies'] = [first]
    after['exitReplies'] = [first, dict(key='skyweave_prison.travel.unvisited', added=263), last]
    checks = report['checks']
    checks.remove('client-ceiling-cache-retired')
    checks.remove('native-world-and-integrated-server-retired')
    checks.remove('native-contact-views')
    report['ticks'] = 1010
    rows = [dict(at=740, ms=12001, afterPress=True, endpoint='send', id='ping-wheel-c2s:ping-location'),
            dict(at=740, ms=12005, afterPress=True, endpoint='server', id='ping-wheel-c2s:ping-location'),
            dict(at=741, ms=12060, afterPress=True, endpoint='client', id='ping-wheel-s2c:echo')]
    trace = report['pingWalk'] = dict(actor=ACTOR, world=after['status']['world'], provider='b'*64,
            version='1.12.2', target='215, 97, 729', face='NORTH', mapping='key.pingwheel.ping_location',
            key='key.keyboard.g', modifier='NONE', conflicts=[], settings=dict(pingDuration=10,
                pingDistance=2048, raycastDistance=1024, defaultChannelMode='AUTO',
                playerTrackingEnabled=True, msToRegenerate=1000, rateLimit=5),
            frames=[], packets=rows, overflow=False, delivery='matched', start=500, pressed=740, released=741,
            pressMs=12000, releaseMs=12050, finished=985, finishMs=24250, clientTick=885, serverTick=950)
    for side in ('sending', 'receiving'):
        trace[side] = dict(before=12, input=2, after=11, types={'ping-wheel-c2s:ping-location': 1, 'example:other': 2})
    for name, tick in [('before', 733), ('aim', 739), ('active', 760), ('expired', 984)]:
        checks.append('actual-iris-state-ping-' + name)
        row = dict(name=name, at=tick, ms=(tick-500)*50, clientTick=tick-100, serverTick=tick-36,
                x=215.5, feetY=97, z=726.5, yaw=12, pitch=21, fov=70, guiScale=5, irisEnabled=False,
                irisActive=False, irisError='Optional.empty', frameSha256=hashlib.sha256(name.encode()).hexdigest())
        if name == 'aim':
            trace['aim'] = dict(row, yaw=0, pitch=24.13, eyeY=98.62, block='minecraft:smooth_quartz',
                                face='NORTH', hitX=215.5, hitY=97.5, hitZ=729)
        else:
            trace['frames'].append(row)
    checks.extend(('client-ceiling-cache-retired', 'native-world-and-integrated-server-retired',
                   'native-contact-views', 'native-ping-received'))
    return report


def patch_light(dx=0, dy=0):
    return bytes(254 if abs(x-dx)+abs(y-dy) <= 4 else 145
                 for y in range(-12, 13) for x in range(-12, 13)).hex()


def marker_walk():
    report = ping_walk()
    trace = report['pingWalk']
    trace['markerSampling'] = 'pier-v1'
    before, active, expired = trace['frames']
    before.update(at=718, ms=10900, clientTick=618, serverTick=682)
    for row in (before, active, expired):
        row.update(samples=dict(width=1920, height=1200, left='91'*625, right='91'*625))
    for row, tick in ((before, 733), (active, 780)):
        name = 'opposite-' + row['name']
        other = dict(row, name=name, samples=row['samples'].copy(), yaw=-12, at=tick,
                     ms=(tick-500)*50, clientTick=tick-100, serverTick=tick-36,
                     frameSha256=hashlib.sha256(name.encode()).hexdigest())
        trace['frames'].insert(trace['frames'].index(row)+1, other)
        checks = report['checks']
        checks.insert(checks.index('actual-iris-state-ping-'+row['name'])+1, 'actual-iris-state-ping-'+name)
    active['samples']['left'] = patch_light()
    trace['frames'][3]['samples']['right'] = patch_light()
    return report


class MarkerWalkTest(unittest.TestCase):
    def test_pack_projection_requires_matching_sampler(self):
        report = marker_walk()
        report.update(constructionVersion=8, profile=contact.COURT_PROFILE_8)
        trace = report['pingWalk']
        for row in [*report['views'], *trace['frames'], trace['aim']]:
            row['fov'] = 90
        with self.assertRaisesRegex(ValueError, 'wrong pier sampling projection'):
            contact.validate(report, TEXT, require_ping_marker=True)
        trace['markerSampling'] = 'pier-fov-v2'
        contact.validate(report, TEXT, require_ping_marker=True)
        for sample, sign in zip(contact.prison_ping_walk.marker_motion(trace), (-1, 1), strict=True):
            self.assertEqual(sample['offset'], [58*sign, 19])
            self.assertAlmostEqual(sample['projected'][0], sign*58, delta=.15)
            self.assertAlmostEqual(sample['projected'][1], 19, delta=.15)

    def test_single_press_and_matching_mark_across_the_two_camera_angles(self):
        report = marker_walk()
        self.assertEqual(contact.validate(report, TEXT, require_ping_marker=True), 'ping-wheel-c2s:ping-location')
        result = contact.prison_ping_walk.marker_motion(report['pingWalk'])
        for sample, sign in zip(result, (-1, 1), strict=True):
            self.assertEqual(sample['bright'], 41)
            self.assertEqual(sample['offset'], [83*sign, 27])
            self.assertAlmostEqual(sample['projected'][0], sign*83, delta=.1)
            self.assertAlmostEqual(sample['projected'][1], 27, delta=.1)
        with self.assertRaisesRegex(ValueError, 'missing pier samples'):
            contact.validate(ping_walk(), TEXT, require_ping_marker=True)

    def reject(self, *changes):
        for i, change in enumerate(changes):
            report = marker_walk()
            change(report['pingWalk']['frames'])
            with self.subTest(change=i), self.assertRaises(ValueError):
                contact.validate(report, TEXT, require_ping_marker=True)

    def test_a_static_overlay_or_a_hash_change_is_insufficient(self):
        self.reject(lambda f: f[2]['samples'].update(left='91'*625),
                    lambda f: f[2]['samples'].update(left='ff'*625),
                    lambda f: f[2]['samples'].update(right=patch_light()),
                    lambda f: f[3]['samples'].update(left=patch_light(), right='91'*625),
                    lambda f: f[2]['samples'].update(left=patch_light(dx=5)),
                    lambda f: f[3]['samples'].update(right=patch_light(dy=-6)),
                    lambda f: f[4]['samples'].update(left=patch_light()),
                    lambda f: f[4]['samples'].update(right='83'*625),
                    lambda f: f[1]['samples'].update(right=patch_light()))

    def test_sample_size_pose_time_and_scene_are_bound(self):
        self.reject(lambda f: f[0]['samples'].update(width=960),
                    lambda f: f[2]['samples'].update(right='91'*624),
                    lambda f: f[3]['samples'].update(left='xy'*625),
                    lambda f: f[3]['samples'].update(height=1200.0),
                    lambda f: f[1].update(yaw=12), lambda f: f[3].update(pitch=23),
                    lambda f: f[1].update(at=734), lambda f: f[3].update(at=771),
                    lambda f: f[3].update(ms=22000), lambda f: f[3].update(irisActive=True),
                    lambda f: f[3].update(frameSha256=f[2]['frameSha256']),
                    lambda f: f[3].update(serverTick=1000), lambda f: f.pop(1))

    def test_all_six_files_are_verified_even_on_failed_delivery(self):
        report = marker_walk()
        paths = []

        def read(path):
            paths.append(path.parent.name)
            return hashlib.sha256(path.parent.name.removeprefix('ping-').encode()).hexdigest()

        with patch.object(Path, 'is_file', return_value=True), patch.object(Path, 'is_symlink', return_value=False), \
                patch.object(Path, 'stat') as stat, patch.object(contact.prison_ping_walk, 'digest', read):
            stat.return_value.st_size = 100
            report['passed'] = False
            report['pingWalk'].update(delivery='unmatched', packets=[])
            with self.assertRaisesRegex(ValueError, 'unmatched.*six hashes matched.*offsets and expiry.*timing incomplete'):
                contact.validate(report, TEXT, Path('captures'), require_ping_marker=True)
            self.assertEqual(paths, ['ping-before', 'ping-opposite-before', 'ping-aim', 'ping-active',
                                     'ping-opposite-active', 'ping-expired'])
            report['pingWalk']['frames'][3]['samples']['left'] = patch_light()
            with self.assertRaisesRegex(ValueError, 'unmatched.*marker rejected.*timing incomplete'):
                contact.validate(report, TEXT, Path('captures'), require_ping_marker=True)

    def test_a_correct_marker_cannot_substitute_for_packet_or_retirement_evidence(self):
        for change in (lambda r: r['pingWalk']['packets'].clear(),
                       lambda r: r['pingWalk']['sending']['types'].clear(),
                       lambda r: r['checks'].remove('native-world-and-integrated-server-retired'),
                       lambda r: r['checks'].remove('actual-iris-state-ping-opposite-active')):
            report = marker_walk()
            change(report)
            with self.assertRaises(ValueError):
                contact.validate(report, TEXT, require_ping_marker=True)


class PingWalkTest(unittest.TestCase):
    def test_one_local_receipt_with_or_without_echo(self):
        report = ping_walk()
        self.assertEqual(contact.validate(report, TEXT, require_ping=True), 'ping-wheel-c2s:ping-location')
        trace = report['pingWalk']
        trace['packets'].pop()
        trace['frames'][2]['frameSha256'] = trace['frames'][0]['frameSha256']
        self.assertEqual(contact.validate(report, TEXT), 'ping-wheel-c2s:ping-location')

    def reject(self, *changes):
        for index, change in enumerate(changes):
            report = ping_walk()
            change(report['pingWalk'])
            with self.subTest(index=index), self.assertRaises(ValueError):
                contact.validate(report, TEXT)

    def test_fresh_unmixed_contact_and_exact_binding_required(self):
        with self.assertRaisesRegex(ValueError, 'separate ping'):
            contact.validate(chalk_walk(), TEXT, require_ping=True)
        report = ping_walk()
        report.pop('pingWalk')
        with self.assertRaisesRegex(ValueError, 'missing ping'):
            contact.validate(report, TEXT)
        report = ping_walk()
        report['checks'].remove('native-ping-received')
        with self.assertRaisesRegex(ValueError, 'check order'):
            contact.validate(report, TEXT)
        self.reject(lambda r: r.update(actor='different'), lambda r: r.update(world='different'),
                    lambda r: r.update(provider='a'*64), lambda r: r.update(face='UP'),
                    lambda r: r.update(target='213, 97, 726'), lambda r: r.update(version='1.12.1'),
                    lambda r: r.update(key='key.mouse.5'), lambda r: r.update(modifier='SHIFT'),
                    lambda r: r.update(mapping='key.pingwheel.open_settings'),
                    lambda r: r.update(conflicts=['key.example']),
                    lambda r: r['settings'].update(playerTrackingEnabled=1),
                    lambda r: r['settings'].update(rateLimit=6), lambda r: r['settings'].update(pingDuration=5))

    def test_client_echo_cannot_replace_received_packet_or_obscure_other_traffic(self):
        self.reject(lambda r: r.update(overflow=True), lambda r: r.update(packets=[]),
                    lambda r: r['packets'].pop(0),
                    lambda r: r['packets'][0].update(id='minecraft:ping'),
                    lambda r: r['packets'][0].update(endpoint='outbound'),
                    lambda r: r['packets'][0].update(ms=11999),
                    lambda r: r['packets'][0].update(at=739),
                    lambda r: r['packets'][0].update(afterPress=False, ms=12000),
                    lambda r: r['packets'][2].update(endpoint='server'),
                    lambda r: r['packets'][1].update(at=737),
                    lambda r: r['packets'][1].update(ms=12000),
                    lambda r: r['packets'][1].update(afterPress=False),
                    lambda r: r['packets'].append(dict(r['packets'][0], at=800, ms=15000)),
                    lambda r: r['packets'].insert(0, dict(r['packets'][0], at=730, ms=11000, afterPress=False)))

    def test_disconnected_or_unmatched_witnesses(self):
        self.reject(lambda r: r['packets'].pop(1), lambda r: r['packets'][1].update(id='pingwheel:other'),
                    lambda r: r['packets'][0].update(endpoint='server'),
                    lambda r: r['packets'][1].update(endpoint='client'),
                    lambda r: r['sending'].update(before=0), lambda r: r['receiving'].update(input=0),
                    lambda r: r['receiving'].update(after=True), lambda r: r['sending'].update(types={}),
                    lambda r: r['receiving']['types'].update({'ping-wheel-c2s:ping-location': 2}),
                    lambda r: r['sending']['types'].update({'pingwheel:other': 1}),
                    lambda r: r['receiving']['types'].update({'ping-wheel-c2s:ping-location': True}),
                    lambda r: r['sending']['types'].update({'test:t'+str(i): 1 for i in range(31)}),
                    lambda r: r.update(delivery='unmatched'))

    def test_local_marker_without_traffic_is_a_failure_even_after_retirement(self):
        report = ping_walk()
        report.update(passed=False, error='no send')
        report['pingWalk'].update(packets=[], delivery='No Ping Wheel send observed after G')
        for side in ('sending', 'receiving'):
            report['pingWalk'][side]['types'].pop('ping-wheel-c2s:ping-location')
        report['checks'].remove('native-ping-received')
        with self.assertRaisesRegex(ValueError, 'No Ping Wheel send.*retirement observed=True, frames=metadata only'):
            contact.validate(report, TEXT)
        report['checks'].remove('native-world-and-integrated-server-retired')
        with self.assertRaisesRegex(ValueError, 'retirement observed=False'):
            contact.validate(report, TEXT, require_ping=True)

    def test_untimed_counts_and_disconnect_error_remain_separate_failures(self):
        report = ping_walk()
        report.update(passed=False, error='NullPointerException during capture')
        report['pingWalk'].update(packets=[], delivery='No Ping Wheel send observed after G')
        report['checks'].remove('native-ping-received')
        report['checks'].remove('native-world-and-integrated-server-retired')
        with self.assertRaisesRegex(ValueError, 'retirement observed=False.*sending ping-wheel-c2s:ping-location=1'
                                    '.*receiving ping-wheel-c2s:ping-location=1.*no timed packets'
                                    '.*timing incomplete.*NullPointerException'):
            contact.validate(report, TEXT, require_ping=True)

    def test_only_the_observed_location_type_can_match(self):
        for wrong in ('pingwheel:ping-location', 'ping-wheel-c2s:other', 'ping-wheel-s2c:ping-location'):
            report = ping_walk()
            trace = report['pingWalk']
            for packet in trace['packets'][:2]:
                packet['id'] = wrong
            for side in ('sending', 'receiving'):
                trace[side]['types'] = {wrong: 1}
            with self.subTest(wrong=wrong), self.assertRaises(ValueError):
                contact.validate(report, TEXT)
        self.reject(lambda r: r['packets'][2].update(id='ping-wheel-c2s:ping-location'),
                    lambda r: r['receiving']['types'].update({'ping-wheel-c2s:other': 1}))

    def test_centered_aim_must_precede_the_input(self):
        self.reject(lambda r: r['aim'].update(face='SOUTH'), lambda r: r['aim'].update(at=740),
                    lambda r: r['aim'].update(block='create:small_andesite_bricks'),
                    lambda r: r['aim'].update(yaw=12, pitch=21), lambda r: r['aim'].update(eyeY=98.3),
                    lambda r: r['aim'].update(hitZ=729.5), lambda r: r['aim'].update(hitX=float('nan')),
                    lambda r: r['aim'].update(ms=12001), lambda r: r['aim'].update(irisActive=True),
                    lambda r: r['aim'].update(frameSha256=r['frames'][2]['frameSha256']))

    def test_wrong_input_timing_added_movement_and_stale_views(self):
        self.reject(lambda r: r.update(released=744), lambda r: r.update(pressed=738),
                    lambda r: r.update(start=550), lambda r: r.update(clientTick=896),
                    lambda r: r.update(finishMs=15100),
                    lambda r: r['frames'][0].update(at=739), lambda r: r['frames'][2].update(ms=22500),
                    lambda r: r['frames'][1].update(ms=23500), lambda r: r['frames'][1].update(yaw=0),
                    lambda r: r['frames'][1].update(irisEnabled=True),
                    lambda r: r['frames'][0].update(serverTick=950),
                    lambda r: r['frames'][2].update(x=215.8),
                    lambda r: r['frames'][1].update(frameSha256='1'*64),
                    lambda r: r['frames'][1].update(frameSha256=r['frames'][0]['frameSha256']),
                    lambda r: r['frames'].reverse())

    def test_four_distinct_writer_paths_and_hashes(self):
        captured = []
        def image(path):
            self.assertEqual(path.parent.parent.name, 'writer')
            self.assertEqual(path.name, 'frame.jpg')
            captured.append(path.parent.name)
            return hashlib.sha256(path.parent.name.removeprefix('ping-').encode()).hexdigest()

        with patch.object(Path, 'is_file', return_value=True), patch.object(Path, 'is_symlink', return_value=False), \
                patch.object(Path, 'stat') as stat, patch.object(contact.prison_ping_walk, 'digest', image):
            stat.return_value.st_size = 100
            report = ping_walk()
            contact.prison_ping_walk.verify(report, Path('captures'))
            self.assertEqual(captured, ['ping-before', 'ping-aim', 'ping-active', 'ping-expired'])
            report.update(passed=False, error='timeout')
            with self.assertRaisesRegex(ValueError, 'timeout.*four hashes matched'):
                contact.validate(report, TEXT, Path('captures'))
            report['pingWalk']['frames'][1]['frameSha256'] = '7'*64
            with self.assertRaisesRegex(ValueError, 'timeout.*frames=rejected ping capture mismatch'):
                contact.validate(report, TEXT, Path('captures'))
            with self.assertRaisesRegex(ValueError, 'ping capture mismatch'):
                contact.prison_ping_walk.verify(report, Path('captures'))
