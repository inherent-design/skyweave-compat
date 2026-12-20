"""One closed, bounded native catwalk chunk; never a personal-world input."""
import hashlib
import json
import os
import re
import shutil
from pathlib import Path
from fixture_files import copy_owned

MARKER = 'catwalk-world-snapshot.json'
FILES = {'catwalk-world-expected.nbt': 262144, 'world/level.dat': 8*1024*1024,
         'world/region/r.0.0.mca': 8*1024*1024, 'world/skyweave-catwalk-bridge.json': 4096}


def digest(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def snapshot(source):
    source = Path(source).expanduser()
    if source.is_symlink():
        raise ValueError('Original closed catwalk snapshot required')
    source = source.resolve(strict=True)
    marker = source / MARKER
    if marker.is_symlink() or not marker.is_file() or not 0 < marker.stat().st_size <= 65536:
        raise ValueError('Bounded catwalk snapshot marker required')
    data = json.loads(marker.read_text())
    if (data.get('owner') != 'skyweave-catwalk-world' or data.get('nativeClosed') is not True
            or data.get('nativePassed') is not True or type(data.get('writerPid')) is not int or data['writerPid'] <= 0
            or data.get('generator') != 'net.minecraft.world.level.levelgen.FlatLevelSource'
            or not isinstance(data.get('files'), dict) or data['files'].keys() != FILES.keys()
            or not isinstance(data.get('cohort'), dict) or set(data['cohort']) != {'runtime', 'dependencies'}
            or not re.fullmatch('[0-9a-f]{64}', str(data['cohort']['runtime']))
            or not isinstance(data['cohort']['dependencies'], dict) or not data['cohort']['dependencies']
            or any(not isinstance(k, str) or not re.fullmatch('[0-9a-f]{64}', str(v)) for k, v in data['cohort']['dependencies'].items())):
        raise ValueError('Successful closed native catwalk writer required')
    try:
        os.kill(data['writerPid'], 0)
    except ProcessLookupError:
        pass
    else:
        raise ValueError('Recorded catwalk writer PID is still present')
    actual = set()
    for path in source.rglob('*'):
        if path.is_symlink():
            raise ValueError('Catwalk snapshots refuse symlinks')
        if path.is_file(): actual.add(path.relative_to(source).as_posix())
    if actual != set(FILES) | {MARKER}:
        raise ValueError('Unexpected catwalk snapshot member')
    for name, limit in FILES.items():
        path = source / name
        if not path.is_file() or not 0 < path.stat().st_size <= limit or digest(path) != data['files'][name]:
            raise ValueError('Catwalk snapshot member changed or exceeds bound')
    return source, data


def capture(run, output, cohort, proof, native_pid, native_exit, minimum_free_bytes=0):
    if native_exit != 0 or proof.get('passed') is not True or proof.get('worldWriter') is not True or proof.get('writerPid') != native_pid or proof.get('worldBlocks') != 18:
        raise ValueError('Successful normal-stop catwalk writer required')
    target = Path(output) / 'catwalk-world-snapshot'
    if target.exists(): raise ValueError('Preserve existing catwalk snapshot')
    if shutil.disk_usage(output).free < minimum_free_bytes + sum(FILES.values()):
        raise ValueError('Catwalk capture would consume the free-space reserve')
    target.mkdir()
    files = {}
    for name, limit in FILES.items():
        path = Path(run) / name.replace('world/', 'probe-world/', 1)
        if path.is_symlink() or path.parent.is_symlink() or not path.is_file() or not 0 < path.stat().st_size <= limit:
            raise ValueError('Catwalk writer file exceeds closed capture scope')
        before = digest(path); copy_owned(path, target/name, target)
        if digest(path) != before or digest(target/name) != before: raise ValueError('Closed catwalk file changed during capture')
        files[name] = before
    data = {'owner': 'skyweave-catwalk-world', 'nativeClosed': True, 'nativePassed': True, 'writerPid': native_pid,
            'generator': proof['generator'], 'cohort': cohort, 'files': files}
    (target/MARKER).write_text(json.dumps(data, indent=2)+'\n')
    return snapshot(target)


def stage(source, data, run, cohort, refusal=False):
    source, checked = snapshot(source)
    previous = data['cohort']
    if checked != data or previous.get('runtime') != cohort.get('runtime'):
        raise ValueError('Catwalk snapshot/runtime changed')
    if (cohort != previous and not (refusal and all(previous['dependencies'].get(key) == value for key, value in cohort['dependencies'].items()))):
        raise ValueError('Catwalk writer/reader cohort differs')
    for name, sha in data['files'].items():
        target = Path(run) / name.replace('world/', 'probe-world/', 1)
        if target.exists(): raise ValueError('Fresh catwalk fixture destination required')
        copy_owned(source/name, target, run)
        if digest(target) != sha: raise ValueError('Staged catwalk member changed')
    if snapshot(source)[1] != data: raise ValueError('Source catwalk snapshot changed during staging')


def unchanged_chunks(run, data):
    return all(digest(Path(run)/name.replace('world/', 'probe-world/', 1)) == sha
               for name, sha in data['files'].items() if name != 'world/level.dat')


def refused_before_levels(log, proof_exists, implementation_loaded, chunks_unchanged, source_unchanged):
    # Native Minecraft can return process status zero after an initServer exception.
    # Require the actual selected guard and unchanged content, never an exit-code guess.
    return (not proof_exists and not implementation_loaded and chunks_unchanged and source_unchanged
            and 'Catwalk bridge save admission refused:' in log
            and 'Restore the recorded content cohort and startup choice; no blocks or items were converted.' in log
            and 'ServerLifecycleHooks.handleServerAboutToStart' in log
            and 'Preparing level ' not in log and '] Done (' not in log)
