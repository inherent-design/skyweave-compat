#!/usr/bin/env python3
"""Prepare/run a marked TCP grave client. The caller owns desktop admission and server lifetime."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import shutil
import subprocess
import time
import tomllib
import uuid
import zipfile

from client_bootstrap import argument_file, packaged_bootstrap

ROOT = Path(__file__).resolve().parents[1]


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def prepare(args):
    root = args.root.expanduser().resolve()
    if root.exists():
        raise ValueError('Use a fresh owned root; do not replace previous evidence')
    if not args.java or not args.config or not 1024 <= args.tcp_port <= 65535 or not args.mod:
        raise ValueError('Explicit Java, config, runtime/observers/providers and loopback port required')
    if args.construct and args.overflow:
        raise ValueError('Select the separate construct or overflow control')
    mods = {}
    files = {}
    for source in args.mod:
        source = source.resolve(strict=True)
        if source.name in files or source.suffix != '.jar':
            raise ValueError('Unique explicit JAR filenames required')
        with zipfile.ZipFile(source) as archive:
            if archive.testzip():
                raise ValueError('Corrupt fixture input')
            if 'META-INF/neoforge.mods.toml' not in archive.namelist():
                # Kotlin for Forge is a jar-in-jar language-service container, not a mod row.
                if digest(source) != '1aa52c3e992d8ee4d1b9e9bdb0c62bf7ad03845195136d63f312ade6f30809de':
                    raise ValueError('Unreviewed metadata-free library')
                files[source.name] = source
                continue
            for mod in tomllib.loads(archive.read('META-INF/neoforge.mods.toml').decode())['mods']:
                if mod['modId'] in mods:
                    raise ValueError('Duplicate mod identity')
                mods[mod['modId']] = {'version': mod['version'], 'sha256': digest(source), 'file': source.name}
        files[source.name] = source
    required = {'skyweave_compat', 'reform', 'skyweave_compat_probe', 'skyweave_client_probe', 'yigd',
                'inventoryprofilesnext', 'libipn', 'cloth_config'}
    if args.construct:
        required.add('sable')
        if mods.get('sable', {}).get('sha256') != '9c199157843bf953a47dff625fc5bb41c01a90538d35ad18e6996bbcb8a617c2':
            raise ValueError('Construct fixture requires the exact supported Sable archive')
    if set(mods) != required:
        raise ValueError('This minimum grave control requires exactly its explicit provider/observer cohort: ' + str(set(mods)))
    for mod, version in {'reform': '0.7.0', 'yigd': '2.0.13', 'inventoryprofilesnext': '2.2.5', 'libipn': '6.6.3'}.items():
        if mods[mod]['version'] != version:
            raise ValueError('Unreviewed grave fixture version: ' + mod)
    policy = args.config.resolve(strict=True)
    config = json.loads(policy.read_text())
    if (config['inventoryConfig']['itemLoss']['enabled'] or not config['graveConfig']['generateOnLastGroundPos']
            or not config['graveConfig']['generateGraveInVoid']):
        raise ValueError('Preserve the selected last-ground/void/no-loss policy')
    root.mkdir(parents=True)
    (root / 'mods').mkdir()
    (root / 'config/skyweave').mkdir(parents=True)
    for name, source in files.items():
        shutil.copy2(source, root / 'mods' / name)
    shutil.copy2(policy, root / 'config/yigd.json')
    keys = re.findall(r'^    \w+\("([^"]+)"', (ROOT / 'src/main/java/design/inherent/skyweavecompat/Feature.java').read_text(), re.M)
    (root / 'config/skyweave/skyweave_compat-features.properties').write_text(
        ''.join(key + '=' + str(args.repair == 'on' and key == 'yigd.inventory_restoration'
                               or args.construct and key == 'yigd.construct_recovery').lower() + '\n' for key in keys))
    (root / 'options.txt').write_text('onboardAccessibility:false\nrenderDistance:2\nsimulationDistance:5\nguiScale:2\nmaxFps:60\npauseOnLostFocus:false\n')
    marker = {'owner': 'skyweave-grave-session', 'nonce': str(uuid.uuid4()), 'tcpPort': args.tcp_port,
              'repair': args.repair == 'on', 'construct': args.construct, 'overflow': args.overflow, 'productSha256': mods['skyweave_compat']['sha256'], 'mods': mods,
              'configSha256': digest(policy), 'transport': 'loopback TCP'}
    (root / 'grave-client-fixture.json').write_text(json.dumps(marker, indent=2) + '\n')
    vm, program = packaged_bootstrap(root)
    vm = [arg for arg in vm if not arg.startswith(('-Xmx', '-Xms'))]
    vm += ['-Xms512M', '-Xmx2G', '-Dskyweave_compat.probe.graveSession=true', '-Dneighbors.probe.graveRoot=' + str(root)]
    argument_file(root / 'vm.args', vm)
    argument_file(root / 'program.args', program)
    launch = {'command': [str(args.java.resolve(strict=True)), '@classpath.args', '@vm.args', 'net.neoforged.devlaunch.Main', '@program.args'],
              'inputHashes': {name: digest(source) for name, source in files.items()},
              'configHashes': {str(path.relative_to(root)): digest(path) for path in (root / 'config').rglob('*') if path.is_file()}}
    (root / 'launch.json').write_text(json.dumps(launch, indent=2) + '\n')


def run(root):
    root = root.resolve(strict=True)
    marker = json.loads((root / 'grave-client-fixture.json').read_text())
    if marker['owner'] != 'skyweave-grave-session' or (root / 'run-result.json').exists():
        raise ValueError('Expected a fresh prepared grave root')
    launch = json.loads((root / 'launch.json').read_text())
    for name, sha in launch['inputHashes'].items():
        if digest(root / 'mods' / name) != sha:
            raise ValueError('Prepared input changed: ' + name)
    for name, sha in launch['configHashes'].items():
        if digest(root / name) != sha:
            raise ValueError('Prepared policy changed: ' + name)
    start = time.monotonic()
    with (root / 'native.log').open('wb') as log:
        process = subprocess.Popen(launch['command'], cwd=root, stdout=log, stderr=subprocess.STDOUT)
        (root / 'native-pid.json').write_text(json.dumps({'pid': process.pid, 'root': str(root)}) + '\n')
        try:
            code = process.wait(timeout=180)
        except subprocess.TimeoutExpired:
            process.terminate()
            try:
                code = process.wait(timeout=15)
            except subprocess.TimeoutExpired:
                process.kill(); code = process.wait(timeout=10)
    result = {'nativeExit': code, 'pid': process.pid, 'seconds': round(time.monotonic() - start, 3)}
    for name in ['grave-client-result.json', 'grave-server-result.json']:
        path = root / name
        if path.is_file():
            result[name] = {'sha256': digest(path), 'passed': json.loads(path.read_text()).get('passed', False)}
    result['passed'] = code == 0 and all(result.get(name, {}).get('passed') for name in ['grave-client-result.json', 'grave-server-result.json'])
    (root / 'run-result.json').write_text(json.dumps(result, indent=2) + '\n')
    print(json.dumps(result))
    return 0 if result['passed'] else 1


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root', type=Path, required=True)
    parser.add_argument('--java', type=Path)
    parser.add_argument('--mod', type=Path, action='append', default=[])
    parser.add_argument('--config', type=Path)
    parser.add_argument('--tcp-port', type=int, default=0)
    parser.add_argument('--repair', choices=['on', 'off'], default='on')
    parser.add_argument('--construct', action='store_true', help='Actual Sable deck collision and construct grave, separately from the ordinary-island control')
    parser.add_argument('--overflow', action='store_true', help='Separate native grave-priority merge with newly acquired inventory and actual overflow drops')
    parser.add_argument('--run', action='store_true')
    args = parser.parse_args()
    if args.run:
        return run(args.root)
    prepare(args)
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
