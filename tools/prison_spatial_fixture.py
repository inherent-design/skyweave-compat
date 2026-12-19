"""Closed native spatial worlds; source custody is independent of the legacy authored-kit schema."""
import json
import re
from pathlib import Path, PurePosixPath
from fixture_files import copy_owned
from prison_fixture import digest, versions

MARKER = 'prison-spatial-snapshot.json'
REQUIRED = {'expected.nbt', 'world/level.dat', 'world/data/skyweave_prison_nodes.dat',
            'world/dimensions/skyweave_prison/labyrinth/skyweave-prison-profile.sha256'}
TOTAL = 128 * 1024**2


def change_saved_offset(run):
    from prison_fixture import _change_saved_int
    return _change_saved_int(run, ('Data', 'WorldGenSettings', 'dimensions', 'skyweave_prison:labyrinth',
                                   'generator', 'profile', 'vertical_offset'), 0, 63)


def change_resource_offset(run, old, new):
    from prison_fixture import _change_resource
    return _change_resource(run, old, new, 'vertical_offset', 'skyweave_prison:spatial_labyrinth', 0, 64)


def finish_refusal(run, output, pid, source, protected, change, log):
    from prison_fixture import protected_files
    load_path = output / 'prison-spatial-load.json'
    load = json.loads(load_path.read_text()) if load_path.is_file() else {}
    proof_path = output / 'prison-spatial-proof.json'
    proof = json.loads(proof_path.read_text()) if proof_path.is_file() else {}
    result = {
        'nativeGuardObserved': 'Prison profile differs from its saved marker' in log and 'no terrain was converted' in log,
        'actualChangedOffsetObserved': load.get('pid') == pid and load.get('verticalOffset') == change['new']
            and load.get('provider') == 'skyweave_prison:spatial_labyrinth',
        'protectedFilesUnchanged': protected_files(run) == protected,
        'sourceSnapshotUnchanged': snapshot(source[0])[1] == source[1],
        'noActorChecks': not proof.get('checks'),
    }
    result['passed'] = all(result.values())
    return result


def members(root):
    result = {}
    for path in root.rglob('*'):
        if path.is_symlink():
            raise ValueError('Spatial snapshot refuses linked members')
        if not path.is_file() or path.relative_to(root).as_posix() == MARKER:
            continue
        name = path.relative_to(root).as_posix()
        if (not (name == 'expected.nbt' or name.startswith('world/')) or name == 'world/session.lock'
                or len(name) > 256 or '\\' in name or ':' in name
                or any(p in ('', '.', '..') for p in PurePosixPath(name).parts)
                or path.stat().st_size > 32*1024**2):
            raise ValueError('Invalid spatial snapshot member: ' + name)
        result[name] = path
    if (not REQUIRED <= result.keys() or len(result) > 512 or sum(p.stat().st_size for p in result.values()) > TOTAL
            or not any(re.fullmatch(r'world/dimensions/skyweave_prison/labyrinth/region/r\.-?[0-9]+\.-?[0-9]+\.mca', p)
                       for p in result)):
        raise ValueError('Incomplete or oversized spatial world snapshot')
    return result


def hashes(root):
    return {name: digest(path) for name, path in sorted(members(root).items())}


def snapshot(source):
    root = Path(source).resolve(strict=True)
    marker = root / MARKER
    if marker.is_symlink() or not marker.is_file() or marker.stat().st_size > 256*1024:
        raise ValueError('Bounded spatial snapshot marker required')
    value = json.loads(marker.read_text())
    if (not isinstance(value, dict) or set(value) != {'schema', 'writerPid', 'scene', 'cohort', 'files'}
            or type(value['schema']) is not int or value['schema'] != 1 or value['scene'] != 'spatial'
            or type(value['writerPid']) is not int or value['writerPid'] <= 0 or value['files'] != hashes(root)):
        raise ValueError('Spatial snapshot identity or native files differ')
    cohort = value['cohort']
    if (not isinstance(cohort, dict) or set(cohort) != {'runtime', 'dependencies'}
            or not isinstance(cohort['runtime'], str) or not re.fullmatch('[0-9a-f]{64}', cohort['runtime'])
            or not isinstance(cohort['dependencies'], dict) or len(cohort['dependencies']) > 512
            or any(not isinstance(k, str) or not 1 <= len(k) <= 256 or not isinstance(v, str)
                   or not re.fullmatch('[0-9a-f]{64}', v) for k, v in cohort['dependencies'].items())):
        raise ValueError('Spatial snapshot cohort is invalid')
    return root, value


def stage(root, metadata, run, cohort):
    if snapshot(root)[1] != metadata or metadata['cohort'] != cohort:
        raise ValueError('Spatial reopen requires its exact unchanged native cohort')
    if (run / 'probe-world').exists() or (run / 'prison-spatial-expected.nbt').exists():
        raise ValueError('Spatial reopen destination must be fresh')
    for name, source in members(root).items():
        target = run / ('prison-spatial-expected.nbt' if name == 'expected.nbt'
                        else 'probe-world/' + name.removeprefix('world/'))
        copy_owned(source, target, run)


def capture(run, output, cohort, proof, pid, returncode, minimum_free_bytes=0):
    if (returncode != 0 or proof.get('passed') is not True or proof.get('actualServerStopped') is not True
            or proof.get('writerPid') != pid or proof.get('mode') != 'write'):
        raise ValueError('Spatial capture needs its successful normally stopped native writer')
    custody = json.loads((run / 'owned-startup-fixture.json').read_text())
    if (custody.get('owner') != 'startup_probe.py' or custody.get('artifactSha256') != cohort['runtime']
            or Path(custody.get('output', '')).resolve() != output.resolve()):
        raise ValueError('Spatial writer custody differs')
    if minimum_free_bytes:
        import shutil
        if shutil.disk_usage(output).free < minimum_free_bytes:
            raise ValueError('Spatial snapshot capacity reserve is unavailable')
    target = output / 'spatial-snapshot'
    if target.exists():
        raise ValueError('Retained spatial snapshot already exists')
    world = run / 'probe-world'
    candidates = []
    for path in world.rglob('*'):
        if path.is_symlink():
            raise ValueError('Native spatial world contains a link')
        if path.is_file() and path.relative_to(world).as_posix() != 'session.lock':
            candidates.append((path, 'world/' + path.relative_to(world).as_posix()))
    candidates.append((run / 'prison-spatial-expected.nbt', 'expected.nbt'))
    if (len(candidates) > 512 or any(not p.is_file() or p.stat().st_size > 32*1024**2 for p, _ in candidates)
            or sum(p.stat().st_size for p, _ in candidates) > TOTAL):
        raise ValueError('Native spatial writer files exceed snapshot bounds')
    target.mkdir()
    for source, name in candidates:
        copy_owned(source, target / name, target)
    value = {'schema': 1, 'writerPid': pid, 'scene': 'spatial', 'cohort': cohort, 'files': hashes(target)}
    (target / MARKER).write_text(json.dumps(value, indent=2) + '\n')
    if snapshot(target)[1] != value:
        raise ValueError('Captured spatial snapshot failed readback')
    return target, value


def finish(run, output, cohort, pid, returncode, source=None, minimum_free_bytes=0):
    path = output / 'prison-spatial-proof.json'
    proof = json.loads(path.read_text()) if path.is_file() else {'passed': False, 'error': 'No native spatial proof'}
    count = proof.get('chunkCount')
    passed = (returncode == 0 and proof.get('passed') is True and proof.get('actualServerStopped') is True
              and proof.get('writerPid') == pid and type(count) is int and 8 <= count <= 64
              and proof.get('cellsCompared') == count * 65536)
    result = {'proof': proof, 'passed': passed}
    if not passed:
        return result
    try:
        if source:
            root, metadata = source
            if (proof.get('mode') != 'read' or proof.get('sourceWriterPid') != metadata['writerPid']
                    or pid == metadata['writerPid'] or proof.get('nativeNoiseChunks') != 0
                    or snapshot(root)[1] != metadata or metadata['cohort'] != cohort):
                raise ValueError('Spatial reader source, fresh JVM, or no-regeneration proof differs')
            result['sourceUnchanged'] = True
        else:
            target, metadata = capture(run, output, cohort, proof, pid, returncode, minimum_free_bytes)
            result['snapshot'] = {'path': str(target), 'metadata': metadata}
    except (ValueError, OSError) as failure:
        result['passed'] = False
        result['snapshotError'] = str(failure)
    return result
