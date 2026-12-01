"""Closed task-owned flat-world snapshots for the Backpack persistence fixture."""
import hashlib
import json
from pathlib import Path, PurePosixPath
import re
from fixture_files import copy_owned

MARKER = 'backpack-cold-snapshot.json'
EXPECTED = 'backpack-cold-expected.nbt'
MAX_FILES = 4096
MAX_BYTES = 256 * 1024 * 1024


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def members(root, excluded=()):
    if root.is_symlink() or not root.is_dir():
        raise ValueError('Original Backpack fixture directory required')
    result = {}; size = 0
    for path in sorted(root.rglob('*')):
        if path.is_symlink():
            raise ValueError('Backpack fixture snapshots refuse symlinks')
        if not path.is_file():
            continue
        name = path.relative_to(root).as_posix()
        if name in excluded:
            continue
        size += path.stat().st_size
        if len(result) >= MAX_FILES or size > MAX_BYTES:
            raise ValueError('Backpack flat fixture exceeds 4096 files or 256 MiB')
        result[name] = path
    return result


def backpack_cold_snapshot(source):
    source = Path(source).expanduser()
    if source.is_symlink():
        raise ValueError('Original Backpack fixture snapshot root required')
    source = source.resolve(strict=True)
    marker = source / MARKER
    if marker.is_symlink() or not marker.is_file() or not 0 < marker.stat().st_size <= 1024 * 1024:
        raise ValueError('Bounded closed Backpack fixture marker required')
    metadata = json.loads(marker.read_text())
    if (not isinstance(metadata, dict) or metadata.get('owner') != 'skyweave-backpack-cold'
            or metadata.get('nativeClosed') is not True or metadata.get('nativePassed') is not True
            or type(metadata.get('writerPid')) is not int or metadata['writerPid'] <= 0
            or metadata.get('worldGenerator') != 'net.minecraft.world.level.levelgen.FlatLevelSource'
            or not isinstance(metadata.get('cohort'), dict)
            or not re.fullmatch('[0-9a-f]{64}', str(metadata['cohort'].get('runtimeSha256', '')))
            or not isinstance(metadata.get('files'), dict)):
        raise ValueError('Successful closed native Backpack writer identity required')
    files = metadata['files']
    if not {EXPECTED, 'world/level.dat', 'world/region/r.0.0.mca'} <= files.keys() or len(files) > MAX_FILES:
        raise ValueError('Complete Backpack expected payload and native flat chunk required')
    for name, sha in files.items():
        if not isinstance(name, str):
            raise ValueError('Invalid Backpack fixture snapshot member')
        path = PurePosixPath(name)
        if (str(path) != name or path.is_absolute() or '..' in path.parts
                or not (name == EXPECTED or path.parts[0] == 'world')
                or name == 'world/session.lock' or not re.fullmatch('[0-9a-f]{64}', str(sha))):
            raise ValueError('Invalid Backpack fixture snapshot member')
    actual = members(source, {MARKER})
    if actual.keys() != files.keys():
        raise ValueError('Backpack fixture snapshot member set differs')
    for name, path in actual.items():
        if digest(path) != files[name]:
            raise ValueError('Backpack fixture snapshot member digest changed: ' + name)
    return source, metadata


def stage_backpack_cold_snapshot(source, metadata, run, cohort):
    source, checked = backpack_cold_snapshot(source)
    if metadata != checked:
        raise ValueError('Backpack fixture identity changed before staging')
    run = Path(run)
    if metadata['cohort'] != cohort:
        raise ValueError('Backpack writer and reader cohorts must match')
    if run.is_symlink() or not run.is_dir():
        raise ValueError('Fresh owned Backpack fixture destination required')
    if (run / 'probe-world').exists() or (run / EXPECTED).exists():
        raise ValueError('Fresh owned Backpack fixture destination required')
    for name, sha in metadata['files'].items():
        target = run / ('probe-world/' + name[len('world/'):] if name.startswith('world/') else name)
        copy_owned(source / name, target, run)
        if digest(target) != sha:
            raise ValueError('Staged Backpack fixture member differs')
    if backpack_cold_snapshot(source)[1] != metadata:
        raise ValueError('Backpack source snapshot changed during staging')


def capture_backpack_cold_snapshot(run, output, cohort, proof, native_exit):
    run, output = Path(run), Path(output)
    if run.is_symlink() or output.is_symlink() or not run.is_dir() or not output.is_dir():
        raise ValueError('Owned native Backpack runtime and evidence directories required')
    if (native_exit != 0 or proof.get('mode') != 'write' or proof.get('passed') is not True
            or proof.get('stage') != 'await-normal-save-and-close' or type(proof.get('pid')) is not int
            or proof.get('worldGenerator') != 'net.minecraft.world.level.levelgen.FlatLevelSource'):
        raise ValueError('Completed closed native Backpack writer required')
    expected = run / EXPECTED
    if expected.is_symlink() or not expected.is_file() or digest(expected) != proof.get('expectedSha256'):
        raise ValueError('Native Backpack expected payload changed during shutdown')
    world = run / 'probe-world'
    sources = {'world/' + name: path for name, path in members(world, {'session.lock'}).items()}
    sources[EXPECTED] = expected
    if not {'world/level.dat', 'world/region/r.0.0.mca'} <= sources.keys():
        raise ValueError('Native Backpack writer did not save its flat chunk')
    target = output / 'backpack-world-snapshot'
    if target.exists():
        raise ValueError('Preserve the existing Backpack snapshot')
    target.mkdir()
    hashes = {}
    for name, path in sources.items():
        before = digest(path)
        copy_owned(path, target / name, target)
        if digest(path) != before or digest(target / name) != before:
            raise ValueError('Native Backpack closed member changed while capturing')
        hashes[name] = before
    metadata = {'owner': 'skyweave-backpack-cold', 'nativeClosed': True, 'nativePassed': True,
                'writerPid': proof['pid'], 'worldGenerator': proof['worldGenerator'], 'cohort': cohort,
                'files': hashes, 'excludedTransient': ['world/session.lock']}
    # Written last: a partial copy is not a completed or retryable snapshot.
    (target / MARKER).write_text(json.dumps(metadata, indent=2) + '\n')
    backpack_cold_snapshot(target)
    return target, metadata
