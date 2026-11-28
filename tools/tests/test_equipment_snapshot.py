import hashlib
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

TOOLS = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(TOOLS))
from startup_probe import equipment_snapshot


class EquipmentSnapshotTest(unittest.TestCase):
    def fixture(self, parent):
        root = parent / 'snapshot'; root.mkdir()
        files = {}
        for name in ['11111111-1111-1111-1111-111111111111.dat',
                     '22222222-2222-2222-2222-222222222222.dat',
                     '33333333-3333-3333-3333-333333333333.dat',
                     'parachutist-equipment-expected.nbt']:
            payload = ('synthetic parser input only/' + name).encode()
            (root / name).write_bytes(payload)
            files[name] = hashlib.sha256(payload).hexdigest()
        marker = {'owner': 'skyweave-parachutist-equipment-disk', 'nativeClosed': True,
                  'nativePassed': True, 'playerCount': 3,
                  'providerSha256': '3b47787eb97cff3b5f3ef92592ff55c19c8fea4af893091a110c5234f4c01cdb',
                  'files': files, 'scope': 'Synthetic parser test, never native evidence'}
        (root / 'equipment-snapshot.json').write_text(json.dumps(marker))
        return root, marker

    def test_admits_exact_closed_members_without_writing_inputs(self):
        with tempfile.TemporaryDirectory() as temporary:
            root, marker = self.fixture(Path(temporary))
            before = {p.name: p.read_bytes() for p in root.iterdir()}
            admitted, metadata = equipment_snapshot(root)
            self.assertEqual(admitted, root.resolve())
            self.assertEqual(metadata, marker)
            self.assertEqual(before, {p.name: p.read_bytes() for p in root.iterdir()})

    def test_refuses_open_failed_wrong_provider_and_member_drift(self):
        for field, value in [('nativeClosed', False), ('nativePassed', False), ('playerCount', 2),
                             ('owner', 'foreign'), ('providerSha256', 'other')]:
            with self.subTest(field=field), tempfile.TemporaryDirectory() as temporary:
                root, marker = self.fixture(Path(temporary)); marker[field] = value
                (root / 'equipment-snapshot.json').write_text(json.dumps(marker))
                with self.assertRaises(ValueError): equipment_snapshot(root)
        with tempfile.TemporaryDirectory() as temporary:
            root, _ = self.fixture(Path(temporary))
            (root / 'parachutist-equipment-expected.nbt').write_bytes(b'changed')
            with self.assertRaisesRegex(ValueError, 'digest changed'): equipment_snapshot(root)

    def test_refuses_extra_missing_and_external_named_members(self):
        for change in ['extra', 'missing', 'external']:
            with self.subTest(change=change), tempfile.TemporaryDirectory() as temporary:
                root, marker = self.fixture(Path(temporary))
                if change == 'extra': (root / 'foreign-world.dat').write_bytes(b'never admit')
                elif change == 'missing': (root / 'parachutist-equipment-expected.nbt').unlink()
                else:
                    marker['files']['../outside.dat'] = marker['files'].pop('11111111-1111-1111-1111-111111111111.dat')
                    (root / 'equipment-snapshot.json').write_text(json.dumps(marker))
                with self.assertRaises(ValueError): equipment_snapshot(root)
                self.assertFalse((root.parent / 'outside.dat').exists())

    def test_refuses_member_links_and_oversized_data(self):
        for change in ['link', 'oversized']:
            with self.subTest(change=change), tempfile.TemporaryDirectory() as temporary:
                parent = Path(temporary); root, marker = self.fixture(parent)
                member = root / 'parachutist-equipment-expected.nbt'
                if change == 'link':
                    original = parent / 'original.nbt'; original.write_bytes(member.read_bytes())
                    member.unlink(); member.symlink_to(original)
                else:
                    member.write_bytes(b'x' * 1048577)
                    marker['files'][member.name] = hashlib.sha256(member.read_bytes()).hexdigest()
                    (root / 'equipment-snapshot.json').write_text(json.dumps(marker))
                with self.assertRaises(ValueError): equipment_snapshot(root)

    def test_invalid_roles_refuse_before_creating_output(self):
        tails = [
            ['--parachutist-equipment-disk', 'read'],
            ['--parachutist-content', 'repaired', '--parachutist-equipment-disk', 'read'],
            ['--parachutist-content', 'repaired', '--parachutist-equipment-disk', 'write',
             '--parachutist-equipment-disk-input', 'missing'],
            ['--parachutist-equipment-disk-input', 'missing'],
            ['--parachutist-equipment-filled'],
            ['--parachutist-content', 'repaired', '--parachutist-equipment-disk', 'write', '--parachutist-equipment'],
        ]
        for tail in tails:
            with self.subTest(tail=tail), tempfile.TemporaryDirectory() as temporary:
                root = Path(temporary); output = root / 'must-not-exist'
                result = subprocess.run([sys.executable, str(TOOLS / 'startup_probe.py'),
                                         '--server', str(root / 'not-a-server'), '--java', 'not-a-java',
                                         '--scenario', 'standalone', '--output', str(output), *tail],
                                        capture_output=True, text=True)
                self.assertEqual(result.returncode, 2, result.stderr)
                self.assertFalse(output.exists())

    def test_filled_read_refuses_unmarked_snapshot_before_launch(self):
        for value in [None, False, 'true']:
            with self.subTest(value=value), tempfile.TemporaryDirectory() as temporary:
                parent = Path(temporary); root, marker = self.fixture(parent)
                marker['filledBackpack'] = value
                (root / 'equipment-snapshot.json').write_text(json.dumps(marker))
                output = parent / 'must-not-exist'
                result = subprocess.run([sys.executable, str(TOOLS / 'startup_probe.py'),
                                         '--server', str(parent / 'not-a-server'), '--java', 'not-a-java',
                                         '--scenario', 'full', '--output', str(output),
                                         '--parachutist-content', 'repaired', '--parachutist-equipment-disk', 'read',
                                         '--parachutist-equipment-filled', '--parachutist-equipment-disk-input', str(root)],
                                        capture_output=True, text=True)
                self.assertEqual(result.returncode, 2, result.stderr)
                self.assertIn('marked filled native snapshot', result.stderr)
                self.assertFalse(output.exists())


if __name__ == '__main__':
    unittest.main()
