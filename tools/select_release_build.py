"""Select successful Main checks and retained artifacts for the exact release commit."""
import argparse
import json
import re
import subprocess
from pathlib import Path

from release import RUNNERS


def api(*arguments):
    return json.loads(subprocess.check_output(['gh', 'api', *arguments], text=True))


def require_main_run(run, repository, sha):
    expected = dict(head_sha=sha, head_branch='main', event='push',
                    status='completed', conclusion='success')
    if (not isinstance(run, dict)
            or any(run.get(key) != value for key, value in expected.items())
            or not isinstance(run.get('head_repository'), dict)
            or run['head_repository'].get('full_name') != repository
            or type(run.get('id')) is not int or run['id'] <= 0
            or type(run.get('run_attempt')) is not int or run['run_attempt'] <= 0):
        raise ValueError('Release requires successful Main push checks from this repository for the exact tag commit.')
    return run['id']


def require_artifacts(payload):
    if (not isinstance(payload, dict) or not isinstance(payload.get('artifacts'), list)
            or not all(isinstance(row, dict) for row in payload['artifacts'])):
        raise ValueError('The checked build artifact inventory is unavailable.')
    required = {f'build-{runner}' for runner in RUNNERS}
    selected = [row for row in payload['artifacts'] if row.get('name') in required]
    if (sorted(row['name'] for row in selected) != sorted(required)
            or any(row.get('expired') is not False for row in selected)):
        raise ValueError('Checked build artifacts are missing, expired, or ambiguous. Rerun the Main checks, then this release workflow.')
    ids = [row.get('id') for row in selected]
    if any(type(value) is not int or value <= 0 for value in ids) or len(set(ids)) != len(ids):
        raise ValueError('Checked build artifacts need distinct immutable identities.')
    by_name = {row['name']: row['id'] for row in selected}
    return tuple(by_name[f'build-{runner}'] for runner in RUNNERS)


def select_build(repository, sha):
    if not re.fullmatch(r'[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+', repository) or not re.fullmatch(r'[0-9a-f]{40}', sha):
        raise ValueError('Select a repository and full commit SHA, not a branch or version label.')
    listing = api('--method', 'GET', f'repos/{repository}/actions/workflows/build.yml/runs',
                  '-f', 'branch=main', '-f', 'event=push', '-f', 'status=success',
                  '-f', f'head_sha={sha}', '-F', 'per_page=100')
    runs = listing.get('workflow_runs') if isinstance(listing, dict) else None
    if not isinstance(runs, list) or not runs or not isinstance(runs[0], dict):
        raise ValueError('No successful Main push checks for this exact commit. Finish or rerun its Main checks, then rerun this release workflow.')
    run_id = runs[0].get('id')
    if type(run_id) is not int or run_id <= 0:
        raise ValueError('The checked Main run has no valid identity.')
    run = api(f'repos/{repository}/actions/runs/{run_id}')
    if require_main_run(run, repository, sha) != run_id:
        raise ValueError('The checked Main run identity changed during selection.')
    artifact_ids = require_artifacts(api(f'repos/{repository}/actions/runs/{run_id}/artifacts?per_page=100'))
    after = api(f'repos/{repository}/actions/runs/{run_id}')
    if (require_main_run(after, repository, sha) != run_id
            or after['run_attempt'] != run['run_attempt']):
        raise ValueError('Main checks changed during artifact selection. Let them settle, then rerun this release workflow.')
    return run_id, artifact_ids


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--repository', required=True)
    parser.add_argument('--sha', required=True)
    parser.add_argument('--output', type=Path, required=True, help='The current GitHub step output file')
    args = parser.parse_args()
    try:
        run_id, artifact_ids = select_build(args.repository, args.sha)
    except (ValueError, subprocess.CalledProcessError) as failure:
        parser.exit(1, f'Cannot select checked release inputs: {failure}\n')
    with args.output.open('a', encoding='utf-8') as output:
        output.write(f'run-id={run_id}\n')
        output.write('artifact-ids=' + ','.join(map(str, artifact_ids)) + '\n')
    print(f'Selected Main checks https://github.com/{args.repository}/actions/runs/{run_id} at {args.sha}')


if __name__ == '__main__':
    main()
