#!/usr/bin/env python3
"""Exercise native mod/host routes and their original forms in a retained minimum client."""
import argparse
import json
from pathlib import Path
import shutil
import subprocess
import time
from reform_probe import Client, digest, packaged_command
from reform_workspace_probe import open_information, capture


def run(java, artifacts, output):
    if output.exists():
        raise ValueError('Choose a fresh evidence directory')
    output.mkdir(parents=True)
    game = output / 'runtime'
    (game / 'mods').mkdir(parents=True)
    for path in artifacts:
        shutil.copy2(path, game / 'mods' / path.name)
    (game / 'config-review-fixture.json').write_text('{}\n')
    (game / 'options.txt').write_text('onboardAccessibility:false\nguiScale:2\nfullscreen:false\n'
                                    'overrideWidth:1100\noverrideHeight:760\nrenderDistance:2\nsimulationDistance:5\nmaxFps:40\n')
    features = game / 'config/skyweave/skyweave_compat-features.properties'
    features.parent.mkdir(parents=True)
    features.write_bytes(b'# Native menu fixture\r\nnavigation\\.wayfinder = tr\\\r\n ue\r\n')
    initial = features.read_bytes()
    report = {'status': 'FAIL', 'artifacts': {str(p): digest(p) for p in artifacts}, 'boots': [],
              'scope': 'Original Configure native navigation, canonical form controls, owner/draft/history/save and fresh-JVM readback; no optional gameplay, physical input, world, or performance claim'}
    try:
        for reopen in (False, True):
            for name in ('config-review-control.json', 'config-review-state.json'):
                (game / name).unlink(missing_ok=True)
            boot = {'reopen': reopen}
            report['boots'].append(boot)
            with (output / ('reopen.log' if reopen else 'first.log')).open('wb') as console:
                process = subprocess.Popen(packaged_command(game, java, gameplay=False), cwd=game,
                                           stdout=console, stderr=subprocess.STDOUT)
                boot['pid'] = process.pid
                (output / 'native-processes.json').write_text(json.dumps(report['boots'], indent=2) + '\n')
                client = Client(game, process)
                client.deadline = time.monotonic() + 300
                try:
                    client.ready_context()
                    first = client.proof('reform-catalog-proof', 'reform-catalog-proof.json')
                    boot['initial'] = first
                    assert first['homeSelected']
                    assert not any(owner['opened'] for owner in first['owners']), first['owners']
                    rows = [row for row in first['composition'] if row['placement'].startswith('skyweave_compat:features/')]
                    keys = [row['placement'].split('features/', 1)[1] for row in rows]
                    assert len(keys) == len(set(keys)) == 183, keys
                    assert all(row['route'] == 'skyweave_compat:features' for row in rows)
                    assert all(len(row['path']) == 2 and row['path'][0].startswith('skyweave_compat:catalog/mod/') for row in rows)
                    assert all(row['title'] == 'Fixes' for row in rows), rows
                    blue_map = next(row for row in first['composition'] if row['placement'] == 'skyweave_compat:files/bluemap')
                    assert blue_map['placementTitle'] == 'BlueMap viewer', blue_map
                    assert all('inactive in this session' not in row['placementHelp'] for row in first['composition'])
                    assert not any('/documents/' in row['placement'] or '/catalog/integrations' in '/'.join(row['path'])
                                   for row in first['composition'])
                    target = next(row for row in rows if row['placement'].endswith('/navigation.wayfinder'))
                    assert target['path'] == ['skyweave_compat:catalog/mod/minecraft', 'skyweave_compat:catalog/mod/minecraft/server']
                    for route in target['path']:
                        client.act('reform-category', id=route)
                        assert features.read_bytes() == initial if not reopen else features.read_bytes() != initial
                    if not reopen:
                        # Use the original shell's one search; no second custom picker.
                        state = client.act('snapshot')
                        inputs = [row for row in state['widgets'] if 'value' in row and row['label'] == 'Search settings']
                        assert len(inputs) == 1, inputs
                        client.field('', 'no-native-menu-entry-matches', label='Search settings')
                        assert features.read_bytes() == initial
                        client.act('snapshot')
                        client.field('no-native-menu-entry-matches', '', label='Search settings')
                    client.navigate('skyweave_compat:features/navigation.wayfinder')
                    editor = client.ready_editor()
                    assert editor['document'] == 'skyweave_compat:features'
                    assert editor['draft'].get('navigation.wayfinder', True) is (not reopen), editor
                    if not reopen:
                        client.act('reform-field-click', field='navigation.wayfinder')
                        changed = client.until(lambda: value if (value := client.ready_editor())['dirty'] else None,
                                               'Original field did not stage')
                        assert changed['draft']['navigation.wayfinder'] is False
                        assert features.read_bytes() == initial
                        boot['information'] = open_information(client)
                        assert boot['information']['key'] == 'navigation.wayfinder'
                        assert boot['information']['purpose'] == 'Teleport to targeted terrain after the server checks the destination’s footing. Operators only by default.'
                        client.reveal('Close information')
                        client.click('Close information')
                        client.navigate('skyweave_compat:features/bluemap.viewer')
                        boot['blueMapInformation'] = open_information(client, field='bluemap.viewer')
                        facts = {row['label']: row['value'] for row in boot['blueMapInformation']['facts']}
                        assert facts['Physical scope'] == 'Dedicated server', facts
                        assert facts['Running adaptation'] != 'Active', facts
                        client.reveal('Close information')
                        client.click('Close information')
                        # The guarded context may not manufacture a running server or lose the draft.
                        client.act('reform-category', id='skyweave_compat:context/running_world')
                        state = client.act('snapshot')
                        assert not any(widget['label'] == 'Edit world policies' for widget in state['widgets'])
                        client.navigate('skyweave_compat:features/navigation.wayfinder')
                        assert client.ready_editor()['draft']['navigation.wayfinder'] is False
                        boot['captures'] = []
                        for suffix, width, height, scale in [('wide', 1100, 760, 2), ('narrow', 700, 500, 2), ('high-gui', 1100, 760, 4)]:
                            client.act('resize', width=width, height=height)
                            client.act('scale', value=scale)
                            client.ready_editor()
                            assert client.ready_editor()['draft']['navigation.wayfinder'] is False
                            boot['captures'].append(capture(client, output, 'reform-native-menu-' + suffix + '.png'))
                        client.act('resize', width=1100, height=760)
                        client.act('scale', value=2)
                        client.ready_editor()
                        client.click('Save for restart')
                        client.until(lambda: features.read_bytes() != initial, 'Original save did not write')
                        assert features.read_bytes().startswith(b'# Native menu fixture\r\n')
                        receipt = client.proof('reform-receipt', 'reform-receipt.json')
                        assert receipt['persistence'] == 'SAVED', receipt
                        boot['saveReceipt'] = receipt
                        boot['saved'] = features.read_text()
                    client.act('quit')
                    assert process.wait(timeout=25) == 0
                    boot['nativeExit'] = 0
                finally:
                    if process.poll() is None:
                        process.terminate()
                        try:
                            process.wait(timeout=15)
                        except subprocess.TimeoutExpired:
                            process.kill()
                            process.wait(timeout=10)
                    boot['actualExit'] = process.returncode
        report['status'] = 'PASS'
    finally:
        (output / 'receipt.json').write_text(json.dumps(report, indent=2) + '\n')
    return report


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--java', required=True, type=Path)
    parser.add_argument('--compat', required=True, type=Path)
    parser.add_argument('--probe', required=True, type=Path)
    parser.add_argument('--reform', required=True, type=Path)
    parser.add_argument('--output', required=True, type=Path)
    args = parser.parse_args()
    result = run(args.java, [args.compat.resolve(strict=True), args.probe.resolve(strict=True), args.reform.resolve(strict=True)], args.output.resolve())
    print(json.dumps({'status': result['status'], 'receipt': str(args.output / 'receipt.json')}))
