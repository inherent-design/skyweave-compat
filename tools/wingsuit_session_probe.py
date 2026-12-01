#!/usr/bin/env python3
"""Prepare or run a marked packaged-client wingsuit session; desktop access is coordinated by the caller."""
import argparse
import hashlib
import json
import re
from pathlib import Path
import shutil
import subprocess
import sys
import time
import tomllib
import zipfile

from client_bootstrap import argument_file, packaged_bootstrap


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def prepare(args):
    root = args.root.resolve()
    if root.exists():
        raise ValueError('Select a new owned fixture directory; existing inputs and evidence are preserved')
    inputs = {}
    mods = {}
    for path in args.mod:
        path = path.resolve(strict=True)
        if path.name in inputs or path.suffix != '.jar':
            raise ValueError('Each explicit gameplay/probe JAR must have a unique filename')
        with zipfile.ZipFile(path) as archive:
            if archive.testzip() is not None:
                raise ValueError('Corrupt explicit artifact')
            metadata = tomllib.loads(archive.read('META-INF/neoforge.mods.toml').decode())
            for entry in metadata['mods']:
                if entry['modId'] in mods:
                    raise ValueError('Duplicate native mod identity: ' + entry['modId'])
                mods[entry['modId']] = {'path': str(path), 'sha256': digest(path), 'version': entry['version']}
        inputs[path.name] = path
    required = {'skyweave_compat', 'reform', 'parachutist', 'curios', 'accessories',
                'accessories_compat_layer', 'owo', 'travelersbackpack', 'skyweave_compat_probe', 'skyweave_client_probe'}
    if not required <= mods.keys() or mods['parachutist']['sha256'] != '3b47787eb97cff3b5f3ef92592ff55c19c8fea4af893091a110c5234f4c01cdb':
        raise ValueError('Exact provider and explicit current equipment/probe cohort required')
    if (args.creative_config_readback or args.creative_config_trace) and any(key not in mods or mods[key]['version'] != version
                                            for key, version in {'creativecore': '2.13.55', 'cmdcam': '2.2.9'}.items()):
        raise ValueError('Config observation requires explicit exact CreativeCore 2.13.55 and CMDcam 2.2.9 inputs')
    if args.acquisition and not args.progression:
        parser.error('--acquisition requires --progression')
    if args.progression and (not {'ftbquests', 'questlog'} <= mods.keys() or mods['ftbquests']['version'] != '2101.1.38' or mods['questlog']['version'] != '3.5.4'):
        raise ValueError('Progression control requires the exact native FTB/Questlog cohort')
    if args.grapple_wing and (not {'grapplemod', 'yet_another_config_lib_v3'} <= mods.keys() or mods['grapplemod']['sha256'] != '6e973cff926db4b70cf36b745933ebdc1469e2c02eefd245f9c2fe3bf2eb1248'):
        raise ValueError('Grapple/wing requires the exact locked hook artifact and its declared YACL provider')
    if args.rope_wing:
        for key, sha in {'simulated': '6a7d67e29029836ee366bd5d7d8a67e2581923975ad00e8fa478cad9dcb624c8',
                         'climbable_ropes': 'd227c3206393c86f03599df3c5336bb66846738496c39e95f7c7de1843524c3d',
                         'create': 'ef87fe5709f1ba1f5b8bb20a2925b5afb4669e178fd6d8bf10c167759eefe37a',
                         'sable': '9c199157843bf953a47dff625fc5bb41c01a90538d35ad18e6996bbcb8a617c2'}.items():
            if key not in mods or mods[key]['sha256'] != sha:
                raise ValueError('Rope control requires exact native provider: ' + key)
    rope_config = {}
    if args.rope_wing:
        for name in ['climbable_ropes-server.toml', 'climbable_ropes-client.toml',
                     'simulated-server.toml', 'simulated-client.toml',
                     'sable-server.toml', 'sable-common.toml', 'sable-client.toml']:
            path = (args.rope_config / name).resolve(strict=True)
            if path.stat().st_size > 1048576:
                raise ValueError('Rope provider config exceeds the explicit input bound')
            tomllib.loads(path.read_text())
            rope_config[name] = path
    if not args.client_policy and not args.policy_packs:
        raise ValueError('Current world controls require exact --policy-packs inputs')
    policies = {}
    if args.policy_packs:
        for name, sha in {
            'parachutist-equipment.zip': '899ebae03ca03509c53ed104f5f00c7dd657bda8534a22ef5f313699d0843eda',
            'parachutist-red-bull-removal.zip': '0937d43af99a7e28e3770e3550379e98e59f0955024c0ee9ded5d96890c4c069',
        }.items():
            path = (args.policy_packs / name).resolve(strict=True)
            if digest(path) != sha:
                raise ValueError('Client data-side control requires the exact qualified policy bundle: ' + name)
            policies[name] = path
    with zipfile.ZipFile(mods['skyweave_compat_probe']['path']) as archive:
        roster = json.loads(archive.read('skyweave_wingsuit_session_probe.mixins.json'))
    if args.equipment and 'WingsuitEquipmentUseTraceMixin' not in roster['mixins']:
        raise ValueError('Equipment input controls require the actual native Use observer roster')
    if args.equipment_menu and "WingsuitEquipmentMenuTraceMixin" not in roster["mixins"]:
        raise ValueError("Equipment menu requires actual native packet observer roster")
    if args.equipment_break:
        with zipfile.ZipFile(mods['skyweave_client_probe']['path']) as archive:
            if 'CuriosBreakClientWitnessMixin' not in json.loads(archive.read('skyweave_distance_probe.mixins.json'))['client']:
                raise ValueError('Break control requires its native client notification observer')
    if args.grapple_wing and 'GrappleWingKeyTraceMixin' not in roster['mixins']:
        raise ValueError('Grapple/wing requires actual original key source observers')
    if args.rope_wing and 'RopePacketTraceMixin' not in roster['mixins']:
        raise ValueError('Rope control requires the original packet source observer')
    if (args.rope_restart or args.rope_landing) and 'RopeFlightCommandTraceMixin' not in roster['mixins']:
        raise ValueError('Rope restart requires the passive original flight-command observer')
    if args.rope_landing and 'RopeFallResultTraceMixin' not in roster['mixins']:
        raise ValueError('Rope landing requires the passive final fall-result observer')
    if args.grapple_variant.endswith(('motor', 'rocket')):
        with zipfile.ZipFile(mods['skyweave_client_probe']['path']) as archive:
            selected = set(json.loads(archive.read('skyweave_distance_probe.mixins.json'))['client'])
        if not {'GrapplePoweredMotionAccess', 'GrappleMotorWitnessMixin', 'GrappleRocketWitnessMixin'} <= selected:
            raise ValueError('Powered hook controls require actual original motor/rocket observers')
    if args.grapple_variant.endswith('retract'):
        with zipfile.ZipFile(mods['skyweave_client_probe']['path']) as archive:
            selected = set(json.loads(archive.read('skyweave_distance_probe.mixins.json'))['client'])
        if not {'GrappleRopeControlAccess', 'GrappleRopeWitnessMixin'} <= selected:
            raise ValueError('Retraction/swing controls require actual original rope operation observers')
    if args.creative_config_trace:
        with zipfile.ZipFile(mods['skyweave_client_probe']['path']) as archive:
            client_roster = json.loads(archive.read('skyweave_distance_probe.mixins.json'))
        if not {'CreativeConfigRegistrationWitnessMixin', 'CreativeConfigLookupWitnessMixin'} <= set(client_roster['client']):
            raise ValueError('Config producer trace requires both original registration and lookup observers')
    if args.flight_early_packet:
        with zipfile.ZipFile(mods['skyweave_client_probe']['path']) as archive:
            client_roster = json.loads(archive.read('skyweave_distance_probe.mixins.json'))
        if 'WingsuitEarlyPacketClientTraceMixin' not in client_roster['client']:
            raise ValueError('Early packet control requires the actual original-teleport callback roster')
    if args.instruments:
        with zipfile.ZipFile(mods['skyweave_client_probe']['path']) as archive:
            if 'InstrumentHudWitnessMixin' not in json.loads(archive.read('skyweave_distance_probe.mixins.json'))['client']:
                raise ValueError('Instrument control requires its actual registered-HUD observer')
    if args.flight_presentation:
        with zipfile.ZipFile(mods['skyweave_client_probe']['path']) as archive:
            if not {'WingsuitLayerWitnessMixin', 'WingsuitMovesPoseWitnessMixin', 'WingsuitTouchPoseWitnessMixin',
                    'WingsuitYawExtractWitnessMixin', 'WingsuitYawBlendWitnessMixin', 'WingsuitYawModelWitnessMixin',
                    'WingsuitCapeTurnWitnessMixin', 'WingsuitFlightAngleWitnessMixin', 'WingsuitModelSpaceWitnessMixin'} <= set(json.loads(archive.read('skyweave_distance_probe.mixins.json'))['client']):
                raise ValueError('Flight presentation requires the actual native body-layer observer')
            if args.expect_flight_rotation and 'WingsuitCosineCorrectionWitnessMixin' not in json.loads(archive.read('skyweave_distance_probe.mixins.json'))['client']:
                raise ValueError('Flight rotation control requires the actual owned numerical-helper observer')
    if args.grapple_wing and (args.grapple_properties.stat().st_size > 1048576 or not isinstance(json.loads(args.grapple_properties.read_text()), dict)):
        raise ValueError('Bounded explicit native hook property object required')
    root.mkdir(parents=True)
    (root / 'mods').mkdir()
    for name, path in inputs.items():
        shutil.copy2(path, root / 'mods' / name)
    config = root / 'config/skyweave'
    config.mkdir(parents=True)
    (config / 'skyweave_compat-features.properties').write_text(
        f'parachutist.equipment={str(not args.native_canopies).lower()}\nparachutist.red_bull_removal={str(not args.native_drink).lower()}\n'
        'accessories_compat_layer.curios_bindings=true\n' +
        ('grapplemod.shared_use=true\n' if args.grapple_wing else ''))
    if args.equipment_break:
        with (config / 'skyweave_compat-features.properties').open('a') as feature_file:
            feature_file.write('accessories_compat_layer.curio_break=' + str(args.equipment_break == 'repaired').lower() + '\n')
    if args.grapple_wing:
        shutil.copy2(args.grapple_properties, root / 'config/grapplemod-properties.json')
    if args.rope_wing:
        keys = set(re.findall(r'\("([a-z0-9_]+(?:\.[a-z0-9_]+)+)"',
                              (Path(__file__).resolve().parents[1] / 'src/main/java/design/inherent/skyweavecompat/Feature.java').read_text()))
        enabled = {'minecraft.patrol_probability', 'navigation.wayfinder',
                   'accessories_compat_layer.curio_break', 'accessories_compat_layer.curios_bindings'}
        if not args.native_canopies:
            enabled.add('parachutist.equipment')
        if not args.native_drink:
            enabled.add('parachutist.red_bull_removal')
        if args.rope_canopy == 'backpack':
            enabled.add('parachutist.backpack_canopy')
        if not enabled <= keys:
            raise ValueError('Native rope fixture feature catalog changed')
        (config / 'skyweave_compat-features.properties').write_text(
            ''.join(key + '=' + str(key in enabled).lower() + '\n' for key in sorted(keys)))
        for name, path in rope_config.items():
            shutil.copy2(path, root / 'config' / name)
    (root / 'config/dynamic_fps.json').write_text('{"enabled":false}\n')
    if policies:
        (config / 'data-packs').mkdir()
        for name, path in policies.items():
            shutil.copy2(path, config / 'data-packs' / name)
    # Pinned Minecraft 1.21.1 native options schema; string key names must not enter legacy numeric-key migration.
    (root / 'options.txt').write_text('version:3955\nonboardAccessibility:false\npauseOnLostFocus:false\nenableVsync:false\nmaxFps:60\nrenderDistance:3\nsimulationDistance:5\n' +
        ('key_key.inventory:key.keyboard.h\n' if args.client_policy else '') +
        ('key_accessories.key.open_accessories_screen:key.keyboard.unknown\n' if args.rope_canopy else ''))
    marker = {'owner': 'skyweave-wingsuit-session', 'scope': ('Disposable native client control/tooltip inspection; no world or gameplay acceptance' if args.client_policy else 'Disposable native flight/landing control with explicit marked landing selection; not whole-E0 acceptance'),
              'productSha256': mods['skyweave_compat']['sha256'], 'providerSha256': mods['parachutist']['sha256'],
              'inputs': mods, 'transport': ('native client UI only' if args.client_policy else ('integrated' if args.tcp_port is None else 'loopback TCP'))}
    marker['finalFallResultObserver'] = not (args.equipment or args.instruments) and 'WingsuitFallResultTraceMixin' in roster['mixins']
    marker['equipmentUseObserver'] = args.equipment and 'WingsuitEquipmentUseTraceMixin' in roster['mixins']
    marker['clientPolicy'] = args.client_policy
    marker['equipment'] = args.equipment
    marker['equipmentMenu'] = args.equipment_menu
    if args.equipment:
        marker['equipmentCaseCount'] = 6 if args.equipment_menu else 8
        marker['scope'] = 'Connected native mouse/per-hand equipment Use and item/component replication; no equipment GUI, flight, tracked rendering or saved migration acceptance'
    if args.equipment_menu:
        marker['scope'] = 'Connected original Accessories screen callbacks, native menu packets and full component replication; not hardware input, other screen variants, flight, tracked world rendering or disk migration'
    if args.equipment_break:
        marker['equipmentBreak'] = args.equipment_break
        marker['equipmentCaseCount'] = 3
        marker['scope'] = 'Controlled native server durability/break callback and TCP self notification/gear replication; original or repaired cancellation boundary. Not natural combat wear, tracked peer, hardware input, disk or full playing cohort.'
    marker['policyDataInputs'] = {name: digest(path) for name, path in policies.items()}
    marker['inventoryKeyFixture'] = args.client_policy
    marker['wingsuitOnly'] = not args.native_canopies
    marker['drinkRemoval'] = not args.native_drink
    marker['expectRetiredPresentation'] = args.expect_retired_presentation
    marker['safeLanding'] = args.safe_landing
    marker['flightPresentation'] = args.flight_presentation
    marker['presentationLayers'] = args.presentation_layers
    marker['trackingRole'] = args.tracking_role
    marker['creativeConfigReadback'] = args.creative_config_readback
    marker['creativeConfigTrace'] = args.creative_config_trace
    if args.tracking_role != 'none':
        marker['trackingPeerRoot'] = str(args.tracking_peer_root.resolve())
        marker['trackingNonce'] = args.tracking_nonce
    marker['expectedPresentationSkin'] = 'WIDE' if args.presentation_profile == 'wide' else 'SLIM'
    marker['expectFlightRotation'] = args.expect_flight_rotation
    marker['acquisition'] = args.acquisition
    marker['acquisitionReopen'] = args.acquisition_reopen
    marker['progression'] = args.progression
    if args.progression:
        marker['scope'] = 'Native synced quest display/book plus original server recipe/predicate kernels; no inventory/progress/reward writes'
    if args.acquisition:
        marker['scope'] = 'Native survival crafting menu, actual ingredient debit and item acquisition, native quest completion/FTB reward control plus one explicit stale duplicate packet; fixture ingredients/table only'
    if args.acquisition_reopen:
        marker['scope'] = 'Original native openWorld loads an owned closed acquisition save copy; preserved inventory/components/progression and one post-reopen stale FTB reward refusal, no grants/crafting/source writes'
    marker['instrumentGeometry'] = args.instrument_geometry
    marker['instruments'] = args.instruments
    if args.instrument_geometry:
        marker['scope'] = 'Original registered HUD/query in static native columns and main/off/helmet/CuriosHead sources, GUI visibility and measured bounded work; not moving Sable bodies or universal cost'
    marker['grappleWing'] = args.grapple_wing
    marker['grappleVariant'] = args.grapple_variant
    marker['grapplePermission'] = args.grapple_permission
    marker['grapplePowered'] = args.grapple_variant.endswith(('motor', 'rocket'))
    marker['grappleRope'] = args.grapple_variant.endswith('retract')
    marker['ropeWing'] = args.rope_wing
    marker['ropeCanopy'] = args.rope_canopy or ''
    marker['ropeLifecycle'] = args.rope_lifecycle
    marker['ropePlunger'] = args.rope_plunger
    marker['ropeZipline'] = args.rope_zipline
    marker['ropeZiplineTravel'] = args.rope_zipline_travel
    marker['ropeTransfer'] = args.rope_transfer
    marker['ropeRearm'] = args.rope_rearm
    marker['plungerLifecycle'] = args.plunger_lifecycle
    marker['ropeRestart'] = bool(args.rope_restart or args.rope_landing)
    marker['ropeLanding'] = args.rope_landing or ''
    marker['ropeKeyPhase'] = (args.rope_key_phase or 'pre') if (args.rope_restart or args.rope_landing) else 'post'
    if args.rope_wing:
        marker['scope'] = 'Original static connector createRope fixture and native hover/Use/Shift attachment; observe flight/wear, not repaired policy, hardware or full-E0 proof'
        marker['finalFallResultObserver'] = False
        marker['ropeFeatureSelection'] = {'enabled': sorted(enabled), 'otherFeatures': 'explicit false in disposable fixture only; not product defaults'}
        marker['ropeProviderConfig'] = {name: {'path': str(path), 'sha256': digest(path)} for name, path in rope_config.items()}
        if args.rope_plunger:
            marker['scope'] = 'Separate native launcher Use twice and projectile collision pair, client original empty-hand plunger hover Use/Shift and actual entity controller; no private controller/flight/synced-data writes, hardware or repaired-policy acceptance'
        if args.rope_rearm:
            marker['scope'] += '; one controlled original server stopFallFlying/tryToStartFallFlying during the actual ride, not physical Jump/restart proof'
        if args.plunger_lifecycle:
            marker['scope'] += '; explicit post-journey native source API lifecycle kernel, no private adapter/controller/synced-data writes, not more player input'
        if args.rope_restart:
            marker['scope'] = 'Original native keyboard wing start/hover Use attach/Jump detach/deliberate post-detach wing start. Passive original flight and rope packet order; no direct controller/flight/episode writes or hardware claim.'
        if args.rope_landing:
            marker['scope'] = 'Original pre-tick keyboard rope journey to real supported landing; selected native restart or stowed fall, one original client Entity.turn dive. Native final fall result, damage and replicated health; owned platform/100health actor only, no server flight/damage/episode writes.'
            marker['finalFallResultObserver'] = True
        if args.rope_zipline:
            marker['scope'] = 'Native horizontal plunger pair and actual tagged wrench hover/Use zipline, original Shift release. Actual PlungerZiplineController and source identity; no private controller/flight writes, hardware or moving-host claim.'
    if args.rope_canopy:
        marker['scope'] = 'Original H canopy deploy, native hover/Use/ride and dismount, server-owned rope stow and fresh-H same-source reentry; fixture sources/lateral exit only, not hardware or full E0 acceptance'
    if args.grapple_wing:
        marker['grapplePropertySource'] = {'path': str(args.grapple_properties.resolve(strict=True)), 'sha256': digest(args.grapple_properties)}
        marker['scope'] = f'Native wingsuit keyboard start/shared Use hook launch/actual attachment/detach/landing, selected native {args.grapple_variant} profile through original per-item customization writer; no broader rope/action/whole-E0 acceptance'
        if args.grapple_permission != 'none':
            marker['scope'] = 'Original native Use during actual wing flight; a fixture-owned server-only RightClickItem permission subscriber refuses or consumes the interaction. Observe zero native hook calls/entities/controllers for20ticks, original input release/look and native landing damage. No installed protection-plugin, other-hand, canopy-hook or full-cohort claim.'
    if not (args.client_policy or args.equipment or args.climbing):
        marker['flightCaseCount'] = 1 if args.grapple_wing else 4 + int(args.flight_correction) + int(args.flight_early_packet) + 3 * int(args.flight_lifetime)
        marker['flightEarlyPacket'] = args.flight_early_packet
        marker['flightLifetime'] = args.flight_lifetime
        marker['flightCorrection'] = args.flight_correction
        if args.rope_wing:
            marker['flightCaseCount'] = 0
    marker['climbing'] = args.climbing
    marker['expectClimbingRetirement'] = args.expect_climbing_retirement
    if args.climbing:
        marker['scope'] = 'Disposable native ladder Jump and flight-into-ladder observation; no inherited landing/custom-rope acceptance'
    if args.tcp_port is not None:
        marker['tcpPort'] = args.tcp_port
    (root / 'wingsuit-client-fixture.json').write_text(json.dumps(marker, indent=2) + '\n')
    vm, program = packaged_bootstrap(root)
    vm = [arg for arg in vm if not arg.startswith(('-Xmx', '-Xms')) and arg not in {'-XX:+UseG1GC', '-XX:+UseZGC', '-XX:+ZGenerational'}]
    if any(arg.startswith('-XX:+Use') and arg.endswith('GC') for arg in vm):
        raise ValueError('Unexpected collector in client bootstrap')
    vm += ['-Xms512M', '-Xmx12G', '-XX:+UseZGC', '-XX:+ZGenerational', '-Dmixin.debug.export=true',
           f'-Dskyweave_compat.probe.wingsuitPresentation={str(args.flight_presentation).lower()}',
           f'-Dskyweave_compat.probe.wingsuitPresentationLayers={str(args.presentation_layers).lower()}',
           f'-Dskyweave_compat.probe.creativeConfigReadback={str(args.creative_config_readback).lower()}',
           f'-Dskyweave_compat.probe.creativeConfigTrace={str(args.creative_config_trace).lower()}',
           '-Dowo.handshake.enabled=true',
           f'-Dskyweave_compat.probe.instrumentGeometry={str(args.instrument_geometry).lower()}', f'-Dneighbors.probe.instrumentGeometry={str(args.instrument_geometry).lower()}',
           f'-Dskyweave_compat.probe.wingsuitProgression={str(args.progression).lower()}', f'-Dneighbors.probe.wingsuitProgression={str(args.progression).lower()}',
           f'-Dneighbors.probe.grappleWing={str(args.grapple_wing).lower()}',
           f'-Dskyweave_compat.probe.grapplePowered={str(args.grapple_variant.endswith(("motor", "rocket"))).lower()}',
           f'-Dskyweave_compat.probe.grappleRope={str(args.grapple_variant.endswith("retract")).lower()}',
           f'-Dneighbors.probe.ropeSession={str(args.rope_wing).lower()}',
           f'-Dneighbors.probe.ropeRestart={str(bool(args.rope_restart or args.rope_landing)).lower()}',
           f'-Dneighbors.probe.ropeLanding={str(bool(args.rope_landing)).lower()}',
           f'-Dskyweave_compat.probe.instruments={str(args.instruments).lower()}', f'-Dneighbors.probe.instruments={str(args.instruments).lower()}',
           f'-Dskyweave_compat.probe.wingsuitEarlyPacket={str(args.flight_early_packet).lower()}',
           f'-Dneighbors.probe.wingsuitEquipmentMenu={str(args.equipment_menu).lower()}',
           f'-Dneighbors.probe.curiosBreak={str(bool(args.equipment_break)).lower()}', f'-Dskyweave_compat.probe.curiosBreak={str(bool(args.equipment_break)).lower()}',
           f'-Dskyweave_compat.probe.wingsuitSession={str(not (args.client_policy or args.equipment or args.instruments)).lower()}', f'-Dneighbors.probe.wingsuitSession={str(not (args.client_policy or args.equipment or args.instruments or args.rope_wing or args.tracking_role == "viewer")).lower()}',
           f'-Dskyweave_compat.probe.wingsuitEquipment={str(args.equipment).lower()}', f'-Dneighbors.probe.wingsuitEquipment={str(args.equipment).lower()}',
           f'-Dskyweave_compat.probe.wingsuitClientPolicy={str(args.client_policy).lower()}',
           f'-Dneighbors.probe.wingsuitClientPolicy={str(args.client_policy).lower()}',
           '-Dneighbors.probe.wingsuitRoot=' + str(root)]
    if sys.platform == 'darwin' and '-XstartOnFirstThread' not in vm:
        vm.append('-XstartOnFirstThread')
    for key, value in [('--username', 'E0WingViewer' if args.tracking_role == 'viewer' else 'E0WingProbe'), ('--width', '960'), ('--height', '640')]:
        if key in program:
            program[program.index(key) + 1] = value
        else:
            program += [key, value]
    if args.presentation_profile == 'wide':
        if '--uuid' in program:program[program.index('--uuid')+1]='00000000-0000-0000-0000-000000000009'
        else:program += ['--uuid','00000000-0000-0000-0000-000000000009']
    argument_file(root / 'vm.args', vm)
    argument_file(root / 'program.args', program)
    command = [str(args.java.resolve(strict=True)), '@classpath.args', '@vm.args',
               'net.neoforged.devlaunch.Main', '@program.args']
    (root / 'launch.json').write_text(json.dumps({'command': command, 'inputHashes':
        {p.name: digest(p) for p in (root / 'mods').iterdir()}, 'configHashes':
        {str(p.relative_to(root)): digest(p) for p in (root / 'config').rglob('*') if p.is_file()}}, indent=2) + '\n')
    print(json.dumps({'prepared': str(root), 'modFiles': len(inputs), 'nativeLaunchStarted': False}))


def run(args):
    root = args.root.resolve(strict=True)
    marker = json.loads((root / 'wingsuit-client-fixture.json').read_text())
    if marker['owner'] not in {'skyweave-wingsuit-session', 'skyweave-canopy-session'}:
        raise ValueError('Unowned fixture root')
    launch = json.loads((root / 'launch.json').read_text())
    if marker.get('acquisitionReopen', False):
        required = {'acquisition-reopen-baseline.json', 'saves/wingsuit-session/level.dat'}
        actor = 'b70f4257-441b-32a0-bb5f-b77b8bd14d4e'
        required.update({'saves/wingsuit-session/playerdata/' + actor + '.dat',
                         'saves/wingsuit-session/playerdata/' + actor + '.questlog.dat',
                         'saves/wingsuit-session/ftbquests/' + actor + '.snbt'})
        if not required <= launch.get('configHashes', {}).keys():
            raise ValueError('Saved acquisition requires its prelaunch-bound copied native state and baseline')
    if (root / 'run-result.json').exists():
        raise ValueError('Preserve the completed/failed run; do not relaunch it')
    for name, sha in launch['inputHashes'].items():
        if digest(root / 'mods' / name) != sha:
            raise ValueError('Prepared artifact changed: ' + name)
    for name, sha in launch['configHashes'].items():
        if digest(root / name) != sha:
            raise ValueError('Prepared configuration changed: ' + name)
    started = time.monotonic()
    with (root / 'native.log').open('w') as log:
        process = subprocess.Popen(launch['command'], cwd=root, stdout=log, stderr=subprocess.STDOUT)
        (root / 'native-pid.json').write_text(json.dumps({'pid': process.pid, 'root': str(root)}) + '\n')
        try:
            code = process.wait(timeout=360 if marker.get('trackingRole') == 'viewer' or marker.get('canopyTrackingRole') in {'primary', 'viewer'} else 240)
        except subprocess.TimeoutExpired:
            process.terminate()
            try:
                code = process.wait(timeout=15)
            except subprocess.TimeoutExpired:
                process.kill(); code = process.wait(timeout=10)
            timeout = True
        else:
            timeout = False
    result = {'nativeExit': code, 'timeout': timeout, 'seconds': round(time.monotonic() - started, 3),
              'command': launch['command'], 'pid': process.pid, 'root': str(root)}
    reports = ['wingsuit-client-result.json'] if marker.get('clientPolicy', False) else ['wingsuit-client-result.json', 'wingsuit-server-trace.json']
    if marker.get('progression', False):
        reports = ['wingsuit-client-result.json', 'wingsuit-progression-server.json']
    if marker.get('acquisition', False):
        reports = ['wingsuit-client-result.json', 'wingsuit-acquisition-server.json']
    if marker.get('instruments', False):
        reports = ['wingsuit-client-result.json', 'instrument-server-trace.json']
    if marker.get('instrumentGeometry', False):
        reports = ['wingsuit-client-result.json', 'instrument-geometry-server.json']
    if marker.get('ropeWing', False):
        reports = ['wingsuit-client-result.json', 'rope-server-trace.json']
    if marker.get('trackingRole') == 'viewer':
        reports = ['wingsuit-client-result.json', 'wingsuit-tracking-viewer.json']
    if marker.get('canopyTrackingRole') == 'viewer':
        reports = ['wingsuit-client-result.json', 'canopy-tracking-viewer.json']
    if marker.get('creativeConfigReadback', False):
        reports = ['wingsuit-client-result.json', 'creative-config-readback.json']
    if marker.get('creativeConfigTrace', False) and 'creative-config-readback.json' not in reports:
        reports.append('creative-config-readback.json')
    for name in reports:
        path = root / name
        if path.exists():
            result[name] = {'sha256': digest(path), 'passed': json.loads(path.read_text()).get('passed', False)}
    result['passed'] = (code == 0 and not timeout and all(result.get(name, {}).get('passed')
                       for name in reports))
    (root / 'run-result.json').write_text(json.dumps(result, indent=2) + '\n')
    print(json.dumps(result, indent=2))
    return 0 if result['passed'] else 1


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root', type=Path, required=True)
    parser.add_argument('--java', type=Path)
    parser.add_argument('--mod', type=Path, action='append', default=[])
    parser.add_argument('--tcp-port', type=int, metavar='1024..65535')
    parser.add_argument('--tracking-role', choices=['none', 'primary', 'viewer'], default='none', help='Owned actual two-native-client TCP presentation control')
    parser.add_argument('--tracking-peer-root', type=Path)
    parser.add_argument('--tracking-nonce', help='Explicit correlation for reciprocal primary/viewer roots')
    parser.add_argument('--creative-config-readback', action='store_true', help='Read-only exact CreativeCore/CMDcam native login discriminator; passive viewer only, no flight acceptance')
    parser.add_argument('--creative-config-trace', action='store_true', help='Passive original root registration/lookup callbacks alongside a TCP viewer; exact CreativeCore/CMDcam required')
    parser.add_argument('--client-policy', action='store_true', help='Observe native title/control/tooltip registration without creating a world')
    parser.add_argument('--equipment-menu', action='store_true', help='Actual original Accessories screen/slot callbacks; requires --equipment')
    parser.add_argument('--equipment-break', choices=['original', 'repaired'], help='Separate TCP equipment control: native server damage, self break notification and exact gear replication; explicitly select the cancellation repair')
    parser.add_argument('--equipment', action='store_true', help='Observe connected native mouse/per-hand equipment Use and ordinary item/release controls; requires exact --policy-packs')
    parser.add_argument('--policy-packs', type=Path, help='Stage the exact qualified two policy ZIPs for the selected native client/session control')
    parser.add_argument('--native-canopies', action='store_true', help='Select native wingsuit-only OFF in a new disposable fixture')
    parser.add_argument('--native-drink', action='store_true', help='Select native drink-removal OFF in a new disposable fixture')
    parser.add_argument('--expect-retired-presentation', action='store_true', help='Require retired keys/instructions/icon in the new native UI control')
    parser.add_argument('--flight-early-packet', action='store_true', help='Explicit authenticated command/move packet-order stress, not native keyboard input; requires TCP flight')
    parser.add_argument('--flight-lifetime', action='store_true', help='Add actual native Body source removal/replacement and stopFallFlying after qualified motion; no private episode writes')
    parser.add_argument('--flight-presentation', action='store_true', help='Passive native self body-layer/cloth/vertex witnesses and third-person captures; ordinary flight only')
    parser.add_argument('--presentation-layers', action='store_true', help='Observe native armor/backpack/generated-cape consumers and actual resource reload; requires flight presentation')
    parser.add_argument('--presentation-profile', choices=['native','wide'], default='native', help='Native default skin/profile UUID input for the owned presentation fixture')
    parser.add_argument('--expect-flight-rotation', action='store_true', help='Require an actual owned cosine correction in the ordinary presentation control')
    parser.add_argument('--acquisition', action='store_true', help='Original crafting menu/result and native quest reward claim plus duplicate refusal; requires progression')
    parser.add_argument('--acquisition-reopen', action='store_true', help='Load a prelaunch-bound copied acquisition save and check post-reopen stale claim; requires progression/acquisition')
    parser.add_argument('--progression', action='store_true', help='Actual synced client quest choices/book plus original server recipe/predicate kernels, no progress/claims')
    parser.add_argument('--instrument-geometry', action='store_true', help='Native instrument source/geometry/HUD/query control; requires instruments')
    parser.add_argument('--instruments', action='store_true', help='Original HUD across actual native immediate death/respawn; independent of flight/equipment controls')
    parser.add_argument('--grapple-variant', choices=['single', 'dual', 'motor', 'rocket', 'dual-motor', 'dual-rocket', 'retract', 'dual-retract'], default='single', help='Native per-item hook/module profile and original-input control; nondefault selections require --grapple-wing')
    parser.add_argument('--grapple-wing', action='store_true', help='Native single-hook/shared Use/wing/detach landing fixture; requires explicit native property input')
    parser.add_argument('--grapple-permission', choices=['none', 'deny', 'consume'], default='none', help='Server-only native RightClickItem permission owner; separate single-hook refusal control')
    parser.add_argument('--grapple-properties', type=Path)
    parser.add_argument('--rope-canopy', choices=['rig', 'backpack'], help='Original H canopy deployment, native rope attach/stow and fresh-H reentry; requires separate --rope-wing profile')
    parser.add_argument('--rope-wing', action='store_true', help='Observe original static-rope hover/Use/Shift ownership and server flight/wear; requires exact Create/Sable/Simulated/Climbable Ropes')
    parser.add_argument('--rope-lifecycle', action='store_true', help='Separate native rope ownership and post-journey lifecycle kernel; requires --rope-wing')
    parser.add_argument('--rope-plunger', action='store_true', help='Separate native launcher/projectile pair and empty-hand plunger climb baseline; requires --rope-wing without --rope-lifecycle')
    parser.add_argument('--rope-zipline', action='store_true', help='Native horizontal plunger pair/tagged wrench zipline control; requires separate --rope-plunger profile')
    parser.add_argument('--rope-zipline-travel', action='store_true', help='Add original W input, measured along-rope travel and actual third-person captures; requires --rope-zipline')
    parser.add_argument('--rope-transfer', action='store_true', help='Observe native wing state across rope transfer without the post-journey strand kernel; requires --rope-wing')
    parser.add_argument('--rope-rearm', action='store_true', help='One original server stop/start while actually riding; requires --rope-transfer, no private episode writes or physical Jump claim')
    parser.add_argument('--plunger-lifecycle', action='store_true', help='Post-journey native source API kernel; requires --rope-plunger --rope-transfer without --rope-rearm or --native-canopies')
    parser.add_argument('--rope-restart', action='store_true', help='Native keyboard Jump detach and deliberate wing restart; requires --rope-transfer without lifecycle/rearm/--native-canopies')
    parser.add_argument('--rope-landing', choices=['resumed','stowed'], help='Separate pre-tick rope journey to real landing with native restart or stowed fall; native fall damage, no other rope profile')
    parser.add_argument('--rope-key-phase', choices=['pre','post'], help='Restart-role keyboard delivery before or after the native client tick (default pre); other roles retain their original post-tick input')
    parser.add_argument('--rope-config', type=Path, help='Read-only pack config directory; stage only seven exact rope/Create-Sable provider files')
    parser.add_argument('--flight-correction', action='store_true', help='Add an explicit native mid-flight correction negative; separate from climbing/equipment/UI modes')
    parser.add_argument('--safe-landing', action='store_true', help='Retired option; refused before preparing or launching a current fixture')
    parser.add_argument('--climbing', action='store_true', help='Observe native ladder jump and flight-into-ladder with the unchanged provider')
    parser.add_argument('--expect-climbing-retirement', action='store_true', help='Require actual connected ladder flight/wear withdrawal; requires --climbing')
    parser.add_argument('--run', action='store_true', help='Launch only after the caller obtains fresh re:desktop access')
    args = parser.parse_args()
    if args.safe_landing:
        parser.error('--safe-landing is retired; the current candidate preserves native landing behavior')
    if args.tcp_port is not None and not 1024 <= args.tcp_port <= 65535:
        parser.error('--tcp-port must be a loopback fixture port from 1024 to 65535')
    if args.tracking_role != 'none':
        if args.tcp_port is None or not args.flight_presentation or not args.flight_lifetime or not args.tracking_peer_root or not args.tracking_nonce or not re.fullmatch(r'[a-zA-Z0-9-]{16,80}', args.tracking_nonce):
            parser.error('Tracking requires TCP, flight-presentation/lifetime, peer root and a 16..80 character nonce')
        if args.tracking_peer_root.resolve() == args.root.resolve():
            parser.error('Tracking requires distinct primary and viewer roots')
        if args.tracking_role == 'viewer' and (not args.presentation_layers or args.expect_flight_rotation):
            parser.error('Passive viewer requires presentation-layers and cannot own the local rotation fixture')
        if args.tracking_role == 'primary' and args.presentation_layers:
            parser.error('Tracking equipment/reload observation belongs to the passive viewer')
    elif args.tracking_peer_root or args.tracking_nonce:
        parser.error('Tracking peer/nonce require an explicit tracking-role')
    if args.creative_config_readback and args.tracking_role != 'viewer':
        parser.error('--creative-config-readback requires a passive TCP tracking viewer')
    if args.creative_config_trace and args.tracking_role != 'viewer':
        parser.error('--creative-config-trace requires a passive TCP tracking viewer')
    if args.client_policy and args.tcp_port is not None:
        parser.error('--client-policy does not connect to a server')
    if args.flight_early_packet and (args.client_policy or args.equipment or args.climbing or args.tcp_port is None):
        parser.error('--flight-early-packet requires its own actual TCP flight control')
    if args.flight_lifetime and (args.client_policy or args.equipment or args.climbing or args.flight_early_packet or args.flight_correction):
        parser.error('--flight-lifetime requires its own ordinary flight control')
    if args.flight_presentation and (args.client_policy or args.equipment or args.climbing or args.instruments or args.rope_wing or args.grapple_wing or args.flight_early_packet):
        parser.error('--flight-presentation requires the ordinary native flight fixture')
    if (args.presentation_layers or args.presentation_profile != 'native') and not args.flight_presentation:
        parser.error('--presentation-layers/profile requires --flight-presentation')
    if args.expect_flight_rotation and (not args.flight_presentation or args.native_canopies):
        parser.error('--expect-flight-rotation requires active wingsuit-only flight presentation')
    if args.acquisition and not args.progression:
        parser.error('--acquisition requires --progression')
    if args.acquisition_reopen and not (args.acquisition and args.progression):
        parser.error('--acquisition-reopen requires --progression --acquisition')
    if args.progression and (args.client_policy or args.equipment or args.climbing or args.instruments or args.rope_wing or args.grapple_wing or args.flight_presentation or args.flight_lifetime or args.flight_correction or args.flight_early_packet or args.safe_landing or args.tcp_port is not None):
        parser.error('--progression requires its own integrated quest control')
    if args.instrument_geometry and (not args.instruments or args.tcp_port is not None or args.rope_wing or args.grapple_wing):
        parser.error('--instrument-geometry requires its own integrated --instruments control')
    if args.instruments and (args.client_policy or args.equipment or args.climbing or args.flight_early_packet or args.flight_correction or args.flight_lifetime or args.safe_landing):
        parser.error('--instruments requires its own HUD fixture')
    if args.grapple_wing and (args.client_policy or args.equipment or args.climbing or args.instruments or args.flight_early_packet or args.flight_correction or args.flight_lifetime or not args.run and not args.grapple_properties):
        parser.error('--grapple-wing requires its own flight fixture and explicit --grapple-properties')
    if args.grapple_variant != 'single' and not args.grapple_wing:
        parser.error('--grapple-variant requires --grapple-wing')
    if args.grapple_permission != 'none' and (not args.grapple_wing or args.grapple_variant != 'single'):
        parser.error('--grapple-permission requires its separate single-hook --grapple-wing control')
    if args.grapple_properties and not args.grapple_wing:
        parser.error('--grapple-properties requires --grapple-wing')
    if args.rope_wing and (args.client_policy or args.equipment or args.climbing or args.instruments or args.grapple_wing or args.safe_landing and not (args.rope_lifecycle or args.rope_transfer or args.rope_landing) or args.flight_early_packet or args.flight_correction or args.flight_lifetime):
        parser.error('--rope-wing requires its own unprotected native ownership observation')
    if args.rope_canopy and (not args.rope_wing or args.native_canopies or args.rope_lifecycle or args.rope_transfer or args.rope_rearm or args.rope_restart or args.rope_landing or args.plunger_lifecycle):
        parser.error('--rope-canopy requires its separate active --rope-wing profile')
    if args.rope_lifecycle and (not args.rope_wing or args.native_canopies):
        parser.error('--rope-lifecycle requires the separate --rope-wing profile')
    if args.rope_plunger and (not args.rope_wing or args.rope_lifecycle):
        parser.error('--rope-plunger requires its separate --rope-wing baseline profile')
    if args.rope_zipline and (not args.rope_plunger or args.rope_lifecycle or args.rope_rearm or args.plunger_lifecycle or args.rope_restart or args.rope_landing):
        parser.error('--rope-zipline requires its separate --rope-plunger profile')
    if args.rope_zipline_travel and not args.rope_zipline:
        parser.error('--rope-zipline-travel requires --rope-zipline')
    if args.rope_transfer and (not args.rope_wing or args.rope_lifecycle):
        parser.error('--rope-transfer requires its separate --rope-wing profile')
    if args.rope_rearm and not args.rope_transfer:
        parser.error('--rope-rearm requires --rope-transfer')
    if args.plunger_lifecycle and (not args.rope_plunger or not args.rope_transfer or args.rope_rearm or args.native_canopies):
        parser.error('--plunger-lifecycle requires its separate --rope-plunger --rope-transfer profile with wingsuit-only enabled')
    if args.rope_restart and (not args.rope_transfer or args.rope_rearm or args.rope_lifecycle or args.plunger_lifecycle or args.native_canopies):
        parser.error('--rope-restart requires its separate --rope-transfer profile with wingsuit-only enabled')
    if args.rope_landing and (not args.rope_wing or args.rope_restart or args.rope_transfer or args.rope_rearm or args.rope_lifecycle or args.plunger_lifecycle or args.native_canopies or args.rope_key_phase=='post'):
        parser.error('--rope-landing requires its separate pre-tick --rope-wing profile with wingsuit-only enabled')
    if args.rope_key_phase and not (args.rope_restart or args.rope_landing):
        parser.error('--rope-key-phase requires --rope-restart or --rope-landing')
    if args.rope_wing and not args.run and not args.rope_config:
        parser.error('--rope-wing preparation requires --rope-config')
    if args.rope_config and not args.rope_wing:
        parser.error('--rope-config requires --rope-wing')
    if args.flight_correction and (args.client_policy or args.equipment or args.climbing):
        parser.error('--flight-correction requires the actual ordinary flight fixture')
    if args.equipment_menu and not args.equipment:
        parser.error('--equipment-menu requires --equipment')
    if args.equipment_break and (not args.equipment or args.equipment_menu or args.tcp_port is None
                                 or args.tracking_role != 'none' or args.progression or args.instruments):
        parser.error('--equipment-break requires its separate --equipment TCP fixture without menu/tracking/progression/instrument controls')
    if args.equipment and (args.client_policy or args.climbing or args.safe_landing or not args.policy_packs):
        parser.error('--equipment requires its own native input fixture and exact --policy-packs')
    if args.climbing and args.client_policy:
        parser.error('--climbing requires an actual player session')
    if args.expect_climbing_retirement and (not args.climbing or args.native_canopies):
        parser.error('Climbing retirement requires wingsuit-only climbing mode')
    if args.expect_retired_presentation and (not args.client_policy or args.native_canopies):
        parser.error('Retired presentation requires wingsuit-only client-policy mode')
    if args.run:
        return run(args)
    if args.java is None or not args.mod:
        parser.error('Preparation requires --java and repeated --mod inputs')
    prepare(args)
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
