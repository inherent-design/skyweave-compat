from pathlib import Path
import sys
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from startup_probe import canopy_runtime_identity


class CanopyRuntimeIdentityTest(unittest.TestCase):
    def test_different_runtime_requires_the_exact_explicit_writer(self):
        writer, reader = 'a' * 64, 'b' * 64
        metadata = {'sourceRuntimeSha256': writer}
        self.assertFalse(canopy_runtime_identity(metadata, writer)['explicitRuntimeMigration'])
        with self.assertRaisesRegex(ValueError, 'must match'):
            canopy_runtime_identity(metadata, reader)
        with self.assertRaisesRegex(ValueError, 'writer digest'):
            canopy_runtime_identity(metadata, reader, 'c' * 64)
        with self.assertRaisesRegex(ValueError, 'different closed'):
            canopy_runtime_identity(metadata, writer, writer)
        result = canopy_runtime_identity(metadata, reader, writer)
        self.assertTrue(result['explicitRuntimeMigration'])
        self.assertEqual((writer, reader), (result['writerRuntimeSha256'], result['readerRuntimeSha256']))
        for bad in ['', 'unknown', 'A' * 64, None, 123]:
            with self.assertRaisesRegex(ValueError, 'Exact'):
                canopy_runtime_identity({'sourceRuntimeSha256': bad}, reader, bad)


if __name__ == '__main__':
    unittest.main()
