from pathlib import Path
import hashlib
import json
import sys
import tempfile
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from startup_probe import cookery_shelf_snapshot


class CookerySnapshotTest(unittest.TestCase):
    def test_closed_snapshot_refuses_changed_foreign_and_linked_members(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            source = root / 'snapshot'
            (source / 'region').mkdir(parents=True)
            files = {}
            for name in ['level.dat', 'region/r.0.0.mca']:
                path = source / name
                path.write_bytes(b'owned fixture')
                files[name] = hashlib.sha256(path.read_bytes()).hexdigest()
            metadata = {'owner': 'skyweave-cookery-shelf', 'nativeClosed': True, 'nativePassed': True,
                        'worldGenerator': 'net.minecraft.world.level.levelgen.FlatLevelSource', 'files': files,
                        'runtimeSha256': 'a' * 64, 'dependencies': {'native.jar': 'b' * 64}}
            marker = source / 'shelf-snapshot.json'
            marker.write_text(json.dumps(metadata))
            self.assertEqual(cookery_shelf_snapshot(source)[1], metadata)
            metadata['nativeClosed'] = False
            marker.write_text(json.dumps(metadata))
            with self.assertRaises(ValueError):
                cookery_shelf_snapshot(source)
            metadata['nativeClosed'] = True
            marker.write_text(json.dumps(metadata))
            (source / 'extra.dat').write_bytes(b'foreign')
            with self.assertRaises(ValueError):
                cookery_shelf_snapshot(source)
            (source / 'extra.dat').unlink()
            (source / 'level.dat').write_bytes(b'changed')
            with self.assertRaises(ValueError):
                cookery_shelf_snapshot(source)
            (source / 'level.dat').unlink()
            outside = root / 'outside.dat'
            outside.write_bytes(b'owned fixture')
            (source / 'level.dat').symlink_to(outside)
            with self.assertRaises(ValueError):
                cookery_shelf_snapshot(source)
            link = root / 'linked-root'
            link.symlink_to(source, target_is_directory=True)
            with self.assertRaises(ValueError):
                cookery_shelf_snapshot(link)


if __name__ == '__main__':
    unittest.main()
