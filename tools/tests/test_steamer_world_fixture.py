import copy
import json
from pathlib import Path
import tempfile
import unittest
from types import SimpleNamespace
from unittest.mock import patch
from steamer_world_fixture import (EXPECTED, FILES, MARKER, capture_steamer_world, digest,
                                   stage_steamer_world, steamer_world_snapshot)


class SteamerWorldFixtureTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.cohort = {'runtimeSha256': 'a' * 64, 'dependencies': {'native.jar': 'b' * 64},
                       'fixtureConfig': {'skyweave/features.properties': 'c' * 64}}
        self.source = self.root / 'source'; self.source.mkdir()
        files = {}
        for name in FILES:
            p = self.source / name; p.parent.mkdir(parents=True, exist_ok=True); p.write_bytes(name.encode()); files[name] = digest(p)
        self.metadata = {'owner': 'skyweave-steamer-world', 'nativeClosed': True, 'nativePassed': True, 'writerPid': 123,
                         'worldGenerator': 'net.minecraft.world.level.levelgen.FlatLevelSource', 'cohort': self.cohort, 'files': files}
        self.marker()

    def marker(self):
        (self.source / MARKER).write_text(json.dumps(self.metadata))

    def test_closed_exact_files_stage_without_changing_source(self):
        source, metadata = steamer_world_snapshot(self.source)
        run = self.root / 'run'; run.mkdir(); stage_steamer_world(source, metadata, run, self.cohort)
        self.assertEqual(steamer_world_snapshot(source)[1], metadata)
        self.assertEqual(digest(run / EXPECTED), metadata['files'][EXPECTED])
        self.assertEqual(digest(run / 'probe-world/region/r.0.0.mca'), metadata['files']['world/region/r.0.0.mca'])
        with self.assertRaises(ValueError): stage_steamer_world(source, metadata, run, self.cohort)

    def test_changed_cohort_refuses_before_any_staging(self):
        run = self.root / 'run'; run.mkdir(); changed = copy.deepcopy(self.cohort); changed['runtimeSha256'] = 'd' * 64
        with self.assertRaises(ValueError): stage_steamer_world(self.source, self.metadata, run, changed)
        self.assertEqual(list(run.iterdir()), [])

    def test_changed_member_extra_file_and_symlink_refuse(self):
        (self.source / EXPECTED).write_bytes(b'changed')
        with self.assertRaises(ValueError): steamer_world_snapshot(self.source)
        (self.source / EXPECTED).write_bytes(EXPECTED.encode()); extra = self.source / 'unexpected'; extra.write_bytes(b'x')
        with self.assertRaises(ValueError): steamer_world_snapshot(self.source)
        extra.unlink(); p = self.source / EXPECTED; p.unlink(); p.symlink_to(self.root / 'outside')
        with self.assertRaises(ValueError): steamer_world_snapshot(self.source)

    def test_wrong_owner_open_writer_and_oversized_state_refuse(self):
        self.metadata['owner'] = 'skyweave-cookery-shelf'; self.marker()
        with self.assertRaises(ValueError): steamer_world_snapshot(self.source)
        self.metadata['owner'] = 'skyweave-steamer-world'; self.metadata['nativeClosed'] = False; self.marker()
        with self.assertRaises(ValueError): steamer_world_snapshot(self.source)
        self.metadata['nativeClosed'] = True; p = self.source / EXPECTED; p.write_bytes(b'x' * 262145)
        self.metadata['files'][EXPECTED] = digest(p); self.marker()
        with self.assertRaises(ValueError): steamer_world_snapshot(self.source)

    def test_capture_requires_normal_stop_and_final_native_checks(self):
        run = self.root / 'run'; run.mkdir(); output = self.root / 'output'; output.mkdir()
        for name in FILES:
            p = run / (name.replace('world/', 'probe-world/', 1) if name.startswith('world/') else name)
            p.parent.mkdir(parents=True, exist_ok=True); p.write_bytes((self.source / name).read_bytes())
        proof = {'passed': True, 'writerFinalCargoVerified': True, 'writerPlacedTimerArraysVerified': True, 'normalStopWriterArmed': True}
        stop = {'passed': True, 'stopObserverRetired': True, 'writerPid': 123, 'worldGenerator': self.metadata['worldGenerator'], 'blocks': 6, 'expectedSha256': digest(run / EXPECTED)}
        with self.assertRaises(ValueError): capture_steamer_world(run, output, self.cohort, proof, stop, 123, 1)
        bad = dict(proof, writerFinalCargoVerified=False)
        with self.assertRaises(ValueError): capture_steamer_world(run, output, self.cohort, bad, stop, 123, 0)
        with patch('steamer_world_fixture.shutil.disk_usage', return_value=SimpleNamespace(free=0)):
            with self.assertRaisesRegex(ValueError, 'free-space reserve'):
                capture_steamer_world(run, output, self.cohort, proof, stop, 123, 0)
        self.assertEqual(list(output.iterdir()), [])
        snapshot, metadata = capture_steamer_world(run, output, self.cohort, proof, stop, 123, 0)
        self.assertEqual(steamer_world_snapshot(snapshot)[1], metadata)


if __name__ == '__main__':
    unittest.main()
