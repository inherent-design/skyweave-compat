"""Construction 4 through 8 evidence from the island spatial observer. No game or world mutation."""
import hashlib
import json
import re
import tomllib
import zipfile
from collections import Counter

from prison_fixture import digest

PROVIDER = 'skyweave_prison:spatial_labyrinth'
MARKER = 'dimensions/skyweave_prison/labyrinth/skyweave-prison-profile.sha256'
# Flight centers relative to the room door. Rotation and reflection are checked
# from the measured legs, independently of the Java route selector.
GALLERIES = {'mess': (26, 10), 'archive': (18, 5), 'library': (22, 8),
             'forge': (22, 8), 'chapel': (22, 6)}


def fingerprint(value):
    return hashlib.sha256(json.dumps(value, sort_keys=True, separators=(',', ':')).encode()).hexdigest()


def check_profile(profile, generator, dimension):
    if (not all(isinstance(row, dict) for row in (profile, generator, dimension))
            or dimension.get('type') != 'skyweave_prison:labyrinth' or dimension.get('generator') != generator
            or generator.get('type') != PROVIDER or generator.get('layout_revision') != 3
            or generator.get('profile') != profile or profile.get('identity') != 'skyweave_prison:court_network'
            or profile.get('vertical_offset') != 32 or not isinstance(profile.get('construction'), dict)
            or type(profile['construction'].get('version')) is not int
            or profile['construction']['version'] not in (4, 5, 6, 7, 8)):
        raise ValueError('Island fixture requires matching construction 4 through 8 profile, generator and dimension')
    policy = profile['construction']
    routes = policy.get('routes', {})
    if not isinstance(routes, dict):
        raise ValueError('Invalid route settings')
    if policy['version'] >= 7:
        bounds = {'paired_percent': (0, 100), 'edge_spread': (8, 40),
                  'raised_percent': (0, 100), 'upper_crossing_percent': (0, 100)}
        if routes.keys() != bounds.keys() or any(type(routes[k]) is not int or not lo <= routes[k] <= hi
                                                  for k, (lo, hi) in bounds.items()):
            raise ValueError('Invalid paired route settings')
    elif 'paired_percent' in routes:
        raise ValueError('Unexpected paired routes on an earlier construction')
    if policy['version'] >= 6:
        levels = policy.get('node_levels')
        if (not isinstance(levels, dict) or levels.keys() != {'middle_percent', 'upper_percent'}
                or any(type(v) is not int or not 1 <= v <= 98 for v in levels.values())
                or sum(levels.values()) >= 100):
            raise ValueError('Invalid return chamber weights')
    elif 'node_levels' in policy:
        raise ValueError('Unexpected return chamber weights')
    if policy['version'] >= 5:
        if policy.get('cell_masonry') != 'create:small_andesite_bricks':
            raise ValueError('Missing construction 5 housing masonry')
    elif 'cell_masonry' in policy:
        raise ValueError('Unexpected housing masonry on construction 4')
    return policy['version']


def inputs(archive, probe, costs=False, *, doors=False):
    """Check the three generated data consumers and the dedicated observer before staging."""
    with zipfile.ZipFile(archive) as jar:
        def resource(path):
            name = 'data/skyweave_prison/' + path + '.json'
            if jar.namelist().count(name) != 1 or jar.getinfo(name).file_size > 65536:
                raise ValueError('Expected one bounded Prison resource ' + name)
            return json.loads(jar.read(name))

        version = check_profile(resource('prison_profile/spatial_review'), resource('prison_generator/spatial_review'),
                                resource('dimension/labyrinth'))
    if costs and version not in (7, 8):
        raise ValueError('Spatial costs require construction 7 or 8')
    if doors and (costs or version not in (7, 8)):
        raise ValueError('Room walks require a separate construction 7 or 8 pair')
    check_probe(probe, costs, doors=doors)
    return version


def check_probe(probe, costs=False, *, doors=False):
    with zipfile.ZipFile(probe) as jar:
        meta = tomllib.loads(jar.read('META-INF/neoforge.mods.toml').decode())
        if ([mod['modId'] for mod in meta.get('mods', [])] != ['skyweave_compat_probe']
                or 'design/inherent/skyweavecompat/probe/PrisonSpatialProbe.class' not in jar.namelist()):
            raise ValueError('Island fixture requires the dedicated spatial observer')
        if doors and jar.namelist().count('design/inherent/skyweavecompat/probe/PrisonDoorWalks.class') != 1:
            raise ValueError('Missing or duplicate room walk observer')
        if costs:
            for name in ('PrisonSpatialCosts', 'PrisonSpatialCosts$Sample', 'mixin/spatial/SpatialCostWitness',
                         'mixin/spatial/SpatialLightWitness'):
                if jar.namelist().count('design/inherent/skyweavecompat/probe/' + name + '.class') != 1:
                    raise ValueError('Missing or duplicate spatial timing class ' + name)


def staged_inputs(run, mod_name, cohort, config, seed):
    """Bind the comparison to the files actually present before world staging."""
    mods = run / 'mods'
    expected = cohort['dependencies']
    if mod_name in expected or len(expected) > 512:
        raise ValueError('Ambiguous or oversized court cohort')
    artifacts = {mod_name: cohort['runtime'], **expected}
    if {p.name for p in mods.glob('*.jar')} != artifacts.keys():
        raise ValueError('Unexpected court artifacts')
    for name, sha in artifacts.items():
        path = mods / name
        if path.is_symlink() or not path.is_file() or digest(path) != sha:
            raise ValueError('Staged court artifact differs: ' + name)
    root = run / 'config'
    actual = {p.relative_to(root).as_posix(): digest(p) for p in root.rglob('*') if p.is_file()}
    if actual != config:
        raise ValueError('Staged court config differs')
    return {'seed': seed, 'configSha256': fingerprint(actual)}


def point(value):
    if not isinstance(value, str) or not re.fullmatch(r'-?\d{1,8}, \d{1,3}, -?\d{1,8}', value):
        raise ValueError('Invalid Prison waypoint')
    return tuple(map(int, value.split(', ')))


def gallery_paths(paths):
    if not isinstance(paths, dict) or paths.keys() != GALLERIES.keys():
        raise ValueError('Incomplete high gallery selection')
    crossed = set()
    for family, (rear, lane) in GALLERIES.items():
        # Start at the foot of the stairs, climb to the rear, turn across
        # the room and return on the upper walk. The chapel continues up.
        lengths = [rear - 2, 2 * lane, rear - 4]
        rises = [6, 6, 0]
        if family == 'chapel':
            lengths += [2 * lane, rear - 4]
            rises += [6, 0]
        path = paths[family]
        if not isinstance(path, list) or len(path) != len(lengths) + 1:
            raise ValueError('Incomplete gallery walk ' + family)
        points = [point(value) for value in path]
        if points[0][1] not in ((85,) if family == 'mess' else (85, 115)):
            raise ValueError('Wrong gallery floor ' + family)
        directions = []
        for a, b, distance, rise in zip(points[:-1], points[1:], lengths, rises, strict=True):
            x, y, z = (end - start for start, end in zip(a, b))
            if (x != 0 and z != 0) or abs(x + z) != distance or y != rise:
                raise ValueError('Wrong gallery leg ' + family)
            dx, dz = x // distance, z // distance
            directions.append((dx, dz))
            for step in range(distance + 1):
                crossed.add(((a[0] + step * dx) // 16, (a[2] + step * dz) // 16))
        along, across = directions[:2]
        if along[0] * across[0] + along[1] * across[1] != 0 or any(
                (x, z) != (-u, -v) for (x, z), (u, v) in zip(directions, directions[2:])):
            raise ValueError('Wrong gallery turns ' + family)
    return crossed


# Room coordinates in the two unmodified housing slots. Derive orientation
# independently from the door and verify every point, including the three
# cell visits that must belong to the same gallery room.
HOUSING = {
    'gallery': [(0, 0, 0), (2, 0, 0), (2, 0, 6), (35, 6, 6), (35, 12, -6),
                (23, 12, -6), (23, 12, 6), (12, 12, 6), (12, 6, -6), (2, 0, -6), (2, 0, 0)],
    'ground': [(2, 0, 0), (18, 0, 0), (18, 0, 14)],
    'middle': [(23, 6, 6), (23, 6, -6), (24, 6, -6), (24, 6, -14)],
    'upper': [(23, 12, 6), (18, 12, 6), (18, 12, 14)],
    'radial': [(0, 0, 0), (2, 0, 0), (2, 0, 6), (20, 6, 6), (20, 6, -6), (2, 0, -6), (2, 0, 0)],
}


def housing_paths(paths):
    if not isinstance(paths, dict) or paths.keys() != HOUSING.keys():
        raise ValueError('Incomplete housing walks')
    crossed = set()
    for family in ('gallery', 'radial'):
        rows = paths[family]
        if not isinstance(rows, list) or len(rows) != len(HOUSING[family]):
            raise ValueError('Wrong housing walk size')
        x, y, z = point(rows[0])
        end_x, _, end_z = point(rows[1])
        dx, dz = end_x-x, end_z-z
        if y not in (55, 115) or (dx, dz) not in ((2, 0), (-2, 0), (0, 2), (0, -2)):
            raise ValueError('Invalid housing door')
        dx, dz = dx//2, dz//2
        side = 1 if y == 55 else -1

        def local(u, rise, v):
            return x + dx*u - side*dz*v, y+rise, z + dz*u + side*dx*v

        names = ('radial',) if family == 'radial' else ('gallery', 'ground', 'middle', 'upper')
        for name in names:
            expected = [local(*p) for p in HOUSING[name]]
            if (not isinstance(paths[name], list) or len(paths[name]) != len(expected)
                    or [point(row) for row in paths[name]] != expected):
                raise ValueError('Mismatched housing walk ' + name)
            for a, b in zip(expected, expected[1:]):
                for i in range(min(a[0], b[0])//16, max(a[0], b[0])//16 + 1):
                    for j in range(min(a[2], b[2])//16, max(a[2], b[2])//16 + 1):
                        crossed.add((i, j))
        sx, _, sz = local(19, 3, 8) if family == 'gallery' else local(17, 1, -3)
        crossed.add((sx//16, sz//16))
    return crossed


HOUSING_LINKS = {f'{family}-{leg}' for family in ('gallery', 'radial') for leg in ('approach', 'return')}


def housing_survey(proof):
    """Reconstruct both walks from the owning exits, independently of the door traces."""
    survey, paths = proof.get('housingSurvey'), proof.get('housingWalks')
    if (not isinstance(survey, dict) or set(survey) != {'gallery', 'radial', 'ring', 'cells', 'anchors'}
            or any(type(survey[k]) is not int for k in ('cells', 'anchors', 'ring'))
            or not 1 <= survey['anchors'] <= survey['cells'] <= 1024 or not 0 <= survey['ring'] <= 8
            or not isinstance(paths, dict) or set(paths) != HOUSING.keys() | HOUSING_LINKS):
        raise ValueError('Invalid bounded housing survey')
    crossed = housing_paths({k: paths[k] for k in HOUSING})
    ring = 0
    for family in ('gallery', 'radial'):
        owner = survey[family]
        if (not isinstance(owner, dict) or set(owner) != {'exit', 'turns', 'radius'}
                or type(owner['turns']) is not int or owner['turns'] not in range(4)
                or type(owner['radius']) is not int or owner['radius'] not in (16, 24, 32)):
            raise ValueError('Invalid housing socket')
        x, y, z = point(owner['exit'])
        ring = max(ring, abs(x//256 - proof['exitX']//256), abs(z//256 - proof['exitZ']//256))
        crossed.add((x//16, z//16))
        if y not in ((49, 73, 97) if proof.get('constructionVersion') in (6, 7, 8) else (49,)):
            raise ValueError('Invalid housing exit')
        r = owner['radius']
        floor = point(paths[family][0])[1]
        side = 1 if floor == 55 else -1

        def world(u, height, v):
            u *= side
            for _ in range(owner['turns']):
                u, v = -v, u
            return x+u, height, z+v

        center = 20+r
        approach = [(0, 49, 4), (0, 49, center-12), (r-4, 49, center-12),
                    (r-4, 55, center-4), (r+4, 55, center-4)]
        if floor == 115:
            approach.extend([(r+4, 85, center-46), (r+10, 85, center-46), (r+10, 85, center-4),
                             (r+4, 85, center-4), (r+4, 115, center-46), (r+10, 115, center-46)])
        else:
            approach.append((r+10, 55, center-4))
        approach.extend([(r+10, floor, center), (r+12, floor, center)])
        if world(*approach[-1]) != point(paths[family][0]):
            raise ValueError('Housing door detached from owner')
        lane = center - (4 if family == 'radial' else 2)
        back = [(r+10, floor, center), (r+26, floor, center), (r+26, floor, lane), (r+49, floor, lane),
                (r+49, floor, center+24), (r+10, floor, center+24), (r+10, floor, center)]
        for kind, route in (('approach', approach), ('return', back)):
            actual = paths[f'{family}-{kind}']
            expected = [world(*row) for row in route]
            if (not isinstance(actual, list) or len(actual) != len(expected)
                    or [point(value) for value in actual] != expected):
                raise ValueError(f'Incorrect {family} {kind}')
            for a, b in zip(expected, expected[1:]):
                for i in range(min(a[0], b[0])//16, max(a[0], b[0])//16 + 1):
                    for j in range(min(a[2], b[2])//16, max(a[2], b[2])//16 + 1):
                        crossed.add((i, j))
    if ring != survey['ring']:
        raise ValueError('Housing search and selected districts disagree')
    return crossed


def wall_tanks(proof, required):
    """Reconstruct the fixture, supporting wall and two clear steps for each stall."""
    stalls = proof.get('stallSurvey')
    if not isinstance(stalls, dict) or len(stalls) != 6:
        raise ValueError('Expected six stall observations')
    crossed = set()
    for y in (49, 73, 97):
        room = proof['returnSurvey'][str(y)]
        x, _, z = point(room['exit'])
        radius = room['radius']
        fx, fz, wall = [(0, 1, 'north'), (-1, 0, 'east'), (0, -1, 'south'), (1, 0, 'west')][room['turns']]
        for offset in (15, 19):
            tx = x + fz*(radius+offset) + fx*(radius-11)
            tz = z - fx*(radius+offset) + fz*(radius-11)
            pos = f'{tx}, 55, {tz}'
            row = stalls.get(pos)
            if (not isinstance(row, dict) or row.get('facing') != wall or row.get('support') is not True
                    or row.get('approach') is not True or row.get('block') != 'refurbished_furniture:white_toilet'
                    or row.get('outline') != [1.1875, .625, .625]):
                raise ValueError('Missing wall tank or obstructed approach at ' + pos)
            required.add('wall-tank-' + pos)
            for i in (-1, 0, 1, 2):
                crossed.add(((tx+i*fx)//16, (tz+i*fz)//16))
    required.add('six-return-stalls')
    return crossed


def return_survey(proof):
    """Rebuild the switchbacks from the exits. Verify height, turns and crossed chunks."""
    survey = proof.get('returnSurvey')
    heights = (49, 73, 97)
    if (not isinstance(survey, dict) or survey.keys() != {'entryY', 'regions', '49', '73', '97'}
            or type(survey['entryY']) is not int or survey['entryY'] not in heights
            or type(survey['regions']) is not int or not 1 <= survey['regions'] <= 49):
        raise ValueError('Incomplete return survey')
    regions = [(x, z) for ring in range(4) for x in range(-ring, ring+1) for z in range(-ring, ring+1)
               if max(abs(x), abs(z)) == ring]
    entry = proof['exitX'], proof['exitZ']
    crossed = {((entry[0]+2)//16, entry[1]//16)}
    owners = set()
    last = 0
    for y in heights:
        owner = survey[str(y)]
        name = f'return-{y}'
        fields = {'exit', 'turns', 'radius', name}
        if y == 97:
            fields.add('tower-crossing')
        if (not isinstance(owner, dict) or owner.keys() != fields or type(owner['turns']) is not int
                or owner['turns'] not in range(4) or type(owner['radius']) is not int
                or owner['radius'] not in (16, 24, 32)):
            raise ValueError('Invalid return socket')
        x, height, z = point(owner['exit'])
        if height != y or (x, z) in owners or ((x, z) == entry) != (y == survey['entryY']):
            raise ValueError('Wrong return height or owner')
        owners.add((x, z))
        crossed.add((x//16, z//16))
        last = max(last, regions.index((x//256, z//256))+1)

        def world(u, level, v):
            for _ in range(owner['turns']):
                u, v = -v, u
            return x+u, level, z+v

        def verify(key, points):
            path = [world(*p) for p in points]
            if not isinstance(owner[key], list) or list(map(point, owner[key])) != path:
                raise ValueError('Unexpected route ' + key)
            for a, b in zip(path, path[1:]):
                for i in range(min(a[0], b[0])//16, max(a[0], b[0])//16+1):
                    for j in range(min(a[2], b[2])//16, max(a[2], b[2])//16+1):
                        crossed.add((i, j))

        path = [(0, 49, 4)]
        if y == 49:
            path.append((0, 49, 1))
        else:
            path.append((0, 49, 0))
            for base in range(49, y, 24):
                path.extend([(4, base, 0), (4, base+12, -16), (-4, base+12, -16), (-4, base+24, 0)])
            path.append((-1, y, 0))
        verify(name, path)
        if y == 97:
            span, rear = owner['radius']+10, owner['radius']-26
            verify('tower-crossing', [(-span, 85, rear), (-10, 85, rear), (-10, 85, 12),
                                      (10, 85, 12), (10, 85, rear), (span, 85, rear)])
    if last != survey['regions']:
        raise ValueError('Wrong return survey extent')
    return crossed


PAIRED = {'paired-ground', 'paired-low', 'paired-high', 'paired-link', 'paired-link-negative', 'paired-link-positive'}


def paired_survey(proof):
    """Check both routes across a shared border and the stair over its ground passage."""
    data = proof.get('pairedSurvey')
    if not isinstance(data, dict) or data.keys() != PAIRED | {'ground', 'alongX', 'lowerSide', 'regions'}:
        raise ValueError('Incomplete paired survey')
    crossed = set()
    for name, path in paired_routes(data).items():
        if not isinstance(data[name], list) or list(map(point, data[name])) != path:
            raise ValueError('Unexpected route ' + name)
        for a, b in zip(path, path[1:]):
            for i in range(min(a[0], b[0])//16, max(a[0], b[0])//16+1):
                for j in range(min(a[2], b[2])//16, max(a[2], b[2])//16+1):
                    crossed.add((i, j))
    return crossed


def paired_routes(data):
    """Reconstruct the shared border for both dedicated and client observations."""
    if (type(data['alongX']) is not bool or type(data['lowerSide']) is not int
            or data['lowerSide'] not in (-1, 1) or type(data['regions']) is not int):
        raise ValueError('Incomplete paired survey')
    x, y, z = point(data['ground'])
    east = data['alongX']
    if y != 49 or (x if east else z) % 256 or not 88 <= (z if east else x) % 256 <= 168:
        raise ValueError('Invalid regional border')
    owners = {(x//256, z//256), ((x-int(east))//256, (z-int(not east))//256)}
    regions = [(i, j) for r in range(4) for i in range(-r, r+1) for j in range(-r, r+1)
               if max(abs(i), abs(j)) == r]
    first = next((index for index, region in enumerate(regions, 1) if region in owners), None)
    if data['regions'] != first:
        raise ValueError('Wrong paired survey extent')

    def world(u, height, v):
        offset = v * data['lowerSide']
        return (x+u, height, z+offset) if east else (x-offset, height, z+u)

    start, end = world(-24, 49, 0), world(24, 49, 0)
    low, high = world(0, 55, 11), world(0, 61, -11)
    return {
        'paired-ground': [start, (x, y, z), end],
        'paired-low': [start, world(-24, 49, 11), low, world(24, 49, 11), end],
        'paired-high': [start, world(-24, 49, -11), high, world(24, 49, -11), end],
        'paired-link': [low, (x, 61, z), high],
        'paired-link-negative': [world(-1, 55, 11), world(-1, 61, 0), world(-1, 61, -11)],
        'paired-link-positive': [world(1, 55, 11), world(1, 61, 0), world(1, 61, -11)],
    }


def required_checks(transfer, version=4):
    routes = {'gallery--1-36', 'gallery-1-36', 'gallery--1-66', 'cross-wing', 'checkpoint',
              'mess-counter', 'kitchen-counter'} | {'high-' + name for name in GALLERIES}
    if transfer != 'none in nine planned regions':
        point(transfer)
        routes.add('regional-transfer')
    required = {'actual-new-spatial-generator', 'actual-codec-provider', 'native-registry-codec-roundtrip',
                'requested-construction-version', 'projected-main-socket', 'bounded-court-chunks',
                'court-collision-enabled', 'all-five-high-galleries', 'native-mess-bench',
                'exact-native-version-skyweave_compat', 'exact-native-version-skyweave_prison',
                'gallery-material-create:industrial_iron_block', 'gallery-material-create:cut_andesite_bricks',
                'gallery-material-createdeco:industrial_iron_catwalk'}
    if version >= 7:
        routes.update(PAIRED)
        required.update({'bounded-paired-survey', 'paired-well-glass-1', 'paired-well-glass-9', 'paired-native-deck'})
        required.update(f'paired-well-clear-{i}' for i in range(2, 9))
        required.update(f'paired-{kind}-{side}' for kind in ('owner', 'directions') for side in (-1, 1))
    if version >= 6:
        routes.update({'return-49', 'return-73', 'return-97', 'tower-crossing'})
        required.update({'elevated-entry-position', 'return-survey-no-discovery', 'bounded-return-survey',
                         'all-return-levels'})
        required.update(f'return-{kind}-{y}-{height}' for kind in ('owner', 'door')
                        for y in (49, 73, 97) for height in (49, 73, 97))
    if version >= 5:
        routes.update('housing-' + name for name in HOUSING.keys() | HOUSING_LINKS)
        required.update(('bounded-housing-survey', 'housing-owner-gallery', 'housing-owner-radial',
                         'housing-exit-gallery', 'housing-exit-radial',
                         'housing-directions-read-only', 'housing-directions-gallery', 'housing-directions-radial',
                         'housing-directions-denied-gallery', 'housing-directions-denied-radial'))
        required.update(('both-housing-walks', 'housing-masonry-gallery', 'housing-masonry-radial'))
    required.update(f'serving-window-{x}-{z}' for x in range(22, 30) for z in range(2, 5))
    required.update(f'native-court-rise-12-{side}-{sign}' for side in (-1, 1) for sign in (-1, 1))
    for name in ('food', 'service', 'laundry', 'medical', 'staff'):
        required.update(('packaged-loot-table-' + name, 'native-loot-roll-' + name))
    for name in routes:
        required.add('clear-origin-' + name)
        required.update(f'native-connected-walk-{name}-{sign}' for sign in (-1, 1))
    return len(routes), required


def witness(run, output, proof, pid, seed, reading, version=4, costs=False, *, doors=False):
    """Compare the same selected cells and walking observations across two processes."""
    load_path = output / 'prison-spatial-load.json'
    if load_path.is_symlink() or not load_path.is_file() or load_path.stat().st_size > 4096:
        raise ValueError('Missing or oversized court load record')
    load = json.loads(load_path.read_bytes())
    if load != {'pid': pid, 'provider': PROVIDER, 'verticalOffset': 32}:
        raise ValueError('Missing or mismatched native Prison load')
    profile = proof.get('profile')
    marker = run / 'probe-world' / MARKER
    if (not isinstance(profile, str) or not re.fullmatch('[0-9a-f]{64}', profile)
            or marker.is_symlink() or marker.stat().st_size != 65 or marker.read_bytes() != (profile + '\n').encode()):
        raise ValueError('Prison proof and closed profile marker differ')
    return observations(proof, seed, reading, version, costs, doors=doors)


def observations(proof, seed, reading, version, costs, *, doors=False):
    """Validate report contents independently of the fixture's on-disk custody checks."""
    profile = proof.get('profile')
    if (not isinstance(profile, str) or not re.fullmatch('[0-9a-f]{64}', profile)
            or proof.get('mode') != ('read' if reading else 'write') or 'error' in proof or 'failedWalk' in proof
            or proof.get('layoutRevision') != 3 or type(proof.get('constructionVersion')) is not int
            or version not in (4, 5, 6, 7, 8) or proof['constructionVersion'] != version
            or type(proof.get('seed')) is not int or proof['seed'] != seed
            or type(proof.get('chunkCount')) is not int or not 8 <= proof['chunkCount'] <= 160
            or proof.get('cellsCompared') != proof['chunkCount'] * 65536
            or any(type(proof.get(k)) is not int for k in ('exitX', 'exitZ', 'nativeNoiseChunks'))):
        raise ValueError('Unexpected native Prison identity or mode')
    crossed = gallery_paths(proof.get('highWalks'))
    crossed.add((proof['exitX'] // 16, proof['exitZ'] // 16))
    if version >= 7:
        crossed.update(paired_survey(proof))
    elif 'pairedSurvey' in proof:
        raise ValueError('Unexpected paired regional crossing')
    if version >= 6:
        crossed.update(return_survey(proof))
    elif 'returnSurvey' in proof:
        raise ValueError('Unexpected return survey')
    if version >= 5:
        crossed.update(housing_survey(proof))
    elif 'housingWalks' in proof or 'housingSurvey' in proof:
        raise ValueError('Unexpected housing walks in construction 4')
    count, required = required_checks(proof.get('regionalTransfer'), version)
    if version == 8:
        prior = proof.get('construction7Profile')
        if not isinstance(prior, str) or not re.fullmatch('[0-9a-f]{64}', prior) or prior == profile:
            raise ValueError('Missing or reused construction 7 profile')
        required.add('distinct-wall-tank-profile')
        crossed.update(wall_tanks(proof, required))
        if reading:
            required.add('saved-stallSurvey')
    elif 'stallSurvey' in proof or 'construction7Profile' in proof:
        raise ValueError('Unexpected wall tank survey on older construction')
    if doors:
        from prison_doors import survey
        if version not in (7, 8) or costs or 'costs' in proof:
            raise ValueError('Door walks require a separate construction 7 or 8 pair')
        try:
            crossed.update(survey(proof, required))
        except (TypeError, KeyError, IndexError, AttributeError) as error:
            raise ValueError('Malformed door walk survey') from error
        count += 17 + (3 if 'hall-49' in proof['doorWalks'] else 0)
        if reading:
            required.update(('same-door-walk-mode', 'saved-doorWalks'))
    elif 'doorWalks' in proof:
        raise ValueError('Unexpected door walk survey')
    checks = proof.get('checks')
    if (not isinstance(checks, list) or not all(isinstance(c, str) for c in checks)
            or proof.get('connectedRoutes') != count):
        raise ValueError('Invalid Prison route or check list')
    observed = Counter(checks)
    for prefix in ('native-panel-claim-', 'native-entity-', 'native-action-'):
        if not any(name.startswith(prefix) for name in observed):
            raise ValueError('No court evidence for ' + prefix)
    if reading:
        if version >= 7:
            required.add('saved-pairedSurvey')
        if version >= 6:
            required.add('saved-returnSurvey')
        if version >= 5:
            required.update(('saved-housingSurvey', 'saved-housingWalks'))
        required.update(('fresh-native-jvm', 'saved-native-seed-and-profile', 'saved-node-and-world-authority',
                         'complete-saved-chunk-list', 'complete-cold-body-and-movement-case-without-noise-generation'))
        prefix = 'actual-cold-body-'
    else:
        if proof['nativeNoiseChunks'] < proof['chunkCount']:
            raise ValueError('Incomplete writer noise coverage')
        required.update(('configured-native-seed', 'original-native-noise-callbacks-observed'))
        prefix = 'original-noise-stage-'
    chunks = sorted(name.removeprefix(prefix) for name in observed if name.startswith(prefix))
    if len(chunks) != proof['chunkCount']:
        raise ValueError('Incomplete spatial chunk witnesses')
    for chunk in chunks:
        if not re.fullmatch(r'\[-?\d{1,7}, -?\d{1,7}\]', chunk):
            raise ValueError('Invalid native chunk coordinates')
        crossed.discard(tuple(map(int, chunk[1:-1].split(', '))))
        required.add(prefix + chunk)
        if reading:
            required.add('saved-position-' + chunk)
        else:
            required.update(f'native-height-query-{chunk}-{i}' for i in (0, 8, 15))
    if crossed:
        raise ValueError('No complete body evidence along gallery walk or at socket')
    for name in sorted(required):
        if observed[name] != 1:
            raise ValueError('Missing or duplicate Prison check ' + name)
    evidence = {'chunks': chunks, 'profile': profile, 'exit': [proof['exitX'], proof['exitZ']],
                'transfer': proof['regionalTransfer'], 'paths': proof['highWalks']}
    if doors:
        evidence['doors'] = proof['doorWalks']
    if version >= 7:
        evidence['paired'] = proof['pairedSurvey']
    if version == 8:
        evidence['stalls'] = proof['stallSurvey']
        evidence['previous'] = proof['construction7Profile']
    if version >= 6:
        evidence['returns'] = proof['returnSurvey']
    if version >= 5:
        evidence['housing'] = proof['housingWalks']
        evidence['survey'] = proof['housingSurvey']
    if costs:
        from prison_costs import summarize
        try:
            summarize(proof, reading)
        except (TypeError, KeyError, IndexError, AttributeError) as error:
            raise ValueError('Malformed spatial costs') from error
        # Only deterministic body observations belong in the saved comparison.
        evidence['bodies'] = proof['costs']['bodies']
    return fingerprint(evidence)
