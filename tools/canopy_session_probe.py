#!/usr/bin/env python3
"""Prepare the explicit minimum TCP canopy scene. Desktop access and initial focus admission belong to its caller."""
import argparse
import hashlib
import json
import re
import shutil
import sys
import tomllib
import uuid
from copy import copy
import zipfile
from pathlib import Path
from client_bootstrap import argument_file, packaged_bootstrap
from wingsuit_session_probe import run


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


EQUIPMENT_PROFILES = {
    'reference': {
        'curiosVersion': '9.6.0+1.21.1', 'backpackVersion': '10.1.41',
        'backpackSha256': 'c0fabf0ff28654f23a5a11697f2222377b5df2eb870deddd646e1f911ce0ffd1',
    },
    'current': {
        'curiosVersion': '9.6.1+1.21.1', 'backpackVersion': '10.1.42',
        'curiosSha256': '84188457b9ef22e74113f1856fca7ffeb1195445627bfdf976f2e3006f0f3f5b',
        'backpackSha256': '33aaf272a8227b42d32d7ff8cceaf96cef1ea74381507f3ff484a8276d66c299',
    },
}
EQUIPMENT_PROFILES['public-070'] = {
    **EQUIPMENT_PROFILES['current'],
    'reformVersion': '0.7.0',
    'reformSha256': 'bec0b1d79e68e00b10646ad03d94bfcc46f7aa5703a48cc7a775b686201491c1',
}


def validate_equipment_profile(mods, profile):
    selected = EQUIPMENT_PROFILES[profile]
    versions = {'reform': selected.get('reformVersion', '0.4.0'), 'parachutist': '1.1.0',
                'curios': selected['curiosVersion'], 'travelersbackpack': selected['backpackVersion']}
    for key, version in versions.items():
        if mods[key]['version'] != version:
            raise ValueError('Unsupported minimum artifact for ' + profile + ': ' + key)
    archives = {'parachutist': '3b47787eb97cff3b5f3ef92592ff55c19c8fea4af893091a110c5234f4c01cdb',
                'travelersbackpack': selected['backpackSha256'],
                'reform': selected.get('reformSha256', '179dbbc9caf062a13435d71f128626ccc65340bf60000e93490a6eedea449d4e')}
    if 'curiosSha256' in selected:
        archives['curios'] = selected['curiosSha256']
    for key, sha in archives.items():
        if mods[key]['sha256'] != sha:
            raise ValueError('Minimum original archive differs for ' + profile + ': ' + key)


def prepare(args):
    root = args.root.expanduser().resolve()
    if root.exists():
        raise ValueError('Use a fresh fixture root; existing inputs and evidence are preserved')
    if not args.java or not args.policy or not 1024 <= args.tcp_port <= 65535:
        raise ValueError('Explicit Java, matching policy and loopback port required')
    mods = {}
    files = {}
    for source in args.mod:
        source = source.expanduser().resolve(strict=True)
        if source.suffix != '.jar' or source.name in files:
            raise ValueError('Unique explicit artifact filenames required')
        with zipfile.ZipFile(source) as jar:
            if jar.testzip():
                raise ValueError('Corrupt explicit input')
            for item in tomllib.loads(jar.read('META-INF/neoforge.mods.toml').decode())['mods']:
                key = item['modId']
                if key in mods:
                    raise ValueError('Duplicate mod ID: ' + key)
                mods[key] = {'path': str(source), 'sha256': digest(source), 'version': item['version']}
        files[source.name] = source
    required = {'skyweave_compat', 'reform', 'parachutist', 'curios', 'travelersbackpack', 'skyweave_compat_probe', 'skyweave_client_probe'}
    if args.grapple_canopy:
        required |= {'grapplemod', 'yet_another_config_lib_v3'}
        for key, sha in {'grapplemod': '6e973cff926db4b70cf36b745933ebdc1469e2c02eefd245f9c2fe3bf2eb1248', 'yet_another_config_lib_v3': 'b5c30321b46cfaa521645a04aff89d2804d8167a25bb23ad4b1ae8da73093a2f'}.items():
            if key not in mods or mods[key]['sha256'] != sha:
                raise ValueError('Exact native hook provider required: ' + key)
        if not args.grapple_properties or digest(args.grapple_properties.resolve(strict=True)) != 'a276d6cf52e6c35e837a0efad7e0ae9483937c520ee370d63752704e4a7e8f1f':
            raise ValueError('Exact original grapple property input required')
    if set(mods) != required:
        raise ValueError('This minimum control requires exactly its selected explicit gameplay/library/probe artifacts')
    validate_equipment_profile(mods, args.equipment_profile)
    movement_trace = False
    with zipfile.ZipFile(mods['skyweave_compat_probe']['path']) as probe:
        roster = json.loads(probe.read('skyweave_canopy_session_probe.mixins.json'))
        if roster.get('mixins') != ['CanopyToggleWitness'] or 'design/inherent/skyweavecompat/probe/mixin/canopy/CanopyToggleWitness.class' not in probe.namelist():
            raise ValueError('Exact native canopy-toggle observer roster required')
        if args.grapple_canopy:
            hook_roster = json.loads(probe.read('skyweave_wingsuit_session_probe.mixins.json'))
            movement_trace = 'GrappleCanopyMovementTraceMixin' in hook_roster['mixins']
            movement_class = 'design/inherent/skyweavecompat/probe/mixin/wingsuit/GrappleCanopyMovementTraceMixin.class' in probe.namelist()
            if movement_trace != movement_class: raise ValueError('Movement trace roster/class mismatch')
            if 'GrappleWingKeyTraceMixin' not in hook_roster['mixins']:
                raise ValueError('Original native hook key observer required')
    if args.instruments:
        with zipfile.ZipFile(mods['skyweave_client_probe']['path']) as probe:
            roster = json.loads(probe.read('skyweave_distance_probe.mixins.json'))
            if 'InstrumentHudWitnessMixin' not in roster['client'] or 'design/inherent/skyweavecompat/clientprobe/ClientCanopyInstruments.class' not in probe.namelist():
                raise ValueError('Actual instrument HUD observer required')
    policy = args.policy.resolve(strict=True)
    if digest(policy) != '899ebae03ca03509c53ed104f5f00c7dd657bda8534a22ef5f313699d0843eda':
        raise ValueError('Unqualified assembly-policy input')
    with zipfile.ZipFile(mods['skyweave_compat']['path']) as jar:
        if 'design/inherent/skyweavecompat/parachutist/CanopySourcePacket.class' not in jar.namelist():
            raise ValueError('Selected artifact lacks the actual source bridge')
    root.mkdir(parents=True)
    (root / 'mods').mkdir()
    for name, source in files.items():
        shutil.copy2(source, root / 'mods' / name)
    config = root / 'config/skyweave'; (config / 'data-packs').mkdir(parents=True)
    shutil.copy2(policy, config / 'data-packs/parachutist-equipment.zip')
    (config / 'skyweave_compat-features.properties').write_text('parachutist.equipment=' + str(not args.native_pouch_control).lower() + '\nparachutist.backpack_canopy=' + str(not args.native_pouch_control).lower() + '\nparachutist.red_bull_removal=false\n')
    if args.instruments:
        (root / 'config/parachutist-client.toml').write_text('showInstrumentHud=true\nshowWorldY=true\nshowCanopyStatus=true\n')
    if args.grapple_canopy:
        with (config / 'skyweave_compat-features.properties').open('a') as out:
            out.write('grapplemod.shared_use=' + str(not args.native_shared_use).lower() + '\n')
            if args.canopy_handoff is not None: out.write('grapplemod.canopy_handoff=' + str(args.canopy_handoff == 'on').lower() + '\n')
        shutil.copy2(args.grapple_properties, root / 'config/grapplemod-properties.json')
    (root / 'config/parachutist-server.toml').write_text('deploymentTicks=0\n')
    (root / 'options.txt').write_text('version:3955\nonboardAccessibility:false\nskipMultiplayerWarning:true\npauseOnLostFocus:false\nenableVsync:false\nmaxFps:60\nrenderDistance:3\nsimulationDistance:5\n')
    marker = {'owner': 'skyweave-canopy-session', 'canopySession': True, 'equipmentProfile': args.equipment_profile, 'nonce': str(uuid.uuid4()), 'inputs': mods,
              'canopyMovementTrace': movement_trace and bool(args.grapple_landing), 'canopyHandoff': args.canopy_handoff, 'canopyLanding': args.grapple_landing, 'canopyInstruments': args.instruments, 'canopyGrapple': args.grapple_canopy, 'grappleWing': bool(args.grapple_canopy), 'nativeSharedUse': args.native_shared_use, 'canopyEntityUse': args.entity_use, 'canopyActions': args.actions or args.ongoing_use or args.use_transitions or args.climbing,
              'canopyOngoingUse': args.ongoing_use, 'canopyUseTransitions': args.use_transitions,
              'canopyClimbing': args.climbing, 'canopyLifecycle': args.lifecycle or args.reconnect, 'canopyReconnect': args.reconnect, 'canopyUpgradeMenu': args.upgrade_menu, 'canopyPresentation': args.presentation, 'canopyTrackingTransitions': args.tracking_transitions, 'nativePouchControl': args.native_pouch_control, 'subjectName': args.subject_name,
              'tcpPort': args.tcp_port, 'productSha256': mods['skyweave_compat']['sha256'], 'providerSha256': mods['parachutist']['sha256'],
              'scope': 'Minimum actual TCP native-H source binding/withdrawal and snapshots; setup equipment and camera only. No shared Use, hardware, menu/disk, shader or whole-E0 claim',
              'transport': 'loopback TCP', 'policyDataInputs': {'parachutist-equipment.zip': digest(policy)}}
    if args.upgrade_menu:
        marker['scope'] = 'Native TCP backpack screen removal/reinsertion and inventory crafting recovery; fixture setup and read-only inspection only. No hardware, hostile-packet, fresh-JVM or whole-E0 claim'
    if args.presentation:
        marker['scope'] = 'Actual TCP owner canopy mesh/source/texture and view/reload observations; native chest pouch control is separate from rig/backpack qualification'
    (root / 'wingsuit-client-fixture.json').write_text(json.dumps(marker, indent=2) + '\n')
    vm, program = packaged_bootstrap(root)
    vm = [arg for arg in vm if not arg.startswith(('-Xmx', '-Xms')) and arg not in {'-XX:+UseG1GC', '-XX:+UseZGC', '-XX:+ZGenerational'}]
    if any(arg.startswith('-XX:+Use') and arg.endswith('GC') for arg in vm):
        raise ValueError('Unexpected collector in bootstrap')
    vm += ['-Xms512M', '-Xmx' + args.heap, '-XX:+UseZGC', '-XX:+ZGenerational', '-Dmixin.debug.export=true',
           '-Dskyweave_compat.probe.canopySession=true', '-Dneighbors.probe.canopySession=true',
           '-Dneighbors.probe.wingsuitRoot=' + str(root), '-Dowo.handshake.enabled=true']
    if args.instruments: vm.append('-Dskyweave_compat.probe.instruments=true')
    if args.presentation: vm.append('-Dskyweave_compat.probe.canopyPresentation=true')
    if sys.platform == 'darwin' and '-XstartOnFirstThread' not in vm:
        vm.append('-XstartOnFirstThread')
    for key, value in [('--username', args.subject_name), ('--width', '960'), ('--height', '640')]:
        if key in program:
            program[program.index(key) + 1] = value
        else:
            program += [key, value]
    argument_file(root / 'vm.args', vm); argument_file(root / 'program.args', program)
    launch = {'command': [str(args.java.resolve(strict=True)), '@classpath.args', '@vm.args', 'net.neoforged.devlaunch.Main', '@program.args'],
              'inputHashes': {name: digest(root / 'mods' / name) for name in files},
              'configHashes': {str(p.relative_to(root)): digest(p) for p in (root / 'config').rglob('*') if p.is_file()}}
    for name in ['options.txt', 'vm.args', 'program.args', 'classpath.args', 'wingsuit-client-fixture.json']:
        launch['configHashes'][name] = digest(root / name)
    (root / 'launch.json').write_text(json.dumps(launch, indent=2) + '\n')
    print(json.dumps({'prepared': str(root), 'modFiles': len(files), 'nativeLaunchStarted': False}))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root', type=Path, required=True)
    parser.add_argument('--java', type=Path)
    parser.add_argument('--policy', type=Path)
    parser.add_argument('--tcp-port', type=int, default=0)
    parser.add_argument('--mod', type=Path, action='append', default=[])
    parser.add_argument('--run', action='store_true')
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument('--grapple-canopy', choices=['rig-first', 'backpack-wing-first', 'backpack-first'], help='Native single-hook attachment with rig/BP canopy, dedicated H transition/detach/reentry')
    parser.add_argument('--grapple-landing', choices=['canopy-first', 'hook-first', 'retract', 'hook-only', 'fling-rehook', 'canopy-only', 'source-loss'], help='Separate ceiling-hook input sequence through actual impact; requires a canopy-first equipment profile')
    parser.add_argument('--canopy-handoff', choices=['on', 'off'], help='Explicit canopy/hook handoff control; select the same value on the served endpoint')
    parser.add_argument('--heap', choices=['2G', '4G', '12G'], default='12G', help='Explicit disposable client heap; historical default unchanged')
    parser.add_argument('--native-shared-use', action='store_true', help='With canopy-first hook control, explicit Shared Use false and original native poll behavior')
    parser.add_argument('--grapple-properties', type=Path)
    mode.add_argument('--instruments', action='store_true', help='Native altimeter/goggle HUD and queries during actual rig/backpack canopy descent over TCP')
    mode.add_argument('--entity-use', action='store_true', help='Native TCP entity Use: main/off-hand shearing, armor transfer, wing refusal and foreign permission denial')
    mode.add_argument('--actions', action='store_true', help='Separate native rebound/SneakUse/block-placement and wing-restriction journey')
    mode.add_argument('--ongoing-use', action='store_true', help='Separate actual apple Use followed by native wing entry with Use held')
    mode.add_argument('--use-transitions', action='store_true', help='Separate charged bow retirement and native apple/bow Use in rig/backpack canopy modes')
    mode.add_argument('--climbing', action='store_true', help='Native H descent into ladder, climb/exit and fresh-key reentry for rig/backpack/exhausted-rig sources')
    mode.add_argument('--lifecycle', action='store_true', help='Actual TCP rig/backpack dimension transfer and native death/automatic respawn; same-payload fresh H')
    mode.add_argument('--reconnect', action='store_true', help='Separate actual TCP logout/login with bound rig/backpack; native player save/load and fresh H')
    mode.add_argument('--upgrade-menu', action='store_true', help='Native worn backpack screen removal/reinsertion, source retirement and inventory crafting recovery over TCP')
    mode.add_argument('--presentation', action='store_true', help='Actual native owner canopy/harness/pouch meshes and fabric across views and reload')
    parser.add_argument('--tracking-transitions', action='store_true', help='With paired presentation, native tracking departure/reentry and bound-source withdrawal; no ordinary owner-view replay')
    parser.add_argument('--tracking-viewer-root', type=Path, help='With managed presentation, prepare a reciprocal native spectator client; no synthetic player or remote input')
    parser.add_argument('--native-pouch-control', action='store_true', help='With presentation, explicitly disable equipment/backpack adapters and use original chest canopy as native pouch-positive control')
    parser.add_argument('--equipment-profile', choices=EQUIPMENT_PROFILES, default='reference', help='Explicit reference, current-gear/legacy-reform, or public-070 cohort; every selected archive remains pinned')
    parser.add_argument('--subject-name', default='E0CanopyProbe', help='Presentation only: native offline player name for actual default wide/slim skin selection; no skin override')
    args = parser.parse_args()
    if not re.fullmatch(r'[A-Za-z0-9_]{1,16}', args.subject_name) or args.subject_name != 'E0CanopyProbe' and not args.presentation:
        parser.error('Alternate bounded subject names require --presentation')
    if args.native_pouch_control and not args.presentation:
        parser.error('--native-pouch-control requires --presentation')
    if args.tracking_transitions and (not args.presentation or not args.tracking_viewer_root):
        parser.error('--tracking-transitions requires --presentation and a fresh --tracking-viewer-root')
    if args.canopy_handoff is not None and not args.grapple_landing:
        parser.error('--canopy-handoff requires an explicit landing diagnostic')
    if args.grapple_landing and args.grapple_canopy not in {'rig-first', 'backpack-first'}:
        parser.error('--grapple-landing requires rig-first or backpack-first')
    if args.native_shared_use and args.grapple_canopy not in {'rig-first', 'backpack-first'}:
        parser.error('--native-shared-use requires a canopy-first hook profile')
    if args.grapple_properties and not args.grapple_canopy:
        parser.error('--grapple-properties requires --grapple-canopy')
    if args.run:
        marker = json.loads((args.root / 'wingsuit-client-fixture.json').read_text())
        if marker.get('owner') != 'skyweave-canopy-session' or not marker.get('canopySession'):
            raise ValueError('Expected a sealed canopy scene')
        return run(args)
    if args.tracking_viewer_root:
        if not args.presentation or args.native_pouch_control or args.tracking_viewer_root.resolve() == args.root.resolve() or args.tracking_viewer_root.exists() or args.subject_name == 'E0CanopyViewer':
            parser.error('Tracking requires managed presentation, distinct fresh roots, and separate actor/viewer names')
        peer = copy(args)
        peer.root = args.tracking_viewer_root
        peer.subject_name = 'E0CanopyViewer'
        prepare(args)
        prepare(peer)
        nonce = str(uuid.uuid4())
        for path, other, role in [(args.root, peer.root, 'primary'), (peer.root, args.root, 'viewer')]:
            path = path.resolve()
            marker_path = path / 'wingsuit-client-fixture.json'
            marker = json.loads(marker_path.read_text())
            marker.update(canopyTrackingRole=role, trackingPeerRoot=str(other.resolve()), trackingNonce=nonce)
            marker_path.write_text(json.dumps(marker, indent=2) + '\n')
            launch_path = path / 'launch.json'
            launch = json.loads(launch_path.read_text())
            launch['configHashes']['wingsuit-client-fixture.json'] = digest(marker_path)
            launch_path.write_text(json.dumps(launch, indent=2) + '\n')
    else:
        prepare(args)
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
