# SPDX-License-Identifier: Apache-2.0
"""Synthetic client and server samples. No game or saved-world input."""
from contextlib import contextmanager
import copy
import hashlib
import io
import json
from pathlib import Path
import sys
from types import SimpleNamespace
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from prison_gallery import dedicated_pair, inspect, lane_walks, lane_writer, validate
from prison_courts import paired_routes


def tour(reader=False, east=True, side=-1, negative=False):
    axis = -256 if negative else 0
    x, z = (axis, 98) if east else (98, axis)
    dx, dz = (0, -side) if east else (side, 0)

    def location(d, y):
        return x + (d-11)*dx, y, z + (d-11)*dz

    def label(d, y):
        return ', '.join(map(str, location(d, y)))

    checks = ['native-authorized-client-and-server-arrival', 'native-gallery-round-trip',
              'native-world-and-integrated-server-retired', 'client-ceiling-cache-retired']
    views = []
    for name, d, y in [('well-from-below', 11, 49), ('junction-stairs', 0, 55),
                       ('well-from-above', 11, 61), ('junction-deck', 22, 61)]:
        px, _, pz = location(d, y)
        views.append(dict(name=name, x=px+.5, feetY=y, z=pz+.5, nativeClientBodySamples=27))
        checks.append('completed-native-frame-' + name)
    rows = []

    def add(leg, d):
        px, y, pz = location(d, min(61, max(55, 55 + (int(4*d)-7)//2*.5)))
        t = len(rows)
        rows.append(dict(leg=leg, forward=leg == 'ASCEND', backward=leg == 'DESCEND',
                         client=[px+.5, y, pz+.5, True, 100+t],
                         server=[px+.5, y, pz+.5, True, 200+t]))

    add('START', 0)
    for i in range(1, 88):
        add('ASCEND', i/4)
    for _ in range(5):
        add('HIGH', 22)
    for i in reversed(range(1, 88)):
        add('DESCEND', i/4)
    for _ in range(5):
        add('LOW', 0)
    facing = {(1, 0): 'east', (-1, 0): 'west', (0, 1): 'south', (0, -1): 'north'}[dx, dz]
    walk = dict(clientStairFacing=facing, serverStairFacing=facing,
                actor='1fd74a6b-73d2-4d0e-9e19-cb528b93f750', complete=True, low=label(0, 55),
                high=label(22, 61), samples=rows)
    return dict(reader=reader, passed=True, layoutRevision=3, constructionVersion=7, views=views,
                pid=300+reader, profile='a'*64, checks=checks, pairedGround=label(11, 49),
                pairedRegions=3 if negative and east else 5 if negative else 1,
                pairedLowerSide=side, pairedAlongX=east, galleryWalk=walk)


TEXT = {'skyweave_prison.status.' + state: 'Translation for ' + state
        for state in ('away', 'visited', 'unvisited')}


def feedback(reader=False, visited=True, turns=2, height=73, texts=TEXT, **orientation):
    report = tour(reader, **orientation)
    corridor = ((-140, -162), (-149, -171), (-140, -180), (-131, -171))[turns]
    feet = f'{corridor[0]}, 49, {corridor[1]}'
    report.update(node=f'-140, {height}, -171', quarterTurns=turns,
                  beforeEntry=feet if reader else '-832, 340, -896')
    target = f'-138, {height}, -171'
    prison = 'skyweave_prison:labyrinth'
    report['entryTrace'] = [
        dict(pending=True, ticksLeft=100-i, readiness=stage, target=target, feet=report['beforeEntry'],
             dimension=prison if reader else 'minecraft:overworld')
        for i, stage in enumerate(['loading', 'awaiting-visible-chunk', 'awaiting-entities'])]
    report['entryTrace'].append(dict(pending=False, ticksLeft=0, readiness='idle', target='',
                                     feet=target, dimension=prison))
    report['checks'].extend(['saved-corridor-before-entry' if reader else 'overworld-before-entry',
                             'original-prison-entry-request', 'entry-finished-before-camera-poses'])
    for name, location, yaw, pitch, sent in (
            ('status-exit', f'-138, {height}, -171', 90, 18, 1300),
            ('status-corridor', feet, (180, -90, 0, 90)[turns], 0, 1520)):
        key = 'skyweave_prison.status.' + ('away' if name == 'status-corridor' else
                                          'visited' if visited else 'unvisited')
        x, y, z = map(int, location.split(', '))
        chat = dict(actor=report['galleryWalk']['actor'], world='c509e144-36cf-4888-9df5-414f2cd09329',
                    provider='f'*64, feet=location, visited=visited, sent=sent, added=sent+1, captured=sent+4,
                    unchanged=True, language='en_us', key=key, expected=key, text=texts[key], frameSha256='b'*64)
        report['views'].append(dict(name=name, x=x+.5, feetY=y, z=z+.5, yaw=yaw, pitch=pitch,
                                    nativeClientBodySamples=27, nativeRenderQueueIdleFrames=12, completeChunkRadius=4,
                                    poseTicks=219, status=chat))
        report['checks'].extend(['native-chat-'+name, 'completed-native-frame-'+name])
    return report


def lanes(reader=False, east=True, side=-1, negative=False, texts=TEXT):
    report = feedback(reader, east=east, side=side, negative=negative, texts=texts)
    report.update(reloadSchedule='none', courtRadius=16, gallerySides={},
                  renderProviders=dict(iris='1', sodium='2', veil='3'))
    checks = report['checks']
    checks.extend(['three-native-gallery-round-trips', 'court-seed', 'furnished-island-consumer',
                   'actual-version-skyweave_compat', 'actual-version-skyweave_prison'])
    views = report['views']
    facing = (0 if east else 90) + (180 if side < 0 else 0)
    for i, (yaw, pitch) in enumerate([(facing, -86), (facing+180, -25), (facing, 86), (facing, 15)]):
        views[i].update(yaw=yaw, pitch=pitch)
    for row in report['galleryWalk']['samples']:
        row.update(yaw=facing+180, pitch=-25)
    for index, (name, offset) in enumerate((('junction-negative', -1), ('junction-positive', 1)), 1):
        axis = 0 if east else 2
        frame = dict(views[1], name=name)
        frame['x' if east else 'z'] += offset
        views.insert(1+index, frame)
        checks.append('completed-native-frame-'+name)
        walk = copy.deepcopy(report['galleryWalk'])
        report['gallerySides'][name] = walk
        for end in ('low', 'high'):
            pos = list(map(int, walk[end].split(', ')))
            pos[axis] += offset
            walk[end] = ', '.join(map(str, pos))
        for row in walk['samples']:
            for who in ('client', 'server'):
                row[who][axis] += offset
                row[who][4] += index*240
    for tick, view in zip((20, 95, 335, 575, 815, 880, 950, 1180), views, strict=True):
        checks.append('actual-iris-state-'+view['name'])
        view.update(clientTick=tick, irisActive=False, irisEnabled=False, irisError='Optional.empty',
                    renderDistance=6, simulationDistance=5, fov=70, guiScale=5, skyWitness=False,
                    completeChunkRadius=4, nativeRenderQueueIdleFrames=12)
        if 'status' in view:
            view['status']['discovered'] = False
        view.get('status', view)['frameSha256'] = hashlib.sha256(sample_image(reader, view)).hexdigest()
    return report


def sample_image(reader, view):
    return f"{reader}-{view['name']}".encode()


@contextmanager
def captures(*reports):
    files = {}
    for report in reports:
        root = Path('captures') / ('reader' if report['reader'] else 'writer')
        for view in report['views']:
            directory = root / view['name']
            files[directory/'view.json'] = json.dumps(view)
            files[directory/'frame.jpg'] = sample_image(report['reader'], view)
    with (patch.object(Path, 'stat', lambda p: SimpleNamespace(st_size=len(files[p]))),
          patch.object(Path, 'read_text', lambda p: files[p]),
          patch.object(Path, 'open', lambda p, mode: io.BytesIO(files[p]))):
        yield Path('captures')


def reference(report):
    survey = inspect(report, report['reader'])['border']
    paths = paired_routes(survey)
    survey.update({k: [', '.join(map(str, p)) for p in path] for k, path in paths.items()})
    return dict(version=report['constructionVersion'], profile=report['profile'], survey=survey, node=(-140, 73, -171),
                fingerprint='c'*64, doors=dict(turns=2, radius=16))


class LaneTest(unittest.TestCase):
    def test_writer_requires_both_status_captures_and_every_walk_before_reopen(self):
        writer = lanes()
        with (captures(writer) as root, patch('prison_gallery.dedicated_pair', return_value=reference(writer))):
            options = dict(status=TEXT, captures=root, lanes=({}, {}))
            result = lane_writer(writer, **options)
            self.assertNotIn('reader', result)
            self.assertEqual(3, len(result['writer']['lanes']['legs']))
            for change in (lambda r: r['views'][-1]['status'].update(text='wrong'),
                           lambda r: r['gallerySides']['junction-negative'].update(complete=False),
                           lambda r: r.update(reader=True),
                           lambda r: r['renderProviders'].update(iris='absent')):
                altered = copy.deepcopy(writer)
                change(altered)
                with self.subTest(change=change), self.assertRaises(ValueError):
                    lane_writer(altered, **options)

    def test_three_separate_round_trips_on_rotated_and_signed_borders(self):
        for east in (True, False):
            for side in (-1, 1):
                for negative in (True, False):
                    writer, reader = [lanes(reading, east, side, negative) for reading in (False, True)]
                    with (self.subTest(east=east, side=side, negative=negative), captures(writer, reader) as root,
                          patch('prison_gallery.dedicated_pair', return_value=reference(writer))):
                        result = validate(writer, reader, status=TEXT, captures=root, lanes=({}, {}))
                        self.assertEqual(3, len(result['reader']['lanes']['legs']))
                        self.assertEqual(result['writer']['lanes'], result['reader']['lanes'])

    def test_center_walk_cannot_replace_sides_or_other_dedicated_geometry(self):
        writer, reader = lanes(), lanes(True)
        with self.assertRaisesRegex(ValueError, 'supply --lanes'):
            validate(writer, reader, status=TEXT)
        with self.assertRaisesRegex(ValueError, 'supply --lanes'):
            validate(feedback(), feedback(True), status=TEXT, lanes=({}, {}))
        base = reference(writer)
        for change in (lambda r: r['gallerySides'].pop('junction-negative'),
                       lambda r: r['gallerySides'].update({'junction-positive': r['galleryWalk']}),
                       lambda r: r['gallerySides']['junction-positive'].update(actor='0'*36),
                       lambda r: r['views'][2].update(yaw=90),
                       lambda r: r['views'][2].update(clientTick=112),
                       lambda r: r['views'][3].update(irisEnabled=True),
                       lambda r: r['views'][4].update(frameSha256='b'*64),
                       lambda r: r['views'][-1]['status'].update(discovered=True),
                       lambda r: r.update(courtRadius=17),
                       lambda r: r.update(profile='d'*64),
                       lambda r: r.update(opticalControlsPassed=True)):
            changed = copy.deepcopy(writer)
            change(changed)
            with self.subTest(change=change), captures(changed) as root, self.assertRaises(ValueError):
                lane_walks(changed, inspect(changed, False), base, root)
        with captures(writer) as root, self.assertRaisesRegex(ValueError, 'different dedicated gallery'):
            lane_walks(writer, inspect(writer, False), reference(lanes(side=1)), root)

    def test_rejects_broken_return_wrong_support_and_drift_on_either_side(self):
        def lose_deck(rows):
            for row in rows:
                if row['leg'] == 'DESCEND' and int(row['server'][2]) == 104:
                    row['server'][3] = False

        for name in ('junction-negative', 'junction-positive'):
            for change in (lose_deck, lambda rows: rows[10].update(pitch=0),
                           lambda rows: rows[20]['server'].__setitem__(0, .5),
                           lambda rows: rows[10].update(forward=False),
                           lambda rows: rows.pop(100),
                           lambda rows: rows.pop(),
                           lambda rows: rows[0]['server'].__setitem__(4, 1)):
                report = lanes()
                change(report['gallerySides'][name]['samples'])
                with self.subTest(name=name, change=change), captures(report) as root, self.assertRaises(ValueError):
                    lane_walks(report, inspect(report, False), reference(report), root)

    def test_requires_a_clean_saved_dedicated_pair(self):
        w = dict(passed=True, actualServerStopped=True, constructionVersion=7, writerPid=10, nativeNoiseChunks=300,
                 profile='a'*64, pairedSurvey={}, exitX=-140, exitZ=-171, returnSurvey={'entryY': 73})
        r = dict(w, writerPid=11, nativeNoiseChunks=0)
        with patch('prison_gallery.observations', return_value='d'*64):
            self.assertEqual((-140, 73, -171), dedicated_pair(w, r)['node'])
            for bad in (dict(r, constructionVersion=8), dict(r, writerPid=10), dict(r, nativeNoiseChunks=1),
                        dict(r, actualServerStopped=False), dict(r, passed=False)):
                with self.assertRaises(ValueError):
                    dedicated_pair(w, bad)
        with patch('prison_gallery.observations', side_effect=['a'*64, 'b'*64]), self.assertRaises(ValueError):
            dedicated_pair(w, r)


class StatusTest(unittest.TestCase):
    def test_rotated_corridors_and_all_return_levels_with_both_histories(self):
        for turns in range(4):
            for height in (49, 73, 97):
                for visited in (False, True):
                    a, b = (feedback(mode, visited, turns, height) for mode in (False, True))
                    self.assertIs(validate(a, b, status=TEXT)['status']['visited'], visited)

    def test_both_views_and_explicit_verification_required(self):
        with self.assertRaisesRegex(ValueError, 'pass --status'):
            validate(feedback(), feedback(True))
        report = feedback()
        report['views'].pop()
        with self.assertRaisesRegex(ValueError, 'view order'):
            validate(report, feedback(True), status=TEXT)

    def test_rejects_stale_and_untranslated_messages_and_wrong_owner(self):
        for key, value in [('added', 1299), ('captured', 1302), ('captured', 1401),
                           ('key', 'skyweave_prison.status.eligible'), ('visited', False),
                           ('text', 'skyweave_prison.status.visited'), ('language', 'de_de'),
                           ('actor', 'c509e144-36cf-4888-9df5-414f2cd09329'), ('unchanged', False),
                           ('feet', '-140, 73, -171'), ('frameSha256', '')]:
            with self.subTest(key=key, value=value), self.assertRaises(ValueError):
                report = feedback()
                report['views'][-2]['status'][key] = value
                validate(report, feedback(True), status=TEXT)

    def test_entry_needs_one_continuous_ticket_and_a_timely_arrival(self):
        for index, key, value in [(0, 'ticksLeft', 99), (1, 'target', '-140, 73, -171'),
                                  (1, 'ticksLeft', 100), (2, 'pending', False),
                                  (-1, 'dimension', 'minecraft:overworld'), (-1, 'feet', '-140, 49, -180')]:
            with self.subTest(index=index, key=key), self.assertRaisesRegex(ValueError, 'entry'):
                reader = feedback(True)
                reader['entryTrace'][index][key] = value
                validate(feedback(), reader, status=TEXT)
        reader = feedback(True)
        rows = reader['entryTrace']
        rows[:-1] = [dict(rows[0], ticksLeft=100-tick) for tick in range(100)]
        validate(feedback(), reader, status=TEXT)
        rows.insert(-1, dict(rows[0], ticksLeft=0))
        with self.assertRaisesRegex(ValueError, 'late'):
            validate(feedback(), reader, status=TEXT)

    def test_wrong_saved_position_or_approach(self):
        reader = feedback(True)
        reader['beforeEntry'] = '-138, 73, -171'
        with self.assertRaisesRegex(ValueError, 'entry'):
            validate(feedback(), reader, status=TEXT)
        for field, value in [('yaw', -90), ('x', -137), ('nativeRenderQueueIdleFrames', 11)]:
            reader = feedback(True)
            reader['views'][-2][field] = value
            with self.assertRaisesRegex(ValueError, 'standing view'):
                validate(feedback(), reader, status=TEXT)

    def test_reopen_cannot_change_history_or_world(self):
        with self.assertRaisesRegex(ValueError, 'different exit'):
            validate(feedback(), feedback(True, False), status=TEXT)
        reader = feedback(True)
        for view in reader['views'][-2:]:
            view['status']['world'] = 'f509e144-36cf-4888-9df5-414f2cd09329'
        with self.assertRaisesRegex(ValueError, 'different exit'):
            validate(feedback(), reader, status=TEXT)

    def test_reply_overlap_and_unfinished_capture(self):
        writer = feedback()
        writer['views'][-1]['status'].update(sent=1499, added=1500, captured=1504)
        with self.assertRaisesRegex(ValueError, 'overlapping'):
            validate(writer, feedback(True), status=TEXT)
        reader = feedback(True)
        reader['pendingStatus'] = {}
        with self.assertRaisesRegex(ValueError, 'entry'):
            validate(feedback(), reader, status=TEXT)


class GalleryTest(unittest.TestCase):
    def test_both_orientations_signs_and_negative_borders(self):
        for east in (True, False):
            for side in (-1, 1):
                for negative in (True, False):
                    with self.subTest(east=east, side=side, negative=negative):
                        result = validate(*(tour(r, east, side, negative) for r in (False, True)))
                        self.assertEqual(result['writer']['samples'], 185)

    def test_cold_gallery_requires_same_construction(self):
        writer, reader = tour(), tour(True)
        writer['constructionVersion'] = 8
        with self.assertRaisesRegex(ValueError, 'different gallery construction'):
            validate(writer, reader)
        reader['constructionVersion'] = 8
        validate(writer, reader)

    def test_endpoint_or_image_mismatch(self):
        for key, value in [('pairedRegions', 3), ('pairedAlongX', False), ('pairedLowerSide', 1),
                           ('pairedGround', '0, 49, 99'), ('passed', False)]:
            with self.subTest(key=key), self.assertRaises(ValueError):
                validate(tour(), tour(True) | {key: value})
        reader = tour(True)
        reader['views'][2]['feetY'] = 49
        with self.assertRaisesRegex(ValueError, 'wrong view'):
            validate(tour(), reader)

    def test_wrong_stair_even_when_both_sides_agree(self):
        reader = tour(True)
        reader['galleryWalk'].update(clientStairFacing='north', serverStairFacing='north')
        with self.assertRaisesRegex(ValueError, 'wrong stair'):
            validate(tour(), reader)

    def test_cold_reader_identity(self):
        for key, value in [('profile', 'b'*64), ('pid', 300), ('reader', False)]:
            with self.subTest(key=key), self.assertRaises(ValueError):
                validate(tour(), tour(True) | {key: value})
        with self.assertRaisesRegex(ValueError, 'different gallery'):
            validate(tour(), tour(True, side=1))

    def test_input_gap_and_short_settle(self):
        for mutate in [lambda rows: rows.pop(25), lambda rows: rows.pop(),
                       lambda rows: rows[128].update(backward=False),
                       lambda rows: rows[94].update(leg='START')]:
            reader = tour(True)
            mutate(reader['galleryWalk']['samples'])
            with self.assertRaises(ValueError):
                validate(tour(), reader)

    def test_input_must_continue_until_the_landing(self):
        for powered, rest in [('ASCEND', 'HIGH'), ('DESCEND', 'LOW')]:
            reader = tour(True)
            motion = [r for r in reader['galleryWalk']['samples'] if r['leg'] == powered]
            for row in motion[1:]:
                row.update(leg=rest, forward=False, backward=False)
            with self.assertRaisesRegex(ValueError, 'release position'):
                validate(tour(), reader)

    def test_jump_discontinuity_and_false_ground(self):
        for side in ['server', 'client']:
            for index, coordinate, value in [(18, 1, 60), (18, 0, .95), (85, 4, 1), (20, 1, float('nan'))]:
                writer = tour()
                writer['galleryWalk']['samples'][index][side][coordinate] = value
                with self.assertRaises(ValueError):
                    validate(writer, tour(True))
            for distance in (11, 17):
                writer = tour()
                for row in writer['galleryWalk']['samples']:
                    if row['leg'] == 'DESCEND' and int(row[side][2]) == 87 + distance:
                        row[side][3] = False
                with self.assertRaisesRegex(ValueError, 'incomplete stair'):
                    validate(writer, tour(True))

    def test_rejects_incomplete_return_even_with_pass_flags(self):
        writer = tour()
        writer['galleryWalk']['samples'] = writer['galleryWalk']['samples'][:94]
        with self.assertRaisesRegex(ValueError, 'input sequence'):
            validate(writer, tour(True))


if __name__ == '__main__':
    unittest.main()
