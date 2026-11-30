import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from rendering_probe import disable_recording_sounds


class RecordingFixtureTest(unittest.TestCase):
    def test_control_preserves_existing_owner_settings_and_never_creates_legacy_copy(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            settings = root / 'config/skyweave/skyweave_compat-features.properties'
            settings.parent.mkdir(parents=True)
            settings.write_text('terrain.preset=false\nflashback.synthetic_sounds=true\n')
            disable_recording_sounds(root)
            self.assertEqual(settings.read_text(), 'terrain.preset=false\nflashback.synthetic_sounds=false\n')
            self.assertFalse((root / 'config/skyweave_compat-features.properties').exists())

    def test_missing_settings_use_the_native_owner_directory(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            disable_recording_sounds(root)
            self.assertEqual((root / 'config/skyweave/skyweave_compat-features.properties').read_text().strip(),
                             'flashback.synthetic_sounds=false')

    def test_legacy_or_duplicate_settings_are_refused_without_rewriting(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            legacy = root / 'config/skyweave_compat-features.properties'
            legacy.parent.mkdir(parents=True)
            legacy.write_text('terrain.preset=false\n')
            with self.assertRaisesRegex(ValueError, 'Legacy Compat'):
                disable_recording_sounds(root)
            self.assertEqual(legacy.read_text(), 'terrain.preset=false\n')
            settings = root / 'config/skyweave/skyweave_compat-features.properties'
            self.assertFalse(settings.exists())
            legacy.unlink()
            settings.parent.mkdir(parents=True)
            original = 'flashback.synthetic_sounds=true\nflashback.synthetic_sounds=false\n'
            settings.write_text(original)
            with self.assertRaisesRegex(ValueError, 'Duplicate'):
                disable_recording_sounds(root)
            self.assertEqual(settings.read_text(), original)
