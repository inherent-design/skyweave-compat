"""Exercise release history against real temporary Git repositories and pinned git-cliff."""
import shutil
import importlib.util
import os
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


class ChangelogTest(unittest.TestCase):
    def setUp(self):
        self.temporary = tempfile.TemporaryDirectory(prefix='compat-changelog-')
        self.addCleanup(self.temporary.cleanup)
        self.root = Path(self.temporary.name)
        self.timestamp = 1577836800
        shutil.copy2(ROOT / 'cliff.toml', self.root / 'cliff.toml')
        self.git('init', '-q')
        self.commit('feat: published baseline')
        self.git('tag', 'v0.1.0')

    def git(self, *args):
        return subprocess.run(['git', *args], cwd=self.root, check=True, capture_output=True)

    def commit(self, message):
        self.git('add', '.')
        self.timestamp += 1
        date = f'{self.timestamp} +0000'
        subprocess.run(['git', '-c', 'user.name=Fixture', '-c', 'user.email=fixture@example.invalid',
                        'commit', '--allow-empty', '-qm', message], cwd=self.root, check=True,
                       capture_output=True, env={**os.environ, 'GIT_AUTHOR_DATE': date,
                                                 'GIT_COMMITTER_DATE': date})

    def cliff(self, *args):
        return subprocess.run(['git-cliff', '--config', 'cliff.toml', '--offline', '--no-exec', *args],
                              cwd=self.root, text=True, encoding='utf-8', capture_output=True,
                              env={**os.environ, 'GIT_CLIFF__GIT__REQUIRE_CONVENTIONAL': 'true'})

    def test_supported_types_and_release_preparation(self):
        for kind in ('feat', 'fix', 'perf', 'refactor', 'docs', 'build', 'ci', 'test', 'style', 'chore', 'revert'):
            self.commit(f'{kind}(fixture): accepted {kind} change')
        self.commit('chore(release): internal preparation')
        result = self.cliff('--unreleased', '--strip', 'all')
        self.assertEqual(0, result.returncode, result.stderr)
        for kind in ('feat', 'fix', 'perf', 'refactor', 'docs', 'build', 'ci', 'test', 'style', 'chore', 'revert'):
            self.assertIn(f'Accepted {kind} change', result.stdout)
        self.assertNotIn('Internal preparation', result.stdout)
        self.assertLess(result.stdout.index('### Features'), result.stdout.index('### Fixes'))

    def test_rejects_unclassified_commit(self):
        self.commit('unclassified release change')
        result = self.cliff('--unreleased', '--strip', 'all')
        self.assertNotEqual(0, result.returncode)

    def test_rejects_new_unsupported_conventional_type(self):
        self.commit('merge(runtime): unsupported manual type')
        self.assertNotEqual(0, self.cliff('--unreleased', '--strip', 'all').returncode)

    def test_rejects_malformed_supported_type(self):
        self.commit('fix:')
        self.assertNotEqual(0, self.cliff('--unreleased', '--strip', 'all').returncode)

    def test_breaking_changes_survive_filtering(self):
        self.commit('fix(api)!: new required domain')
        self.commit('chore(release): incompatible preparation\n\nBREAKING CHANGE: retained migration obligation')
        result = self.cliff('--unreleased', '--strip', 'all')
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn('[breaking] New required domain', result.stdout)
        self.assertIn('[breaking] Incompatible preparation', result.stdout)

    def test_prepend_preserves_published_section_exactly(self):
        historical = '## v0.1.0 · 2020-01-01\n\nPublished bytes, punctuation, and old links stay exact.\n'
        path = self.root / 'CHANGELOG.md'
        path.write_text('# Changelog\n\n<!-- git-cliff: end of header -->\n\n' + historical,
                        encoding='utf-8', newline='\n')
        self.commit('fix(config): retain an existing draft')
        result = self.cliff('--tag', 'v0.2.0', 'v0.1.0..HEAD', '--prepend', 'CHANGELOG.md')
        self.assertEqual(0, result.returncode, result.stderr)
        actual_bytes = path.read_bytes()
        self.assertTrue(actual_bytes.endswith(historical.encode('utf-8')), actual_bytes)
        actual = actual_bytes.decode('utf-8')
        self.assertEqual(1, actual.count('## 0.2.0'))
        self.assertNotIn('## 0.1.0\n', actual)
        self.assertIn('Retain an existing draft', actual)

    def test_current_tag_body_excludes_other_releases(self):
        self.commit('fix(audio): current tag change')
        self.git('tag', 'v0.2.0')
        self.commit('feat(editor): later unreleased change')
        self.git('checkout', '--detach', '-q', 'v0.2.0')
        result = self.cliff('--current', '--strip', 'all')
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn('Current tag change', result.stdout)
        self.assertNotIn('Published baseline', result.stdout)
        self.assertNotIn('Later unreleased change', result.stdout)

    def test_current_tag_after_annotated_published_release(self):
        self.commit('fix(audio): old single digit release')
        self.git('-c', 'user.name=Fixture', '-c', 'user.email=fixture@example.invalid',
                 'tag', '-a', 'v0.9.0', '-m', 'Older published release')
        self.commit('fix(audio): already published repair')
        self.git('-c', 'user.name=Fixture', '-c', 'user.email=fixture@example.invalid',
                 'tag', '-a', 'v0.46.0', '-m', 'Published release')
        self.commit('fix(config): current candidate repair')
        self.git('tag', 'v0.46.2')
        result = self.cliff('--current', '--strip', 'all')
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn('Current candidate repair', result.stdout)
        self.assertNotIn('Already published repair', result.stdout)
        self.assertEqual(['## 0.46.2'], [line for line in result.stdout.splitlines()
                                      if line.startswith('## ')])

    def test_normal_merge_is_allowed_and_keeps_branch_changes(self):
        branch = subprocess.check_output(['git', 'branch', '--show-current'], cwd=self.root, text=True).strip()
        self.git('checkout', '-qb', 'fixture-side')
        self.commit('fix(config): branch change')
        self.git('checkout', '-q', branch)
        self.commit('docs: main change')
        self.git('-c', 'user.name=Fixture', '-c', 'user.email=fixture@example.invalid',
                 'merge', '--no-ff', '-qm', 'Merge fixture-side', 'fixture-side')
        result = self.cliff('--unreleased', '--strip', 'all')
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn('Branch change', result.stdout)
        self.assertIn('Main change', result.stdout)
        self.assertNotIn('Merge fixture-side', result.stdout)

    def test_release_tool_uses_current_tag_commits(self):
        self.commit('fix(editor): retain the selected draft')
        self.git('tag', 'v0.2.0')
        specification = importlib.util.spec_from_file_location('fixture_release', ROOT / 'tools/release.py')
        module = importlib.util.module_from_spec(specification)
        specification.loader.exec_module(module)
        notes = module.release_notes(self.root).read_text()
        self.assertIn('Retain the selected draft', notes)
        self.assertNotIn('Published baseline', notes)
