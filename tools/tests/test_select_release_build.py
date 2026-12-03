import copy
import sys
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import select_release_build as selection


class CheckedReleaseBuildTest(unittest.TestCase):
    def setUp(self):
        self.repository = 'example/compat'
        self.sha = 'a' * 40
        self.run = dict(id=42, run_attempt=1, head_sha=self.sha, head_branch='main', event='push',
                        status='completed', conclusion='success',
                        head_repository=dict(full_name=self.repository))
        self.artifacts = dict(artifacts=[dict(id=index, name=f'build-{runner}', expired=False)
                                        for index, runner in enumerate(selection.RUNNERS, 1)])

    def test_selects_exact_checked_main_run_before_any_artifact_download(self):
        with patch.object(selection, 'api', side_effect=[dict(workflow_runs=[dict(id=42)]),
                                                       self.run, self.artifacts, self.run]) as request:
            self.assertEqual((42, (1, 2, 3)), selection.select_build(self.repository, self.sha))
        self.assertIn('head_sha=' + self.sha, request.call_args_list[0].args)
        self.assertEqual((f'repos/{self.repository}/actions/runs/42',), request.call_args_list[1].args)
        self.assertEqual((f'repos/{self.repository}/actions/runs/42/artifacts?per_page=100',), request.call_args_list[2].args)
        self.assertEqual(request.call_args_list[1], request.call_args_list[3], 'Recheck the successful attempt before exporting artifact IDs')

    def test_rejects_foreign_commit_branch_event_and_incomplete_or_failed_checks(self):
        for key, value in [('head_sha', 'b' * 40), ('head_branch', 'other'), ('event', 'pull_request'),
                           ('event', 'workflow_dispatch'), ('status', 'in_progress'),
                           ('conclusion', 'failure'), ('conclusion', 'cancelled'),
                           ('head_repository', dict(full_name='foreign/compat'))]:
            with self.subTest(key=key, value=value):
                run = dict(self.run, **{key: value})
                with patch.object(selection, 'api', side_effect=[dict(workflow_runs=[dict(id=42)]), run]) as request:
                    with self.assertRaises(ValueError):
                        selection.select_build(self.repository, self.sha)
                    self.assertEqual(2, request.call_count, 'Unqualified sources must not reach artifact selection')

    def test_missing_checked_run_does_not_fall_back_to_another_commit_or_rebuild(self):
        with patch.object(selection, 'api', return_value=dict(workflow_runs=[])) as request:
            with self.assertRaisesRegex(ValueError, 'Finish or rerun its Main checks'):
                selection.select_build(self.repository, self.sha)
            request.assert_called_once()

    def test_rejects_missing_expired_or_duplicate_build_artifacts(self):
        missing = copy.deepcopy(self.artifacts); missing['artifacts'].pop()
        expired = copy.deepcopy(self.artifacts); expired['artifacts'][0]['expired'] = True
        duplicate = copy.deepcopy(self.artifacts); duplicate['artifacts'].append(duplicate['artifacts'][0])
        for payload in [missing, expired, duplicate]:
            with self.subTest(payload=payload), self.assertRaisesRegex(ValueError, 'missing, expired, or ambiguous'):
                selection.require_artifacts(payload)

    def test_allows_other_artifact_roles_without_substituting_them_for_builds(self):
        payload = copy.deepcopy(self.artifacts)
        payload['artifacts'].append(dict(name='other-report', expired=True))
        selection.require_artifacts(payload)
        payload['artifacts'].pop(0)
        with self.assertRaises(ValueError):
            selection.require_artifacts(payload)

    def test_rejects_malformed_or_changed_run_identity(self):
        for invalid in [None, False, '42', 0, -1]:
            with self.subTest(invalid=invalid), self.assertRaises(ValueError):
                selection.require_main_run(dict(self.run, id=invalid), self.repository, self.sha)
        with patch.object(selection, 'api', side_effect=[dict(workflow_runs=[dict(id=42)]), dict(self.run, id=43)]):
            with self.assertRaisesRegex(ValueError, 'identity changed'):
                selection.select_build(self.repository, self.sha)

    def test_refuses_short_shas_and_invalid_repository_before_network(self):
        for repository, sha in [(self.repository, 'main'), (self.repository, 'a' * 7), ('other/repo/extra', self.sha)]:
            with self.subTest(repository=repository, sha=sha), patch.object(selection, 'api') as request:
                with self.assertRaises(ValueError):
                    selection.select_build(repository, sha)
                request.assert_not_called()

    def test_rejects_rerun_or_lost_success_during_selection(self):
        for changed in [dict(self.run, run_attempt=2), dict(self.run, status='in_progress'),
                        dict(self.run, conclusion='failure')]:
            with self.subTest(changed=changed), patch.object(selection, 'api', side_effect=[
                    dict(workflow_runs=[dict(id=42)]), self.run, self.artifacts, changed]):
                with self.assertRaises(ValueError):
                    selection.select_build(self.repository, self.sha)

    def test_rejects_missing_or_reused_artifact_identity(self):
        for invalid in [None, False, '1', 0, -1, 2]:
            payload = copy.deepcopy(self.artifacts)
            payload['artifacts'][0]['id'] = invalid
            with self.subTest(invalid=invalid), self.assertRaisesRegex(ValueError, 'immutable identities'):
                selection.require_artifacts(payload)


if __name__ == '__main__':
    unittest.main()
