"""Bounded closed flat-world snapshots for the native steamer lifecycle control."""
import hashlib
import json
import os
from pathlib import Path
import re
from fixture_files import copy_owned

MARKER = 'steamer-world-snapshot.json'
EXPECTED = 'steamer-world-expected.nbt'
FILES = {EXPECTED, 'world/level.dat', 'world/region/r.0.0.mca'}


def digest(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def steamer_world_snapshot(source):
    source = Path(source).expanduser()
    if source.is_symlink():
        raise ValueError('Original owned steamer snapshot required')
    source = source.resolve(strict=True)
    marker = source / MARKER
    if marker.is_symlink() or not marker.is_file() or not 0 < marker.stat().st_size <= 65536:
        raise ValueError('Bounded closed steamer snapshot marker required')
    metadata = json.loads(marker.read_text())
    if (metadata.get('owner') != 'skyweave-steamer-world' or metadata.get('nativeClosed') is not True
            or metadata.get('nativePassed') is not True or type(metadata.get('writerPid')) is not int or metadata['writerPid'] <= 0
            or metadata.get('worldGenerator') != 'net.minecraft.world.level.levelgen.FlatLevelSource'
            or not isinstance(metadata.get('cohort'), dict) or set(metadata['cohort']) != {'runtimeSha256', 'dependencies', 'fixtureConfig'}
            or not re.fullmatch('[0-9a-f]{64}', str(metadata['cohort']['runtimeSha256']))
            or any(not isinstance(metadata['cohort'][name], dict) or not metadata['cohort'][name]
                   or any(not isinstance(key, str) or not re.fullmatch('[0-9a-f]{64}', str(value))
                          for key, value in metadata['cohort'][name].items()) for name in ['dependencies', 'fixtureConfig'])
            or not isinstance(metadata.get('files'), dict) or set(metadata['files']) != FILES):
        raise ValueError('Successful closed native steamer writer/cohort required')
    actual = set()
    for p in source.rglob('*'):
        if p.is_symlink():
            raise ValueError('Steamer snapshots refuse symlinks')
        if p.is_file():
            actual.add(p.relative_to(source).as_posix())
    if actual != FILES | {MARKER}:
        raise ValueError('Unexpected steamer snapshot members')
    for name, sha in metadata['files'].items():
        p = source / name
        if not p.is_file() or not 0 < p.stat().st_size <= (262144 if name == EXPECTED else 8 * 1024 * 1024) or not re.fullmatch('[0-9a-f]{64}', str(sha)) or digest(p) != sha:
            raise ValueError('Steamer snapshot member changed or exceeds bound')
    return source, metadata


def stage_steamer_world(source, metadata, run, cohort):
    source, checked = steamer_world_snapshot(source)
    if checked != metadata or metadata['cohort'] != cohort:
        raise ValueError('Steamer writer/reader identity or cohort differs')
    run = Path(run)
    if run.is_symlink() or not run.is_dir() or (run / 'probe-world').exists() or (run / EXPECTED).exists():
        raise ValueError('Fresh owned steamer fixture destination required')
    for name, sha in metadata['files'].items():
        target = run / (name.replace('world/', 'probe-world/', 1) if name.startswith('world/') else name)
        copy_owned(source / name, target, run)
        if digest(target) != sha:
            raise ValueError('Staged steamer snapshot digest differs')
    if steamer_world_snapshot(source)[1] != metadata:
        raise ValueError('Source steamer snapshot changed during staging')


def capture_steamer_world(run, output, cohort, proof, stop, native_pid, native_exit, minimum_free_bytes=0):
    run, output = Path(run), Path(output)
    if (native_exit != 0 or proof.get('passed') is not True or proof.get('writerFinalCargoVerified') is not True
            or proof.get('writerPlacedTimerArraysVerified') is not True or proof.get('normalStopWriterArmed') is not True
            or stop.get('passed') is not True or stop.get('stopObserverRetired') is not True or stop.get('writerPid') != native_pid
            or stop.get('worldGenerator') != 'net.minecraft.world.level.levelgen.FlatLevelSource' or stop.get('blocks') != 6):
        raise ValueError('Successful normal-stop native steamer writer required')
    sources = {EXPECTED: run / EXPECTED, 'world/level.dat': run / 'probe-world/level.dat', 'world/region/r.0.0.mca': run / 'probe-world/region/r.0.0.mca'}
    for name, p in sources.items():
        if p.is_symlink() or p.parent.is_symlink() or not p.is_file() or not 0 < p.stat().st_size <= (262144 if name == EXPECTED else 8 * 1024 * 1024):
            raise ValueError('Native steamer saved member exceeds bounded regular-file scope')
    if digest(sources[EXPECTED]) != stop.get('expectedSha256'):
        raise ValueError('Native normal-stop expected state changed')
    capacity = os.statvfs(output)
    if capacity.f_bavail * capacity.f_frsize < minimum_free_bytes + sum(p.stat().st_size for p in sources.values()):
        raise ValueError('Native steamer snapshot would consume the existing free-space reserve')
    target = output / 'steamer-world-snapshot'
    if target.exists():
        raise ValueError('Preserve existing closed steamer snapshot')
    target.mkdir()
    files = {}
    for name, p in sources.items():
        before = digest(p); copy_owned(p, target / name, target)
        if digest(p) != before or digest(target / name) != before:
            raise ValueError('Native closed steamer member changed during capture')
        files[name] = before
    metadata = {'owner': 'skyweave-steamer-world', 'nativeClosed': True, 'nativePassed': True, 'writerPid': native_pid,
                'worldGenerator': stop['worldGenerator'], 'cohort': cohort, 'files': files}
    (target / MARKER).write_text(json.dumps(metadata, indent=2) + '\n')
    steamer_world_snapshot(target)
    return target, metadata
