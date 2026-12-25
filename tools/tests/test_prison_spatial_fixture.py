"""Synthetic file/custody controls; these are not native game qualification."""
import copy
import contextlib
import io
import json
import tempfile
import unittest
import gzip
import struct
import zipfile
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import prison_courts
import prison_doors
import prison_spatial_fixture as spatial


class PrisonSpatialFixtureTest(unittest.TestCase):
    def test_resource_offset_changes_only_its_staged_member_and_requires_exact_old_value(self):
        with tempfile.TemporaryDirectory() as tmp:
            run = Path(tmp);(run / 'mods').mkdir();path = run / 'mods/resource.jar'
            name = 'data/skyweave_prison/dimension/labyrinth.json'
            value = {'type': 'skyweave_prison:labyrinth', 'generator': {
                'type': 'skyweave_prison:spatial_labyrinth', 'layout_revision': 1,
                'profile': {'vertical_offset': 32, 'identity': 'skyweave_prison:spatial_review'}}}
            with zipfile.ZipFile(path, 'w') as archive:
                archive.writestr(name, json.dumps(value));archive.writestr('unchanged', b'owner content')
            before = path.read_bytes()
            with self.assertRaises(ValueError):spatial.change_resource_offset(run, 31, 32)
            self.assertEqual(before, path.read_bytes())
            result = spatial.change_resource_offset(run, 32, 33)
            with zipfile.ZipFile(path) as archive:
                expected = copy.deepcopy(value);expected['generator']['profile']['vertical_offset'] = 33
                self.assertEqual(json.loads(archive.read(name)), expected)
                self.assertEqual(archive.read('unchanged'), b'owner content')
            self.assertNotEqual(result['beforeSha256'], result['afterSha256'])

    def test_changed_offset_edits_one_native_int_and_preserves_unrelated_metadata(self):
        def text(value):
            raw = value.encode();return struct.pack('>H', len(raw)) + raw
        def compound(name, child):
            return b'\x0a' + text(name) + child + b'\0'
        raw = b'\x03' + text('vertical_offset') + struct.pack('>i', 32)
        for name in ['profile', 'generator', 'skyweave_prison:labyrinth', 'dimensions', 'WorldGenSettings', 'Data']:
            raw = compound(name, raw)
        raw = compound('', raw + b'\x08' + text('untouched') + text('owner metadata'))
        with tempfile.TemporaryDirectory() as tmp:
            run = Path(tmp);path = run / 'probe-world/level.dat';path.parent.mkdir()
            path.write_bytes(gzip.compress(raw))
            result = spatial.change_saved_offset(run)
            after = gzip.decompress(path.read_bytes())
            self.assertEqual((result['old'], result['new'], result['nativeIntWidthBytes']), (32, 33, 4))
            self.assertEqual(len(raw), len(after))
            self.assertEqual(sum(a != b for a, b in zip(raw, after)), 1)
            self.assertIn(b'owner metadata', after)

    def test_native_refusal_requires_changed_load_observation_and_unchanged_occupied_files(self):
        from prison_fixture import protected_files
        with tempfile.TemporaryDirectory() as tmp:
            run, output, cohort, proof = self.prepare(Path(tmp))
            extra = run / 'probe-world/dimensions/skyweave_prison/labyrinth/region/r.0.0.mca'
            extra.write_bytes(b'other occupied region')
            source = spatial.capture(run, output, cohort, proof, 42, 0)
            protected = protected_files(run)
            path = output / 'prison-spatial-load.json'
            load = {'pid': 99, 'verticalOffset': 33, 'provider': 'skyweave_prison:spatial_labyrinth'}
            path.write_text(json.dumps(load))
            log = 'Prison profile differs from its saved marker; no terrain was converted'
            self.assertTrue(spatial.finish_refusal(run, output, 99, source, protected, {'new': 33}, log)['passed'])
            for key, value in [('pid', 42), ('verticalOffset', 32), ('provider', 'another:generator')]:
                path.write_text(json.dumps(dict(load, **{key: value})))
                self.assertFalse(spatial.finish_refusal(run, output, 99, source, protected, {'new': 33}, log)['passed'])
            path.write_text(json.dumps(load))
            extra.write_bytes(b'changed occupied terrain')
            self.assertFalse(spatial.finish_refusal(run, output, 99, source, protected, {'new': 33}, log)['passed'])

    def prepare(self, base):
        run, output = base / 'run', base / 'output'
        run.mkdir()
        output.mkdir()
        cohort = {'runtime': 'a'*64, 'dependencies': {'fixture.jar': 'b'*64}}
        for relative in spatial.REQUIRED | {'world/dimensions/skyweave_prison/labyrinth/region/r.-1.0.mca'}:
            target = run / ('prison-spatial-expected.nbt' if relative == 'expected.nbt'
                            else 'probe-world/' + relative.removeprefix('world/'))
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(b'synthetic custody content')
        (run / 'probe-world/session.lock').write_bytes(b'not copied')
        (run / 'owned-startup-fixture.json').write_text(json.dumps({'owner': 'startup_probe.py',
            'artifactSha256': cohort['runtime'], 'output': str(output)}))
        proof = {'passed': True, 'actualServerStopped': True, 'writerPid': 42, 'mode': 'write'}
        return run, output, cohort, proof

    # Synthetic reports follow PrisonSpatialProbe's output format. Build
    # the routes and their chunk witnesses independently of the validator.
    def court_report(self, output, reading=False, size=65, housing=False):
        pid = 99 if reading else 42
        checks = ['actual-new-spatial-generator', 'actual-codec-provider', 'native-registry-codec-roundtrip',
                  'projected-main-socket', 'requested-construction-version', 'bounded-court-chunks',
                  'all-five-high-galleries', 'native-mess-bench', 'court-collision-enabled',
                  'exact-native-version-skyweave_compat', 'exact-native-version-skyweave_prison',
                  'gallery-material-create:industrial_iron_block', 'gallery-material-create:cut_andesite_bricks',
                  'gallery-material-createdeco:industrial_iron_catwalk',
                  'native-action-test', 'native-panel-claim-test', 'native-entity-test']
        for name in ('food', 'staff', 'service', 'laundry', 'medical'):
            checks.extend(['native-loot-roll-' + name, 'packaged-loot-table-' + name])
        for x in range(22, 30):
            checks.extend(f'serving-window-{x}-{z}' for z in range(2, 5))
        for side in (-1, 1):
            checks.extend(f'native-court-rise-12-{side}-{sign}' for sign in (1, -1))
        walks = {}
        for family, length, width in [('mess', 24, 20), ('archive', 16, 10), ('forge', 20, 16),
                                      ('chapel', 20, 12), ('library', 20, 16)]:
            # Reflected, across both signed seams. The chapel turns twice more.
            y = 85 if family == 'mess' else 115
            walks[family] = [f'9, {y}, -8', f'{9-length}, {y+6}, -8',
                             f'{9-length}, {y+12}, {width-8}', f'7, {y+12}, {width-8}']
        walks['chapel'] += ['7, 133, -8', '-11, 133, -8']
        for name in ('gallery--1-36', 'gallery-1-36', 'gallery--1-66', 'checkpoint', 'cross-wing',
                     'mess-counter', 'kitchen-counter', 'regional-transfer', *('high-' + f for f in walks)):
            checks += ['clear-origin-' + name, 'native-connected-walk-' + name + '-1',
                       'native-connected-walk-' + name + '--1']
        proof = dict(passed=True, actualServerStopped=True, writerPid=pid, seed=42, profile='c'*64,
                     layoutRevision=3, constructionVersion=4, exitX=-1, exitZ=4, highWalks=walks,
                     connectedRoutes=13, regionalTransfer='-512, 55, -399', checks=checks,
                     chunkCount=size, cellsCompared=size*65536, nativeNoiseChunks=0 if reading else size+10,
                     mode='read' if reading else 'write')
        if reading:
            proof['sourceWriterPid'] = 42
            checks += ['fresh-native-jvm', 'saved-native-seed-and-profile', 'saved-node-and-world-authority',
                       'complete-saved-chunk-list', 'complete-cold-body-and-movement-case-without-noise-generation']
        else:
            checks += ['configured-native-seed', 'original-native-noise-callbacks-observed']
        for i in range(size):
            chunk = f'[{i%5-2}, {i//5-1}]' if housing else f'[{i%2-1}, {i//2-1}]'
            if reading:
                checks += ['actual-cold-body-' + chunk, 'saved-position-' + chunk]
            else:
                checks.append('original-noise-stage-' + chunk)
                checks.extend(f'native-height-query-{chunk}-{n}' for n in (0, 8, 15))
        (output / 'prison-spatial-load.json').write_text(json.dumps(
            dict(pid=pid, provider='skyweave_prison:spatial_labyrinth', verticalOffset=32)))
        (output / 'prison-spatial-proof.json').write_text(json.dumps(proof))
        return proof

    def court_fixture(self, root):
        run, output, cohort, _ = self.prepare(root)
        cohort['courts'] = {'seed': 42, 'configSha256': 'd'*64}
        (run / 'probe-world' / prison_courts.MARKER).write_text('c'*64 + '\n')
        return run, output, cohort

    def test_court_reader_checks_clipped_walks_and_retains_the_original_writer(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            run, output, cohort = self.court_fixture(root)
            self.court_report(output)
            result = spatial.finish(run, output, cohort, 42, 0)
            self.assertTrue(result['passed'], result.get('snapshotError'))
            source = spatial.snapshot(output / 'spatial-snapshot')
            self.assertEqual(2, source[1]['schema'])
            fresh = root / 'fresh'
            fresh.mkdir()
            for field, value in [('seed', -42), ('configSha256', 'e'*64)]:
                other = copy.deepcopy(cohort)
                other['courts'][field] = value
                with self.assertRaises(ValueError):
                    spatial.stage(*source, fresh, other)
                self.assertFalse(list(fresh.iterdir()))
            spatial.stage(*source, fresh, cohort)
            read = root / 'read'
            read.mkdir()
            proof = self.court_report(read, True)
            self.assertTrue(spatial.finish(fresh, read, cohort, 99, 0, source)['sourceUnchanged'])
            for field, value in [('exitX', 0), ('regionalTransfer', '1, 55, 0'), ('seed', -42),
                                 ('nativeNoiseChunks', 1), ('profile', 'b'*64), ('sourceWriterPid', 21)]:
                (read / 'prison-spatial-proof.json').write_text(json.dumps(dict(proof, **{field: value})))
                with self.subTest(field=field):
                    self.assertFalse(spatial.finish(fresh, read, cohort, 99, 0, source)['passed'])
            # A valid additional chunk and a valid shifted gallery still differ from the writer.
            self.court_report(read, True, 66)
            self.assertIn('changed', spatial.finish(fresh, read, cohort, 99, 0, source)['snapshotError'])
            proof['highWalks']['mess'] = ['8, 85, -8', '-16, 91, -8', '-16, 97, 12', '6, 97, 12']
            (read / 'prison-spatial-proof.json').write_text(json.dumps(proof))
            self.assertIn('changed', spatial.finish(fresh, read, cohort, 99, 0, source)['snapshotError'])
            self.court_report(read, True)
            (fresh / 'prison-spatial-expected.nbt').write_bytes(b'different')
            self.assertIn('body records changed', spatial.finish(fresh, read, cohort, 99, 0, source)['snapshotError'])
            self.assertEqual(source, spatial.snapshot(source[0]))

    def test_housing_paths_accept_both_wings_and_all_rotations_across_seams(self):
        for floor, side in ((55, 1), (115, -1)):
            for turns in range(4):
                def waypoint(u, rise, v):
                    x, z = side*u, v
                    for _ in range(turns):
                        x, z = -z, x
                    return f'{x-1}, {floor+rise}, {z-1}'

                paths = {name: [waypoint(*row) for row in rows] for name, rows in prison_courts.HOUSING.items()}
                checkpoints = prison_courts.housing_paths(paths)
                self.assertIn((-1, -1), checkpoints)
                for path in paths.values():
                    for pos in path:
                        x, _, z = prison_courts.point(pos)
                        self.assertIn((x//16, z//16), checkpoints)
                for name in ('ground', 'middle', 'upper'):
                    wrong = copy.deepcopy(paths)
                    wrong[name] = [waypoint(u, rise, -v) for u, rise, v in prison_courts.HOUSING[name]]
                    with self.assertRaises(ValueError):
                        prison_courts.housing_paths(wrong)

    def housing_report(self, output, reading=False):
        proof = self.court_report(output, reading, housing=True)
        proof['housingSurvey'] = dict(cells=34, anchors=5, ring=1,
                                      gallery=dict(exit='36, 49, -12', radius=16, turns=1),
                                      radial=dict(exit='36, 49, 163', radius=16, turns=1))
        proof.update(constructionVersion=5, connectedRoutes=22, housingWalks={
            'gallery-approach': ['32, 49, -12', '12, 49, -12', '12, 49, 0', '4, 55, 0',
                                 '4, 55, 8', '4, 55, 14', '0, 55, 14', '0, 55, 16'],
            'gallery-return': ['0, 55, 14', '0, 55, 30', '2, 55, 30', '2, 55, 53',
                               '-24, 55, 53', '-24, 55, 14', '0, 55, 14'],
            'radial-approach': ['32, 49, 163', '12, 49, 163', '12, 49, 151', '4, 55, 151',
                                '4, 55, 143', '46, 85, 143', '46, 85, 137', '4, 85, 137', '4, 85, 143',
                                '46, 115, 143', '46, 115, 137', '0, 115, 137', '0, 115, 135'],
            'radial-return': ['0, 115, 137', '0, 115, 121', '4, 115, 121', '4, 115, 98',
                              '-24, 115, 98', '-24, 115, 137', '0, 115, 137'],
            'gallery': ['0, 55, 16', '0, 55, 18', '-6, 55, 18', '-6, 61, 51', '6, 67, 51',
                        '6, 67, 39', '-6, 67, 39', '-6, 67, 28', '6, 61, 28', '6, 55, 18', '0, 55, 18'],
            'ground': ['0, 55, 18', '0, 55, 34', '-14, 55, 34'],
            'middle': ['-6, 61, 39', '6, 61, 39', '6, 61, 40', '14, 61, 40'],
            'upper': ['-6, 67, 39', '-6, 67, 34', '-14, 67, 34'],
            'radial': ['0, 115, 135', '0, 115, 133', '-6, 115, 133', '-6, 121, 115',
                       '6, 121, 115', '6, 115, 133', '0, 115, 133'],
        })
        checks = proof['checks']
        checks += ['both-housing-walks', 'housing-masonry-gallery', 'housing-masonry-radial',
                   'housing-owner-gallery', 'housing-owner-radial', 'bounded-housing-survey',
                   'housing-exit-gallery', 'housing-exit-radial',
                   'housing-directions-read-only', 'housing-directions-gallery', 'housing-directions-radial',
                   'housing-directions-denied-gallery', 'housing-directions-denied-radial']
        if reading:
            checks += ['saved-housingSurvey', 'saved-housingWalks']
        for name in proof['housingWalks']:
            checks.append('clear-origin-housing-' + name)
            checks.extend(f'native-connected-walk-housing-{name}-{sign}' for sign in (-1, 1))
        (output / 'prison-spatial-proof.json').write_text(json.dumps(proof))
        return proof

    def test_stacked_housing_writer_and_reader_need_same_rooms_routes_and_version(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            run, output, cohort = self.court_fixture(root)
            self.housing_report(output)
            self.assertFalse(spatial.finish(run, output, cohort, 42, 0)['passed'])
            cohort['courts']['constructionVersion'] = 5
            result = spatial.finish(run, output, cohort, 42, 0)
            self.assertTrue(result['passed'], result.get('snapshotError'))
            source = spatial.snapshot(output / 'spatial-snapshot')
            fresh, read = root / 'staged', root / 'read'
            fresh.mkdir()
            read.mkdir()
            spatial.stage(*source, fresh, cohort)
            proof = self.housing_report(read, True)
            self.assertTrue(spatial.finish(fresh, read, cohort, 99, 0, source)['passed'])

            # Rotate complete approaches and returns across the signed seams,
            # independently of the consumer's reconstruction from each exit.
            rotated = copy.deepcopy(proof)
            crossed = prison_courts.housing_survey(proof)

            def rotate(pos):
                x, y, z = prison_courts.point(pos)
                return f'{-z-1}, {y}, {x}'

            for _ in range(4):
                rotated['exitX'], rotated['exitZ'] = -rotated['exitZ']-1, rotated['exitX']
                for family in ('gallery', 'radial'):
                    owner = rotated['housingSurvey'][family]
                    owner['exit'] = rotate(owner['exit'])
                    owner['turns'] = (owner['turns']+1) % 4
                for name, path in rotated['housingWalks'].items():
                    rotated['housingWalks'][name] = list(map(rotate, path))
                crossed = {(-z-1, x) for x, z in crossed}
                self.assertEqual(crossed, prison_courts.housing_survey(rotated))
            self.assertEqual(proof, rotated)

            def refused(bad):
                (read / 'prison-spatial-proof.json').write_text(json.dumps(bad))
                self.assertFalse(spatial.finish(fresh, read, cohort, 99, 0, source)['passed'])

            refused(dict(proof, failedWalk={'route': 'housing-radial-return'}))
            for missing in ('housing-exit-gallery', 'housing-exit-radial',
                            'housing-masonry-gallery', 'both-housing-walks', 'native-connected-walk-housing-radial--1',
                            'housing-owner-radial', 'bounded-housing-survey', 'saved-housingWalks', 'saved-housingSurvey',
                            'housing-directions-read-only', 'housing-directions-denied-gallery', 'housing-directions-radial',
                            'native-connected-walk-housing-gallery-approach-1', 'clear-origin-housing-radial-return'):
                bad = copy.deepcopy(proof)
                bad['checks'].remove(missing)
                refused(bad)
            for name in proof['housingWalks']:
                bad = copy.deepcopy(proof)
                x, y, z = prison_courts.point(bad['housingWalks'][name][-1])
                bad['housingWalks'][name][-1] = f'{x+1}, {y}, {z}'
                with self.assertRaises(ValueError):
                    prison_courts.housing_survey(bad)
                refused(bad)
            bad = copy.deepcopy(proof)
            # A locally valid translation still selects a different room.
            positions = map(prison_courts.point, bad['housingWalks']['radial'])
            bad['housingWalks']['radial'] = [f'{x}, {y}, {z+1}' for x, y, z in positions]
            prison_courts.housing_paths({k: bad['housingWalks'][k] for k in prison_courts.HOUSING})
            refused(bad)
            for field, value in (('ring', 0), ('cells', 1025), ('anchors', 35), ('ring', True)):
                bad = copy.deepcopy(proof)
                bad['housingSurvey'][field] = value
                with self.assertRaises(ValueError):
                    prison_courts.housing_survey(bad)
                refused(bad)
            for field, value in (('exit', '36, 49, 162'), ('radius', 24), ('turns', 3)):
                bad = copy.deepcopy(proof)
                bad['housingSurvey']['radial'][field] = value
                with self.assertRaises(ValueError):
                    prison_courts.housing_survey(bad)
                refused(bad)
            # Different but plausible search counts still change the cold identity.
            bad = copy.deepcopy(proof)
            bad['housingSurvey']['cells'] += 1
            prison_courts.housing_survey(bad)
            refused(bad)
            bad = copy.deepcopy(proof)
            bad['checks'] = [c.replace('[-1, 3]', '[-2, 3]') for c in bad['checks']]
            refused(bad)
            refused(dict(proof, constructionVersion=4))
            self.assertEqual(source, spatial.snapshot(source[0]))

    def tower_report(self, output, reading=False):
        data = self.housing_report(output, reading)
        data.update(constructionVersion=6, connectedRoutes=26, exitX=0, exitZ=22)
        data['housingSurvey']['gallery']['exit'] = '36, 73, -12'
        data['returnSurvey'] = {
            'regions': 3, 'entryY': 97,
            '49': dict(exit='3, 49, 150', turns=0, radius=16, **{'return-49': ['3, 49, 154', '3, 49, 151']}),
            '73': {'exit': '-1, 73, 95', 'turns': 1, 'radius': 24, 'return-73': [
                '-5, 49, 95', '-1, 49, 95', '-1, 49, 99', '15, 61, 99', '15, 61, 91', '-1, 73, 91', '-1, 73, 94']},
            '97': {'exit': '0, 97, 22', 'turns': 0, 'radius': 16, 'return-97': [
                '0, 49, 26', '0, 49, 22', '4, 49, 22', '4, 61, 6', '-4, 61, 6', '-4, 73, 22',
                '4, 73, 22', '4, 85, 6', '-4, 85, 6', '-4, 97, 22', '-1, 97, 22'],
                'tower-crossing': ['-26, 85, 12', '-10, 85, 12', '-10, 85, 34',
                                   '10, 85, 34', '10, 85, 12', '26, 85, 12']}}
        checks = data['checks']
        checks.extend(['elevated-entry-position', 'bounded-return-survey', 'all-return-levels',
                       'return-survey-no-discovery'])
        for level in (49, 73, 97):
            for y in (49, 73, 97):
                checks.extend([f'return-owner-{level}-{y}', f'return-door-{level}-{y}'])
        for route in ('return-49', 'return-73', 'return-97', 'tower-crossing'):
            checks.extend([f'clear-origin-{route}', f'native-connected-walk-{route}-1',
                           f'native-connected-walk-{route}--1'])
        if reading:
            checks.append('saved-returnSurvey')
        (output / 'prison-spatial-proof.json').write_text(json.dumps(data))
        return data

    def test_staggered_nodes_require_actual_rises_door_ownership_and_cold_return_routes(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            run, output, cohort = self.court_fixture(root)
            self.tower_report(output)
            cohort['courts']['constructionVersion'] = 6
            result = spatial.finish(run, output, cohort, 42, 0)
            self.assertTrue(result['passed'], result.get('snapshotError'))
            source = spatial.snapshot(output / 'spatial-snapshot')
            fresh, read = root / 'staged', root / 'read'
            fresh.mkdir()
            read.mkdir()
            spatial.stage(*source, fresh, cohort)
            proof = self.tower_report(read, True)
            self.assertTrue(spatial.finish(fresh, read, cohort, 99, 0, source)['passed'])

            def refuse(bad):
                (read / 'prison-spatial-proof.json').write_text(json.dumps(bad))
                self.assertFalse(spatial.finish(fresh, read, cohort, 99, 0, source)['passed'])

            for missing in ('saved-returnSurvey', 'return-survey-no-discovery', 'return-owner-49-73',
                            'return-door-97-97', 'native-connected-walk-tower-crossing--1',
                            'native-connected-walk-return-73-1', 'bounded-return-survey'):
                refuse(dict(proof, checks=[c for c in proof['checks'] if c != missing]))
            for field, value in [('regions', 4), ('entryY', 49)]:
                refuse(dict(proof, returnSurvey=dict(proof['returnSurvey'], **{field: value})))
            for key, route in [('49', 'return-49'), ('73', 'return-73'), ('97', 'return-97'), ('97', 'tower-crossing')]:
                bad = copy.deepcopy(proof)
                bad['returnSurvey'][key][route][-1] = '0, 49, 0'
                with self.assertRaises(ValueError):
                    prison_courts.return_survey(bad)
                refuse(bad)
            bad = copy.deepcopy(proof)
            bad['returnSurvey']['73']['radius'] = 16
            prison_courts.return_survey(bad)
            refuse(bad)
            self.assertEqual(source, spatial.snapshot(source[0]))

    def paired_report(self, output, reading=False, side=1):
        data = self.tower_report(output, reading)
        data.update(constructionVersion=7, connectedRoutes=32)
        start, end = '-24, 49, 128', '24, 49, 128'
        a, b = 128 + 11*side, 128 - 11*side
        data['pairedSurvey'] = {
            'regions': 1, 'ground': '0, 49, 128', 'alongX': True, 'lowerSide': side,
            'paired-ground': [start, '0, 49, 128', end],
            'paired-low': [start, f'-24, 49, {a}', f'0, 55, {a}', f'24, 49, {a}', end],
            'paired-high': [start, f'-24, 49, {b}', f'0, 61, {b}', f'24, 49, {b}', end],
            'paired-link-negative': [f'-1, 55, {a}', '-1, 61, 128', f'-1, 61, {b}'],
            'paired-link-positive': [f'1, 55, {a}', '1, 61, 128', f'1, 61, {b}'],
            'paired-link': [f'0, 55, {a}', '0, 61, 128', f'0, 61, {b}']}
        checks = data['checks']
        checks.extend(['bounded-paired-survey', 'paired-well-glass-1', 'paired-well-glass-9',
                       'paired-native-deck',
                       'paired-owner--1', 'paired-owner-1', 'paired-directions--1', 'paired-directions-1'])
        checks.extend(f'paired-well-clear-{i}' for i in range(2, 9))
        for route in ('paired-ground', 'paired-low', 'paired-high', 'paired-link',
                      'paired-link-negative', 'paired-link-positive'):
            checks.extend([f'clear-origin-{route}', f'native-connected-walk-{route}-1',
                           f'native-connected-walk-{route}--1'])
        if reading:
            checks.append('saved-pairedSurvey')
        (output / 'prison-spatial-proof.json').write_text(json.dumps(data))
        return data

    def door_report(self, output, reading=False, upper="Chapel"):
        proof = self.paired_report(output, reading)
        walks = {'turns': 0, 'radius': 16}
        proof.update(connectedRoutes=49, doorWalks=walks)
        checks = proof['checks']
        checks.extend(('door-suggestions-no-generation', 'door-suggestions-permissions-and-reversals'))
        if reading:
            checks.extend(('saved-doorWalks', 'same-door-walk-mode'))
        # Ground hall at 0 49 26. One explicit signed set of coordinates
        # independent of the transform used to check the delivered guide.
        doors = [
            [('Showers', 17), ('Restroom', 30), ('Stacked gallery', 58),
             ('Checkpoint', 15), ('Guard room', 27), ('Dormitory', 58)],
            [('Maintenance', 23), ('Laundry', 43), ('Forge', 66),
             ('Janitorial supplies', 28), ('Mess hall', 48), ('Kitchen', 69)],
            [('Execution chamber', 22), ('Workshop', 47), (upper, 72),
             ('Administration', 25), ('Radial cells', 58)]]
        for level, floor in enumerate(('lower', 'middle', 'upper')):
            page = 'skyweave prison guide rooms 0 97 22 ' + floor
            for i, (name, z) in enumerate(doors[level], 1):
                sign = 1 if i <= 3 else -1
                y = [55, 85, 115][level]
                path = [(0, 49, 26), (0, 49, 46), (12, 49, 46), (12, 55, 54), (20, 55, 54)]
                if level == 0:
                    path.append((26, 55, 54))
                else:
                    path += [(20, 85, 12), (26, 85, 12)]
                    if level == 2:
                        path += [(26, 85, 54), (20, 85, 54), (20, 115, 12), (26, 115, 12)]
                path += [(26, y, z), (28, y, z)]
                path = [(sign * a, b, c) for a, b, c in path]
                key = f'door-{floor}-{i}'
                walks[key] = {
                    'door': f'{name}  {28 * sign} {y} {z}', 'command': page + ' ' + str(i),
                    'out': '\n'.join(['Ground hall to ' + name, *prison_doors.instructions(path),
                                      'Show return route', '/' + page]),
                    'back': '\n'.join([name + ' to ground hall', *prison_doors.instructions(path[::-1]),
                                       'Show outward route', '/' + page])}
                checks.extend(('clear-origin-' + key, 'native-connected-walk-' + key + '-1',
                               'native-connected-walk-' + key + '--1'))
        return proof

    def hall_report(self, output, reading=False):
        proof = self.door_report(output, reading)
        paths = {
            '3 49 150': [(5, 49, 150), (5, 49, 152), (3, 49, 152), (3, 49, 154)],
            '-1 73 95': [(-3, 73, 95), (-3, 73, 91), (15, 61, 91), (15, 61, 99),
                         (-1, 49, 99), (-3, 49, 99), (-3, 49, 95), (-5, 49, 95)],
            '0 97 22': [(2, 97, 22), (2, 97, 24), (-4, 97, 24), (-4, 85, 6), (4, 85, 6),
                        (4, 73, 22), (-4, 73, 22), (-4, 61, 6), (4, 61, 6), (4, 49, 22),
                        (4, 49, 24), (0, 49, 24), (0, 49, 26)]}
        # Independent stair and doorway coordinates for the three sample exits.
        pages = {
            'hall-49': ('south', '15 49 174', '-9 49 174',
                        ['31 55 145', '31 55 158', '31 55 186', '-25 55 143', '-25 55 155', '-25 55 186']),
            'hall-73': ('west', '-33 49 115', '-33 49 75',
                        ['-4 55 131', '-17 55 131', '-45 55 131', '-2 55 59', '-14 55 59', '-45 55 59']),
            'hall-97': ('south', '12 49 46', '-12 49 46',
                        ['28 55 17', '28 55 30', '28 55 58', '-28 55 15', '-28 55 27', '-28 55 58'])}
        proof['connectedRoutes'] += len(paths)
        proof['checks'].append('door-suggestions-hall-links')
        for socket, path in paths.items():
            key = 'hall-' + socket.split()[1]
            page = f'skyweave prison guide rooms {socket} lower'
            facing, left, right, positions = pages[key]
            names = ['Showers', 'Restroom', 'Stacked gallery', 'Checkpoint', 'Guard room', 'Dormitory']
            doors = [name+'  '+at for name, at in zip(names, positions, strict=True)]
            proof['doorWalks'][key] = {
                'command': page + ' hall',
                'page': '\n'.join([f'Lower rooms at Y55. Face {facing} at Y49.',
                                   'Entry to hall  Hall to entry  Middle  Upper',
                                   'Left stair at '+left+'  Climb to Y55', *doors[:3],
                                   'Right stair at '+right+'  Climb to Y55', *doors[3:]]),
                'out': '\n'.join(['Court entry to ground hall', *prison_doors.instructions(path),
                                  'Hall to entry', '/' + page]),
                'back': '\n'.join(['Ground hall to court entry', *prison_doors.instructions(path[::-1]),
                                   'Entry to hall', '/' + page])}
            proof['checks'].extend(('clear-origin-' + key, 'native-connected-walk-' + key + '-1',
                                    'native-connected-walk-' + key + '--1'))
        return proof

    def test_entry_walk_avoids_exit_and_joins_doors_on_both_sides_of_chunk_seams(self):
        for x in (-18, -17, -16, -3, -2, -1, 0, 13, 14, 15, 16):
            for height in (49, 73, 97):
                for turns in range(4):
                    path = prison_doors.hall_path(x, height, -1, turns)
                    first, last = path[0], path[-1]
                    self.assertEqual((x//16, 2, height, -1),
                                     (first[0]//16, abs(first[0]-x), first[1], first[2]))
                    self.assertEqual(last, prison_doors.route(x, -1, 24, turns, -1, 2, 0)[0])
                    for (a, y, b), (c, h, d) in zip(path, path[1:]):
                        self.assertNotEqual(a == c, b == d)
                        self.assertIn(y-h, (0, 12))
                        if y == height:
                            self.assertFalse(min(a, c) <= x <= max(a, c) and min(b, d) <= -1 <= max(b, d))

    def test_native_hints_required_on_every_room_and_flight_in_both_directions(self):
        with tempfile.TemporaryDirectory() as tmp:
            output = Path(tmp)
            pair = self.hall_report(output), self.hall_report(output, True)
            with self.assertRaisesRegex(ValueError, 'Missing walking hints'):
                prison_doors.compare(*pair, require_hints=True)
            for proof in pair:
                for row in proof['doorWalks'].values():
                    if not isinstance(row, dict):
                        continue
                    for direction in ('out', 'back'):
                        lines = row[direction].replace(' | ', '\n').splitlines()
                        legs = lines[2:-2]
                        start = lines[1].removeprefix('Start at ')
                        tips = []
                        for i, leg in enumerate(legs, 1):
                            end = leg.split('  ')[1]
                            next_turn = 'End of route.' if i == len(legs) else 'Then '+legs[i].split('  ')[0].lower()+'.'
                            tips.append(f'Move {i} of {len(legs)}\nStart at {start}\nStop at {end}\n{next_turn}')
                            start = end
                        row[direction+'Hints'] = tips
            self.assertTrue(prison_doors.compare(*pair, require_hints=True))
            for key in ('hall-97', 'door-upper-4', 'door-lower-1'):
                bad = copy.deepcopy(pair)
                for proof in bad:
                    proof['doorWalks'][key]['backHints'].reverse()
                with self.assertRaisesRegex(ValueError, 'Wrong walking hints'):
                    prison_doors.compare(*bad)
            with self.assertRaisesRegex(ValueError, 'Missing next move links'):
                prison_doors.compare(*pair, require_links=True)
            for proof in pair:
                for row in proof['doorWalks'].values():
                    if not isinstance(row, dict):
                        continue
                    for direction in ('out', 'back'):
                        lines = row[direction].splitlines()
                        lines[-2] += '  Next move'
                        row[direction] = '\n'.join(lines)
                        row[direction+'Next'] = row['command']+(' next' if direction == 'out' else ' back next')
            self.assertTrue(prison_doors.compare(*pair, require_links=True))
            for key in ('hall-73', 'door-upper-4', 'door-lower-1'):
                bad = copy.deepcopy(pair)
                for proof in bad:
                    row = proof['doorWalks'][key]
                    row['backNext'] = row['outNext']
                with self.assertRaisesRegex(ValueError, 'Wrong next move suggestion'):
                    prison_doors.compare(*bad)

    def test_saved_tanks_require_six_supported_stalls_and_matching_construction(self):
        with tempfile.TemporaryDirectory() as tmp:
            output = Path(tmp)
            writer, reader = self.hall_report(output), self.hall_report(output, True)
            for proof in (writer, reader):
                proof.update(constructionVersion=8, stallSurvey={}, construction7Profile='e'*64)
                checks = proof['checks']
                checks.extend(['six-return-stalls', 'distinct-wall-tank-profile'])
                if proof is reader:
                    checks.append('saved-stallSurvey')
                for x, z, wall in [(34, 155, 'north'), (38, 155, 'north'),
                                   (-14, 134, 'east'), (-14, 138, 'east'),
                                   (31, 27, 'north'), (35, 27, 'north')]:
                    pos = f'{x}, 55, {z}'
                    proof['stallSurvey'][pos] = dict(block='refurbished_furniture:white_toilet', facing=wall,
                                                     outline=[1.1875, .625, .625], support=True, approach=True)
                    checks.append('wall-tank-' + pos)
            self.assertTrue(prison_doors.compare(writer, reader, require_halls=True))
            for key, value in [('facing', 'south'), ('outline', [.625, .625, 1.1875]), ('support', False),
                               ('approach', 1), ('block', 'minecraft:air')]:
                bad = copy.deepcopy(reader)
                bad['stallSurvey']['34, 55, 155'][key] = value
                with self.assertRaisesRegex(ValueError, 'wall tank'):
                    prison_doors.compare(writer, bad)
            for prior in (reader['profile'], 'f'*64, 'bad'):
                with self.assertRaises(ValueError):
                    prison_doors.compare(writer, dict(reader, construction7Profile=prior))
            for check in ('saved-stallSurvey', 'six-return-stalls', 'wall-tank--14, 55, 138'):
                bad = copy.deepcopy(reader)
                bad['checks'].remove(check)
                with self.assertRaisesRegex(ValueError, 'Missing or duplicate'):
                    prison_doors.compare(writer, bad)
            with self.assertRaises(ValueError):
                prison_doors.compare(writer, self.hall_report(output, True))
            with self.assertRaises(ValueError):
                prison_doors.compare(dict(writer, constructionVersion=7), dict(reader, constructionVersion=7))

    def test_exact_entry_guides_require_all_heights_and_reverse_walks(self):
        with tempfile.TemporaryDirectory() as tmp:
            output = Path(tmp)
            writer, reader = self.hall_report(output), self.hall_report(output, True)
            self.assertTrue(prison_doors.compare(writer, reader, require_halls=True))
            with self.assertRaisesRegex(ValueError, 'Missing court entry'):
                prison_doors.compare(self.door_report(output), self.door_report(output, True), require_halls=True)
            for check in ('door-suggestions-hall-links', 'clear-origin-hall-49',
                          'native-connected-walk-hall-73-1', 'native-connected-walk-hall-97--1'):
                bad = copy.deepcopy(reader)
                bad['checks'].remove(check)
                with self.subTest(missing=check), self.assertRaises(ValueError):
                    prison_doors.compare(writer, bad)
            for height, old, wrong in [(49, '31 55 145', '32 55 145'), (73, 'west', 'east'),
                                        (97, 'Stacked gallery', 'Split-level cells')]:
                pair = copy.deepcopy(writer), copy.deepcopy(reader)
                for report in pair:
                    row = report['doorWalks'][f'hall-{height}']
                    row['page'] = row['page'].replace(old, wrong)
                with self.subTest(height=height), self.assertRaises(ValueError):
                    prison_doors.compare(*pair, require_halls=True)
            for height, field, original, wrong in [(49, 'command', 'lower', 'upper'),
                                                    (73, 'out', '-3 73 95', '1 73 95'),
                                                    (97, 'back', 'Climb', 'Descend')]:
                bad = copy.deepcopy(reader)
                row = bad['doorWalks'][f'hall-{height}']
                row[field] = row[field].replace(original, wrong)
                with self.subTest(height=height), self.assertRaisesRegex(ValueError, 'Wrong entry'):
                    prison_doors.compare(writer, bad)
            del reader['doorWalks']['hall-49']
            with self.assertRaises(ValueError):
                prison_doors.compare(writer, reader)

    def test_all_door_guides_need_both_walks_and_a_cold_match(self):
        with tempfile.TemporaryDirectory() as tmp:
            output = Path(tmp)
            writer, reader = self.door_report(output), self.door_report(output, True)
            self.assertTrue(prison_doors.compare(writer, reader))
            with self.assertRaisesRegex(ValueError, 'changed across restart'):
                prison_doors.compare(writer, self.door_report(output, True, 'Library'))
            with self.assertRaisesRegex(ValueError, 'Unexpected door'):
                prison_courts.observations(writer, 42, False, 7, False)
            for check in ('saved-doorWalks', 'door-suggestions-no-generation', 'same-door-walk-mode',
                          'door-suggestions-permissions-and-reversals', 'native-connected-walk-door-middle-6--1',
                          'clear-origin-door-lower-3', 'native-connected-walk-door-upper-5-1'):
                bad = copy.deepcopy(reader)
                bad['checks'].remove(check)
                with self.subTest(missing=check), self.assertRaises(ValueError):
                    prison_doors.compare(writer, bad)
            for change in [dict(writerPid=42), dict(actualServerStopped=False), dict(nativeNoiseChunks=1),
                           dict(sourceWriterPid=105), dict(connectedRoutes=32), dict(costs={})]:
                with self.subTest(change=change), self.assertRaises(ValueError):
                    prison_doors.compare(writer, dict(reader, **change))

    def test_room_snapshot_binds_both_processes_to_the_same_mode(self):
        self.check_room_snapshot(self.door_report, self.hall_report)

    def test_entry_snapshot_cannot_drop_the_hall_walks_on_reopen(self):
        self.check_room_snapshot(self.hall_report, self.door_report)

    def check_room_snapshot(self, matched, mismatched):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            run, output, cohort = self.court_fixture(root)
            cohort['courts'].update(constructionVersion=7, doors=True)
            proof = matched(output)
            (output / 'prison-spatial-proof.json').write_text(json.dumps(proof))
            result = spatial.finish(run, output, cohort, 42, 0)
            self.assertTrue(result['passed'], result.get('snapshotError'))
            source = spatial.snapshot(output / 'spatial-snapshot')
            fresh, read = root / 'staged', root / 'read'
            fresh.mkdir()
            read.mkdir()
            other = copy.deepcopy(cohort)
            del other['courts']['doors']
            with self.assertRaises(ValueError):
                spatial.stage(*source, fresh, other)
            self.assertFalse(list(fresh.iterdir()))
            spatial.stage(*source, fresh, cohort)
            proof = matched(read, True)
            (read / 'prison-spatial-proof.json').write_text(json.dumps(proof))
            result = spatial.finish(fresh, read, cohort, 99, 0, source)
            self.assertTrue(result['passed'], result.get('snapshotError'))
            wrong = mismatched(read, True)
            (read / 'prison-spatial-proof.json').write_text(json.dumps(wrong))
            self.assertFalse(spatial.finish(fresh, read, cohort, 99, 0, source)['passed'])
            self.paired_report(read, True)
            self.assertFalse(spatial.finish(fresh, read, cohort, 99, 0, source)['passed'])

    def test_consistently_wrong_instructions_are_not_walk_evidence(self):
        with tempfile.TemporaryDirectory() as tmp:
            output = Path(tmp)
            for key, field, old, wrong in [
                    ('door-lower-1', 'out', 'Walk south', 'Walk north'),
                    ('door-lower-6', 'command', '97', '49'),
                    ('door-middle-1', 'out', 'Climb north  20 85 12', 'Walk north  20 85 12'),
                    ('door-middle-6', 'door', '-28', '28'),
                    ('door-upper-4', 'back', 'Descend south', 'Climb south'),
                    ('door-upper-5', 'back', 'Walk west  ', 'Walk east  '),
                    ('door-upper-1', 'out', 'Show return route', 'Show outward route')]:
                pair = self.door_report(output), self.door_report(output, True)
                for proof in pair:
                    row = proof['doorWalks'][key]
                    self.assertIn(old, row[field])
                    row[field] = row[field].replace(old, wrong)
                with self.subTest(key=key, field=field), self.assertRaises(ValueError):
                    prison_doors.compare(*pair)

    def test_rotated_walks_keep_the_same_stairs_and_reverse_compass(self):
        for radius in (16, 24, 32):
            for side in (-1, 1):
                for turn in range(4):
                    route = prison_doors.route(-255, -16, radius, turn, side, 2, -33)
                    self.assertEqual([49, 49, 49, 55, 55, 85, 85, 85, 85, 115, 115, 115, 115],
                                     [p[1] for p in route])
                    self.assertTrue(prison_doors.instructions(route)[1].startswith(
                        'Walk ' + ['south', 'west', 'north', 'east'][turn]))
                    back = prison_doors.instructions(route[::-1])
                    self.assertEqual(7, len(back))
                    self.assertTrue(all(row.count(' | ') == 1 for row in back[1:]))
                    direction = ['north', 'east', 'south', 'west'][turn]
                    self.assertEqual('Walk ' + direction + '  ' + prison_doors.position(route[0]),
                                     back[-1].split(' | ')[1])

    def test_paired_crossing_needs_shared_border_materials_and_both_directions(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            run, output, cohort = self.court_fixture(root)
            writer = self.paired_report(output)
            self.assertEqual({(x, z) for x in range(-2, 2) for z in (7, 8)}, prison_courts.paired_survey(writer))
            cohort['courts']['constructionVersion'] = 7
            result = spatial.finish(run, output, cohort, 42, 0)
            self.assertTrue(result['passed'], result.get('snapshotError'))
            source = spatial.snapshot(output / 'spatial-snapshot')
            fresh, read = root / 'staged', root / 'read'
            fresh.mkdir()
            read.mkdir()
            spatial.stage(*source, fresh, cohort)
            proof = self.paired_report(read, True)
            self.assertTrue(spatial.finish(fresh, read, cohort, 99, 0, source)['passed'])

            def refuse(bad):
                (read / 'prison-spatial-proof.json').write_text(json.dumps(bad))
                self.assertFalse(spatial.finish(fresh, read, cohort, 99, 0, source)['passed'])

            for missing in ('saved-pairedSurvey', 'paired-owner--1', 'paired-well-clear-5', 'paired-well-glass-1',
                            'native-connected-walk-paired-link-negative--1', 'paired-well-glass-9',
                            'paired-directions-1', 'paired-native-deck', 'native-connected-walk-paired-link--1',
                            'native-connected-walk-paired-ground-1', 'bounded-paired-survey'):
                refuse(dict(proof, checks=[c for c in proof['checks'] if c != missing]))
            for key, value in [('ground', '1, 49, 128'), ('regions', 2), ('lowerSide', True), ('alongX', False)]:
                refuse(dict(proof, pairedSurvey=dict(proof['pairedSurvey'], **{key: value})))
            for route in prison_courts.PAIRED:
                bad = copy.deepcopy(proof)
                bad['pairedSurvey'][route][1] = '0, 55, 129'
                with self.assertRaises(ValueError):
                    prison_courts.paired_survey(bad)
                refuse(bad)
            moved = self.paired_report(read, True, -1)
            self.assertEqual(prison_courts.paired_survey(moved), prison_courts.paired_survey(proof))
            refuse(moved)
            self.assertEqual(source, spatial.snapshot(source[0]))

    def test_court_writer_needs_exact_checks_clear_turns_and_complete_chunk_selection(self):
        with tempfile.TemporaryDirectory() as tmp:
            run, output, cohort = self.court_fixture(Path(tmp))
            proof = self.court_report(output)
            path = output / 'prison-spatial-proof.json'

            def refused(bad):
                path.write_text(json.dumps(bad))
                self.assertFalse(spatial.finish(run, output, cohort, 42, 0)['passed'])
                self.assertFalse((output / 'spatial-snapshot').exists())

            for name in ('native-connected-walk-high-chapel--1', 'serving-window-29-4',
                         'gallery-material-create:industrial_iron_block', 'native-mess-bench',
                         'requested-construction-version', 'native-height-query-[0, 0]-8',
                         'native-loot-roll-laundry', 'native-panel-claim-test'):
                with self.subTest(name=name):
                    bad = copy.deepcopy(proof)
                    bad['checks'].remove(name)
                    refused(bad)
                    if name != 'native-panel-claim-test':
                        refused(dict(proof, checks=proof['checks'] + [name]))
            for field, value in [('constructionVersion', 3), ('layoutRevision', 2), ('actualServerStopped', False),
                                 ('nativeNoiseChunks', 0), ('error', 'partial'), ('connectedRoutes', 12)]:
                refused(dict(proof, **{field: value}))
            for point in ('10, 91, -9', '-15, 90, -8', 'not a point', '33, 91, -8'):
                bad = copy.deepcopy(proof)
                bad['highWalks']['mess'][1] = point
                refused(bad)
            bad = copy.deepcopy(proof)
            bad['highWalks']['chapel'].pop()
            refused(bad)
            # Replace one full chunk of evidence by another. Counts alone match.
            refused(dict(proof, checks=[c.replace('[-1, -1]', '[3, 3]') for c in proof['checks']]))
            (output / 'prison-spatial-load.json').write_text('{}')
            refused(proof)

    def test_partial_court_proof_is_kept_without_creating_a_snapshot(self):
        with tempfile.TemporaryDirectory() as tmp:
            run, output, cohort = self.court_fixture(Path(tmp))
            path = output / 'prison-spatial-proof.json'
            for body in ['{"passed":', '[]', '{}']:
                path.write_text(body)
                self.assertFalse(spatial.finish(run, output, cohort, 42, 0)['passed'])
                self.assertEqual(body, path.read_text())
                self.assertFalse((output / 'spatial-snapshot').exists())

    def test_court_arguments_require_an_island_fixture_and_consistent_archives(self):
        # Only parse the options. No staging, server directory or executable.
        from startup_probe import fixture_options
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            resources, observer = root / 'resources.jar', root / 'observer.jar'
            profile = dict(identity='skyweave_prison:court_network', construction=dict(version=4), vertical_offset=32)
            generator = dict(type='skyweave_prison:spatial_labyrinth', layout_revision=3, profile=profile)

            def prepare(dimension_generator):
                entries = {'prison_profile/spatial_review': profile, 'prison_generator/spatial_review': generator,
                           'dimension/labyrinth': dict(type='skyweave_prison:labyrinth', generator=dimension_generator)}
                with zipfile.ZipFile(resources, 'w') as archive:
                    for path, value in entries.items():
                        archive.writestr('data/skyweave_prison/' + path + '.json', json.dumps(value))

            prepare(generator)
            with zipfile.ZipFile(observer, 'w') as archive:
                archive.writestr('META-INF/neoforge.mods.toml', '[[mods]]\nmodId="skyweave_compat_probe"')
                archive.writestr('design/inherent/skyweavecompat/probe/PrisonSpatialProbe.class', b'synthetic')
            base = ['--server', 'unused', '--java', 'unused', '--prison-spatial']
            self.assertFalse(fixture_options(base + ['--scenario', 'standalone'])[2])
            options = base + ['--scenario', 'full', '--output', str(root / 'unused-output'),
                              '--resource-patches', str(resources), '--extra-mod', str(observer)]
            _, args, courts = fixture_options(options + ['--islands'])
            self.assertTrue(courts)
            self.assertEqual(4, args.court_version)
            profile['construction'].update(version=5, cell_masonry='create:small_andesite_bricks')
            prepare(generator)
            self.assertEqual(5, fixture_options(options + ['--islands'])[1].court_version)
            profile['construction'].update(version=6, node_levels={'middle_percent': 45, 'upper_percent': 35})
            prepare(generator)
            self.assertEqual(6, fixture_options(options + ['--islands'])[1].court_version)
            policy = profile['construction']
            policy.update(version=7, routes=dict(edge_spread=32, raised_percent=70,
                                                upper_crossing_percent=50, paired_percent=65))
            prepare(generator)
            self.assertEqual(7, fixture_options(options + ['--islands'])[1].court_version)
            timed = options + ['--islands', '--prison-spatial-costs']
            with contextlib.redirect_stderr(io.StringIO()):
                with self.assertRaises(SystemExit):
                    fixture_options(timed)
                with self.assertRaises(SystemExit):
                    fixture_options(base + ['--scenario', 'standalone', '--prison-spatial-costs'])
            with zipfile.ZipFile(observer, 'a') as archive:
                for name in ('PrisonSpatialCosts', 'PrisonSpatialCosts$Sample', 'mixin/spatial/SpatialCostWitness',
                             'mixin/spatial/SpatialLightWitness'):
                    archive.writestr('design/inherent/skyweavecompat/probe/' + name + '.class', b'synthetic')
            self.assertTrue(fixture_options(timed)[1].prison_spatial_costs)
            door_args = options + ['--islands', '--prison-spatial-doors']
            with contextlib.redirect_stderr(io.StringIO()), self.assertRaises(SystemExit):
                fixture_options(door_args)
            with zipfile.ZipFile(observer, 'a') as archive:
                archive.writestr('design/inherent/skyweavecompat/probe/PrisonDoorWalks.class', b'synthetic')
            self.assertTrue(fixture_options(door_args)[1].prison_spatial_doors)
            for bad in (door_args + ['--prison-spatial-costs'], base + ['--scenario', 'standalone', '--prison-spatial-doors']):
                with contextlib.redirect_stderr(io.StringIO()), self.assertRaises(SystemExit):
                    fixture_options(bad)
            for invalid in (True, 101, -1, None):
                policy['routes']['paired_percent'] = invalid
                prepare(generator)
                with contextlib.redirect_stderr(io.StringIO()), self.assertRaises(SystemExit):
                    fixture_options(options + ['--islands'])
            del policy['routes']
            policy['version'] = 6
            for key, value in (('middle_percent', True), ('extra', 1), ('upper_percent', 55)):
                profile['construction']['node_levels'] = dict(middle_percent=45, upper_percent=35)
                profile['construction']['node_levels'][key] = value
                prepare(generator)
                with contextlib.redirect_stderr(io.StringIO()), self.assertRaises(SystemExit):
                    fixture_options(options + ['--islands'])
            del profile['construction']['node_levels']
            profile['construction']['version'] = 5
            del profile['construction']['cell_masonry']
            prepare(generator)
            with contextlib.redirect_stderr(io.StringIO()), self.assertRaises(SystemExit):
                fixture_options(options + ['--islands'])
            profile['construction']['version'] = 4
            prepare(generator)
            with contextlib.redirect_stderr(io.StringIO()):
                for extra in [[], ['--islands', '--serve'], ['--islands', '--heap', '1G'],
                              ['--islands', '--extra-mod', str(observer)]]:
                    with self.subTest(extra=extra), self.assertRaises(SystemExit):
                        fixture_options(options + extra)
                prepare(dict(generator, layout_revision=2))
                with self.assertRaises(SystemExit):
                    fixture_options(options + ['--islands'])
                profile['construction']['version'] = 3
                prepare(generator)
                with self.assertRaises(SystemExit):
                    fixture_options(options + ['--islands'])
            self.assertFalse((root / 'unused-output').exists())

    def test_court_inputs_bind_runtime_provider_observer_and_configuration_bytes(self):
        with tempfile.TemporaryDirectory() as tmp:
            run = Path(tmp)
            mods, config = run / 'mods', run / 'config'
            mods.mkdir()
            config.mkdir()
            targets = [mods / 'compat.jar', mods / 'provider.jar', mods / 'observer.jar', config / 'features']
            for path in targets:
                path.write_bytes(path.name.encode())
            cohort = {'runtime': spatial.digest(targets[0]),
                      'dependencies': {p.name: spatial.digest(p) for p in targets[1:3]}}
            settings = {'features': spatial.digest(targets[3])}
            spec = prison_courts.staged_inputs(run, 'compat.jar', cohort, settings, 42)
            self.assertEqual(42, spec['seed'])
            for path in targets:
                path.write_bytes(b'changed')
                with self.subTest(changed=path.name), self.assertRaises(ValueError):
                    prison_courts.staged_inputs(run, 'compat.jar', cohort, settings, 42)
                path.write_bytes(path.name.encode())
            (mods / 'extra.jar').write_bytes(b'not selected')
            with self.assertRaises(ValueError):
                prison_courts.staged_inputs(run, 'compat.jar', cohort, settings, 42)

    def test_rotated_court_with_explicitly_absent_transfer_still_requires_twelve_walks(self):
        with tempfile.TemporaryDirectory() as tmp:
            run, output, cohort = self.court_fixture(Path(tmp))
            proof = self.court_report(output)
            proof['connectedRoutes'] = 12
            proof['checks'] = [c for c in proof['checks'] if 'regional-transfer' not in c]
            for family, path in proof['highWalks'].items():
                proof['highWalks'][family] = [f'{z}, {y}, {-x-1}' for x, y, z in map(prison_courts.point, path)]
            path = output / 'prison-spatial-proof.json'
            path.write_text(json.dumps(proof))
            self.assertFalse(spatial.finish(run, output, cohort, 42, 0)['passed'])
            proof['regionalTransfer'] = 'none in nine planned regions'
            path.write_text(json.dumps(proof))
            result = spatial.finish(run, output, cohort, 42, 0)
            self.assertTrue(result['passed'], result.get('snapshotError'))

    def test_court_budget_does_not_expand_the_standalone_case(self):
        with tempfile.TemporaryDirectory() as tmp:
            run, output, cohort = self.court_fixture(Path(tmp))
            self.court_report(output, size=65)
            standalone = {k: v for k, v in cohort.items() if k != 'courts'}
            self.assertFalse(spatial.finish(run, output, standalone, 42, 0)['passed'])
            self.court_report(output, size=161)
            self.assertFalse(spatial.finish(run, output, cohort, 42, 0)['passed'])
            self.court_report(output, size=160)
            self.assertTrue(spatial.finish(run, output, cohort, 42, 0)['passed'])

    def test_capture_stage_and_source_hashes_preserve_the_original_snapshot(self):
        with tempfile.TemporaryDirectory() as tmp:
            run, output, cohort, proof = self.prepare(Path(tmp))
            source, metadata = spatial.capture(run, output, cohort, proof, 42, 0)
            self.assertNotIn('world/session.lock', metadata['files'])
            self.assertEqual(metadata, spatial.snapshot(source)[1])
            fresh = Path(tmp) / 'fresh'
            fresh.mkdir()
            spatial.stage(source, metadata, fresh, cohort)
            self.assertEqual((run / 'prison-spatial-expected.nbt').read_bytes(), (fresh / 'prison-spatial-expected.nbt').read_bytes())
            self.assertEqual(metadata, spatial.snapshot(source)[1])
            with self.assertRaises(ValueError):
                spatial.stage(source, metadata, fresh, cohort)

    def test_changed_source_wrong_cohort_and_links_refuse(self):
        with tempfile.TemporaryDirectory() as tmp:
            run, output, cohort, proof = self.prepare(Path(tmp))
            source, metadata = spatial.capture(run, output, cohort, proof, 42, 0)
            fresh = Path(tmp) / 'fresh'
            fresh.mkdir()
            wrong = copy.deepcopy(cohort)
            wrong['runtime'] = 'c'*64
            with self.assertRaises(ValueError):
                spatial.stage(source, metadata, fresh, wrong)
            target = source / 'world/level.dat'
            target.write_bytes(b'changed')
            with self.assertRaises(ValueError):
                spatial.snapshot(source)
            target.unlink()
            target.symlink_to(run / 'probe-world/level.dat')
            with self.assertRaises(ValueError):
                spatial.snapshot(source)

    def test_failed_or_live_writer_and_wrong_custody_do_not_create_snapshot(self):
        with tempfile.TemporaryDirectory() as tmp:
            run, output, cohort, proof = self.prepare(Path(tmp))
            for key, value in [('actualServerStopped', False), ('passed', False), ('writerPid', 43), ('mode', 'read')]:
                bad = dict(proof, **{key: value})
                with self.assertRaises(ValueError):
                    spatial.capture(run, output, cohort, bad, 42, 0)
            with self.assertRaises(ValueError):
                spatial.capture(run, output, cohort, proof, 42, 1)
            marker = run / 'owned-startup-fixture.json'
            marker.write_text(json.dumps({'owner': 'another', 'artifactSha256': cohort['runtime'], 'output': str(output)}))
            with self.assertRaises(ValueError):
                spatial.capture(run, output, cohort, proof, 42, 0)
            self.assertFalse((output / 'spatial-snapshot').exists())

    def test_finished_reader_requires_exact_source_fresh_pid_complete_bodies_and_no_regeneration(self):
        with tempfile.TemporaryDirectory() as tmp:
            run, output, cohort, proof = self.prepare(Path(tmp))
            source, metadata = spatial.capture(run, output, cohort, proof, 42, 0)
            read = Path(tmp) / 'read'
            read.mkdir()
            native = dict(proof, mode='read', writerPid=99, sourceWriterPid=42, chunkCount=8, cellsCompared=8*65536, nativeNoiseChunks=0)
            path = read / 'prison-spatial-proof.json'
            path.write_text(json.dumps(native))
            self.assertTrue(spatial.finish(run, read, cohort, 99, 0, (source, metadata))['passed'])
            for key, value in [('sourceWriterPid', 41), ('nativeNoiseChunks', 1), ('cellsCompared', 1), ('mode', 'write')]:
                path.write_text(json.dumps(dict(native, **{key: value})))
                self.assertFalse(spatial.finish(run, read, cohort, 99, 0, (source, metadata))['passed'])


if __name__ == '__main__':
    unittest.main()
