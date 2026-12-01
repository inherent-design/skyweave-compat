import hashlib
from pathlib import Path
import sys
import tempfile
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from startup_probe import preserve_crash_reports


class StartupCrashReportsTest(unittest.TestCase):
    def test_retains_native_crash_text_after_temporary_source_retirement(self):
        with tempfile.TemporaryDirectory() as parent:
            output = Path(parent) / 'evidence'; output.mkdir()
            with tempfile.TemporaryDirectory(dir=parent) as temporary:
                run = Path(temporary); crashes = run / 'crash-reports'; crashes.mkdir()
                payload = b'Native server assertion with process exit 0\n'
                source = crashes / 'crash-2026-12-01-server.txt'; source.write_bytes(payload)
                (crashes / 'level.dat').write_bytes(b'world-like unrelated input')
                self.assertEqual(preserve_crash_reports(run, output), {source.name: hashlib.sha256(payload).hexdigest()})
                self.assertEqual(source.read_bytes(), payload)
                self.assertEqual(sorted(p.name for p in (output / 'crash-reports').iterdir()), [source.name])
            self.assertEqual((output / 'crash-reports' / source.name).read_bytes(), payload)
            self.assertFalse(run.exists())
            self.assertEqual(preserve_crash_reports(run, output), {})

    def test_refuses_links_outside_owned_crash_and_output_roots(self):
        for target in ['source-directory', 'source-file', 'output-directory']:
            with self.subTest(target=target), tempfile.TemporaryDirectory() as parent:
                parent = Path(parent); run = parent / 'run'; output = parent / 'evidence'; foreign = parent / 'foreign'
                run.mkdir(); output.mkdir(); foreign.mkdir(); sentinel = foreign / 'crash-native.txt'; sentinel.write_bytes(b'unchanged foreign data')
                if target == 'source-directory':
                    (run / 'crash-reports').symlink_to(foreign, target_is_directory=True)
                else:
                    (run / 'crash-reports').mkdir()
                    path = run / 'crash-reports/crash-native.txt'
                    if target == 'source-file': path.symlink_to(sentinel)
                    else:
                        path.write_bytes(b'owned native crash')
                        (output / 'crash-reports').symlink_to(foreign, target_is_directory=True)
                with self.assertRaises(ValueError): preserve_crash_reports(run, output)
                self.assertEqual(sentinel.read_bytes(), b'unchanged foreign data')


if __name__ == '__main__':
    unittest.main()
