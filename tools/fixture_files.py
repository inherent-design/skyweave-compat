"""Copy authored inputs into disposable native fixtures without following output links."""
import hashlib
import json
import re
import shutil
import zipfile
import tomllib
from pathlib import Path


def stage_ftb_successor(source, run):
    """Replace the reviewed pair only between closed JVMs in the owned quest fixture."""
    source, run = Path(source), Path(run)
    pair = {'ftblibrary': ('ftb-library-neoforge', '2101.1.39'),
            'ftbquests': ('ftb-quests-neoforge', '2101.1.38')}
    prepared, originals, report = {}, {}, {}
    for identity, (artifact, baseline) in pair.items():
        candidate = source / f'{artifact}-2101.1.41.jar'
        if candidate.is_symlink() or not candidate.is_file() or candidate.stat().st_size > 32 * 1024 * 1024:
            raise ValueError('Expected a bounded regular FTB successor: ' + str(candidate))
        payload = candidate.read_bytes()
        with zipfile.ZipFile(candidate) as archive:
            mods = tomllib.loads(archive.read('META-INF/neoforge.mods.toml').decode())['mods']
        if len(mods) != 1 or (mods[0]['modId'], mods[0]['version']) != (identity, '2101.1.41'):
            raise ValueError('FTB successor identity differs: ' + identity)
        prepared[identity] = candidate
        report[identity] = {'source': str(candidate), 'afterSha256': hashlib.sha256(payload).hexdigest()}
    for original in (run / 'mods').glob('*.jar'):
        if not original.resolve(strict=True).is_file():
            raise ValueError('Quest fixture input must resolve to a regular archive')
        with zipfile.ZipFile(original) as archive:
            if 'META-INF/neoforge.mods.toml' not in archive.namelist():
                continue
            mods = tomllib.loads(archive.read('META-INF/neoforge.mods.toml').decode()).get('mods', [])
        for mod in mods:
            identity = mod['modId']
            if identity not in pair:
                continue
            if identity in originals or mod['version'] != pair[identity][1]:
                raise ValueError('Expected one original FTB baseline: ' + identity)
            originals[identity] = original
            report[identity]['beforeSha256'] = hashlib.sha256(original.read_bytes()).hexdigest()
            report[identity]['beforeSource'] = str(original.resolve(strict=True))
    if originals.keys() != pair.keys():
        raise ValueError('The original FTB pair is incomplete')
    for candidate in prepared.values():
        if (run / 'mods' / candidate.name).exists():
            raise ValueError('FTB successor destination already exists')
    for candidate in prepared.values():
        destination = run / 'mods' / candidate.name
        copy_owned(candidate, destination, run)
    for original in originals.values():
        # Native probe inputs are read-only links. Remove only the owned entry,
        # never its source payload, after validating both complete replacements.
        original.unlink()
    return report


def nested_compile_archives(files, destination):
    """Resolve only the nested JARs of frozen fixture inputs, never stale build-cache libraries."""
    destination = Path(destination)
    destination.mkdir()
    pending, seen, result = list(files), set(), []
    total = 0
    while pending:
        source = pending.pop()
        identity = hashlib.sha256(source.read_bytes()).hexdigest()
        if identity in seen:
            continue
        seen.add(identity)
        if len(seen) > 1024:
            raise ValueError('Fixture compile graph exceeds 1024 archives')
        with zipfile.ZipFile(source) as archive:
            if 'META-INF/jarjar/metadata.json' not in archive.namelist():
                continue
            metadata = json.loads(archive.read('META-INF/jarjar/metadata.json'))
            for row in metadata['jars']:
                member = row['path']
                if not member.startswith('META-INF/') or Path(member).is_absolute() or '..' in Path(member).parts:
                    raise ValueError('Nested compile archive has an invalid member path')
                if archive.namelist().count(member) != 1:
                    raise ValueError('Nested compile archive is missing or ambiguous')
                total += archive.getinfo(member).file_size
                if total > 1024 * 1024 * 1024:
                    raise ValueError('Fixture compile graph exceeds 1 GiB of nested archives')
                payload = archive.read(member)
                digest = hashlib.sha256(payload).hexdigest()
                output = destination / (digest + '.jar')
                if not output.exists():
                    output.write_bytes(payload)
                    result.append(output)
                    pending.append(output)
    return result


def copy_owned(source, destination, root):
    source, destination, root = Path(source), Path(destination), Path(root).resolve()
    if source.is_symlink() or not source.is_file():
        raise ValueError(f'Expected a regular fixture input: {source}')
    if destination.name in {'.', '..', ''} or not destination.parent.resolve().is_relative_to(root):
        raise ValueError('Fixture output parent escapes the owned root')
    if destination.exists() and not destination.is_symlink() and not destination.is_file():
        raise ValueError('Expected an exact fixture output file, not a directory')
    destination.parent.mkdir(parents=True, exist_ok=True)
    if destination.is_symlink():
        destination.unlink()
    shutil.copy2(source, destination)


def stage_configs(pack, root, selected=None):
    pack, root = Path(pack).resolve(), Path(root).resolve()
    if not (pack / 'empack.yml').is_file():
        raise ValueError('Expected an actual authored pack root')
    inputs = {}
    for side in ['common', 'server']:
        directory = pack / 'overrides' / side
        for source in sorted((directory / 'config').rglob('*')):
            if not source.is_file() or source.name == '.DS_Store':
                continue
            relative = source.relative_to(directory)
            if selected is not None and relative.as_posix() not in selected:
                continue
            copy_owned(source, root / relative, root)
            inputs[relative.as_posix()] = {'layer': side, 'authoredSha256': hashlib.sha256(source.read_bytes()).hexdigest()}
    # Host web listeners/downloads are not part of terrain/configuration qualification.
    for relative, text in {'config/bluemap/webserver.conf': 'enabled: false\n',
                           'config/bluemap/core.conf': 'accept-download: false\nmetrics: false\n'}.items():
        if relative in inputs:
            (root / relative).write_text(text)
            inputs[relative]['fixtureOverride'] = 'Disable fixture web listener/downloads; not pack-rule qualification'
    for relative, row in inputs.items():
        row['beforeLaunchSha256'] = hashlib.sha256((root / relative).read_bytes()).hexdigest()
    return inputs


def stage_replay(regions, database, root, seed):
    """Replay marked region copies and a cache, never source save identity or player state."""
    root = Path(root).resolve()
    inputs = {}
    if regions:
        regions = Path(regions).resolve()
        manifest = json.loads((regions / 'replay-fixture.json').read_text())
        if int(manifest['seed']) != seed or len(manifest['regions']) > 16:
            raise ValueError('Replay seed or bounded region list does not match')
        for entry in manifest['regions']:
            name = entry['file']
            if not re.fullmatch(r'r\.-?\d+\.-?\d+\.mca', name):
                raise ValueError('Invalid replay region name')
            source = regions / 'region' / name
            if hashlib.sha256(source.read_bytes()).hexdigest() != entry['sha256']:
                raise ValueError('Replay region digest changed')
            destination = root / 'probe-world/region' / name
            if destination.exists() or destination.is_symlink():
                raise ValueError('Replay cannot replace an existing fixture region')
            copy_owned(source, destination, root)
            inputs[name] = entry['sha256']
    if database:
        database = Path(database)
        copy_owned(database, root / 'probe-world/data/DistantHorizons.sqlite', root)
        inputs['DistantHorizons.sqlite'] = hashlib.sha256(database.read_bytes()).hexdigest()
    return inputs
