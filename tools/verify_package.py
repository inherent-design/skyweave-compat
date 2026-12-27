#!/usr/bin/env python3
"""Check release metadata and ensure fixture/upstream classes are not bundled."""
import json
import io
import sys
import tomllib
import zipfile
from pathlib import Path

root = Path(__file__).resolve().parents[1]
version = sys.argv[1]
reform_version = sys.argv[2]
reform_minimum = sys.argv[3]
reform_sha256 = sys.argv[4]
reform_maximum = sys.argv[5]
reform_development_exception = sys.argv[6]
reform_range = f'[{reform_minimum},{reform_maximum})'
prison_version = next(line.split('=', 1)[1] for line in (root / 'gradle.properties').read_text().splitlines() if line.startswith('prison_version='))
firelands_version = next(line.split('=', 1)[1] for line in (root / 'gradle.properties').read_text().splitlines() if line.startswith('firelands_version='))
reflection_version = next(line.split('=', 1)[1] for line in (root / 'gradle.properties').read_text().splitlines() if line.startswith('reflection_version='))
wayfinder_version = next(line.split('=', 1)[1] for line in (root / 'gradle.properties').read_text().splitlines() if line.startswith('wayfinder_version='))
with zipfile.ZipFile(root / f'build/libs/skyweave-compat-{version}-mc1.21.1-neoforge.jar') as jar:
    names = set(jar.namelist())
    metadata = tomllib.loads(jar.read('META-INF/neoforge.mods.toml').decode())
    assert metadata['license'] == 'Apache-2.0 AND LGPL-3.0-only AND MIT'
    assert metadata['mods'][0]['authors'] == 'inherent.design contributors'
    assert 'https://github.com/inherent-design/skyweave-compat/blob/main/CREDITS.md' in metadata['mods'][0]['credits']
    assert metadata['mods'][0]['version'] == version
    deps = {entry['modId']: entry for entry in metadata['dependencies']['skyweave_compat']}
    assert deps['minecraft']['versionRange'] == '[1.21.1]'
    required = {'minecraft', 'neoforge', 'reform'}
    assert {name for name, d in deps.items() if d['type'] == 'required'} == required
    assert deps['reform']['versionRange'] == reform_range
    assert deps['reform']['side'] == 'BOTH'
    development = dict(line.split('=', 1) for line in jar.read('META-INF/skyweave-compat-development.properties').decode().splitlines() if line)
    assert development['reform'] == reform_version
    assert development['reform.minimum'] == reform_minimum
    assert development['reform.maximum'] == reform_maximum
    assert development['reform.developmentException'] == reform_development_exception
    assert development['reform.sha256'] == reform_sha256
    assert development['minecraft'] == '1.21.1'
    assert metadata['loaderVersion'] == '[4,5)'
    assert deps['neoforge']['versionRange'] == f"[{development['neoforge']},21.2)"
    assert not any(name.startswith('design/inherent/reform/') for name in names), 're:form is a separate base library'
    retired = ['client/ConfigurationOverview', 'client/SettingsPanel', 'client/SettingsControls',
               'client/ServerSettingsView', 'configuration/JsonEdits', 'configuration/RegisteredEdits',
               'configuration/StartupEdits', 'configuration/SettingsCommit', 'configuration/EditSession',
               'configuration/ServerSettingsContext']
    assert not any(any(name.startswith('design/inherent/skyweavecompat/' + entry + '.') or
                       name.startswith('design/inherent/skyweavecompat/' + entry + '$')
                       for entry in retired) for name in names), 'Retired settings belong only to baseline fixtures'
    for name, dependency in deps.items():
        if name not in required:
            assert dependency['type'] == 'optional', name
            assert dependency['versionRange'] == '[0,)', name
    assert not any(name.startswith('data/') and not name.endswith('/') for name in names), 'Integration data must be gated'
    for group in ['terrain', 'ores', 'pressure', 'linear', 'fishing']:
        assert f'packs/{group}/pack.mcmeta' in names
    assert 'packs/terrain/data/skyweave_compat/worldgen/world_preset/islands_v1.json' in names
    assert 'packs/pressure/data/skyweave_compat/dimension_physics/islands_v1.json' in names
    assert 'seedrenderer' not in deps
    assert not any('/skyweavecompat/lod/' in n or '/mixin/lod/' in n or '/clientprobe/' in n for n in names)
    assert b'punchy' not in jar.read('design/inherent/skyweavecompat/Feature.class')
    assert not any('Moves' in n or 'MaterialPunchyMixin' in n for n in names), 'Retired player-rig code leaked into the artifact'
    with zipfile.ZipFile(root / f'build/libs/skyweave-compat-{version}-sources.jar') as sources:
        for notice in ['LICENSE', 'NOTICE', 'licenses/LICENSE.txt', 'licenses/LICENSE.LESSER.txt', 'licenses/BlueMap-MIT.txt']:
            expected = (root / notice).read_bytes()
            assert jar.read(notice) == expected and sources.read(notice) == expected, notice
    bootstrap_path = f'META-INF/jarjar/skyweave-compat-bootstrap-{version}.jar'
    prison_path = f'META-INF/jarjar/skyweave-prison-{prison_version}.jar'
    firelands_path = f'META-INF/jarjar/skyweave-firelands-{firelands_version}.jar'
    reflection_path = f'META-INF/jarjar/re-flection-{reflection_version}.jar'
    wayfinder_path = f'META-INF/jarjar/wayfinder-{wayfinder_version}.jar'
    assert not any(n.startswith(('dev/ftb/', 'org/sathrek/', 'com/ishland/', 'com/aureljz/', 'de/bluecolored/', 'com/palm1/', 'com/b1n_ry/', 'me/shedaniel/', 'com/simibubi/', 'com/copycatsplus/', 'com/supermartijn642/', 'fr0nick/', 'dev/lambdaurora/', 'net/caffeinemc/', 'dev/djefrey/', 'dev/engine_room/', 'com/bearing/', 'com/mcwbridges/', 'dev/simulated_team/', 'dev/ryanhcode/', 'net/createmod/', 'net/sprocketgames/')) or '/probe/' in n or (n.endswith('.jar') and n not in {bootstrap_path, prison_path, firelands_path, reflection_path, wayfinder_path}) for n in names)
    assert json.loads(jar.read('META-INF/jarjar/metadata.json')) == {'jars': [{
        'identifier': {'group': 'design.inherent', 'artifact': 'skyweave-compat-bootstrap'},
        'version': {'range': f'[{version}]', 'artifactVersion': version},
        'path': bootstrap_path, 'isObfuscated': False,
    }, {
        'identifier': {'group': 'design.inherent', 'artifact': 'skyweave-prison'},
        'version': {'range': f'[{prison_version}]', 'artifactVersion': prison_version},
        'path': prison_path, 'isObfuscated': False,
    }, {
        'identifier': {'group': 'design.inherent', 'artifact': 'skyweave-firelands'},
        'version': {'range': f'[{firelands_version}]', 'artifactVersion': firelands_version},
        'path': firelands_path, 'isObfuscated': False,
    }, {
        'identifier': {'group': 'design.inherent.reflection', 'artifact': 're-flection'},
        'version': {'range': f'[{reflection_version}]', 'artifactVersion': reflection_version},
        'path': reflection_path, 'isObfuscated': False,
    }, {
        'identifier': {'group': 'design.inherent.wayfinder', 'artifact': 'wayfinder'},
        'version': {'range': f'[{wayfinder_version}]', 'artifactVersion': wayfinder_version},
        'path': wayfinder_path, 'isObfuscated': False,
    }]}
    assert jar.read(wayfinder_path) == (root / f'wayfinder/build/libs/wayfinder-{wayfinder_version}.jar').read_bytes()
    with zipfile.ZipFile(io.BytesIO(jar.read(wayfinder_path))) as module:
        assert module.testzip() is None
        assert tomllib.loads(module.read('META-INF/neoforge.mods.toml').decode())['mods'][0]['modId'] == 'wayfinder'
        assert 'design/inherent/wayfinder/WayfinderMod.class' in module.namelist()
        assert not any(n.startswith('design/inherent/skyweavecompat/') for n in module.namelist())
    assert jar.read(reflection_path) == (root / f'reflection/build/libs/re-flection-{reflection_version}.jar').read_bytes()
    with zipfile.ZipFile(io.BytesIO(jar.read(reflection_path))) as reflection:
        assert reflection.testzip() is None
        module = tomllib.loads(reflection.read('META-INF/neoforge.mods.toml').decode())
        assert module['mods'][0]['modId'] == 'reflection'
        assert [d for d in module['dependencies']['reflection'] if d['modId'] == 'reform'] == [{
            'modId': 'reform', 'type': 'required', 'versionRange': reform_range, 'side': 'CLIENT', 'ordering': 'AFTER'}]
        assert 'design/inherent/reflection/ReflectionSettings.class' in reflection.namelist()
        assert not any(n.startswith('design/inherent/reform/') or n.endswith('.jar') for n in reflection.namelist())
        assert module['mods'][0]['displayName'] == 're:flection'
        assert module['mixins'] == [{'config': 'reflection.mixins.json'}]
        assert 'reflection.mixins.json' in reflection.namelist()
        assert json.loads(reflection.read('assets/reflection/lang/en_us.json'))['reflection.settings.title'] == 're:flection'
        for ext in ('json', 'fsh', 'vsh'):
            assert reflection.read(f'assets/reflection/shaders/core/mirror.{ext}')
        assert [d for d in module['dependencies']['reflection'] if d['modId'] == 'sodium'] == [{
            'modId': 'sodium', 'type': 'optional', 'side': 'CLIENT', 'ordering': 'AFTER', 'versionRange': '[0,)',
        }]
        assert 'design/inherent/reflection/mixin/MirrorTerrainMixin.class' in reflection.namelist()
        assert not any(n.startswith('net/caffeinemc/mods/sodium/') for n in reflection.namelist())
        assert 'design/inherent/reflection/client/MirrorPass.class' in reflection.namelist()
        assert not any(n.startswith('foundry/') for n in reflection.namelist())
    assert jar.read(firelands_path) == (root / f'firelands/build/libs/skyweave-firelands-{firelands_version}.jar').read_bytes()
    with zipfile.ZipFile(io.BytesIO(jar.read(firelands_path))) as firelands:
        assert firelands.testzip() is None
        mod = tomllib.loads(firelands.read('META-INF/neoforge.mods.toml').decode())['mods'][0]
        assert (mod['modId'], mod['version']) == ('skyweave_firelands', firelands_version)
        assert 'design/inherent/skyweavefirelands/Firelands.class' in firelands.namelist()
        data = 'data/skyweave_firelands/'
        dimension = json.loads(firelands.read(data + 'dimension/firelands.json'))
        assert dimension['type'] == 'skyweave_firelands:firelands'
        assert dimension['generator']['biome_source']['biomes'][0]['biome'] == dimension['type']
        for feature in ('fire_patch', 'quartz_veins'):
            modifier = json.loads(firelands.read(data + f'neoforge/biome_modifier/{feature}_biome_modifier.json'))
            assert modifier['biomes'] == dimension['type']
            assert modifier['features'] == f'skyweave_firelands:{feature}'
        for resource in (root / 'firelands/src/main/resources').rglob('*'):
            if resource.is_file() and resource.suffix in ('.json', '.png', '.mcmeta'):
                name = resource.relative_to(root / 'firelands/src/main/resources').as_posix()
                assert firelands.read(name) == resource.read_bytes(), name
    assert jar.read(bootstrap_path) == (root / f'build/libs/skyweave-compat-bootstrap-{version}.jar').read_bytes()
    assert jar.read(prison_path) == (root / f'prison/build/libs/skyweave-prison-{prison_version}.jar').read_bytes()
    with zipfile.ZipFile(io.BytesIO(jar.read(prison_path))) as prison:
        entries = prison.namelist()
        assert len(entries) == len(set(entries))
        assert prison.testzip() is None
        metadata = tomllib.loads(prison.read('META-INF/neoforge.mods.toml').decode())
        assert metadata['mods'][0]['modId'] == 'skyweave_prison'
        mirrors = [d for d in metadata['dependencies']['skyweave_prison'] if d['modId'] == 'reflection']
        assert len(mirrors) == 1 and mirrors[0]['versionRange'] == f'[{reflection_version}]'
        assert all(name.startswith('design/inherent/skyweaveprison/') for name in entries if name.endswith('.class'))
        assert not any(name.startswith('data/') for name in entries), 'The pack owns dimension adoption/data'
        assert 'design/inherent/skyweavecompat/prison/PrisonPreview.class' in jar.namelist()
        for name in ('SpatialPrisonGenerator', 'PrisonPieces', 'PrisonProgram', 'PrisonDetails', 'PrisonRegions'):
            path = f'design/inherent/skyweaveprison/world/{name}.class'
            assert path in entries and path not in jar.namelist(), path
        retired_prison = {'PrisonGenerator', 'PrisonProfile', 'RegionPlan', 'AuthoredPrisonGenerator',
                          'PrisonAssembly', 'PrisonAuthoredProfile', 'PrisonRegionPlanner', 'PrisonPiece',
                          'PrisonYard', 'PrisonYardGuides', 'PrisonYardData', 'PrisonCaptureExport',
                          'PrisonGuidePlan', 'PrisonGuideRecords'}
        assert not any(name.endswith('.class') and name.rsplit('/', 1)[-1].split('$', 1)[0].removesuffix('.class')
                       in retired_prison for name in entries), 'Retired Prison implementation leaked into the module'
        content = prison.read('design/inherent/skyweaveprison/PrisonContent.class')
        assert b'spatial_labyrinth' in content and b'authored_labyrinth' not in content

    # Both nested payloads are independently compiled project modules, never upstream JARs.
    with zipfile.ZipFile(io.BytesIO(jar.read(bootstrap_path))) as bootstrap:
        entries = bootstrap.namelist()
        assert len(entries) == len(set(entries)), 'Duplicate bootstrap entries'
        classes = root / 'build/classes/java/bootstrap'
        compiled = {path.relative_to(classes).as_posix(): path.read_bytes() for path in classes.rglob('*.class')}
        assert compiled and all(name.startswith('design/inherent/skyweavecompat/bootstrap/') for name in compiled)
        service = 'META-INF/services/net.neoforged.neoforgespi.coremod.ICoreMod'
        catalog = 'design/inherent/skyweavecompat/bootstrap/startup-defaults.properties'
        assert {name for name in entries if not name.endswith('/')} == set(compiled) | {
            'META-INF/MANIFEST.MF', 'LICENSE', 'NOTICE', service, catalog}
        assert bootstrap.read(service) == b'design.inherent.skyweavecompat.bootstrap.GrassriseCoreMod\n'
        assert bootstrap.read(catalog) == (root / 'build/generated/startupDefaults' / catalog).read_bytes()
        assert not any(name.startswith('design/inherent/skyweavecompat/bootstrap/') for name in names), 'No split bootstrap package'
        for name, data in compiled.items():
            assert bootstrap.read(name) == data, name
        for name in ['LICENSE', 'NOTICE']:
            assert bootstrap.read(name) == (root / name).read_bytes(), name
        manifest = bootstrap.read('META-INF/MANIFEST.MF').decode()
        assert 'FMLModType: LIBRARY' in manifest
        assert 'Automatic-Module-Name: design.inherent.skyweavecompat.bootstrap' in manifest
    mixin = json.loads(jar.read('skyweave_compat.mixins.json'))
    assert mixin['required'] and mixin['injectors']['defaultRequire'] == 1
    assert mixin['mixins'] == [] and mixin['client'] == [], 'Every target hook must be selected at startup'
    assert mixin['plugin'] == 'design.inherent.skyweavecompat.OptionalMixinPlugin'
    assert 'design/inherent/skyweavecompat/mixin/StructureSupportMixin.class' in names
print('Release metadata and package boundaries verified')
