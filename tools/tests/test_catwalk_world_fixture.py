import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import catwalk_world_fixture as fixture


class CatwalkWorldFixtureTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.source = self.root/'source'; self.source.mkdir()
        self.cohort = {'runtime': 'a'*64, 'dependencies': {'probe.jar': 'b'*64, 'deco.jar': 'c'*64}}
        self.data = {'owner': 'skyweave-catwalk-world', 'nativeClosed': True, 'nativePassed': True,
                     'writerPid': 1234567, 'generator': 'net.minecraft.world.level.levelgen.FlatLevelSource',
                     'cohort': self.cohort, 'files': {}}
        for name in fixture.FILES:
            path = self.source/name; path.parent.mkdir(parents=True, exist_ok=True); path.write_bytes(name.encode())
            self.data['files'][name] = fixture.digest(path)
        self.save()
        self.dead = patch.object(fixture.os, 'kill', side_effect=ProcessLookupError)
        self.dead.start(); self.addCleanup(self.dead.stop)

    def save(self): (self.source/fixture.MARKER).write_text(json.dumps(self.data))

    def test_closed_source_stages_exactly_and_remains_unchanged(self):
        source, data = fixture.snapshot(self.source)
        run = self.root/'run'; run.mkdir()
        fixture.stage(source, data, run, self.cohort)
        self.assertTrue(fixture.unchanged_chunks(run, data))
        self.assertEqual(fixture.snapshot(source)[1], data)
        with self.assertRaises(ValueError): fixture.stage(source, data, run, self.cohort)

    def test_changed_bytes_unknown_files_and_links_refuse(self):
        for kind in ['bytes', 'foreign', 'link']:
            with self.subTest(kind=kind):
                path = self.source/('catwalk-world-expected.nbt' if kind == 'bytes' else 'extra')
                if kind == 'link': path.symlink_to(self.source/'world/level.dat')
                else: path.write_text('changed')
                with self.assertRaises(ValueError): fixture.snapshot(self.source)
                path.unlink()
                if kind == 'bytes': path.write_bytes(path.name.encode())

    def test_live_writer_refuses(self):
        with patch.object(fixture.os, 'kill', return_value=None):
            with self.assertRaises(ValueError): fixture.snapshot(self.source)

    def test_success_generator_and_cohort_are_required(self):
        for key, value in [('nativePassed', False), ('nativeClosed', False), ('writerPid', True), ('generator', 'other'), ('cohort', {})]:
            original = self.data[key]; self.data[key] = value; self.save()
            with self.assertRaises(ValueError): fixture.snapshot(self.source)
            self.data[key] = original
        self.save()

    def test_refusal_allows_missing_providers_but_not_replacements_or_runtime_changes(self):
        for cohort, allowed in [({'runtime': 'a'*64, 'dependencies': {'probe.jar': 'b'*64}}, True),
                                ({'runtime': 'a'*64, 'dependencies': {'probe.jar': 'd'*64}}, False),
                                ({'runtime': 'e'*64, 'dependencies': self.cohort['dependencies']}, False)]:
            run = self.root/str(len(list(self.root.iterdir()))); run.mkdir()
            if allowed: fixture.stage(self.source, self.data, run, cohort, refusal=True)
            else:
                with self.assertRaises(ValueError): fixture.stage(self.source, self.data, run, cohort, refusal=True)
        run = self.root/'normal'; run.mkdir()
        with self.assertRaises(ValueError): fixture.stage(self.source, self.data, run, {'runtime': 'a'*64, 'dependencies': {'probe.jar': 'b'*64}})

    def test_refusal_requires_exact_guard_before_levels_and_unchanged_content(self):
        log = ('Catwalk bridge save admission refused: '
               'Restore the recorded content cohort and startup choice; no blocks or items were converted. '
               'ServerLifecycleHooks.handleServerAboutToStart')
        self.assertTrue(fixture.refused_before_levels(log, False, False, True, True))
        for arguments in [(log, True, False, True, True), (log, False, True, True, True),
                          (log, False, False, False, True), (log, False, False, True, False),
                          ('other init failure', False, False, True, True),
                          (log+'Preparing level "probe-world"', False, False, True, True)]:
            self.assertFalse(fixture.refused_before_levels(*arguments))

    def test_marker_and_member_bounds(self):
        path = self.source/'world/skyweave-catwalk-bridge.json'; path.write_bytes(b'x'*4097)
        self.data['files']['world/skyweave-catwalk-bridge.json'] = fixture.digest(path); self.save()
        with self.assertRaises(ValueError): fixture.snapshot(self.source)


if __name__ == '__main__': unittest.main()
