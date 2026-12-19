"""Synthetic file/custody controls; these are not native game qualification."""
import copy
import json
import tempfile
import unittest
import gzip
import struct
import zipfile
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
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
