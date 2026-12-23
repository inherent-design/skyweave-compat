"""Exact Prison artifact identity and bounded staged-world controls; never personal saves."""
import gzip
import hashlib
import io
import json
import re
import struct
import tomllib
import zipfile
from pathlib import Path


COURT_PROFILE_8 = 'cc4694533591d1a2c5a436a152a46686b030147c0b486e39088955263fc1ae99'


def versions(artifact):
    def version(archive, mod_id):
        raw = archive.read('META-INF/neoforge.mods.toml')
        if len(raw) > 65536:
            raise ValueError('Oversized native module metadata')
        found = [m['version'] for m in tomllib.loads(raw.decode()).get('mods', []) if m.get('modId') == mod_id]
        if len(found) != 1 or not isinstance(found[0], str) or not re.fullmatch('[0-9][A-Za-z0-9.+_-]{0,80}', found[0]):
            raise ValueError('Exact expanded module version required: ' + mod_id)
        return found[0]
    with zipfile.ZipFile(artifact) as outer:
        compat = version(outer, 'skyweave_compat')
        metadata = json.loads(outer.read('META-INF/jarjar/metadata.json'))
        paths = [v['path'] for v in metadata.get('jars', []) if v.get('identifier', {}).get('artifact') == 'skyweave-prison']
        if len(paths) != 1 or outer.getinfo(paths[0]).file_size > 8 * 1024**2:
            raise ValueError('One bounded bundled prison module required')
        with zipfile.ZipFile(io.BytesIO(outer.read(paths[0]))) as inner:
            prison = version(inner, 'skyweave_prison')
    return compat, prison

def digest(path):
    h = hashlib.sha256()
    with Path(path).open('rb') as stream:
        for block in iter(lambda: stream.read(65536), b''):
            h.update(block)
    return h.hexdigest()

def _change_saved_int(run, target, minimum, maximum):
    """Change one owned typed field; preserve every other decompressed byte."""
    path = Path(run) / 'probe-world/level.dat'
    if path.is_symlink() or not path.is_file() or path.stat().st_size > 8*1024**2:
        raise ValueError('Bounded staged level.dat required')
    before = path.read_bytes()
    with gzip.GzipFile(fileobj=io.BytesIO(before)) as stream:
        raw = stream.read(32*1024**2 + 1)
    if len(raw) > 32*1024**2:
        raise ValueError('Level metadata exceeds 32 MiB')
    cursor = 0;nodes = 0;matches = []
    def take(n):
        nonlocal cursor
        if n < 0 or n > len(raw)-cursor:raise ValueError('Truncated level metadata')
        value = raw[cursor:cursor+n];cursor += n;return value
    def number(fmt):return struct.unpack(fmt, take(struct.calcsize(fmt)))[0]
    def text():return take(number('>H')).replace(b'\xc0\x80', b'\0').decode('utf-8', 'surrogatepass')
    def payload(kind, route, depth):
        nonlocal nodes
        nodes += 1
        if nodes > 1_000_000 or depth > 512:raise ValueError('Level metadata nesting/node bound exceeded')
        if route == target:
            if kind != 3:raise ValueError('Generation control must be a native int')
            matches.append((cursor, number('>i')));return
        if kind in (1,2,3,4,5,6):take({1:1,2:2,3:4,4:8,5:4,6:8}[kind]);return
        if kind in (7,11,12):
            count = number('>i')
            if count < 0:raise ValueError('Invalid level metadata array')
            take(count*{7:1,11:4,12:8}[kind]);return
        if kind == 8:take(number('>H'));return
        if kind == 9:
            child = number('>B');count = number('>i')
            if not 0 <= count <= 1_000_000 or not 0 <= child <= 12 or (count and child == 0):raise ValueError('Invalid level metadata list')
            for _ in range(count):payload(child, route+('[]',), depth+1)
            return
        if kind == 10:
            while True:
                child = number('>B')
                if child == 0:return
                name = text();payload(child, route+(name,), depth+1)
        else:raise ValueError('Invalid native tag type')
    if number('>B') != 10 or text() != '':raise ValueError('Unnamed native level root required')
    payload(10, (), 0)
    if cursor != len(raw) or len(matches) != 1 or not minimum <= matches[0][1] <= maximum:
        raise ValueError('One supported saved generation integer required')
    offset, old = matches[0];changed = bytearray(raw);changed[offset:offset+4] = struct.pack('>i', old+1)
    path.write_bytes(gzip.compress(bytes(changed), mtime=0))
    return {'path': str(path), 'field': '.'.join(target), 'old': old, 'new': old+1,
            'beforeSha256': __import__('hashlib').sha256(before).hexdigest(), 'afterSha256': digest(path),
            'nativeIntWidthBytes': 4, 'decompressedByteDifferences': sum(a != b for a, b in zip(raw, changed))}

def _change_resource(run, old, new, field, expected_kind, minimum, maximum):
    """Apply the explicit generation control only to the staged native datapack."""
    target = 'data/skyweave_prison/dimension/labyrinth.json'
    candidates = []
    for path in (Path(run) / 'mods').glob('*.jar'):
        if path.is_symlink() or not path.is_file() or path.stat().st_size > 32*1024**2:
            raise ValueError('Regular bounded staged mod required')
        with zipfile.ZipFile(path) as archive:
            entries = archive.infolist()
            if target not in archive.namelist():continue
            if len(entries) > 512 or len({i.filename for i in entries}) != len(entries) or sum(i.file_size for i in entries) > 32*1024**2:
                raise ValueError('Bounded unique resource entries required')
            candidates.append((path, [(i, archive.read(i)) for i in entries]))
    if len(candidates) != 1 or type(old) is not int or type(new) is not int or not minimum <= old < maximum or new != old+1:
        raise ValueError('One original resource and adjacent generation control required')
    path, entries = candidates[0]
    raw = next(body for entry, body in entries if entry.filename == target)
    value = json.loads(raw)
    generator = value.get('generator') if isinstance(value, dict) else None
    owner = generator.get('profile') if isinstance(generator, dict) and field in ('floor_y', 'vertical_offset') else generator
    if not isinstance(owner, dict) or generator.get('type') != expected_kind or type(owner.get(field)) is not int or owner[field] != old:
        raise ValueError('Original resource differs from its staged saved generation control')
    pattern = rb'("' + field.encode() + rb'"\s*:\s*)' + str(old).encode() + rb'(?=[,\s}])'
    changed, count = re.subn(pattern, lambda m:m.group(1)+str(new).encode(), raw)
    owner[field] = new
    if count != 1 or json.loads(changed) != value:
        raise ValueError('Exactly one resource generation integer change required')
    before = digest(path)
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, 'w') as archive:
        for entry, body in entries:archive.writestr(entry, changed if entry.filename == target else body)
    path.write_bytes(buffer.getvalue())
    return {'name': path.name, 'member': target, 'field': field, 'old': old, 'new': new,
            'beforeSha256': before, 'afterSha256': digest(path), 'otherMemberPayloadsUnchanged': True}

def protected_files(run):
    root = Path(run) / 'probe-world'
    names = ['data/skyweave_prison_nodes.dat', 'dimensions/skyweave_prison/labyrinth/skyweave-prison-profile.sha256']
    names += [p.relative_to(root).as_posix() for p in (root/'dimensions/skyweave_prison/labyrinth/region').glob('*.mca')]
    if len(names) < 4:raise ValueError('Original occupied terrain and identity required')
    return {name: digest(root/name) for name in sorted(names)}
