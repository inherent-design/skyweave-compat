from pathlib import Path
import sys
import tempfile
import unittest
import zipfile

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from fixture_files import stage_ftb_successor


class FtbUpgradeFixtureTest(unittest.TestCase):
    @staticmethod
    def jar(path, identity, version):
        with zipfile.ZipFile(path, 'w') as archive:
            archive.writestr('META-INF/neoforge.mods.toml',
                             f'[[mods]]\nmodId="{identity}"\nversion="{version}"\n')

    def prepare(self, directory):
        root = Path(directory)
        run, source = root / 'run', root / 'successor'
        (run / 'mods').mkdir(parents=True)
        source.mkdir()
        for identity, artifact, version in [('ftblibrary', 'ftb-library-neoforge', '2101.1.39'),
                                            ('ftbquests', 'ftb-quests-neoforge', '2101.1.38')]:
            self.jar(run / 'mods' / f'{artifact}-{version}.jar', identity, version)
            self.jar(source / f'{artifact}-2101.1.41.jar', identity, '2101.1.41')
        return run, source

    def test_coupled_replacement_retains_world_and_source_bytes(self):
        with tempfile.TemporaryDirectory() as directory:
            run, source = self.prepare(directory)
            (run / 'world-state').write_bytes(b'unchanged saved claims')
            original_sources = {p.name: p.read_bytes() for p in source.iterdir()}
            result = stage_ftb_successor(source, run)
            self.assertEqual(set(result), {'ftblibrary', 'ftbquests'})
            self.assertEqual({p.name: p.read_bytes() for p in (run / 'mods').iterdir()}, original_sources)
            self.assertEqual({p.name: p.read_bytes() for p in source.iterdir()}, original_sources)
            self.assertEqual((run / 'world-state').read_bytes(), b'unchanged saved claims')

    def test_bad_second_provider_refuses_the_whole_pair_before_effects(self):
        with tempfile.TemporaryDirectory() as directory:
            run, source = self.prepare(directory)
            before = {p.name: p.read_bytes() for p in (run / 'mods').iterdir()}
            self.jar(source / 'ftb-quests-neoforge-2101.1.41.jar', 'ftbquests', '2101.1.42')
            with self.assertRaises(ValueError):
                stage_ftb_successor(source, run)
            self.assertEqual({p.name: p.read_bytes() for p in (run / 'mods').iterdir()}, before)

    def test_original_read_only_links_are_replaced_without_touching_their_sources(self):
        with tempfile.TemporaryDirectory() as directory:
            run, source = self.prepare(directory)
            originals = Path(directory) / 'originals'
            originals.mkdir()
            expected = {}
            for path in (run / 'mods').iterdir():
                target = originals / path.name
                path.rename(target)
                expected[target.name] = target.read_bytes()
                path.symlink_to(target)
            stage_ftb_successor(source, run)
            self.assertEqual({p.name: p.read_bytes() for p in originals.iterdir()}, expected)
            self.assertTrue(all(not p.is_symlink() for p in (run / 'mods').iterdir()))

    def test_missing_original_or_existing_destination_refuses_before_effects(self):
        for collision in [False, True]:
            with self.subTest(collision=collision), tempfile.TemporaryDirectory() as directory:
                run, source = self.prepare(directory)
                if collision:
                    (run / 'mods' / 'ftb-quests-neoforge-2101.1.41.jar').write_bytes(b'owned collision')
                else:
                    (run / 'mods' / 'ftb-library-neoforge-2101.1.39.jar').unlink()
                before = {p.name: p.read_bytes() for p in (run / 'mods').iterdir()}
                with self.assertRaises((ValueError, zipfile.BadZipFile)):
                    stage_ftb_successor(source, run)
                self.assertEqual({p.name: p.read_bytes() for p in (run / 'mods').iterdir()}, before)
