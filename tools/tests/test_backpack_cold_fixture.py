from pathlib import Path
import hashlib
import json
import sys
import tempfile
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from backpack_cold_fixture import backpack_cold_snapshot, capture_backpack_cold_snapshot, stage_backpack_cold_snapshot, EXPECTED, MARKER


class BackpackColdFixtureTest(unittest.TestCase):
    def writer(self, root):
        run = root / 'run'; output = root / 'output'; run.mkdir(); output.mkdir()
        (run / 'probe-world/region').mkdir(parents=True)
        (run / 'probe-world/level.dat').write_bytes(b'owned level metadata')
        (run / 'probe-world/region/r.0.0.mca').write_bytes(b'owned region bytes')
        (run / 'probe-world/session.lock').write_bytes(b'transient native lock')
        (run / EXPECTED).write_bytes(b'owned expected native payload')
        proof = {'mode': 'write', 'passed': True, 'stage': 'await-normal-save-and-close', 'pid': 1234,
                 'expectedSha256': hashlib.sha256((run / EXPECTED).read_bytes()).hexdigest(),
                 'worldGenerator': 'net.minecraft.world.level.levelgen.FlatLevelSource'}
        return run, output, proof

    def test_closed_snapshot_stages_a_new_copy_and_keeps_source_exact(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary); run, output, proof = self.writer(root)
            source, meta = capture_backpack_cold_snapshot(run, output, {'runtimeSha256': 'a' * 64}, proof, 0)
            original = {name: (source / name).read_bytes() for name in meta['files']}
            target = root / 'reader'; target.mkdir()
            with self.assertRaisesRegex(ValueError, 'cohorts must match'):
                stage_backpack_cold_snapshot(source, meta, target, {'runtimeSha256': 'b' * 64})
            self.assertFalse((target / 'probe-world').exists())
            stage_backpack_cold_snapshot(source, meta, target, meta['cohort'])
            self.assertFalse((target / 'probe-world/session.lock').exists())
            self.assertEqual((target / EXPECTED).read_bytes(), original[EXPECTED])
            (target / 'probe-world/region/r.0.0.mca').write_bytes(b'native reader derivative')
            self.assertEqual(backpack_cold_snapshot(source)[1], meta)
            self.assertEqual({name: (source / name).read_bytes() for name in meta['files']}, original)
            with self.assertRaisesRegex(ValueError, 'Fresh owned'):
                stage_backpack_cold_snapshot(source, meta, target, meta['cohort'])

    def test_failed_writer_or_changed_native_input_never_admits_a_snapshot(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary); run, output, proof = self.writer(root)
            with self.assertRaisesRegex(ValueError, 'Completed closed'):
                capture_backpack_cold_snapshot(run, output, {'runtimeSha256': 'a' * 64}, proof, 1)
            self.assertFalse((output / 'backpack-world-snapshot').exists())
            source, meta = capture_backpack_cold_snapshot(run, output, {'runtimeSha256': 'a' * 64}, proof, 0)
            (source / 'world/region/r.0.0.mca').write_bytes(b'changed after closure')
            with self.assertRaisesRegex(ValueError, 'digest changed'):
                backpack_cold_snapshot(source)
            target = root / 'reader'; target.mkdir()
            with self.assertRaises(ValueError): stage_backpack_cold_snapshot(source, meta, target, meta['cohort'])
            self.assertFalse((target / 'probe-world').exists())

    def test_snapshot_refuses_redirects_and_unclosed_or_traversal_metadata(self):
        for change in ['link', 'unclosed', 'traversal']:
            with self.subTest(change=change), tempfile.TemporaryDirectory() as temporary:
                root = Path(temporary); run, output, proof = self.writer(root)
                source, meta = capture_backpack_cold_snapshot(run, output, {'runtimeSha256': 'a' * 64}, proof, 0)
                foreign = root / 'foreign'; foreign.write_bytes(b'unchanged foreign')
                if change == 'link':
                    path = source / EXPECTED; path.unlink(); path.symlink_to(foreign)
                elif change == 'unclosed':
                    meta['nativeClosed'] = False; (source / MARKER).write_text(json.dumps(meta))
                else:
                    meta['files']['../foreign'] = hashlib.sha256(foreign.read_bytes()).hexdigest(); (source / MARKER).write_text(json.dumps(meta))
                with self.assertRaises(ValueError): backpack_cold_snapshot(source)
                self.assertEqual(foreign.read_bytes(), b'unchanged foreign')


if __name__ == '__main__':
    unittest.main()
