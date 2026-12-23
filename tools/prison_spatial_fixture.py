"""Closed native spatial worlds; source custody is independent of the legacy authored-kit schema."""
import json
import re
from pathlib import Path, PurePosixPath
from fixture_files import copy_owned
from prison_fixture import digest, versions
import prison_courts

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
    if not isinstance(value, dict) or type(value.get('schema')) is not int or value['schema'] not in (1, 2):
        raise ValueError('Unsupported spatial snapshot schema')
    courts = value['schema'] == 2
    keys = {'schema', 'writerPid', 'scene', 'cohort', 'files'}
    if courts:
        keys.add('courtWitness')
        if not isinstance(value.get('courtWitness'), str) or not re.fullmatch('[0-9a-f]{64}', value['courtWitness']):
            raise ValueError('Missing closed court witness')
    if (set(value) != keys or value['scene'] != 'spatial'
            or type(value['writerPid']) is not int or value['writerPid'] <= 0 or value['files'] != hashes(root)):
        raise ValueError('Spatial snapshot identity or native files differ')
    cohort = value['cohort']
    fields = {'runtime', 'dependencies'}
    if courts:
        fields.add('courts')
    if (not isinstance(cohort, dict) or set(cohort) != fields
            or not isinstance(cohort['runtime'], str) or not re.fullmatch('[0-9a-f]{64}', cohort['runtime'])
            or not isinstance(cohort['dependencies'], dict) or len(cohort['dependencies']) > 512
            or any(not isinstance(k, str) or not 1 <= len(k) <= 256 or not isinstance(v, str)
                   or not re.fullmatch('[0-9a-f]{64}', v) for k, v in cohort['dependencies'].items())):
        raise ValueError('Spatial snapshot cohort is invalid')
    if courts:
        spec = cohort['courts']
        if (not isinstance(spec, dict) or set(spec) not in ({'seed', 'configSha256'},
                                                          {'seed', 'configSha256', 'constructionVersion'},
                                                          {'seed', 'configSha256', 'constructionVersion', 'costs'},
                                                          {'seed', 'configSha256', 'constructionVersion', 'doors'})
                or 'doors' in spec and (spec['doors'] is not True or spec['constructionVersion'] not in (7, 8))
                or 'costs' in spec and (spec['costs'] is not True or spec['constructionVersion'] not in (7, 8))
                or 'constructionVersion' in spec and (type(spec['constructionVersion']) is not int
                                                       or spec['constructionVersion'] not in (5, 6, 7, 8))
                or type(spec['seed']) is not int or not -(2**63) <= spec['seed'] < 2**63
                or not isinstance(spec['configSha256'], str) or not re.fullmatch('[0-9a-f]{64}', spec['configSha256'])):
            raise ValueError('Invalid court seed or configuration')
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
        if digest(target) != metadata['files'][name]:
            raise ValueError('Staged spatial file differs from its closed snapshot: ' + name)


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
    witness = None
    if 'courts' in cohort:
        spec = cohort['courts']
        witness = prison_courts.witness(run, output, proof, pid, spec['seed'], False,
                                        spec.get('constructionVersion', 4), spec.get('costs', False),
                                        doors=spec.get('doors', False))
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
    if witness:
        value.update(schema=2, courtWitness=witness)
    (target / MARKER).write_text(json.dumps(value, indent=2) + '\n')
    if snapshot(target)[1] != value:
        raise ValueError('Captured spatial snapshot failed readback')
    return target, value


def finish(run, output, cohort, pid, returncode, source=None, minimum_free_bytes=0):
    path = output / 'prison-spatial-proof.json'
    if path.is_symlink() or not path.is_file() or path.stat().st_size > 4 * 1024**2:
        return {'passed': False, 'error': 'Missing or oversized native spatial proof'}
    try:
        proof = json.loads(path.read_text())
    except (OSError, ValueError) as failure:
        return {'passed': False, 'error': 'Unreadable native spatial proof: ' + str(failure)}
    if not isinstance(proof, dict):
        return {'passed': False, 'error': 'Invalid native spatial proof'}
    count = proof.get('chunkCount')
    # Only the full island fixture has the 160-chunk court observer and
    # matching witness checks. Legacy standalone snapshots remain capped at 64.
    limit = 160 if 'courts' in cohort else 64
    passed = (returncode == 0 and proof.get('passed') is True and proof.get('actualServerStopped') is True
              and type(proof.get('writerPid')) is int and proof['writerPid'] == pid
              and type(count) is int and 8 <= count <= limit
              and type(proof.get('cellsCompared')) is int and proof['cellsCompared'] == count * 65536)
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
            if 'courts' in cohort:
                expected = run / 'prison-spatial-expected.nbt'
                if expected.is_symlink() or digest(expected) != metadata['files']['expected.nbt']:
                    raise ValueError('Reader expected body records changed')
                spec = cohort['courts']
                witness = prison_courts.witness(run, output, proof, pid, spec['seed'], True,
                                                spec.get('constructionVersion', 4), spec.get('costs', False),
                                                doors=spec.get('doors', False))
                if witness != metadata.get('courtWitness'):
                    raise ValueError('Reader court paths, profile, socket or selected chunks changed')
            result['sourceUnchanged'] = True
        else:
            target, metadata = capture(run, output, cohort, proof, pid, returncode, minimum_free_bytes)
            result['snapshot'] = {'path': str(target), 'metadata': metadata}
    except (ValueError, OSError) as failure:
        result['passed'] = False
        result['snapshotError'] = str(failure)
    return result
