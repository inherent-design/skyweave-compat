#!/usr/bin/env python3
"""Check optional integration startup in disposable dedicated servers."""
import argparse
import hashlib
import json
import re
import select
import shutil
import subprocess
import sys
import tempfile
import time
import tomllib
import zipfile
from pathlib import Path
from fixture_files import copy_owned, stage_configs, stage_replay
import catwalk_world_fixture
from steamer_world_fixture import steamer_world_snapshot, stage_steamer_world, capture_steamer_world
from backpack_cold_fixture import backpack_cold_snapshot, capture_backpack_cold_snapshot, stage_backpack_cold_snapshot
import prison_courts
import prison_fixture
import prison_spatial_fixture

ROOT = Path(__file__).resolve().parents[1]


def fishing_transformed_targets(artifact, active_lines):
    """Exact startup-loaded fishing targets; player hook/landing targets require separate action fixtures."""
    species = any('FISHING_SPECIES' in line for line in active_lines)
    measurements = any('FISHING_MEASUREMENTS' in line for line in active_lines)
    targets = []
    if species and measurements:
        targets += ['class/com/pockyl/handson_fishing/compat/starcatcher/StarcatcherBridge.class',
                    'class/design/inherent/skyweavecompat/mixin/fishing/StarcatcherMeasurementsAccess.class']
    with zipfile.ZipFile(artifact) as archive:
        entries = set(archive.namelist())
    for enabled, mixin, target in [
        (species, 'StarcatcherLiveBindingMixin', 'com/pockyl/handson_fishing/compat/Starcatcher'),
        (measurements, 'HofLiveSpecimenMixin', 'com/pockyl/handson_fishing/tackle/LiveFish'),
        (measurements, 'HofSpecimenCustodyMixin', 'com/pockyl/handson_fishing/angler/Release'),
        (measurements, 'BucketSpecimenMixin', 'net/minecraft/world/entity/animal/Bucketable'),
        (measurements, 'StarcatcherCatchNoticeMixin', 'com/wdiscute/starcatcher/data/FishCaughtCounter'),
    ]:
        if enabled and f'design/inherent/skyweavecompat/mixin/fishing/{mixin}.class' in entries:
            targets.append('class/' + target + '.class')
    return targets


def steamer_transformed_targets(artifact, active_lines):
    """Require the exact selected steamer targets, including a packaged placement-sync hook."""
    if not any('COOKERY_STEAMER_CONTENTS' in line for line in active_lines):
        return []
    targets = ['class/com/github/ysbbbbbb/kaleidoscopecookery/item/SteamerItem.class']
    with zipfile.ZipFile(artifact) as archive:
        if 'design/inherent/skyweavecompat/mixin/inventory/CookerySteamerPlacementSyncMixin.class' in archive.namelist():
            targets.append('class/net/neoforged/neoforge/common/CommonHooks.class')
    return targets


def preserve_crash_reports(run, output):
    """Retain owned native crash text even when the server exits with code zero."""
    directory = Path(run) / 'crash-reports'
    if directory.is_symlink():
        raise ValueError('Native crash directory must not be a symlink')
    result = {}
    for source in sorted(directory.glob('crash-*.txt')):
        target = Path(output) / 'crash-reports' / source.name
        copy_owned(source, target, output)
        result[source.name] = hashlib.sha256(target.read_bytes()).hexdigest()
    return result


def cookery_bag_player_snapshot(source):
    """Admit one closed disposable TCP actor store, never a general world directory."""
    if source.is_symlink():
        raise ValueError('Bag player snapshot root must not be a symlink')
    source = source.expanduser().resolve(strict=True)
    marker = source / 'bag-player-snapshot.json'
    if marker.is_symlink() or not marker.is_file() or marker.stat().st_size > 65536:
        raise ValueError('Bounded bag player snapshot marker required')
    metadata = json.loads(marker.read_text())
    if (not isinstance(metadata, dict) or metadata.get('owner') != 'portfolio8-cookery-bag-player-store'
            or metadata.get('nativeClosed') is not True or metadata.get('nativePassed') is not True
            or type(metadata.get('repaired')) is not bool
            or type(metadata.get('writerPid')) is not int or metadata['writerPid'] <= 0
            or not isinstance(metadata.get('actor'), str)
            or not re.fullmatch(r'[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}', metadata['actor'])
            or not isinstance(metadata.get('runtimeSha256'), str)
            or not re.fullmatch(r'[0-9a-f]{64}', metadata['runtimeSha256'])
            or metadata.get('cookerySha256') != '49f61b54e38298d90bccd22d23af4ae2a43a5c260c97f2c90941845f11bd0aff'
            or not isinstance(metadata.get('expectedNativeState'), dict)
            or metadata['expectedNativeState'].get('actor') != metadata['actor']
            or metadata['expectedNativeState'].get('tcp') is not True
            or not isinstance(metadata.get('files'), dict) or set(metadata['files']) != {'saved-player.dat'}):
        raise ValueError('Successful closed native bag TCP writer required')
    if set(p.name for p in source.iterdir()) != {'saved-player.dat', marker.name}:
        raise ValueError('Unexpected bag snapshot members')
    path = source / 'saved-player.dat'
    if (path.is_symlink() or not path.is_file() or not 0 < path.stat().st_size <= 2 * 1024 * 1024
            or hashlib.sha256(path.read_bytes()).hexdigest() != metadata['files']['saved-player.dat']):
        raise ValueError('Bag player snapshot changed or exceeds its bound')
    if subprocess.run(['ps', '-p', str(metadata['writerPid']), '-o', 'pid='], capture_output=True).returncode == 0:
        raise ValueError('Bag snapshot writer PID is still present; retain the closed source')
    return source, metadata


def cookery_shelf_snapshot(source):
    """Admit only the two bounded files from a successful closed owned shelf writer."""
    if source.is_symlink():
        raise ValueError('Shelf snapshot root must not be a symlink')
    source = source.expanduser().resolve(strict=True)
    marker = source / 'shelf-snapshot.json'
    if marker.is_symlink() or not marker.is_file() or marker.stat().st_size > 16384:
        raise ValueError('Bounded closed shelf snapshot marker required')
    metadata = json.loads(marker.read_text())
    files = metadata.get('files', {})
    if (metadata.get('owner') != 'skyweave-cookery-shelf' or metadata.get('nativeClosed') is not True
            or metadata.get('nativePassed') is not True
            or metadata.get('worldGenerator') != 'net.minecraft.world.level.levelgen.FlatLevelSource'
            or not isinstance(metadata.get('runtimeSha256'), str)
            or not re.fullmatch(r'[a-f0-9]{64}', metadata['runtimeSha256'])
            or not isinstance(metadata.get('dependencies'), dict) or not metadata['dependencies']
            or any(not isinstance(digest, str) or not re.fullmatch(r'[a-f0-9]{64}', digest)
                   for digest in metadata['dependencies'].values())
            or not isinstance(files, dict) or set(files) != {'level.dat', 'region/r.0.0.mca'}):
        raise ValueError('Successful closed native flat shelf snapshot required')
    if {p.relative_to(source).as_posix() for p in source.rglob('*') if p.is_file()} != set(files) | {marker.name}:
        raise ValueError('Unexpected shelf snapshot members')
    for name, digest in files.items():
        path = source / name
        if (path.parent.is_symlink() or path.is_symlink() or not path.is_file()
                or not 0 < path.stat().st_size <= 8 * 1024 * 1024
                or hashlib.sha256(path.read_bytes()).hexdigest() != digest):
            raise ValueError('Shelf snapshot member changed or exceeds its bound')
    return source, metadata


def equipment_snapshot(source):
    """Admit only the closed, bounded, exact three-player fixture snapshot."""
    source = source.expanduser().resolve(strict=True)
    marker = source / 'equipment-snapshot.json'
    if marker.is_symlink() or marker.stat().st_size > 65536:
        raise ValueError('Bounded original equipment snapshot marker required')
    metadata = json.loads(marker.read_text())
    files = metadata.get('files', {})
    if (metadata.get('owner') != 'skyweave-parachutist-equipment-disk' or not metadata.get('nativeClosed')
            or not metadata.get('nativePassed') or metadata.get('playerCount') != 3
            or metadata.get('providerSha256') != '3b47787eb97cff3b5f3ef92592ff55c19c8fea4af893091a110c5234f4c01cdb'
            or not isinstance(files, dict) or len(files) != 4
            or 'parachutist-equipment-expected.nbt' not in files):
        raise ValueError('Successful closed native three-player equipment snapshot required')
    if set(p.name for p in source.iterdir()) != set(files) | {'equipment-snapshot.json'}:
        raise ValueError('Unexpected equipment snapshot members')
    for name, digest in files.items():
        if name != 'parachutist-equipment-expected.nbt' and not re.fullmatch(r'[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}\.dat', name):
            raise ValueError('Foreign player snapshot filename')
        path = source / name
        if path.is_symlink() or not path.is_file() or not 0 < path.stat().st_size <= 1048576:
            raise ValueError('Original bounded equipment snapshot member required')
        if hashlib.sha256(path.read_bytes()).hexdigest() != digest:
            raise ValueError('Equipment snapshot member digest changed')
    return source, metadata


def canopy_snapshot(source):
    """Read only the two bounded files emitted by a successful closed canopy writer."""
    source = source.expanduser().resolve(strict=True)
    marker = source / 'canopy-custody-snapshot.json'
    if marker.is_symlink() or not marker.is_file() or marker.stat().st_size > 65536:
        raise ValueError('Bounded closed canopy snapshot marker required')
    metadata = json.loads(marker.read_text())
    names = {'canopy-custody-player.dat', 'canopy-custody-expected.nbt'}
    if not isinstance(metadata, dict) or not isinstance(metadata.get('files'), dict):
        raise ValueError('Structured canopy snapshot metadata and file digests required')
    if (metadata.get('owner') != 'skyweave-canopy-custody' or metadata.get('nativeClosed') is not True
            or metadata.get('nativePassed') is not True or set(metadata.get('files', {})) != names
            or metadata.get('providerSha256') != '3b47787eb97cff3b5f3ef92592ff55c19c8fea4af893091a110c5234f4c01cdb'
            or not re.fullmatch(r'[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}', metadata.get('playerUuid', ''))
            or type(metadata.get('writerPid')) is not int or metadata['writerPid'] <= 0):
        raise ValueError('Successful exact native canopy writer required')
    if set(p.name for p in source.iterdir()) != names | {marker.name}:
        raise ValueError('Unexpected canopy snapshot members')
    for name in names:
        path = source / name
        if path.is_symlink() or not path.is_file() or not 0 < path.stat().st_size <= 1048576:
            raise ValueError('Original bounded canopy snapshot member required')
        if hashlib.sha256(path.read_bytes()).hexdigest() != metadata['files'][name]:
            raise ValueError('Canopy snapshot member digest changed')
    return source, metadata


def canopy_runtime_identity(metadata, reader_sha256, writer_sha256=None):
    """Different-runtime reads require the exact explicitly selected closed writer identity."""
    source = metadata.get('sourceRuntimeSha256', '')
    if not all(isinstance(value, str) and re.fullmatch(r'[0-9a-f]{64}', value) for value in [source, reader_sha256]):
        raise ValueError('Exact canopy writer and reader runtime digests required')
    if writer_sha256 is None:
        if source != reader_sha256:
            raise ValueError('Canopy writer and reader must match unless the exact migration writer is selected')
    elif writer_sha256 != source or source == reader_sha256:
        raise ValueError('Migration writer digest must match the different closed source runtime')
    return {'writerRuntimeSha256': source, 'readerRuntimeSha256': reader_sha256,
            'explicitRuntimeMigration': writer_sha256 is not None,
            'scope': 'Two copied owned fixture files only; not a personal save or installation migration'}


def adq_ready(run):
    """An intermediate request trace is not the terminal native observation."""
    proof = run / 'adq-search-proof.json'
    if not proof.is_file():
        return False
    try:
        return json.loads(proof.read_text()).get('terminal', False)
    except json.JSONDecodeError:
        return False


def fixture_options(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--server', type=Path, required=True, help='Read-only installed game directory')
    parser.add_argument('--java', required=True)
    parser.add_argument('--heap', choices=['1G','4G','6G','8G'], default='4G', help='Owned fixture maximum heap; 1G is an explicit standalone prison kernel calibration, not a full replay profile')
    parser.add_argument('--scenario', choices=['standalone', 'library-missing', 'library-unsupported', 'all-disabled', 'terrain-disabled', 'terrain', 'full',
                                             'unsupported-disabled', 'unsupported-enabled', 'questlog', 'questlog-disabled', 'jade', 'macaw', 'macaw-disabled'], required=True)
    parser.add_argument('--mod', type=Path)
    parser.add_argument('--common-animation', choices=['original', 'repaired'], help='Paid native cauldron Survival actions, heat and spectator refusal; standalone dedicated kernel')
    parser.add_argument('--carryon-stack', choices=['original', 'repaired'], help='Native carried-entity stacking and mount-refusal custody; constructed server actors only')
    parser.add_argument('--placement-context', choices=['original', 'repaired'], help='Original EB batch handler/AP slab orientations and paid Survival control; standalone arranged actor')
    parser.add_argument('--catwalk-bridge', choices=['active', 'gameplay', 'world-write', 'world-read', 'refuse-off', 'refuse-unavailable', 'inactive', 'unavailable'], help='Standalone native Deco/DnD bridge registry/state/shape control; unavailable keeps the bridge requested with missing providers')
    parser.add_argument('--free-anvil', choices=['original', 'repaired'], help='Arranged native Easy Anvils zero-cost menu/consumption controls; requires explicit provider/config inputs')
    parser.add_argument('--extra-mod', type=Path, action='append', default=[], help='Additional explicit read-only artifacts for a bounded startup boundary')
    parser.add_argument('--catwalk-world', type=Path, help='Only with catwalk world-read/refuse modes: exact closed task-owned flat snapshot; original retained')
    parser.add_argument('--prison-spatial', action='store_true', help='Spatial bodies and cold replay. Use standalone for legacy layouts or full with --islands for constructions 4 through 8')
    parser.add_argument('--prison-spatial-doors', action='store_true',
                        help='Follow all 17 delivered room routes in both directions in construction 7 or 8')
    parser.add_argument('--prison-spatial-costs', action='store_true',
                        help='Measure native construction 7 or 8 plan, emission, lighting and request times')
    parser.add_argument('--prison-spatial-reopen', type=Path, help='Exact closed spatial snapshot; requires --prison-spatial and unchanged cohort')
    parser.add_argument('--prison-spatial-refuse-profile-change', action='store_true', help='Change only the staged saved and datapack spatial offsets and require the original identity refusal')
    parser.add_argument('--expect-reform-private-refusal', help='Standalone control: require the early guard to refuse this exact actual private provider version without rewriting its metadata')
    parser.add_argument('--reform-metadata-version', choices=['0.2.0', '0.3.0', '0.3.99', '0.4.0', '0.4.2', '0.4.99', '0.4.0-rc.1', '0.4.99-SNAPSHOT', '0.5.0-rc.1', '0.5.0', '0.5.99', '0.5.99-SNAPSHOT', '0.6.0-rc.1', '0.6.2', '0.7.0-dev.33', '0.7.0-dev.42', '0.7.0-rc.1', '0.7.99', '0.8.0', '0.9.0', '0.9.99', '0.10.0', '0.9.0-rc.1', '0.9.99-SNAPSHOT'],
                        help='Standalone fixture only: alter the copied library metadata, preserving its bytecode; this tests admission, not a future binary')
    parser.add_argument('--adq-future-only', action='store_true', help='Unsupported-version scenarios only: advertise only a synthetic future ADQ; supply real terrain/library inputs explicitly')
    parser.add_argument('--snow-future-only', action='store_true', help='Unsupported-version scenarios only: advertise only future SRM metadata; supply the real Sky Archipelago/library inputs explicitly')
    parser.add_argument('--output', type=Path, help='New owned evidence directory; preserve other probe reports')
    parser.add_argument('--minimum-free-bytes', type=int, default=0, help='For non-served standalone, version-boundary, recipe-graph, and steamer checks, refuse low-capacity staging/launch and stop only the owned JVM if this reserve is crossed; zero disables this optional guard')
    parser.add_argument('--fixture-config', type=Path, help='Explicit read-only config tree for this disposable fixture')
    parser.add_argument('--capture-config', action='store_true', help='Retain bounded generated fixture configs with the evidence')
    parser.add_argument('--resource-patches', type=Path, help='Read-only candidate resource JAR for full/all-disabled or explicit curated recipe-graph fixtures')
    parser.add_argument('--configuration-pack', type=Path, help='Authored common/server settings for the owned full served fixture')
    parser.add_argument('--serve', action='store_true', help='Keep an owned loopback server running; forward console input until stop')
    parser.add_argument('--fixture-port', type=int, default=0, metavar='0|1024..65535', help='Explicit loopback port for a served disposable fixture; zero retains ephemeral binding')
    parser.add_argument('--cookery-bag-session-root', type=Path, help='Explicit matching owned client root for a separate native TCP bag inventory fixture')
    parser.add_argument('--cookery-bag-player-store', type=Path, help='Closed bounded TCP actor snapshot to stage for native login in a fresh bag fixture')
    parser.add_argument('--wingsuit-session-root', type=Path, help='Matching marked client root for a separate served native wingsuit session')
    parser.add_argument('--grave-session-root', type=Path, help='Matching owned client root for a separate native TCP grave recovery fixture')
    parser.add_argument('--without-compat', action='store_true', help='Serve a standalone fixture without the optional server capability')
    parser.add_argument('--islands', action='store_true', help='Use the islands preset for served checks, ADQ or the full spatial Prison fixture')
    parser.add_argument('--seed', type=int, default=42, help='Seed for fresh owned island and prison-generation fixtures; reopens retain their saved seed')
    parser.add_argument('--replay-regions', type=Path, help='Marked bounded region snapshot; no world identity or players')
    parser.add_argument('--replay-dh', type=Path, help='Existing cache copy for natural server-to-client LOD transfer')
    parser.add_argument('--enable', action='append', default=[], help='Explicit startup feature key to enable in this disposable fixture')
    parser.add_argument('--parachutist-content', choices=['original', 'repaired'], help='Native optional drink/effect, creative and data retirement kernel; requires the explicit provider and probe JARs')
    parser.add_argument('--parachutist-data', choices=['matching', 'native'], help='Observe selected native data packs/recipes/tags; native explicitly expects no admitted policy data, including rejected/missing-bundle controls')
    parser.add_argument('--parachutist-progression', action='store_true', help='Native loaded FTB/Questlog authored wingsuit predicates/rewards; requires the full data cohort, not progress/claim acceptance')
    parser.add_argument('--parachutist-canopy-progression', action='store_true', help='With progression, require the revised wingsuit/backpack-upgrade tag; native predicates only')
    parser.add_argument('--parachutist-capture-metadata', action='store_true', help='Retain only closed native flat-world level.dat/data-pack metadata from a successful data control')
    parser.add_argument('--parachutist-restart-metadata', type=Path, help='Read an owned closed flat-world metadata snapshot into a new disposable data control; no chunks, players, or personal world input')
    parser.add_argument('--parachutist-wingsuit', choices=['original', 'repaired', 'assembly', 'crafting', 'environment', 'release', 'recipe-viewer', 'entity-reload'], help='Add native canopy/rig custody, crafting-menu, entity-binding reload, environment or charged-release controls to the separate Parachutist content kernel')
    parser.add_argument('--parachutist-backpack-placement', action='store_true', help='Add original placed-backpack Use/menu/close/break custody to the separate assembly kernel')
    parser.add_argument('--canopy-create-automation', choices=['original', 'repaired'], help='Native placed Create basin component-custody control; requires explicit Create and canopy providers')
    parser.add_argument('--canopy-create-remainder', choices=['original', 'repaired'], help='Add native mechanical-crafter result and item-remainder controls to the Create canopy kernel')
    parser.add_argument('--connected-inventory', action='store_true', help='Separate owned standalone kernel: native Connected inventory port/bridge transactions and rotated block-entity save/load')
    parser.add_argument('--canopy-powered', action='store_true', help='Separate owned standalone kernel: actual Creative Motor, cogwheel, mixer and basin ticks; exact canopy custody, full-output refusal and foreign recipe')
    parser.add_argument('--parachutist-flight', action='store_true', help='Trace original wing travel and the separate native server-player fall-damage operation; requires content kernel')
    parser.add_argument('--parachutist-body-flight', action='store_true', help='Use native Body equipment with separate backpack and chest armor in the controlled flight kernel; requires --parachutist-flight and explicit Curios')
    parser.add_argument('--parachutist-climbing', choices=['original', 'repaired'], help='Check original complete player ticks entering a real ladder; controlled server kernel only')
    parser.add_argument('--parachutist-equipment', action='store_true', help='Observe native Body/Back/Head equipment and wear with explicit Curios/backpack inputs; requires content kernel')
    parser.add_argument('--parachutist-equipment-use', choices=['original', 'repaired'], help='Exercise original game-mode Use with current Curios/backpack inputs; controlled server kernel only')
    parser.add_argument('--parachutist-curio-context', choices=['original', 'repaired'], help='Check native registered Body item callbacks without requiring Accessories')
    parser.add_argument('--parachutist-equipment-disk', choices=['write', 'read'], help='Separate original three-player PlayerDataStorage write/read kernel, constructed actors only; no whole-save migration')
    parser.add_argument('--parachutist-equipment-filled', action='store_true', help='With the disk kernel, insert/read named cargo through the original backpack storage wrapper')
    parser.add_argument('--parachutist-equipment-disk-input', type=Path, help='Exact closed snapshot produced by the independent write process; required only for read')
    parser.add_argument('--canopy-custody-restart', type=Path, help='Exact closed two-file canopy snapshot into separate assembly kernel JVM; no connected-login or whole-save claim')
    parser.add_argument('--canopy-custody-writer-runtime-sha256', help='Explicit exact different writer runtime for a copied closed canopy migration fixture; requires --canopy-custody-restart')
    parser.add_argument('--canopy-custody-inactive', action='store_true', help='With canopy restart, load/save with backpack adapter explicitly inactive and export a closed resave; preserve the module as inert data')
    parser.add_argument('--questlog-claims', choices=['original', 'repaired'], help='Native definition/component reward, packet codec/claim and refusal controls on an owned constructed server actor')
    parser.add_argument('--deployment', choices=['responsive', 'original'], help='Native arranged canopy deployment/debounce/buffer control; requires explicit Parachutist, Curios and probe inputs')
    parser.add_argument('--rch', choices=['expanded', 'off'], help='Native bounded RCH crop/protection batch or original explicit-OFF control')
    parser.add_argument('--cookery', choices=['original', 'repaired', 'sickle-disabled', 'sickle-enabled', 'content', 'content-reopen', 'lunchbag-original', 'lunchbag-repaired', 'steamer', 'steamer-cooking', 'steamer-lifecycle-original', 'steamer-lifecycle-repaired', 'steamer-world-write', 'steamer-world-read', 'oil', 'skewer', 'skewer-combat', 'skewer-attraction'], help='Exercise native millstone, sickle interaction disable/opt-out, KitchenShelf/food content, lunch-bag, filled-steamer custody, shovel/oil, placed-skewer, skewer-combat, or attraction interactions in the owned server; requires explicit Cookery and probe extra JARs')
    parser.add_argument('--propulsion-drops', action='store_true', help='With the separate native/curated recipe graph, exercise original wing/casing getDrops and game-mode removal; arranged copycat material, no moving or connected-player claim')
    parser.add_argument('--pack-recipe-graph', choices=['native', 'curated'], help='Observe the actual Create/Propulsion 2/Cookery 1.7 recipe graph in a standalone explicit cohort or full curated server cohort; curated requires --resource-patches')
    parser.add_argument('--cookery-furniture-tags', choices=['original', 'repaired'], help='With the full curated recipe cohort, observe Cookery optional-furniture tags and foreign sentinel contributions')
    parser.add_argument('--cookery-stations', action='store_true', help='With the full curated recipe graph, exercise native placed stockpot cooking and serving on ordinary server ticks')
    parser.add_argument('--backpack-workstations', action='store_true', help='With the full curated recipe graph, exercise native portable anvil/stonecutter menu transactions on constructed survival actors; no client/TCP claim')
    parser.add_argument('--backpack-cold', choices=['write', 'read'], help='With the curated server graph, place and save module/cargo/tanks or load a closed owned flat snapshot in a fresh JVM, then native menu/break; no personal worlds or client claim')
    parser.add_argument('--backpack-cold-world', type=Path, help='Only with --backpack-cold read: exact closed task-owned Backpack snapshot, copied before native launch; original retained')
    parser.add_argument('--cookery-flex', choices=['original', 'repaired'], help='With the full curated recipe graph, compare native flexible soup admission for individual and mixed ordinary flours')
    parser.add_argument('--cookery-steamer-world-snapshot', type=Path, help='Exact closed native flat steamer world, required only for steamer-world-read')
    parser.add_argument('--cookery-shelf-snapshot', type=Path, help='Exact closed two-file flat shelf snapshot, required only for content-reopen')
    parser.add_argument('--connector', choices=['original', 'repaired'], help='Observe actual connector COMMON loading and native range readers; requires explicit connector, Aeronautics, Create, Ponder and probe JARs')
    parser.add_argument('--connector-ceiling', type=int, choices=[40, 255], default=255, help='Expected actual Simulated ceiling in the explicit connector fixture config')
    parser.add_argument('--dh-data-capture', action='store_true', help='Retain the closed native overworld DH store after a successful data fixture')
    parser.add_argument('--dh-data-store', type=Path, help='Read a marked closed native store through the actual repo/DTO codec; copied into the disposable fixture')
    parser.add_argument('--dh-data', action='store_true', help='With --dh-queue, read actual nonempty native server LOD data and compare it to the naturally loaded spawn material')
    parser.add_argument('--dh-worker-repair', action='store_true', help='With --dh-workers, enable only the executor retirement adaptation')
    parser.add_argument('--dh-workers', action='store_true', help='With --dh-data, inspect actual native executor queues, listeners and picker callback after server stop')
    parser.add_argument('--dh-queue', choices=['original', 'repaired'], help='Qualify exact optional DH worker startup and dedicated-server client exclusion; requires explicit DH artifact')
    parser.add_argument('--adq-search', choices=['first-read','route'], help='Observe actual ADQ locate futures in a disposable island server; first-read aborts after one native chunk read')
    parser.add_argument('--adq-cargo', action='store_true', help='Qualify native board, cargo and payment on one real saved disposable offer; requires --adq-world')
    parser.add_argument('--adq-owned-observer', action='store_true', help='Observe the owned delivery bridge without writing its feature switch; supports actual default-selection controls')
    parser.add_argument('--adq-trace', choices=['full','phases'], default='full', help='Private observer only: retain native phases/output while omitting per-request instrumentation for overhead controls')
    parser.add_argument('--adq-fault', choices=['search-ticket','endpoint-ticket'], help='Inject one after-mutation native ticket failure; separate explicit negative control')
    parser.add_argument('--adq-world', type=Path, help='Read-only marked disposable ADQ world snapshot to reopen')
    parser.add_argument('--adq-capture-world', action='store_true', help='Retain this disposable ADQ world after normal shutdown for native reopen checks')
    parser.add_argument('--adq-lifetime', action='store_true', help='Hold one fixture-only future proxy, cancel the actual owned job, verify settling admission and native successor')
    parser.add_argument('--adq-expiry', action='store_true', help='With --adq-lifetime, move only the actual fixture job deadline into the past and observe normal tick expiry')
    parser.add_argument('--adq-logout', action='store_true', help='With --adq-lifetime, cancel through actual requesting-player logout and reconnect the same player before a useful successor')
    parser.add_argument('--adq-stop', action='store_true', help='With --adq-lifetime, stop the actual server during an outstanding native request; separate cancellation control, not route success')
    parser.add_argument('--adq-rng', type=int, help='Explicit fixture-only native RNG seed for matched comparisons; preserves native algorithm/draws')
    parser.add_argument('--adq-max-ticks', type=int, choices=[3600,7200,12000], default=3600, help='Explicit disposable observation window; product deadlines remain unchanged')
    parser.add_argument('--adq-admission', action='store_true', help='Engineering5+ only: observe actual status ticket mutations per server tick')
    args = parser.parse_args(argv)
    courts = args.prison_spatial and args.scenario == 'full'
    if args.prison_spatial_doors and (not courts or args.prison_spatial_costs):
        parser.error('Room walks require a separate full --prison-spatial island fixture without costs')
    if args.prison_spatial_costs and not courts:
        parser.error('Spatial costs require --prison-spatial in the full island fixture')
    if courts:
        if (not args.islands or args.serve or not args.output or not args.resource_patches
                or len(args.extra_mod) != 1 or args.heap == '1G' or args.enable or args.adq_cargo or args.adq_search
                or args.prison_spatial_refuse_profile_change):
            parser.error('Full spatial review requires isolated --islands, --output, --resource-patches and one --extra-mod probe')
        try:
            args.court_version = prison_courts.inputs(args.resource_patches, args.extra_mod[0],
                                                       args.prison_spatial_costs, doors=args.prison_spatial_doors)
        except (OSError, ValueError, KeyError, zipfile.BadZipFile) as failure:
            parser.error(f'Invalid Prison court inputs: {failure}')
    return parser, args, courts


def main():
    parser, args, courts = fixture_options()
    if args.placement_context and (args.scenario != 'standalone' or args.serve or args.without_compat
                                   or args.common_animation or args.carryon_stack or args.free_anvil
                                   or args.cookery or args.connector or args.dh_queue or args.adq_search
                                   or args.adq_cargo or args.pack_recipe_graph or args.prison_spatial):
        parser.error('--placement-context requires its separate non-served standalone Compat fixture')
    if bool(args.catwalk_world) != (args.catwalk_bridge in {'world-read', 'refuse-off', 'refuse-unavailable'}):
        parser.error('Only catwalk read/refusal modes require --catwalk-world')
    catwalk_input = catwalk_world_fixture.snapshot(args.catwalk_world) if args.catwalk_world else None
    if args.catwalk_bridge and (args.scenario != 'standalone' or args.serve or args.without_compat or args.placement_context):
        parser.error('--catwalk-bridge requires its separate non-served standalone Compat fixture')
    if args.common_animation and (args.scenario != 'standalone' or args.serve or args.without_compat
                                 or args.carryon_stack or args.cookery or args.connector or args.dh_queue
                                 or args.adq_search or args.adq_cargo or args.pack_recipe_graph
                                 or args.parachutist_content or args.parachutist_data or args.questlog_claims):
        parser.error('--common-animation requires its separate non-served standalone Compat fixture')
    if args.carryon_stack and (args.scenario != 'standalone' or args.serve or args.without_compat and args.carryon_stack != 'original'
                              or args.cookery or args.connector or args.dh_queue or args.adq_search
                              or args.adq_cargo or args.pack_recipe_graph or args.parachutist_content
                              or args.parachutist_data or args.questlog_claims):
        parser.error('--carryon-stack requires its separate non-served standalone Compat fixture')
    if args.cookery_furniture_tags and (args.pack_recipe_graph != 'curated' or args.scenario != 'full'):
        parser.error('--cookery-furniture-tags requires the full curated recipe graph')
    if args.cookery_stations and (args.pack_recipe_graph != 'curated' or args.scenario != 'full'):
        parser.error('--cookery-stations requires the full curated recipe graph')
    if args.cookery_flex and (args.pack_recipe_graph != 'curated' or args.scenario != 'full'):
        parser.error('--cookery-flex requires the full curated recipe graph')
    if args.pack_recipe_graph:
        if args.scenario not in {'standalone', 'full'} or args.serve or args.cookery or args.parachutist_content or args.parachutist_data or args.questlog_claims or args.connector or args.dh_queue or args.adq_search or args.adq_cargo:
            parser.error('--pack-recipe-graph requires its separate non-served standalone or full cohort')
        if args.scenario == 'full' and args.pack_recipe_graph != 'curated':
            parser.error('The full recipe cohort requires an explicit curated resource archive')
        if bool(args.resource_patches) != (args.pack_recipe_graph == 'curated'):
            parser.error('Only the curated recipe graph requires --resource-patches')
        if args.configuration_pack or args.reform_metadata_version or args.replay_regions or args.replay_dh or args.adq_world or args.parachutist_restart_metadata or args.islands:
            parser.error('Recipe graph fixtures do not admit external worlds, configuration cohorts or metadata replacements')
    if (args.dh_data_capture or args.dh_data_store) and not args.dh_data:
        parser.error('--dh-data-capture/store requires --dh-data')
    if args.dh_data_capture and args.dh_data_store:
        parser.error('Capture and independent closed-store readback are separate native fixtures')
    if args.dh_data and not args.dh_queue:
        parser.error('--dh-data requires a separate --dh-queue native fixture')
    if args.dh_worker_repair and not args.dh_workers:
        parser.error('--dh-worker-repair requires --dh-workers')
    if args.dh_workers and not args.dh_data:
        parser.error('--dh-workers requires --dh-data')
    if args.adq_cargo and (not args.adq_world or args.adq_search or args.adq_capture_world or args.serve
                          or args.cookery or args.connector or args.scenario not in {'terrain','full'}):
        parser.error('--adq-cargo requires a separate terrain/full saved ADQ world, without other fixture modes')
    if args.adq_trace == 'phases' and (args.adq_search!='route' or args.adq_lifetime or args.adq_fault or args.adq_admission):
        parser.error('Phase-only tracing requires a plain route without lifecycle/fault/admission instrumentation')
    if args.adq_future_only and not args.scenario.startswith('unsupported-'):
        parser.error('--adq-future-only requires an unsupported-version scenario')
    if args.snow_future_only and (not args.scenario.startswith('unsupported-') or args.adq_future_only):
        parser.error('--snow-future-only requires an unsupported-version scenario without --adq-future-only')
    if args.adq_expiry and not args.adq_lifetime:
        parser.error('Expiry control requires the separate enabled lifecycle fixture')
    if args.adq_logout and (not args.adq_lifetime or args.adq_expiry):
        parser.error('--adq-logout requires --adq-lifetime without --adq-expiry')
    if args.adq_stop and (not args.adq_lifetime or args.adq_expiry or args.adq_logout):
        parser.error('--adq-stop requires --adq-lifetime without expiry/logout controls')
    if args.adq_lifetime and (args.adq_search!='route' or args.adq_fault or 'delivery.structure_search' not in args.enable):
        parser.error('Lifecycle control requires a separate enabled ADQ route fixture')
    if (args.adq_world or args.adq_capture_world) and (not (args.adq_search=='route' or args.adq_cargo) or args.adq_fault):
        parser.error('ADQ world capture/reopen requires a non-fault route fixture')
    if args.adq_world and not (args.adq_world/'skyweave-adq-fixture.json').is_file():
        parser.error('ADQ reopen requires the explicit disposable fixture marker')
    if args.adq_fault and (args.adq_search!='route' or 'delivery.structure_search' not in args.enable):
        parser.error('--adq-fault requires an explicitly enabled ADQ route fixture')
    if args.adq_search and (args.scenario not in {'terrain','full'} or args.serve or args.cookery or args.connector):
        parser.error('--adq-search requires a separate terrain/full island fixture')
    if args.dh_queue and (args.scenario != 'standalone' or args.cookery or args.connector or args.adq_search or args.adq_cargo or args.serve):
        parser.error('--dh-queue requires a separate non-served standalone fixture')
    if args.cookery and args.scenario != 'standalone':
        parser.error('--cookery requires standalone')
    if args.propulsion_drops and not args.pack_recipe_graph:
        parser.error('--propulsion-drops requires the separate native/curated recipe graph')
    if (args.cookery == 'content-reopen') != bool(args.cookery_shelf_snapshot):
        parser.error('Only content-reopen requires --cookery-shelf-snapshot')
    shelf_input = cookery_shelf_snapshot(args.cookery_shelf_snapshot) if args.cookery_shelf_snapshot else None
    if (args.cookery == 'steamer-world-read') != bool(args.cookery_steamer_world_snapshot):
        parser.error('Only steamer-world-read requires --cookery-steamer-world-snapshot')
    steamer_input = steamer_world_snapshot(args.cookery_steamer_world_snapshot) if args.cookery_steamer_world_snapshot else None
    if args.cookery in {'content', 'content-reopen', 'steamer', 'steamer-cooking', 'steamer-lifecycle-original', 'steamer-lifecycle-repaired', 'steamer-world-write', 'steamer-world-read', 'oil', 'skewer', 'skewer-combat'} and (args.serve or args.adq_world or args.replay_regions or args.parachutist_restart_metadata):
        parser.error('Cookery content controls require their separate flat fixture')
    if args.backpack_workstations and (args.scenario != 'full' or args.pack_recipe_graph != 'curated' or args.serve):
        parser.error('--backpack-workstations requires its non-served full curated recipe graph fixture')
    if args.backpack_cold and (args.scenario != 'full' or args.pack_recipe_graph != 'curated' or args.serve
                               or args.backpack_workstations or args.cookery_stations or args.propulsion_drops
                               or not {'parachutist.equipment', 'parachutist.backpack_canopy'} <= set(args.enable)):
        parser.error('--backpack-cold requires a separate non-served curated graph and both explicit canopy enables')
    if bool(args.backpack_cold_world) != (args.backpack_cold == 'read'):
        parser.error('Only --backpack-cold read requires its closed --backpack-cold-world')
    backpack_cold_input = backpack_cold_snapshot(args.backpack_cold_world) if args.backpack_cold_world else None
    if args.connector and (args.scenario != 'standalone' or args.cookery or args.serve):
        parser.error('--connector requires a non-served standalone fixture without --cookery')
    if args.reform_metadata_version and args.scenario != 'standalone':
        parser.error('--reform-metadata-version requires standalone')
    if args.expect_reform_private_refusal and (args.scenario != 'standalone' or args.reform_metadata_version):
        parser.error('--expect-reform-private-refusal requires standalone and an unmodified provider artifact')
    if args.scenario == 'unsupported-enabled' and len(args.enable) > 1:
        parser.error('An unsupported-enabled fixture must select one refusal owner')
    if args.resource_patches:
        if (args.scenario not in {'full','all-disabled'} and not (args.scenario == 'standalone' and args.pack_recipe_graph == 'curated')) or args.configuration_pack:
            parser.error('--resource-patches requires full/all-disabled or the explicit curated recipe graph, without --configuration-pack')
        with zipfile.ZipFile(args.resource_patches) as archive:
            identity=tomllib.loads(archive.read('META-INF/neoforge.mods.toml').decode())
        if [entry['modId'] for entry in identity.get('mods',[])]!=['skyweave_resource_patches']:
            parser.error('--resource-patches must contain only the Resource Patches mod')
    if args.configuration_pack and (not args.serve or args.scenario!='full'):parser.error('--configuration-pack requires full --serve')
    if args.without_compat and (args.scenario != 'standalone' or not args.serve and args.carryon_stack != 'original'):
        parser.error('--without-compat requires standalone with --serve or the original CarryOn control')
    if args.islands and not courts and ((not args.serve and not args.adq_search and not args.adq_cargo) or args.scenario not in {'terrain','full'}):
        parser.error('--islands requires served terrain/full, ADQ or the full spatial Prison fixture')
    if not -(2**63)<=args.seed<2**63:parser.error('--seed must fit a signed Java long')
    if (args.replay_regions or args.replay_dh) and not(args.serve and args.islands):
        parser.error('Replay inputs require an owned served island fixture')
    if args.questlog_claims and (args.scenario != 'standalone' or args.serve or args.cookery or args.connector or args.parachutist_content or args.parachutist_data or args.dh_data):
        parser.error('--questlog-claims requires its separate non-served standalone fixture')
    if args.parachutist_content and (args.scenario not in {'standalone', 'full'} or args.serve or args.cookery or args.connector or args.dh_queue):
        parser.error('--parachutist-content requires its own non-served standalone or full-cohort fixture')
    if args.parachutist_progression and (args.scenario != 'full' or not args.parachutist_data):
        parser.error('--parachutist-progression requires the full native quest/data cohort')
    if args.parachutist_canopy_progression and not args.parachutist_progression:
        parser.error('--parachutist-canopy-progression requires --parachutist-progression')
    if args.parachutist_data and (args.scenario not in {'standalone', 'full'} or args.serve or args.cookery or args.connector or args.dh_queue):
        parser.error('--parachutist-data requires its own non-served standalone or full-cohort fixture')
    if (args.parachutist_capture_metadata or args.parachutist_restart_metadata) and not args.parachutist_data:
        parser.error('Parachutist metadata controls require --parachutist-data')
    server = args.server.expanduser().resolve()
    if args.parachutist_wingsuit and not args.parachutist_content:
        parser.error('--parachutist-wingsuit requires --parachutist-content')
    if args.canopy_create_automation and (not args.parachutist_content or args.parachutist_wingsuit != 'recipe-viewer'):
        parser.error('--canopy-create-automation requires --parachutist-content and its recipe-viewer kernel')
    if args.canopy_create_remainder and not args.canopy_create_automation:
        parser.error('--canopy-create-remainder requires --canopy-create-automation')
    if args.connected_inventory and (args.scenario != 'standalone' or args.serve or args.without_compat or args.canopy_powered or args.parachutist_content or args.pack_recipe_graph or args.cookery or args.questlog_claims or args.connector):
        parser.error('--connected-inventory requires a separate non-served standalone kernel')
    if args.canopy_powered and (args.scenario != 'standalone' or args.serve or args.without_compat
            or args.parachutist_content or args.pack_recipe_graph or args.cookery or args.questlog_claims or args.connector
            or not {'parachutist.equipment', 'parachutist.backpack_canopy', 'parachutist.create_basin_crafting'} <= set(args.enable)):
        parser.error('--canopy-powered requires a separate non-served standalone kernel and the equipment, backpack_canopy and create_basin_crafting enables')
    if args.parachutist_backpack_placement and (args.parachutist_wingsuit != 'assembly'
            or not {'parachutist.equipment', 'parachutist.backpack_canopy'} <= set(args.enable)):
        parser.error('--parachutist-backpack-placement requires the assembly kernel and both explicit equipment/backpack enables')
    if args.parachutist_flight and not args.parachutist_content:
        parser.error('--parachutist-flight requires --parachutist-content')
    if args.parachutist_body_flight and not args.parachutist_flight:
        parser.error('--parachutist-body-flight requires --parachutist-flight')
    if args.parachutist_climbing and not args.parachutist_content:
        parser.error('--parachutist-climbing requires --parachutist-content')
    if args.parachutist_equipment and not args.parachutist_content:
        parser.error('--parachutist-equipment requires --parachutist-content')
    if args.parachutist_equipment_use and not args.parachutist_content:
        parser.error('--parachutist-equipment-use requires --parachutist-content')
    if args.parachutist_curio_context and not args.parachutist_content:
        parser.error('--parachutist-curio-context requires --parachutist-content')
    disk_input = None
    if args.parachutist_equipment_disk:
        if (not args.parachutist_content or args.parachutist_data or args.parachutist_wingsuit
                or args.parachutist_flight or args.parachutist_climbing or args.parachutist_equipment
                or args.parachutist_equipment_use or args.parachutist_curio_context):
            parser.error('--parachutist-equipment-disk requires its separate --parachutist-content profile')
        if (args.parachutist_equipment_disk == 'read') != bool(args.parachutist_equipment_disk_input):
            parser.error('Only equipment read requires --parachutist-equipment-disk-input')
        if args.parachutist_equipment_disk_input:
            disk_input = equipment_snapshot(args.parachutist_equipment_disk_input)
    elif args.parachutist_equipment_disk_input:
        parser.error('--parachutist-equipment-disk-input requires --parachutist-equipment-disk read')
    if args.parachutist_equipment_filled and not args.parachutist_equipment_disk:
        parser.error('--parachutist-equipment-filled requires the independent disk kernel')
    if args.parachutist_equipment_filled and disk_input and disk_input[1].get('filledBackpack') is not True:
        parser.error('Filled-backpack read requires a marked filled native snapshot')
    if args.canopy_custody_inactive and not args.canopy_custody_restart:
        parser.error('--canopy-custody-inactive requires a closed --canopy-custody-restart input')
    canopy_input = None
    if args.canopy_custody_restart:
        if (not args.parachutist_content or args.parachutist_wingsuit != 'assembly' or args.parachutist_data
                or args.parachutist_equipment_disk or 'parachutist.equipment' not in args.enable
                or (not args.canopy_custody_inactive and 'parachutist.backpack_canopy' not in args.enable)
                or (args.canopy_custody_inactive and 'parachutist.backpack_canopy' in args.enable)):
            parser.error('--canopy-custody-restart requires the separate equipment assembly kernel and the selected active/inactive backpack control')
        canopy_input = canopy_snapshot(args.canopy_custody_restart)
    if args.canopy_custody_writer_runtime_sha256 and not canopy_input:
        parser.error('--canopy-custody-writer-runtime-sha256 requires a closed canopy snapshot')
    if args.fixture_port and (not args.serve or not 1024 <= args.fixture_port <= 65535):
        parser.error('--fixture-port requires --serve and a port from 1024 to 65535')
    if args.grave_session_root:
        if args.scenario != 'standalone' or not args.serve or args.wingsuit_session_root:
            parser.error('--grave-session-root requires its separate standalone served fixture')
        grave_root = args.grave_session_root.resolve(strict=True)
        grave_marker = json.loads((grave_root / 'grave-client-fixture.json').read_text())
        if (grave_marker.get('owner') != 'skyweave-grave-session'
                or grave_marker.get('tcpPort') != args.fixture_port
                or grave_marker.get('productSha256') != hashlib.sha256(args.mod.read_bytes()).hexdigest()
                or grave_marker.get('repair') != ('yigd.inventory_restoration' in args.enable)
                or grave_marker.get('construct', False) != ('yigd.construct_recovery' in args.enable)):
            parser.error('Grave fixture marker, endpoint or runtime identity differs')
    if args.wingsuit_session_root:
        if not args.serve or args.scenario != 'standalone' or args.parachutist_content or args.without_compat:
            parser.error('--wingsuit-session-root requires a separate standalone served fixture with Compat')
        marker = json.loads((args.wingsuit_session_root / 'wingsuit-client-fixture.json').read_text())
        if marker.get('owner') not in {'skyweave-wingsuit-session', 'skyweave-canopy-session'} or marker.get('tcpPort') != args.fixture_port or not args.fixture_port:
            parser.error('The wingsuit client marker must admit the selected loopback fixture port')
    bag_player_input = None
    if args.cookery_bag_player_store and not args.cookery_bag_session_root:
        parser.error('--cookery-bag-player-store requires its separate served bag session')
    if args.cookery_bag_session_root:
        if (not args.serve or args.scenario != 'standalone' or not args.fixture_port
                or any((args.without_compat, args.wingsuit_session_root, args.cookery, args.pack_recipe_graph,
                        args.connector, args.parachutist_content, args.parachutist_data, args.dh_data,
                        args.adq_search, args.adq_cargo, args.questlog_claims, args.islands))):
            parser.error('--cookery-bag-session-root requires its own standalone served flat Compat fixture and explicit port')
        try:
            if args.cookery_bag_session_root.is_symlink():
                raise ValueError('session root is a symlink')
            args.cookery_bag_session_root = args.cookery_bag_session_root.expanduser().resolve(strict=True)
            bag_file = args.cookery_bag_session_root / 'cookery-bag-session.json'
            if bag_file.is_symlink() or bag_file.stat().st_size > 8192:
                raise ValueError('session marker must be an ordinary bounded file')
            bag_marker = json.loads(bag_file.read_text())
            if not isinstance(bag_marker, dict):
                raise ValueError('session marker must be an object')
            if (bag_marker.get('owner') != 'portfolio8-cookery-bag-tcp' or bag_marker.get('tcpPort') != args.fixture_port
                    or type(bag_marker.get('repaired')) is not bool
                    or not re.fullmatch(r'[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}', bag_marker.get('nonce', ''))):
                raise ValueError('session identity, mode, nonce or loopback port differs')
            if bag_marker.get('reopen', False) is not bool(args.cookery_bag_player_store):
                raise ValueError('Only the explicit reopen session may read a closed player store')
            if args.cookery_bag_player_store:
                bag_player_input = cookery_bag_player_snapshot(args.cookery_bag_player_store)
                if bag_player_input[1]['repaired'] != bag_marker['repaired']:
                    raise ValueError('Bag player writer and reader startup choices differ')
        except (OSError, ValueError, TypeError) as failure:
            parser.error(f'Invalid Cookery bag session: {failure}; prepare a fresh matching owned session')
    if args.heap == '1G' and not args.prison_spatial:
        parser.error('--heap 1G is restricted to explicit standalone prison kernel fixtures')
    if args.prison_spatial_reopen and not args.prison_spatial:
        parser.error('Spatial reopen requires --prison-spatial')
    if args.prison_spatial_refuse_profile_change and not args.prison_spatial_reopen:
        parser.error('Spatial changed-profile refusal requires a closed spatial snapshot')
    if args.prison_spatial and (args.scenario not in ('standalone', 'full') or args.serve or args.without_compat
            or any((args.cookery, args.free_anvil, args.connector, args.pack_recipe_graph,
                    args.parachutist_content, args.parachutist_data, args.carryon_stack, args.common_animation,
                    args.deployment, args.rch, args.questlog_claims))):
        parser.error('--prison-spatial requires its own non-served standalone or full island fixture')
    spatial_input = prison_spatial_fixture.snapshot(args.prison_spatial_reopen) if args.prison_spatial_reopen else None
    properties = dict(line.split('=', 1) for line in (ROOT / 'gradle.properties').read_text().splitlines() if '=' in line)
    version = properties['mod_version']
    mod = args.mod or ROOT / f'build/libs/skyweave-compat-{version}-mc1.21.1-neoforge.jar'
    launch = list((server / 'libraries/net/neoforged/neoforge').glob(f"{properties['neo_version']}/unix_args.txt"))
    if len(launch) != 1:
        parser.error(f"Expected the developed-against NeoForge {properties['neo_version']} launch configuration")
    output = args.output.expanduser().resolve() if args.output else ROOT / 'build/verification'
    bounded_startup = courts or args.scenario in {'standalone', 'unsupported-disabled', 'unsupported-enabled'}
    if args.minimum_free_bytes < 0 or args.minimum_free_bytes and (args.serve or not (bounded_startup or args.pack_recipe_graph or args.cookery == 'steamer')):
        parser.error('--minimum-free-bytes requires a nonnegative reserve and a bounded non-served startup or content control')
    admission = None
    if args.minimum_free_bytes:
        parent = output.parent
        while not parent.exists():
            parent = parent.parent
        free = min(shutil.disk_usage(parent).free, shutil.disk_usage(tempfile.gettempdir()).free)
        if free < args.minimum_free_bytes:
            parser.error('Fixture free-space reserve is unavailable before staging; no output or native process created')
        admission = {'minimumFreeBytes': args.minimum_free_bytes, 'beforeStagingFreeBytes': free,
                     'lowestObservedFreeBytes': free, 'stoppedForCapacity': False}
    if args.output and output.exists():
        parser.error('Explicit evidence directory must not already exist')
    output.mkdir(parents=True, exist_ok=True)
    report = {'scenario': args.scenario, 'artifact': str(mod), 'sha256': hashlib.sha256(mod.read_bytes()).hexdigest()}
    if admission is not None:
        report['resourceGuard'] = admission
    if shelf_input and shelf_input[1].get('runtimeSha256') != report['sha256']:
        parser.error('Shelf writer/reader runtime artifacts must match')
    if args.wingsuit_session_root and marker['productSha256'] != report['sha256']:
        parser.error('Wingsuit server/client product archives must match')
    if bag_player_input and bag_player_input[1]['runtimeSha256'] != report['sha256']:
        parser.error('Bag player writer and reader runtime archives must match')
    if canopy_input:
        try:
            report['canopyRuntimeIdentity'] = canopy_runtime_identity(canopy_input[1], report['sha256'], args.canopy_custody_writer_runtime_sha256)
        except ValueError as failure:
            parser.error(str(failure))
    selected = {}
    with tempfile.TemporaryDirectory(prefix='skyweave-startup-') as directory:
        run = Path(directory)
        (run / 'libraries').symlink_to(server / 'libraries', target_is_directory=True)
        (run / 'mods').mkdir()
        (run / 'config').mkdir()
        (run / 'config/skyweave').mkdir()
        if bag_player_input:
            source, metadata = cookery_bag_player_snapshot(bag_player_input[0])
            if metadata != bag_player_input[1]:
                raise ValueError('Bag player snapshot identity changed before staging')
            destination = run / 'probe-world/playerdata' / (metadata['actor'] + '.dat')
            destination.parent.mkdir(parents=True)
            copy_owned(source / 'saved-player.dat', destination, run)
            if hashlib.sha256(destination.read_bytes()).hexdigest() != metadata['files']['saved-player.dat']:
                raise ValueError('Staged bag player store digest differs')
            (run / 'cookery-bag-reopen-expected.json').write_text(json.dumps(metadata) + '\n')
            report['cookeryBagPlayerInput'] = metadata
        if shelf_input:
            source, metadata = shelf_input
            for name in metadata['files']:
                destination = run / 'probe-world' / name
                destination.parent.mkdir(parents=True, exist_ok=True)
                copy_owned(source / name, destination, run)
            report['cookeryShelfInput'] = metadata
        if disk_input:
            source, metadata = disk_input
            (run / 'probe-world/playerdata').mkdir(parents=True)
            for name in metadata['files']:
                destination = run / name if name.endswith('.nbt') else run / 'probe-world/playerdata' / name
                shutil.copy2(source / name, destination)
            report['parachutistEquipmentDiskInput'] = metadata
        if canopy_input:
            source, metadata = canopy_input
            (run / 'probe-world/playerdata').mkdir(parents=True, exist_ok=True)
            shutil.copy2(source / 'canopy-custody-player.dat', run / 'probe-world/playerdata' / (metadata['playerUuid'] + '.dat'))
            shutil.copy2(source / 'canopy-custody-expected.nbt', run / 'canopy-custody-expected.nbt')
            report['canopyCustodyRestartInput'] = metadata
        if args.parachutist_restart_metadata:
            source = args.parachutist_restart_metadata.resolve(strict=True)
            metadata = json.loads((source / 'metadata-snapshot.json').read_text())
            if (metadata.get('owner') != 'skyweave-parachutist-data-metadata' or not metadata.get('nativeClosed')
                    or metadata.get('worldGenerator') != 'net.minecraft.world.level.levelgen.FlatLevelSource'
                    or hashlib.sha256((source / 'level.dat').read_bytes()).hexdigest() != metadata.get('levelDatSha256')):
                parser.error('Restart metadata requires the exact closed owned native flat-world snapshot')
            (run / 'probe-world').mkdir()
            shutil.copy2(source / 'level.dat', run / 'probe-world/level.dat')
            report['parachutistRestartMetadata'] = metadata
        if args.dh_data_store:
            source = args.dh_data_store.expanduser().resolve()
            marker = json.loads((source / 'dh-saved-data.json').read_text())
            if marker.get('owner') != 'skyweave-dh-native-data' or not marker.get('closed'):
                parser.error('DH readback requires its closed native store marker')
            if hashlib.sha256((source / 'DistantHorizons.sqlite').read_bytes()).hexdigest() != marker['sha256']:
                parser.error('DH saved-store input digest changed')
            (run / 'dh-readback').mkdir()
            copy_owned(source / 'DistantHorizons.sqlite', run / 'dh-readback/DistantHorizons.sqlite', run)
            report['dhStoreInput'] = marker
        if args.adq_world:
            shutil.copytree(args.adq_world,run/'probe-world')
            report['adqWorldInput']={'path':str(args.adq_world),'questSha256':hashlib.sha256((args.adq_world/'adq_quests.json').read_bytes()).hexdigest()}
        if args.fixture_config:
            source_root = args.fixture_config.expanduser().resolve()
            if not source_root.is_dir():
                parser.error('Fixture config input must be an existing directory')
            report['fixtureConfig'] = {}
            for source in sorted(source_root.rglob('*')):
                if source.is_file():
                    relative = source.relative_to(source_root)
                    copy_owned(source, run / 'config' / relative, run)
                    report['fixtureConfig'][relative.as_posix()] = hashlib.sha256(source.read_bytes()).hexdigest()
        # Historical diagnostics supplied biome overrides explicitly. Current cohorts
        # must not inherit an old installed workaround outside --fixture-config.
        shutil.copy2(server / 'eula.txt', run / 'eula.txt')
        if not args.without_compat:
            shutil.copy2(mod, run / 'mods' / mod.name)
        if args.scenario.startswith('unsupported-'):
            # Our own metadata-only fixture advertises future targets without providing their classes.
            # Disabled adapters must neither reject their versions nor resolve their APIs.
            metadata = 'modLoader="lowcodefml"\nloaderVersion="[1,)"\nlicense="Apache-2.0"\n'
            future_targets = ['snowrealmagic'] if args.snow_future_only else ['aeronautics_delivery_quests'] if args.adq_future_only else ['bettervillage', 'libraryferret', 'sky_archipelago', 'skyvillages', 'architectury', 'sable', 'aeronautics_delivery_quests',
                           'distanthorizons', 'bluemap', 'surveyor', 'lithostitched', 'yungsapi', 'betterdeserttemples', 'betterjungletemples', 'bettermineshafts', 'betterwitchhuts', 'betteroceanmonuments', 'analogaudio', 'analoglib', 'yigd', 'create', 'veil', 'iris', 'sodium', 'aeronautics', 'questlog', 'sabledynlights', 'lambdynlights', 'colorwheel', 'flywheel', 'linearbearing', 'linearbearingsfix', 'simulated', 'aeronautics_utility_objects', 'fusion', 'rechiseled', 'mcwbridges', 'ssrd', 'variantsandventures', 'kaleidoscope_cookery', 'create_aeronautics_throwable_rope_connector']
            for target in future_targets:
                metadata += f'[[mods]]\nmodId="{target}"\nversion="999.0.0"\ndisplayName="Fixture {target}"\n'
            with zipfile.ZipFile(run / 'mods/future-targets-fixture.jar', 'w') as fixture:
                fixture.writestr('META-INF/neoforge.mods.toml', metadata)
        elif args.scenario not in {'standalone', 'library-missing', 'library-unsupported'}:
            for source in sorted((server / 'mods').glob('*.jar')):
                with zipfile.ZipFile(source) as jar:
                    meta = (tomllib.loads(jar.read('META-INF/neoforge.mods.toml').decode())
                            if 'META-INF/neoforge.mods.toml' in jar.namelist() else {})
                ids = {entry['modId'] for entry in meta.get('mods', [])}
                retired = ids & {'create_sky_compat', 'sky_village_neighbors', 'veil_iris_fix'}
                if retired: raise SystemExit('Remove retired integration artifacts from fixture inputs: ' + ', '.join(sorted(retired)))
                if courts and ids.intersection({'skyweave_prison', 'skyweave_compat_probe'}):
                    parser.error('Standalone Prison or an installed probe would duplicate the court fixture')
                if 'skyweave_compat' in ids:
                    continue
                if args.resource_patches and 'skyweave_resource_patches' in ids:
                    continue
                if args.scenario in {'terrain', 'terrain-disabled'} and 'sky_archipelago' not in ids:
                    continue
                if args.scenario in {'questlog', 'questlog-disabled'} and 'questlog' not in ids:
                    continue
                if args.scenario in {'macaw', 'macaw-disabled'} and 'mcwbridges' not in ids:
                    continue
                if args.scenario == 'jade' and 'jade' not in ids:
                    continue
                shutil.copy2(source, run / 'mods' / source.name)
                selected[source.name] = hashlib.sha256(source.read_bytes()).hexdigest()
        if args.scenario == 'library-unsupported':
            fixture = run / 'mods/unsupported-reform-fixture.jar'
            with zipfile.ZipFile(fixture, 'w') as archive:
                archive.writestr('META-INF/neoforge.mods.toml',
                                 'modLoader="lowcodefml"\nloaderVersion="[1,)"\nlicense="Apache-2.0"\n'
                                 '[[mods]]\nmodId="reform"\nversion="0.0.0"\ndisplayName="Unsupported re:form fixture"\n')
            selected[fixture.name] = hashlib.sha256(fixture.read_bytes()).hexdigest()
        if args.resource_patches:
            source=args.resource_patches.resolve()
            if courts and (run / 'mods' / source.name).exists():
                parser.error('Court resource filename conflicts with a staged artifact')
            copy_owned(source,run / 'mods' / source.name,run)
            selected[source.name]=hashlib.sha256(source.read_bytes()).hexdigest()
        for source in args.extra_mod:
            source = source.expanduser().resolve()
            destination = run / 'mods' / source.name
            if not source.is_file() or source.suffix != '.jar' or destination.exists():
                parser.error('Extra startup artifacts must be existing JARs with unique filenames')
            copy_owned(source, destination, run)
            selected[source.name] = hashlib.sha256(source.read_bytes()).hexdigest()
        if shelf_input and shelf_input[1]['dependencies'] != selected:
            parser.error('Shelf writer/reader dependency identities must match')
        if args.dh_queue:
            feature_path = run / 'config/skyweave/skyweave_compat-features.properties'
            # Retain ordinary minimum controls; explicitly select both new keys to test physical-side exclusion.
            overrides = {'distant_horizons.update_queue': args.dh_queue == 'repaired',
                         'distant_horizons.client_completion': True,
                         'distant_horizons.executor_lifecycle': args.dh_worker_repair}
            feature_path.write_text(''.join(f'{key}={str(value).lower()}\n' for key,value in overrides.items()))
            if not args.dh_data:
                (run / 'config/DistantHorizons.toml').write_text('[common.worldGenerator]\ngeneratorPlan="DISABLED"\n')
            report['dhQueueControl'] = args.dh_queue
        if args.reform_metadata_version:
            libraries = []
            for path in (run / 'mods').glob('*.jar'):
                with zipfile.ZipFile(path) as archive:
                    if 'META-INF/neoforge.mods.toml' not in archive.namelist(): continue
                    metadata = tomllib.loads(archive.read('META-INF/neoforge.mods.toml').decode())
                    if any(mod['modId'] == 'reform' for mod in metadata.get('mods', [])): libraries.append(path)
            if len(libraries) != 1: parser.error('The metadata fixture requires exactly one copied re:form JAR')
            library = libraries[0]
            with zipfile.ZipFile(library) as archive:
                entries = [(entry, archive.read(entry.filename)) for entry in archive.infolist()]
            rewritten = library.with_suffix('.fixture')
            with zipfile.ZipFile(rewritten, 'w') as archive:
                for entry, data in entries:
                    if entry.filename == 'META-INF/neoforge.mods.toml':
                        data, count = re.subn(r'(?m)^version\s*=\s*"[^"\n]+"',
                                             f'version="{args.reform_metadata_version}"', data.decode())
                        if count != 1: parser.error('Ambiguous re:form fixture version')
                        data = data.encode()
                    archive.writestr(entry, data)
            rewritten.replace(library)
            report['reformMetadataFixture'] = {'advertised': args.reform_metadata_version,
                                              'sourceSha256': selected[library.name],
                                              'scope': 'metadata only; original library code and other resources unchanged'}
            selected[library.name] = hashlib.sha256(library.read_bytes()).hexdigest()
        if args.scenario in {'all-disabled', 'terrain-disabled', 'unsupported-disabled', 'questlog-disabled', 'macaw-disabled'}:
            keys = re.findall(r'\("([a-z0-9_]+(?:\.[a-z0-9_]+)+)"', (ROOT / 'src/main/java/design/inherent/skyweavecompat/Feature.java').read_text())
            (run / 'config/skyweave/skyweave_compat-features.properties').write_text(''.join(f'{key}=false\n' for key in keys))
        if args.scenario == 'unsupported-enabled':
            # One known target owns this refusal; unrelated newer adapters stay disabled.
            keys = re.findall(r'\("([a-z0-9_]+(?:\.[a-z0-9_]+)+)"', (ROOT / 'src/main/java/design/inherent/skyweavecompat/Feature.java').read_text())
            enabled = set(args.enable or ['navigation.wayfinder'])
            if args.adq_future_only: enabled.add('terrain.preset') # Real prerequisite; future ADQ remains the refusal owner.
            if args.snow_future_only: enabled.update({'terrain.preset', 'terrain.climate'})
            (run / 'config/skyweave/skyweave_compat-features.properties').write_text(
                ''.join(f'{key}={str(key in enabled).lower()}\n' for key in keys))
        if args.enable:
            keys = set(re.findall(r'\("([a-z0-9_]+(?:\.[a-z0-9_]+)+)"', (ROOT / 'src/main/java/design/inherent/skyweavecompat/Feature.java').read_text()))
            if not set(args.enable) <= keys:
                parser.error('Unknown fixture feature key')
            feature_file = run / 'config/skyweave/skyweave_compat-features.properties'
            lines = feature_file.read_text().splitlines() if feature_file.exists() else []
            lines = [line for line in lines if line.partition('=')[0] not in args.enable]
            feature_file.write_text('\n'.join(lines + [key + '=true' for key in args.enable]) + '\n')
        if args.placement_context:
            feature_file = run / 'config/skyweave/skyweave_compat-features.properties'
            lines = feature_file.read_text().splitlines() if feature_file.exists() else []
            key = 'effortlessbuilding.placement_context'
            lines = [line for line in lines if line.partition('=')[0] != key]
            feature_file.write_text('\n'.join(lines + [key + '=' + str(args.placement_context == 'repaired').lower()]) + '\n')
        if args.catwalk_bridge:
            feature_file = run / 'config/skyweave/skyweave_compat-features.properties'
            feature_file.parent.mkdir(parents=True, exist_ok=True)
            keys = re.findall(r'^\s*[A-Z0-9_]+\("([^\"]+)"', (ROOT / 'src/main/java/design/inherent/skyweavecompat/Feature.java').read_text(), re.MULTILINE)
            catwalk_features = {'minecraft.patrol_probability', 'navigation.wayfinder'}
            if args.catwalk_bridge not in {'inactive', 'refuse-off'}: catwalk_features.add('dndecor.deco_catwalks')
            feature_file.write_text(''.join(key + '=' + str(key in catwalk_features).lower() + '\n' for key in keys))
        if args.configuration_pack:
            report['authoredConfiguration']=stage_configs(args.configuration_pack,run)
            adq_config=run / 'config/aeronautics_delivery_quests.toml'
            if adq_config.is_file():
                text,count=re.subn(r'(?m)^(\s*questCreationInterval\s*=).*$',r'\1 1440',adq_config.read_text())
                if count!=1:raise ValueError('Ambiguous native ADQ quest interval')
                adq_config.write_text(text)
                report['authoredConfiguration']['config/aeronautics_delivery_quests.toml']['fixtureOverride']='Defer unrelated periodic quests during navigation checks; not ADQ qualification'
                report['authoredConfiguration']['config/aeronautics_delivery_quests.toml']['beforeLaunchSha256']=hashlib.sha256(adq_config.read_bytes()).hexdigest()
            dh_config=run / 'config/DistantHorizons.toml'
            if dh_config.is_file():
                # Ordinary transfer uses DH's request machinery. A disabled plan also
                # disables retrieval; cache replay may read existing terrain but never generate it.
                text=dh_config.read_text()
                plan='CHUNKS_ONLY' if args.replay_dh else 'DISABLED'
                if 'generatorPlan' in tomllib.loads(text).get('common',{}).get('worldGenerator',{}):
                    text,count=re.subn(r'(?m)^(\s*generatorPlan\s*=).*$',r'\1 "'+plan+'"',text)
                    if count!=1:raise ValueError('Ambiguous native DH generator plan')
                else:text+='\n[common.worldGenerator]\ngeneratorPlan = "'+plan+'"\nchunkGeneratorMode = "PRE_EXISTING_ONLY"\n'
                if args.replay_dh:
                    text,count=re.subn(r'(?m)^(\s*chunkGeneratorMode\s*=).*$',r'\1 "PRE_EXISTING_ONLY"',text)
                    if count!=1:raise ValueError('Ambiguous native DH chunk mode')
                    text,count=re.subn(r'(?m)^(\s*maxGenerationRequestDistance\s*=).*$',r'\1 64',text)
                    if count!=1:raise ValueError('Ambiguous native DH request distance')
                dh_config.write_text(text)
                report['authoredConfiguration']['config/DistantHorizons.toml']['fixtureOverride']=(
                        'Native cache transfer, PRE_EXISTING_ONLY, bounded64chunks; no new terrain or pregen'
                        if args.replay_dh else 'Disable background DH generation; existing cached data only')
                report['authoredConfiguration']['config/DistantHorizons.toml']['beforeLaunchSha256']=hashlib.sha256(dh_config.read_bytes()).hexdigest()
            resources=args.configuration_pack / 'overrides/common/mods/skyweave-resource-patches-0.1.0.jar'
            if resources.is_file():
                copy_owned(resources,run / 'mods' / resources.name,run)
                selected[resources.name]=hashlib.sha256(resources.read_bytes()).hexdigest()
        # Use the island preset only for the admitted island fixtures.
        preset='skyweave_compat:islands_v1' if args.islands else 'minecraft:flat'
        # The generator must establish its own fresh identity. Distant region replay
        # follows startup and refuses any region the new world already created.
        report['replayInputs']=stage_replay(None,args.replay_dh,run,args.seed)
        if args.backpack_cold:
            cold_cohort = {'runtimeSha256': report['sha256'], 'dependencies': dict(selected),
                           'resourceSha256': hashlib.sha256(args.resource_patches.read_bytes()).hexdigest(),
                           'authoredConfig': report.get('fixtureConfig', {}), 'enabledFeatures': sorted(set(args.enable))}
            report['backpackColdCohort'] = cold_cohort
            if backpack_cold_input:
                stage_backpack_cold_snapshot(*backpack_cold_input, run, cold_cohort)
                report['backpackColdInput'] = backpack_cold_input[1]
        if args.catwalk_bridge:
            catwalk_cohort = {'runtime': report['sha256'], 'dependencies': dict(selected)}
            if catwalk_input:
                catwalk_world_fixture.stage(*catwalk_input, run, catwalk_cohort, refusal=args.catwalk_bridge.startswith('refuse-'))
                report['catwalkWorldInput'] = catwalk_input[1]
        report['worldPreset']=preset
        if args.cookery in {'steamer-world-write', 'steamer-world-read'}:
            steamer_cohort = {'runtimeSha256': report['sha256'], 'dependencies': dict(selected), 'fixtureConfig': report.get('fixtureConfig', {})}
            if steamer_input:
                stage_steamer_world(*steamer_input, run, steamer_cohort)
                report['steamerWorldInput'] = steamer_input[1]
        port = args.fixture_port
        (run / 'server.properties').write_text(
            f'server-ip=127.0.0.1\nserver-port={port}\nonline-mode=false\nlevel-name=probe-world\n'
            f'level-type={preset}\ngenerate-structures={str(bool(args.adq_search or args.adq_cargo)).lower()}\nview-distance=2\nsimulation-distance=2\nmax-tick-time=0\n'
            + (f'level-seed={args.seed}\n' if args.islands or args.prison_spatial else '')
            # Native canopy descent otherwise trips vanilla's sustained-flight kick.
            # This is explicit fixture policy, not a production anti-flight adapter.
            + ('allow-flight=true\n' if args.wingsuit_session_root and marker.get('canopySession', False) else '')
            + ('difficulty=peaceful\ngamemode=creative\n' if args.serve else ''))
        command = [args.java, '-Xmx'+args.heap, '-XX:+ExitOnOutOfMemoryError', '-Dmixin.debug.export=true', '-Dmixin.debug.verbose=true',
                   '@' + str(launch[0]), 'nogui']
        if args.grave_session_root:
            command.insert(1, '-Dneighbors.probe.graveRoot=' + str(grave_root))
        if args.cookery_bag_session_root:
            command[1:1] = ['-Dneighbors.probe.cookeryBagRoot=' + str(args.cookery_bag_session_root.resolve(strict=True))]
        if args.wingsuit_session_root:
            equipment = marker.get('equipment', False)
            canopy = marker.get('owner') == 'skyweave-canopy-session' and marker.get('canopySession', False)
            command[1:1] = ['-Dneighbors.probe.canopySession=' + str(canopy).lower(),
                            '-Dneighbors.probe.wingsuitEquipmentMenu=' + str(marker.get('equipmentMenu', False)).lower(),
                            '-Dneighbors.probe.ropeSession=' + str(marker.get('ropeWing', False)).lower(),
                            '-Dneighbors.probe.ropeRestart=' + str(marker.get('ropeRestart', False)).lower(),
                            '-Dneighbors.probe.ropeLanding=' + str(bool(marker.get('ropeLanding', ''))).lower(),
                            '-Dneighbors.probe.grappleWing=' + str(marker.get('grappleWing', False)).lower(),
                            '-Dneighbors.probe.canopyMovementTrace=' + str(marker.get('canopyMovementTrace', False)).lower(),
                            '-Dneighbors.probe.instruments=' + str(marker.get('instruments', False)).lower(),
                            '-Dneighbors.probe.wingsuitSession=' + str(not (canopy or equipment or marker.get('instruments', False) or marker.get('ropeWing', False))).lower(),
                            '-Dneighbors.probe.wingsuitEquipment=' + str(equipment).lower(),
                            '-Dowo.handshake.enabled=true',
                            '-Dneighbors.probe.wingsuitRoot=' + str(args.wingsuit_session_root.resolve(strict=True))]
        if args.dh_data:
            command[1:1] = ['-Dneighbors.probe.dhData=true', '-Dneighbors.probe.output=' + str(run / 'dh-data-proof.json')]
            if args.dh_workers: command.insert(1, '-Dneighbors.probe.dhWorkers=true')
            if args.dh_data_store: command.insert(1, '-Dneighbors.probe.dhDataStore=' + str(run / 'dh-readback'))
        if args.adq_cargo:
            command[1:1] = ['-Dneighbors.probe.adqCargo=true', '-Dneighbors.probe.cargoOutput=' + str(run / 'adq-cargo-proof.json')]
        if args.adq_search:
            command[1:1] = ['-Dneighbors.probe.adqSearch=true', '-Dneighbors.probe.output=' + str(run / 'adq-search-proof.json')]
            command.insert(1,'-Dneighbors.probe.adqRequestTrace='+str(args.adq_trace=='full').lower())
            if args.adq_admission:command.insert(1,'-Dneighbors.probe.adqAdmission=true')
            command.insert(1,'-Dneighbors.probe.adqMaxTicks='+str(args.adq_max_ticks))
            if args.adq_rng is not None:command.insert(1,'-Dneighbors.probe.adqRng='+str(args.adq_rng))
            if args.adq_lifetime:command.insert(1,'-Dneighbors.probe.adqLifetime=true')
            if args.adq_expiry:command.insert(1,'-Dneighbors.probe.adqExpiry=true')
            if args.adq_logout:command.insert(1,'-Dneighbors.probe.adqLogout=true')
            if args.adq_stop:command.insert(1,'-Dneighbors.probe.adqStop=true')
            if args.adq_owned_observer or 'delivery.structure_search' in args.enable:
                command.insert(1, '-Dneighbors.probe.adqBridge=true')
            if args.adq_search == 'first-read':
                command.insert(1, '-Dneighbors.probe.adqFirstRead=true')
            else:
                command.insert(1, '-Dneighbors.probe.adqRoute=true')
            if args.adq_fault:
                command.insert(1, '-Dneighbors.probe.adqFault='+args.adq_fault)
        if args.placement_context:
            command.insert(1, '-Dneighbors.probe.placementContext=' + args.placement_context)
        if args.catwalk_bridge:
            command.insert(1, '-Dneighbors.probe.catwalkBridge=' + args.catwalk_bridge)
            command.insert(1, '-Xlog:class+load=info:file=catwalk-class-loading.log')
        if args.common_animation:
            command.insert(1, "-Dneighbors.probe.commonAnimation=" + args.common_animation)
        if args.carryon_stack:
            command.insert(1, '-Dneighbors.probe.carryonStack=' + args.carryon_stack)
        if args.parachutist_content:
            command.insert(1, '-Dneighbors.probe.parachutistContent=' + args.parachutist_content)
        if args.canopy_create_automation:
            command.insert(1, '-Dneighbors.probe.canopyCreateAutomation=' + args.canopy_create_automation)
        if args.canopy_create_remainder:
            command.insert(1, '-Dneighbors.probe.canopyCreateRemainder=' + args.canopy_create_remainder)
        if args.connected_inventory:
            (run / '.connected-inventory-fixture').write_text('Owned disposable Connected inventory fixture\n')
            command.insert(1, '-Dneighbors.probe.connectedInventory=true')
        if args.canopy_powered:
            (run / '.canopy-powered-fixture').write_text('Owned disposable powered canopy fixture\n')
            command.insert(1, '-Dneighbors.probe.canopyPowered=true')
        if args.parachutist_data:
            command.insert(1, '-Dneighbors.probe.parachutistData=' + args.parachutist_data)
        if args.parachutist_progression:
            command.insert(1, '-Dneighbors.probe.parachutistProgression=true')
        if args.parachutist_canopy_progression:
            command.insert(1, '-Dneighbors.probe.parachutistCanopyProgression=true')
        if args.parachutist_wingsuit:
            command.insert(1, '-Dneighbors.probe.parachutistWingsuit=' + args.parachutist_wingsuit)
        if args.parachutist_backpack_placement:
            command.insert(1, '-Dneighbors.probe.backpackPlacement=true')
        if args.parachutist_flight:
            command.insert(1, '-Dneighbors.probe.parachutistFlight=true')
        if args.parachutist_body_flight:
            command.insert(1, '-Dneighbors.probe.parachutistBodyFlight=true')
        if args.parachutist_climbing:
            command.insert(1, '-Dneighbors.probe.parachutistClimbing=' + args.parachutist_climbing)
        if args.parachutist_equipment:
            command.insert(1, '-Dneighbors.probe.parachutistEquipment=true')
        if args.parachutist_equipment_use:
            command.insert(1, '-Dneighbors.probe.parachutistEquipmentUse=' + args.parachutist_equipment_use)
        if args.parachutist_curio_context:
            command.insert(1, '-Dneighbors.probe.parachutistCurioContext=' + args.parachutist_curio_context)
        if args.parachutist_equipment_disk:
            command.insert(1, '-Dneighbors.probe.parachutistEquipmentDisk=' + args.parachutist_equipment_disk)
        if canopy_input:
            command.insert(1, '-Dneighbors.probe.canopyCustodyRead=true')
            if args.canopy_custody_inactive:command.insert(1, '-Dneighbors.probe.canopyCustodyInactive=true')
        if args.parachutist_equipment_filled:
            command.insert(1, '-Dneighbors.probe.parachutistEquipmentFilled=true')
        if args.questlog_claims:
            command.insert(1, '-Dneighbors.probe.questlogClaims=' + args.questlog_claims)
        if args.deployment:
            command.insert(1, '-Dneighbors.probe.deployment=' + args.deployment)
        if args.rch:
            command.insert(1, '-Dneighbors.probe.rch=' + args.rch)
        if args.free_anvil:
            command.insert(1, '-Dneighbors.probe.freeAnvil=' + args.free_anvil)
        if args.cookery:
            command[1:1] = ['-Dneighbors.probe.cookery=' + args.cookery]
            (run / 'cookery-fixture.json').write_text('{}\n')
        if args.pack_recipe_graph:
            command.insert(1, '-Dneighbors.probe.packRecipes=' + args.pack_recipe_graph)
        if args.propulsion_drops:
            command.insert(1, '-Dneighbors.probe.propulsionDrops=true')
        if args.cookery_furniture_tags:
            command.insert(1, '-Dneighbors.probe.cookeryFurnitureTags=' + args.cookery_furniture_tags)
        if args.cookery_stations:
            command.insert(1, '-Dneighbors.probe.cookeryStations=true')
        if args.backpack_workstations:
            command.insert(1, '-Dneighbors.probe.backpackWorkstations=true')
        if args.backpack_cold:
            command.insert(1, '-Dneighbors.probe.backpackCold=' + args.backpack_cold)
        if args.wingsuit_session_root and marker.get('equipmentBreak') in {'original', 'repaired'}:
            command.insert(1, '-Dneighbors.probe.curiosBreak=true')
        if args.cookery_flex:
            command.insert(1, '-Dneighbors.probe.cookeryFlex=' + args.cookery_flex)
        if args.connector:
            command[1:1] = ['-Dneighbors.probe.connector=' + args.connector]
            (run / 'connector-fixture.json').write_text(json.dumps({'ceiling': args.connector_ceiling}) + '\n')
        if args.prison_spatial:
            expected_compat, expected_prison = prison_spatial_fixture.versions(mod)
            command[1:1] = ['-Dneighbors.probe.prisonSpatial=' + str(output),
                           '-Dneighbors.probe.prisonSpatial.skyweave_compat=' + expected_compat,
                           '-Dneighbors.probe.prisonSpatial.skyweave_prison=' + expected_prison,
                           '-Dneighbors.probe.prisonSpatial.seed=' + str(args.seed)]
            spatial_cohort = {'runtime': report['sha256'], 'dependencies': dict(selected)}
            if courts:
                command.insert(1, f'-Dneighbors.probe.prisonSpatial.constructionVersion={args.court_version}')
                spatial_cohort['courts'] = prison_courts.staged_inputs(
                    run, mod.name, spatial_cohort, report.get('fixtureConfig', {}), args.seed)
                if args.court_version >= 5:
                    spatial_cohort['courts']['constructionVersion'] = args.court_version
                if args.prison_spatial_doors:
                    command.insert(1, '-Dneighbors.probe.prisonSpatial.doors=true')
                    spatial_cohort['courts']['doors'] = True
                if args.prison_spatial_costs:
                    command.insert(1, '-Dneighbors.probe.prisonSpatial.costs=true')
                    spatial_cohort['courts']['costs'] = True
                report['prisonCourtInputs'] = spatial_cohort['courts']
            if spatial_input:
                prison_spatial_fixture.stage(*spatial_input, run, spatial_cohort)
                if args.prison_spatial_refuse_profile_change:
                    spatial_protected = prison_fixture.protected_files(run)
                    spatial_change = prison_spatial_fixture.change_saved_offset(run)
                    resource_change = prison_spatial_fixture.change_resource_offset(run, spatial_change['old'], spatial_change['new'])
                    spatial_change['resource'] = resource_change
                    selected[resource_change['name']] = resource_change['afterSha256']
                    report['prisonSpatialProfileChange'] = spatial_change
                command.insert(1, '-Dneighbors.probe.prisonSpatialReopen=true')
        report['command'] = command
        startup_marker = {'owner':'startup_probe.py','scenario':args.scenario,'output':str(output),'artifactSha256':report['sha256']}
        if args.pack_recipe_graph and args.resource_patches:
            startup_marker['resourceSha256'] = hashlib.sha256(args.resource_patches.read_bytes()).hexdigest()
        (run / 'owned-startup-fixture.json').write_text(json.dumps(startup_marker) + '\n')
        log_path = output / f'startup-{args.scenario}.log'
        started = time.monotonic()
        done = False
        if admission is not None:
            free = min(shutil.disk_usage(run).free, shutil.disk_usage(output).free)
            admission['beforeLaunchFreeBytes'] = free
            admission['lowestObservedFreeBytes'] = min(admission['lowestObservedFreeBytes'], free)
            if free < args.minimum_free_bytes:
                admission['stoppedForCapacity'] = True
                (output / 'resource-admission.json').write_text(json.dumps(admission, indent=2) + '\n')
                raise SystemExit('Fixture free-space reserve crossed during staging; native process not launched')
        with log_path.open('w') as log:
            process = subprocess.Popen(command, cwd=run, stdin=subprocess.PIPE, stdout=log, stderr=subprocess.STDOUT, text=True)
            (output / 'native-process.json').write_text(json.dumps({'pid':process.pid,'runtime':str(run),
                'scope':'Owned disposable native fixture; wrapper exit alone does not prove JVM termination'},indent=2)+'\n')
            try:
                deadline = time.monotonic() + (max(240,args.adq_max_ticks/20+120) if args.adq_search else 240)
                while process.poll() is None and time.monotonic() < deadline:
                    if admission is not None:
                        free = min(shutil.disk_usage(run).free, shutil.disk_usage(output).free)
                        admission['lowestObservedFreeBytes'] = min(admission['lowestObservedFreeBytes'], free)
                        if free < args.minimum_free_bytes:
                            admission['stoppedForCapacity'] = True
                            try:
                                process.communicate('stop\n', timeout=15)
                            except subprocess.TimeoutExpired:
                                pass  # The existing owned-process finally block retires an unresponsive JVM.
                            break
                    if ('Done (' in log_path.read_text(errors='replace')
                            and (not args.prison_spatial or (output / 'prison-spatial-proof.json').is_file())
                            and (not args.canopy_powered or (run / 'canopy-powered-proof.json').is_file())
                            and (not args.connected_inventory or (run / 'connected-inventory-proof.json').is_file())
                            and (not args.cookery or (run / 'cookery-proof.json').is_file())
                            and (not args.rch or (run / 'rch-proof.json').is_file())
                            and (not args.free_anvil or (run / 'free-anvil-proof.json').is_file())
                            and (not args.carryon_stack or (run / 'carryon-stack-proof.json').is_file())
                            and (not args.common_animation or (run / 'common-animation-proof.json').is_file())
                            and (not args.placement_context or (run / 'placement-context-proof.json').is_file())
                            and (not args.catwalk_bridge or (run / 'catwalk-bridge-proof.json').is_file())
                            and (not args.deployment or (run / 'deployment-proof.json').is_file())
                            and (not args.pack_recipe_graph or (run / 'pack-recipes-proof.json').is_file())
                            and (not args.cookery_stations or (run / 'cookery-stations-proof.json').is_file())
                            and (not args.questlog_claims or (run / 'questlog-claims-proof.json').is_file())
                            and (not args.parachutist_content or (run / 'parachutist-content-proof.json').is_file())
                            and (not args.parachutist_data or (run / 'parachutist-data-proof.json').is_file())
                            and (not args.connector or (run / 'connector-proof.json').is_file())
                            and (not args.dh_data or (run / 'dh-data-proof.json').is_file())
                            and (not args.adq_cargo or (run / 'adq-cargo-proof.json').is_file())
                            and (not args.adq_search or adq_ready(run))):
                        done = True
                        if args.serve:
                            report['replayInputs'].update(stage_replay(args.replay_regions,None,run,args.seed))
                            print(json.dumps({'ready': True, 'pid': process.pid, 'run': str(run), 'log': str(log_path), 'port': port}), flush=True)
                            while process.poll() is None:
                                if select.select([sys.stdin], [], [], 0.5)[0]:
                                    line = sys.stdin.readline()
                                    if not line:
                                        process.communicate('stop\n', timeout=90)
                                        break
                                    process.stdin.write(line)
                                    process.stdin.flush()
                        elif process.poll() is None:
                            process.communicate('stop\n', timeout=90)
                        break
                    time.sleep(0.5)
            finally:
                if process.poll() is None:
                    process.terminate()
                    try:
                        process.wait(timeout=15)
                    except subprocess.TimeoutExpired:
                        process.kill()
                        process.wait()
        text = log_path.read_text(errors='replace')
        if admission is not None:
            admission['afterNativeFreeBytes'] = min(shutil.disk_usage(run).free, shutil.disk_usage(output).free)
            admission['lowestObservedFreeBytes'] = min(admission['lowestObservedFreeBytes'], admission['afterNativeFreeBytes'])
            if admission['stoppedForCapacity']:
                proof = run / 'pack-recipes-proof.json'
                if proof.is_file():
                    copy_owned(proof, output / proof.name, output)
                report.update(startup='Done (' in text, exit_code=process.returncode,
                              seconds=round(time.monotonic() - started, 2), passed=False)
                (output / f'startup-{args.scenario}.json').write_text(json.dumps(report, indent=2) + '\n')
                raise SystemExit('Owned fixture stopped for capacity; partial report retained, no native acceptance')
        if courts or args.adq_search or args.adq_cargo or args.dh_data:
            (output/'process-retirement.json').write_text(json.dumps({'pid':process.pid,'exitCode':process.returncode,'pollTerminal':process.poll() is not None},indent=2))
        if args.adq_search or args.adq_cargo or args.dh_data:
            quest=run/'probe-world/adq_quests.json'
            if quest.is_file():shutil.copy2(quest,output/'adq_quests.json')
            if args.adq_capture_world and process.returncode==0 and adq_ready(run):
                world=output/'adq-world';shutil.copytree(run/'probe-world',world)
                (world/'skyweave-adq-fixture.json').write_text(json.dumps({'scope':'Disposable ADQ native qualification world; no personal source','seed':args.seed,'artifactSha256':report['sha256']}))
        if not args.serve and process.returncode == 0 and 'Done (' in text:
            done = done or ((not args.canopy_powered or (run / 'canopy-powered-proof.json').is_file())
                            and (not args.connected_inventory or (run / 'connected-inventory-proof.json').is_file())
                            and (not args.cookery or (run / 'cookery-proof.json').is_file())
                            and (not args.rch or (run / 'rch-proof.json').is_file())
                            and (not args.free_anvil or (run / 'free-anvil-proof.json').is_file())
                            and (not args.carryon_stack or (run / 'carryon-stack-proof.json').is_file())
                            and (not args.common_animation or (run / 'common-animation-proof.json').is_file())
                            and (not args.placement_context or (run / 'placement-context-proof.json').is_file())
                            and (not args.catwalk_bridge or (run / 'catwalk-bridge-proof.json').is_file())
                            and (not args.deployment or (run / 'deployment-proof.json').is_file())
                            and (not args.pack_recipe_graph or (run / 'pack-recipes-proof.json').is_file())
                            and (not args.cookery_stations or (run / 'cookery-stations-proof.json').is_file())
                            and (not args.questlog_claims or (run / 'questlog-claims-proof.json').is_file())
                            and (not args.parachutist_content or (run / 'parachutist-content-proof.json').is_file())
                            and (not args.parachutist_data or (run / 'parachutist-data-proof.json').is_file())
                            and (not args.connector or (run / 'connector-proof.json').is_file())
                            and (not args.dh_data or (run / 'dh-data-proof.json').is_file())
                            and (not args.adq_cargo or (run / 'adq-cargo-proof.json').is_file())
                            and (not args.adq_search or adq_ready(run)))

        # Exported transformed targets must not reference Compat when no adapter was selected.
        references = []
        for target in (run / '.mixin.out').rglob('*.class'):
            if b'design/inherent/skyweavecompat/' in target.read_bytes():
                references.append(str(target.relative_to(run / '.mixin.out')))
        if bag_player_input and cookery_bag_player_snapshot(bag_player_input[0])[1] != bag_player_input[1]:
            raise ValueError('Original bag player store changed during native read')
        report.update(dependencies=selected, startup=done, exit_code=process.returncode,
                      seconds=round(time.monotonic() - started, 2), transformed_targets=references,
                      active_lines=[line for line in text.splitlines() if 'Skyweave: Compatibility Patches active adaptations:' in line],
                      generated_config=sorted(p.name for p in (run / 'config').iterdir()))
        if args.dh_data:
            report['dhData'] = json.loads((run / 'dh-data-proof.json').read_text()) if (run / 'dh-data-proof.json').is_file() else {'complete':False}
            if args.dh_data_capture and process.returncode == 0 and report['dhData'].get('complete') and report['dhData'].get('actualServerStopped'):
                source = run / 'probe-world/data/DistantHorizons.sqlite'
                if (source.with_name(source.name + '-wal')).exists() and source.with_name(source.name + '-wal').stat().st_size:
                    raise ValueError('Closed native DH store retains a nonempty WAL; no incomplete snapshot admitted')
                store = output / 'dh-data-store'; store.mkdir()
                copy_owned(source, store / source.name, output)
                (store / 'dh-saved-data.json').write_text(json.dumps({'owner':'skyweave-dh-native-data', 'closed':True,
                    'sha256':hashlib.sha256(source.read_bytes()).hexdigest(), 'product':report['sha256'],
                    'nativeSection':report['dhData']['nativeSection'], 'decodedColumn':report['dhData']['decodedColumn'],
                    'sourceWorldSeed':report['dhData']['comparisonWorldSeed']}, indent=2) + '\n')

            if (run / 'dh-data-proof.json').is_file(): copy_owned(run / 'dh-data-proof.json', output / 'dh-data-proof.json', output)
        if args.adq_cargo:
            proof = run / 'adq-cargo-proof.json'
            report['adqCargo'] = json.loads(proof.read_text()) if proof.is_file() else {'complete':False,'error':'Missing native cargo proof'}
            if proof.is_file():shutil.copy2(proof,output/'adq-cargo-proof.json')
        if args.adq_search:
            proof = run / 'adq-search-proof.json'
            report['adqSearch'] = json.loads(proof.read_text()) if proof.is_file() else {'observed':False,'error':'Missing actual ADQ observation'}
            if proof.is_file():
                shutil.copy2(proof, output / 'adq-search-proof.json')
            fault=run/'adq-search-proof.json.fault.json'
            if fault.is_file():
                shutil.copy2(fault,output/'adq-ticket-fault.json')
            shutdown=run/'adq-search-proof.json.shutdown.json'
            if shutdown.is_file():shutil.copy2(shutdown,output/'adq-shutdown.json')
        if args.parachutist_content:
            proof = run / 'parachutist-content-proof.json'
            report['parachutistContent'] = json.loads(proof.read_text()) if proof.is_file() else {'passed': False, 'error': 'No native proof'}
            if proof.is_file(): copy_owned(proof, output / proof.name, output)
            custody = run / 'canopy-custody-player.dat'
            if custody.is_file(): copy_owned(custody, output / custody.name, output)
            for name in ['canopy-custody-expected.nbt', 'canopy-custody-observed.nbt', 'canopy-custody-resaved.dat']:
                path = run / name
                if path.is_file(): copy_owned(path, output / name, output)
            expected = run / 'canopy-custody-expected.nbt'
            if expected.is_file():
                disk = report['parachutistContent'].get('canopyAssembly', {}).get('backpack', {}).get('nativePlayerData', {})
                if process.returncode != 0 or not report['parachutistContent'].get('passed') or not disk.get('passed'):
                    raise ValueError('Canopy player-data control did not complete; no snapshot admitted')
                files = {'canopy-custody-player.dat': disk['playerFileSha256'], 'canopy-custody-expected.nbt': disk['expectedSha256']}
                for name, digest in files.items():
                    if hashlib.sha256((run / name).read_bytes()).hexdigest() != digest:
                        raise ValueError('Canopy snapshot changed during shutdown')
                if canopy_input:
                    if (disk.get('mode') != 'fresh-JVM-read' or disk.get('pid') == canopy_input[1]['writerPid'] or files != canopy_input[1]['files']
                            or disk.get('backpackAdapterActive') is not (not args.canopy_custody_inactive)
                            or disk.get('upgradeSlotActive') is not (not args.canopy_custody_inactive)):
                        raise ValueError('Separate canopy reader identity or source files differ')
                    report['canopyCustodyRestart'] = disk
                    if args.canopy_custody_inactive and disk.get('disabledNativeSave'):
                        saved = run / 'canopy-custody-resaved.dat'
                        if hashlib.sha256(saved.read_bytes()).hexdigest() != disk['resavedSha256']:
                            raise ValueError('Disabled native saved output changed')
                        snapshot = output / 'canopy-resave-snapshot'; snapshot.mkdir()
                        shutil.copy2(saved, snapshot / 'canopy-custody-player.dat')
                        shutil.copy2(expected, snapshot / 'canopy-custody-expected.nbt')
                        metadata = {'owner':'skyweave-canopy-custody', 'nativeClosed':True, 'nativePassed':True,
                                    'providerSha256':'3b47787eb97cff3b5f3ef92592ff55c19c8fea4af893091a110c5234f4c01cdb',
                                    'sourceRuntimeSha256':report['sha256'], 'playerUuid':disk['playerUuid'], 'writerPid':disk['pid'],
                                    'files':{'canopy-custody-player.dat':disk['resavedSha256'], 'canopy-custody-expected.nbt':disk['expectedSha256']},
                                    'scope':'Native disabled-adapter save of copied constructed-player data; no connected login or whole-save migration'}
                        (snapshot / 'canopy-custody-snapshot.json').write_text(json.dumps(metadata,indent=2)+'\n')
                        canopy_snapshot(snapshot)
                        report['canopyDisabledResaveSnapshot'] = metadata
                else:
                    snapshot = output / 'canopy-custody-snapshot'; snapshot.mkdir()
                    for name in files: shutil.copy2(run / name, snapshot / name)
                    metadata = {'owner':'skyweave-canopy-custody', 'nativeClosed':True, 'nativePassed':True,
                                'providerSha256':'3b47787eb97cff3b5f3ef92592ff55c19c8fea4af893091a110c5234f4c01cdb',
                                'sourceRuntimeSha256':report['sha256'], 'playerUuid':disk['playerUuid'], 'writerPid':disk['pid'], 'files':files,
                                'scope':'One native constructed-player file and exact gear expectation only; no online login, chunks or whole-save migration'}
                    (snapshot / 'canopy-custody-snapshot.json').write_text(json.dumps(metadata,indent=2)+'\n')
                    canopy_snapshot(snapshot)
                    report['canopyCustodySnapshot'] = metadata
            elif canopy_input:
                raise ValueError('Fresh-JVM canopy reader omitted native custody proof')
            for name in ['parachutist-flight-progress.json', 'parachutist-wall-proof.json']:
                partial = run / name
                if partial.is_file(): copy_owned(partial, output / name, output)
            if args.parachutist_equipment_disk:
                disk = report['parachutistContent'].get('nativeEquipmentDisk', {})
                for name in ['body', 'legacy-chest', 'legacy-back']:
                    observed = run / ('parachutist-equipment-observed-' + name + '.nbt')
                    if observed.is_file():
                        copy_owned(observed, output / observed.name, output)
                if process.returncode != 0 or not report['parachutistContent'].get('passed') or not disk.get('passed'):
                    raise ValueError('Native equipment disk control did not complete; no snapshot admitted')
                report['parachutistEquipmentDisk'] = disk
                if args.parachutist_equipment_disk == 'write':
                    snapshot = output / 'equipment-snapshot'; snapshot.mkdir()
                    files = dict(disk['playerFiles'])
                    files['parachutist-equipment-expected.nbt'] = disk['expectedSha256']
                    if len(files) != 4 or len(disk['cases']) != 3:
                        raise ValueError('Native equipment snapshot member count differs')
                    for name, digest in files.items():
                        path = run / name if name.endswith('.nbt') else run / 'probe-world/playerdata' / name
                        if hashlib.sha256(path.read_bytes()).hexdigest() != digest:
                            raise ValueError('Native equipment file changed during shutdown')
                        shutil.copy2(path, snapshot / name)
                    metadata = {'owner':'skyweave-parachutist-equipment-disk','nativeClosed':True,'nativePassed':True,
                                'playerCount':3,'providerSha256':'3b47787eb97cff3b5f3ef92592ff55c19c8fea4af893091a110c5234f4c01cdb',
                                'filledBackpack':args.parachutist_equipment_filled,
                                'sourceRuntimeSha256':report['sha256'],'files':files,
                                'scope':'Three native constructed-player files only; no chunks, whole save, connected login or Reliable Gliders conversion'}
                    (snapshot / 'equipment-snapshot.json').write_text(json.dumps(metadata,indent=2)+'\n')
                    equipment_snapshot(snapshot)
                    report['parachutistCapturedEquipment'] = metadata
        if args.parachutist_data:
            proof = run / 'parachutist-data-proof.json'
            report['parachutistData'] = json.loads(proof.read_text()) if proof.is_file() else {'passed': False, 'error': 'No native data proof'}
            if proof.is_file(): copy_owned(proof, output / proof.name, output)
            if args.parachutist_capture_metadata:
                data = report['parachutistData']
                if process.returncode != 0 or not data.get('passed') or data.get('worldGenerator') != 'net.minecraft.world.level.levelgen.FlatLevelSource':
                    raise ValueError('Only successful closed native flat-world data controls may produce metadata snapshots')
                snapshot = output / 'world-metadata'; snapshot.mkdir()
                shutil.copy2(run / 'probe-world/level.dat', snapshot / 'level.dat')
                metadata = {'owner':'skyweave-parachutist-data-metadata','nativeClosed':True,
                            'worldGenerator':data['worldGenerator'],'sourceRuntimeSha256':report['sha256'],
                            'levelDatSha256':hashlib.sha256((snapshot / 'level.dat').read_bytes()).hexdigest(),
                            'sourceSelectedPacks':data['selectedPacks'],
                            'scope':'Native saved data-pack selection metadata only; no chunks, players, inventory, or full-world restart claim'}
                (snapshot / 'metadata-snapshot.json').write_text(json.dumps(metadata,indent=2)+'\n')
                report['parachutistCapturedMetadata'] = metadata
        if args.deployment:
            proof = run / 'deployment-proof.json'
            report['deployment'] = json.loads(proof.read_text()) if proof.is_file() else {'passed': False, 'error': 'No native deployment report'}
        if args.rch:
            proof = run / 'rch-proof.json'
            report['rch'] = json.loads(proof.read_text()) if proof.is_file() else {'passed': False, 'error': 'No native RCH report'}
            if not report['rch'].get('passed'): report['rch_failure'] = True
        if args.cookery:
            proof = run / 'cookery-proof.json'
            report['cookery'] = json.loads(proof.read_text()) if proof.is_file() else {'passed': False, 'error': 'Native fixture produced no report'}
            if args.cookery == 'content' and process.returncode == 0 and report['cookery'].get('passed'):
                snapshot = output / 'shelf-snapshot'; snapshot.mkdir()
                files = {}
                for name in ['level.dat', 'region/r.0.0.mca']:
                    source = run / 'probe-world' / name
                    destination = snapshot / name; destination.parent.mkdir(parents=True, exist_ok=True)
                    copy_owned(source, destination, output)
                    files[name] = hashlib.sha256(destination.read_bytes()).hexdigest()
                metadata = {'owner': 'skyweave-cookery-shelf', 'nativeClosed': True, 'nativePassed': True,
                            'worldGenerator': report['cookery'].get('worldGenerator'),
                            'runtimeSha256': report['sha256'], 'dependencies': selected, 'files': files}
                (snapshot / 'shelf-snapshot.json').write_text(json.dumps(metadata, indent=2) + '\n')
                cookery_shelf_snapshot(snapshot)
        if args.questlog_claims:
            proof = run / 'questlog-claims-proof.json'
            report['questlogClaims'] = json.loads(proof.read_text()) if proof.is_file() else {'passed': False, 'error': 'Native fixture produced no report'}
            if proof.is_file(): copy_owned(proof, output / proof.name, output)
            saved = run / 'questlog-claims-player.dat'
            if saved.is_file(): copy_owned(saved, output / saved.name, output)
        if args.connector:
            proof = run / 'connector-proof.json'
            report['connector'] = json.loads(proof.read_text()) if proof.is_file() else {'passed': False, 'error': 'Native fixture produced no report'}
        if args.pack_recipe_graph:
            (output / 'process-retirement.json').write_text(json.dumps({'pid':process.pid,'exitCode':process.returncode,'pollTerminal':process.poll() is not None}, indent=2) + '\n')
            proof = run / 'pack-recipes-proof.json'
            report['packRecipeGraph'] = json.loads(proof.read_text()) if proof.is_file() else {'passed': False, 'error': 'Native graph fixture produced no report'}
            if proof.is_file(): copy_owned(proof, output / proof.name, output)
        if args.cookery_stations:
            proof = run / 'cookery-stations-proof.json'
            report['cookeryStations'] = json.loads(proof.read_text()) if proof.is_file() else {'passed': False, 'error': 'Native station fixture produced no report'}
            if proof.is_file(): copy_owned(proof, output / proof.name, output)
        if args.connected_inventory:
            proof = run / 'connected-inventory-proof.json'
            report['connectedInventory'] = json.loads(proof.read_text()) if proof.is_file() else {'passed': False, 'error': 'Native Connected inventory produced no report'}
            if proof.is_file():
                shutil.copy2(proof, output / proof.name)
        if args.canopy_powered:
            proof = run / 'canopy-powered-proof.json'
            report['canopyPowered'] = json.loads(proof.read_text()) if proof.is_file() else {'passed': False, 'error': 'Native powered mixer produced no report'}
            if proof.is_file(): copy_owned(proof, output / proof.name, output)
        report['nativeCrashReports'] = preserve_crash_reports(run, output)
        report['generated_config_files'] = sorted(str(path.relative_to(run / 'config'))
                                                for path in (run / 'config').rglob('*') if path.is_file())
        inactive = args.scenario in {'all-disabled', 'terrain-disabled', 'unsupported-disabled', 'questlog-disabled', 'macaw-disabled'}
        report['passed'] = (done and process.returncode == 0 and bool(report['active_lines'])
                            and (not inactive or (not references and any('adaptations: []' in line for line in report['active_lines']))))
        if args.scenario == 'unsupported-enabled':
            refusal = 'cannot enable ' + (args.enable[0] if args.enable else 'navigation.wayfinder') + '.'
            report['passed'] = (not done and refusal in text and 'installed 999.0.0' in text
                                and 'developed against ' in text and not report['active_lines'])
        if args.scenario in {'library-missing', 'library-unsupported'}:
            report['libraryDiagnostics'] = [line for line in text.splitlines() if 'reform' in line.lower() or 'mandatory dependencies' in line.lower()][:24]
            expected = '[MISSING]' if args.scenario == 'library-missing' else '0.0.0'
            report['passed'] = (not done and process.returncode in (0, 1) and not report['active_lines']
                                and 'Missing or unsupported mandatory dependencies' in text
                                and "Mod ID: 'reform', Requested by: 'skyweave_compat'" in text
                                and 'Error during pre-loading phase: Mod skyweave_compat requires reform ' in text
                                and expected in '\n'.join(report['libraryDiagnostics']))
        if args.scenario == 'standalone':
            expected = ['class/design/inherent/skyweavecompat/mixin/StructureSearchCacheAccess.class',
                        'class/net/minecraft/server/level/ServerChunkCache.class',
                        'class/net/minecraft/world/level/levelgen/PatrolSpawner.class']
            if args.carryon_stack or args.common_animation or args.placement_context or args.catwalk_bridge:
                expected += ['class/net/minecraft/world/level/chunk/LevelChunk.class',
                             'class/net/minecraft/world/level/levelgen/structure/PoolElementStructurePiece.class',
                             'class/net/minecraft/server/commands/LocateCommand.class',
                             'class/net/minecraft/world/level/chunk/ProtoChunk.class',
                             'class/net/minecraft/world/level/chunk/ChunkGenerator.class',
                             'class/net/minecraft/world/level/chunk/status/ChunkStatusTasks.class',
                             'class/net/minecraft/world/level/levelgen/feature/OreFeature.class']
            if any('CARRYON_STACK_CUSTODY' in line for line in report['active_lines']):
                expected.append('class/tschipp/carryon/common/carry/PlacementHandler.class')
            if args.placement_context:
                if any('EFFORTLESS_HIDE_WELCOME' in line for line in report['active_lines']):
                    expected.append('class/neoforge/nl/requios/effortlessbuilding/config/WelcomeMessageStorage.class')
                if any('EFFORTLESS_HISTORY_CUSTODY' in line or 'EFFORTLESS_PLACEMENT_CONTEXT' in line for line in report['active_lines']):
                    expected.append('class/neoforge/nl/requios/effortlessbuilding/network/PacketHandler.class')
                if any('EFFORTLESS_HISTORY_CUSTODY' in line for line in report['active_lines']):
                    expected += ['class/neoforge/nl/requios/effortlessbuilding/utilities/UndoManager.class',
                                 'class/neoforge/nl/requios/effortlessbuilding/utilities/UndoManager$UndoEntry.class',
                                 'class/neoforge/nl/requios/effortlessbuilding/utilities/UndoManager$BlockChange.class',
                                 'class/design/inherent/skyweavecompat/mixin/construction/EffortlessHistoryAccess.class',
                                 'class/design/inherent/skyweavecompat/mixin/construction/EffortlessHistoryEntryAccess.class',
                                 'class/design/inherent/skyweavecompat/mixin/construction/EffortlessHistoryChangeAccess.class']
            if any('CARRYON_PLAYER_PASSENGERS' in line for line in report['active_lines']):
                expected.append('class/net/minecraft/server/level/ServerEntity.class')
            if any('AMENDMENTS_DYE_HEAT' in line for line in report['active_lines']):
                expected.append('class/net/mehvahdjukaar/amendments/events/behaviors/CauldronDyeWater.class')
            if args.grave_session_root:
                # This marked kernel explicitly disables terrain, Wayfinder and patrol
                # adaptations; its separate observer still instruments the seven targets below.
                expected = []
            if args.grave_session_root and any('GRAVE_INVENTORY_SYNC' in line for line in report['active_lines']):
                expected += ['class/com/b1n_ry/yigd/components/GraveComponent.class',
                             'class/net/minecraft/server/network/ServerCommonPacketListenerImpl.class']
            if args.grave_session_root and grave_marker.get('construct', False):
                expected += ['class/com/b1n_ry/yigd/components/GraveComponent.class',
                             'class/com/b1n_ry/yigd/block/entity/GraveBlockEntity.class',
                             'class/com/b1n_ry/yigd/util/GraveCompassHelper.class',
                             'class/com/b1n_ry/yigd/events/ServerEventHandler.class',
                             'class/net/minecraft/world/item/CompassItem.class']
            if any('COOKERY_OPTIONAL_FURNITURE_TAGS' in line for line in report['active_lines']):
                expected += ['class/net/minecraft/tags/TagLoader.class']
            if any('COOKERY_LUNCH_BAG_COPIES' in line for line in report['active_lines']):
                expected += ['class/net/minecraft/world/item/ItemStack.class',
                             'class/com/github/ysbbbbbb/kaleidoscopecookery/item/TransmutationLunchBagItem$ItemContainer.class']
            if any('RCH_EXPANDED_CROPS' in line or 'RCH_HOE_FOOTPRINTS' in line for line in report['active_lines']):
                expected += ['class/io/github/jamalam360/rightclickharvest/RightClickHarvest.class',
                             'class/design/inherent/skyweavecompat/mixin/inventory/RchHarvestAccess.class']
            expected += fishing_transformed_targets(mod, report['active_lines'])
            if args.deployment:
                expected += ['class/net/minecraft/world/entity/player/Player.class',
                             'class/net/neoforged/neoforge/common/CommonHooks.class']
                expected += ['class/com/diggydwarff/parachutist/' + name + '.class' for name in
                             ['ParachuteItem', 'ParachuteState', 'WingsuitRig', 'WingsuitState', 'WingsuitItem', 'CuriosCompat$1', 'CuriosCompat$2']]
            if any('EASY_ANVILS_FREE_REPAIRS' in line for line in report['active_lines']):
                expected += ['class/fuzs/easyanvils/world/inventory/ModAnvilMenu.class']
            expected += steamer_transformed_targets(args.mod, report['active_lines'])
            if 'minecraft.chunk_unload_ownership' in args.enable and any('CHUNK_UNLOAD_OWNER' in line for line in report['active_lines']):
                expected += ['class/net/minecraft/server/level/ChunkMap.class']
            if args.dh_queue == 'repaired':
                expected += ['class/com/seibel/distanthorizons/core/api/internal/chunkUpdating/ChunkUpdateQueueManager.class']
            if args.dh_workers:
                expected += ['class/com/seibel/distanthorizons/core/util/threading/PriorityTaskPicker$Executor.class']
            if args.dh_worker_repair:
                expected += ['class/com/seibel/distanthorizons/core/util/threading/PriorityTaskPicker.class']
            if args.prison_spatial or args.pack_recipe_graph or args.cookery or args.rch or args.deployment or args.cookery_bag_session_root or args.connector or args.dh_data or args.parachutist_content or args.parachutist_data or args.wingsuit_session_root or args.grave_session_root or args.questlog_claims or args.canopy_powered or args.connected_inventory:
                # The explicit probe JAR instruments these native classes; ordinary standalone
                # startup retains its stricter three-target boundary.
                fixture_targets = [
                    'net/minecraft/server/commands/LocateCommand', 'net/minecraft/world/level/chunk/ChunkGenerator',
                    'net/minecraft/world/level/chunk/LevelChunk', 'net/minecraft/world/level/chunk/ProtoChunk',
                    'net/minecraft/world/level/levelgen/feature/OreFeature',
                    'net/minecraft/world/level/levelgen/structure/PoolElementStructurePiece',
                    'net/minecraft/world/level/chunk/status/ChunkStatusTasks']
                if args.wingsuit_session_root:
                    # A bootstrap without an admitted client has not loaded the gameplay targets.
                    # A completed native login/platform journey loads both, even in a flat fixture.
                    trace_path = args.wingsuit_session_root / ('rope-server-trace.json' if marker.get('ropeWing', False) else 'instrument-server-trace.json' if marker.get('instruments', False) else 'wingsuit-server-trace.json')
                    trace = json.loads(trace_path.read_text()) if trace_path.is_file() else {}
                    # Canopy's server controller admits its first case only after an actual
                    # named TCP login; its report uses state/cases rather than a root UUID.
                    admitted = ('uuid' in trace or marker.get('canopySession', False)
                                and trace.get('state', {}).get('case', 'none') != 'none')
                    if not admitted:
                        fixture_targets.remove('net/minecraft/world/level/levelgen/feature/OreFeature')
                        fixture_targets.remove('net/minecraft/world/level/levelgen/structure/PoolElementStructurePiece')
                if args.prison_spatial:
                    fixture_targets += ['design/inherent/skyweaveprison/world/SpatialPrisonGenerator']
                expected += ['class/' + name + '.class' for name in fixture_targets]
                if args.wingsuit_session_root and admitted and marker.get('canopySession', False) and marker.get('nativePouchControl', False):
                    # The explicit CanopyToggleWitness still instruments original state when
                    # equipment adapters are false; no shipping equipment targets are selected.
                    expected += ['class/com/diggydwarff/parachutist/ParachuteState.class']
                if any('COOKERY_DISABLE_SICKLE' in line for line in report['active_lines']):
                    expected += ['class/com/github/ysbbbbbb/kaleidoscopecookery/item/SickleItem.class']
                if args.cookery == 'repaired':
                    expected += ['class/com/github/ysbbbbbb/kaleidoscopecookery/inventory/itemhandler/MillstoneInputHandler.class']
                if args.connector == 'repaired':
                    expected += ['class/net/sprocketgames/create_aeronautics_throwable_rope_connector/config/ModCommonConfig.class']
                data_wingsuit = False
                if args.parachutist_data and 'parachutist.equipment' in args.enable:
                    for provider in sorted((run / 'mods').glob('*.jar')):
                        with zipfile.ZipFile(provider) as archive:
                            metadata = (tomllib.loads(archive.read('META-INF/neoforge.mods.toml').decode())
                                        if 'META-INF/neoforge.mods.toml' in archive.namelist() else {})
                        if any(entry['modId'] == 'parachutist' for entry in metadata.get('mods', [])):
                            data_wingsuit = True
                            break
                if args.canopy_powered or args.parachutist_wingsuit in {'repaired', 'assembly', 'crafting', 'environment', 'release', 'recipe-viewer'} or data_wingsuit or ((args.wingsuit_session_root or args.parachutist_equipment_disk) and 'parachutist.equipment' in args.enable):
                    # The menu-only kernel never queries flight/deployment state. Keep its
                    # exact native target inventory separate from the source/flight kernels.
                    canopy_recipe_kernel = args.canopy_powered or args.parachutist_wingsuit in {'crafting', 'recipe-viewer'}
                    state_targets = ['ParachuteItem', 'WingsuitRig'] if canopy_recipe_kernel else ['ParachuteItem', 'ParachuteState', 'WingsuitRig']
                    if (args.canopy_powered or args.canopy_create_automation) and any('PARACHUTIST_CREATE_BASIN' in line for line in report['active_lines']):
                        expected += ['class/com/simibubi/create/content/processing/basin/BasinRecipe.class']
                    expected += ['class/com/diggydwarff/parachutist/' + name + '.class'
                                 for name in state_targets]
                    # Historical content-only artifacts predate UI, climbing, and Body-source hooks.
                    # Require each successor target only when its owning adapter exists in the selected archive.
                    with zipfile.ZipFile(args.mod) as artifact:
                        if 'design/inherent/skyweavecompat/mixin/parachutist/CanopySourceOwnerMixin.class' in artifact.namelist():
                            expected += ['class/net/minecraft/world/entity/player/Player.class']
                        if any('design/inherent/skyweavecompat/mixin/parachutist/' + name + '.class' in artifact.namelist()
                               for name in ['WingsuitItemTooltipMixin', 'WingsuitItemEquipmentMixin']):
                            expected += ['class/com/diggydwarff/parachutist/WingsuitItem.class']
                        if 'design/inherent/skyweavecompat/mixin/parachutist/ParachutistTabIconMixin.class' in artifact.namelist():
                            expected += ['class/com/diggydwarff/parachutist/Parachutist.class']
                        if not canopy_recipe_kernel and 'design/inherent/skyweavecompat/mixin/parachutist/WingsuitClimbingMixin.class' in artifact.namelist():
                            expected += ['class/com/diggydwarff/parachutist/WingsuitState.class']
                        curio_use = 'design/inherent/skyweavecompat/mixin/parachutist/WingsuitCurioUseMixin.class' in artifact.namelist()
                        canopy_curio = 'design/inherent/skyweavecompat/mixin/parachutist/ParachuteCurioMixin.class' in artifact.namelist()
                        if 'design/inherent/skyweavecompat/mixin/parachutist/WingsuitUseResultMixin.class' in artifact.namelist():
                            expected += ['class/net/neoforged/neoforge/common/CommonHooks.class']
                        rope_adapter = 'design/inherent/skyweavecompat/mixin/parachutist/WingsuitRopePacketMixin.class' in artifact.namelist()
                    # The optional rope hooks also apply in the native acquisition kernel,
                    # independently of whether a rope-session observer was requested.
                    if rope_adapter and 'parachutist.equipment' in args.enable:
                        for provider in sorted((run / 'mods').glob('*.jar')):
                            with zipfile.ZipFile(provider) as archive:
                                metadata = (tomllib.loads(archive.read('META-INF/neoforge.mods.toml').decode())
                                            if 'META-INF/neoforge.mods.toml' in archive.namelist() else {})
                            if any(entry['modId'] == 'simulated' for entry in metadata.get('mods', [])):
                                expected += ['class/dev/simulated_team/simulated/network/packets/RopeRidingPacket.class',
                                             'class/net/minecraft/server/level/ServerPlayer.class',
                                             'class/net/minecraft/server/network/ServerGamePacketListenerImpl.class']
                                break
                    if curio_use:
                        for provider in sorted((run / 'mods').glob('*.jar')):
                            with zipfile.ZipFile(provider) as archive:
                                metadata = (tomllib.loads(archive.read('META-INF/neoforge.mods.toml').decode())
                                            if 'META-INF/neoforge.mods.toml' in archive.namelist() else {})
                            if any(entry['modId'] == 'curios' for entry in metadata.get('mods', [])):
                                expected += ['class/com/diggydwarff/parachutist/CuriosCompat$2.class']
                                if canopy_curio:
                                    expected += ['class/com/diggydwarff/parachutist/CuriosCompat$1.class']
                                break
                if (args.parachutist_equipment or args.parachutist_equipment_use or args.parachutist_body_flight or args.wingsuit_session_root or args.parachutist_equipment_disk or args.parachutist_wingsuit in {'assembly', 'environment', 'entity-reload', 'crafting', 'recipe-viewer'}) and 'accessories_compat_layer.curios_bindings' in args.enable:
                    expected += ['class/top/theillusivec4/curios/common/data/CuriosEntityManager.class',
                                 'class/io/wispforest/accessories/data/EntitySlotLoader.class']
                if any('SKYBOUND_CANOPY_HANDOFF' in line for line in report['active_lines']):
                    expected += ['class/com/yyon/grapplinghook/network/serverbound/PlayerMovementC2SPayload.class']
                if args.wingsuit_session_root:
                    marker = json.loads((args.wingsuit_session_root / 'wingsuit-client-fixture.json').read_text())
                    if not (marker.get('canopySession', False) or marker.get('instruments', False) or marker.get('ropeWing', False)):
                        expected += ['class/net/minecraft/server/level/ServerPlayerGameMode.class' if marker.get('equipment', False)
                                     else 'class/net/minecraft/server/network/ServerGamePacketListenerImpl.class']
                    if marker.get('equipmentMenu', False):
                        expected += ['class/net/minecraft/server/network/ServerGamePacketListenerImpl.class']
                    if marker.get('finalFallResultObserver', False):
                        expected += ['class/net/neoforged/neoforge/common/CommonHooks.class']
                    if marker.get('canopyMovementTrace', False):
                        expected += ['class/com/yyon/grapplinghook/network/serverbound/PlayerMovementC2SPayload.class']
                    if marker.get('grappleWing', False):
                        expected += ['class/com/yyon/grapplinghook/content/item/GrapplehookItem.class']
                        if 'grapplemod.shared_use' in args.enable:
                            expected += ['class/net/minecraft/server/level/ServerPlayerGameMode.class',
                                         'class/net/minecraft/server/network/ServerGamePacketListenerImpl.class']
                    if marker.get('ropeWing', False):
                        expected += ['class/dev/simulated_team/simulated/network/packets/RopeRidingPacket.class']
                        if 'parachutist.equipment' in args.enable:
                            expected += ['class/net/minecraft/server/level/ServerPlayer.class',
                                         'class/net/minecraft/server/network/ServerGamePacketListenerImpl.class']
            # Several selected adapters/observers can share one exported target class.
            expected = list(dict.fromkeys(expected))
            if args.questlog_claims == 'repaired':
                expected += ['class/org/infernalstudios/questlog/network/packet/QuestRewardCollectPacket.class']
            report['expected_transformed_targets'] = sorted(expected)
            activation_ok = any('PATROL_CHANCE' in line and 'WAYFINDER' in line for line in report['active_lines'])
            if args.grave_session_root:
                selected_active = (['SABLE_GRAVES'] if grave_marker.get('construct', False) else [])
                if grave_marker['repair']: selected_active.append('GRAVE_INVENTORY_SYNC')
                # FeatureSelection owns an immutable Set; its iteration order is unspecified.
                observed_active = [line.partition('active adaptations: ')[2] for line in report['active_lines']]
                activation_ok = any(re.fullmatch(r'\[(?:[A-Z_]+(?:, [A-Z_]+)*)?\]', value)
                                    and set(value[1:-1].split(', ') if value != '[]' else []) == set(selected_active)
                                    for value in observed_active)
            report['passed'] = (done and process.returncode == 0 and
                (not references if args.without_compat else sorted(references) == sorted(expected)
                 and activation_ok))
            if args.reform_metadata_version in ('0.2.0', '0.3.0', '0.3.99', '0.4.0', '0.4.2', '0.4.99', '0.4.0-rc.1', '0.4.99-SNAPSHOT', '0.5.0-rc.1', '0.6.2', '0.8.0', '0.10.0', '0.9.0-rc.1'):
                report['passed'] = (not done and not report['active_lines']
                                    and "Mod ID: 'reform', Requested by: 'skyweave_compat'" in text
                                    and 'Missing or unsupported mandatory dependencies' in text)
            if args.reform_metadata_version in ('0.5.99-SNAPSHOT', '0.6.0-rc.1', '0.7.0-dev.33', '0.7.0-dev.42', '0.7.0-rc.1', '0.9.99-SNAPSHOT'):
                report['passed'] = (not done and not report['active_lines']
                                    and 'reform: developed against ' in text
                                    and f'installed {args.reform_metadata_version}' in text)
            if args.expect_reform_private_refusal:
                report['expectedActualPrivateRefusal'] = args.expect_reform_private_refusal
                report['passed'] = (not done and not report['active_lines']
                                    and 'reform: developed against ' in text
                                    and f'installed {args.expect_reform_private_refusal}' in text)
        if args.backpack_cold:
            cold = report.get('packRecipeGraph', {}).get('backpackCold', {})
            report['backpackCold'] = cold
            for name in ['backpack-cold-expected.nbt', 'backpack-cold-observed.nbt']:
                path = run / name
                if path.is_file(): copy_owned(path, output / name, output)
            (output / 'backpack-cold-control.json').write_text(json.dumps({'nativeExit': process.returncode, 'proof': cold}, indent=2) + '\n')
            if (process.returncode != 0 or report.get('passed') is not True
                    or not report.get('packRecipeGraph', {}).get('passed') or cold.get('passed') is not True or cold.get('mode') != args.backpack_cold
                    or cold.get('pid') != process.pid):
                raise ValueError('Native Backpack cold control did not complete; no closed snapshot admitted')
            if args.backpack_cold == 'write':
                snapshot, metadata = capture_backpack_cold_snapshot(run, output, cold_cohort, cold, process.returncode)
                report['backpackColdSnapshot'] = {'path': str(snapshot), 'metadata': metadata}
            else:
                source, metadata = backpack_cold_input
                if (cold.get('writerPid') != metadata['writerPid'] or cold.get('pid') == metadata['writerPid']
                        or cold.get('expectedSha256') != metadata['files']['backpack-cold-expected.nbt']
                        or backpack_cold_snapshot(source)[1] != metadata):
                    raise ValueError('Backpack cold reader identity or source snapshot changed')
                report['backpackColdSourceUnchanged'] = True
        if args.placement_context:
            proof = run / 'placement-context-proof.json'
            report['placementContext'] = json.loads(proof.read_text()) if proof.is_file() else {'passed': False, 'error': 'No native placement proof'}
            if proof.is_file(): copy_owned(proof, output / proof.name, output)
            report['passed'] = report['passed'] and report['placementContext'].get('passed', False)
        if args.catwalk_bridge:
            proof = run / 'catwalk-bridge-proof.json'
            report['catwalkBridge'] = json.loads(proof.read_text()) if proof.is_file() else {'passed': False, 'error': 'No native catwalk proof'}
            if proof.is_file(): copy_owned(proof, output / proof.name, output)
            report['passed'] = report['passed'] and report['catwalkBridge'].get('passed', False)
            classes = run / 'catwalk-class-loading.log'
            if not classes.is_file() or classes.stat().st_size > 16 * 1024 * 1024:
                raise ValueError('Missing or oversized catwalk class-loading observation')
            copy_owned(classes, output / classes.name, output)
            report['catwalkImplementationLoaded'] = 'design.inherent.skyweavecompat.construction.deco.DecoCatwalks source:' in classes.read_text()
            report['passed'] = report['passed'] and report['catwalkImplementationLoaded'] == (args.catwalk_bridge in {'active', 'gameplay', 'world-write', 'world-read'})
            if args.catwalk_bridge == 'world-write' and report['passed']:
                path, metadata = catwalk_world_fixture.capture(run, output, catwalk_cohort, report['catwalkBridge'], process.pid, process.returncode, args.minimum_free_bytes)
                report['catwalkWorldSnapshot'] = {'path': str(path), 'metadata': metadata}
            if catwalk_input:
                report['catwalkSourceUnchanged'] = catwalk_world_fixture.snapshot(catwalk_input[0])[1] == catwalk_input[1]
                if args.catwalk_bridge.startswith('refuse-'):
                    report['catwalkExpectedRefusal'] = catwalk_world_fixture.refused_before_levels(
                        text, proof.exists(), report['catwalkImplementationLoaded'],
                        catwalk_world_fixture.unchanged_chunks(run, catwalk_input[1]), report['catwalkSourceUnchanged'])
                    report['passed'] = report['catwalkExpectedRefusal']
                else:
                    report['passed'] = report['passed'] and report['catwalkSourceUnchanged']
        if args.common_animation:
            proof = run / 'common-animation-proof.json'
            report['commonAnimation'] = json.loads(proof.read_text()) if proof.is_file() else {'passed': False, 'error': 'No native common action proof'}
            if proof.is_file(): copy_owned(proof, output / proof.name, output)
            report['passed'] = report['passed'] and report['commonAnimation'].get('passed', False)
        if args.carryon_stack:
            proof = run / 'carryon-stack-proof.json'
            report['carryonStack'] = json.loads(proof.read_text()) if proof.is_file() else {'passed':False,'error':'No original native stack proof'}
            if proof.is_file(): copy_owned(proof, output / proof.name, output)
            report['passed'] = report['passed'] and report['carryonStack'].get('passed', False)
        if args.deployment:
            report['passed'] = report['passed'] and report.get('deployment', {}).get('passed', False)
        if args.rch:
            report['passed'] = report['passed'] and report.get('rch', {}).get('passed', False)
        if args.capture_config:
            configs = sorted(path for path in (run / 'config').rglob('*') if path.is_file())
            if len(configs) > 64 or sum(path.stat().st_size for path in configs) > 4 * 1024 * 1024:
                raise ValueError('Fixture config capture exceeds 64 files or 4 MiB')
            report['capturedConfigs'] = {}
            for source in configs:
                relative = source.relative_to(run / 'config')
                copy_owned(source, output / 'config' / relative, output)
                report['capturedConfigs'][relative.as_posix()] = hashlib.sha256(source.read_bytes()).hexdigest()
        if args.parachutist_content:
            report['passed'] = report['passed'] and report['parachutistContent'].get('passed', False)
        if args.parachutist_data:
            report['passed'] = report['passed'] and report['parachutistData'].get('passed', False)
        if args.questlog_claims:
            report['passed'] = report['passed'] and report['questlogClaims'].get('passed', False)
        if args.cookery:
            report['passed'] = report['passed'] and report['cookery'].get('passed', False)
        if args.pack_recipe_graph:
            report['passed'] = report['passed'] and report['packRecipeGraph'].get('passed', False)
        if args.cookery_stations:
            report['passed'] = report['passed'] and report['cookeryStations'].get('passed', False)
        if args.connected_inventory:
            report['passed'] = report['passed'] and report['connectedInventory'].get('passed', False)
        if args.canopy_powered:
            report['passed'] = report['passed'] and report['canopyPowered'].get('passed', False)
        if args.connector:
            report['passed'] = report['passed'] and report['connector'].get('passed', False)
        if args.dh_data:
            report['passed'] = report['passed'] and report['dhData'].get('complete',False)
            if args.dh_workers:
                report['passed'] = report['passed'] and report['dhData'].get('actualServerStopped',False) and not report['dhData'].get('nativeWorldPresentAfterStop',True) and report['dhData'].get('nativeWorkers',{}).get('retired',False) and report['dhData'].get('nativeWorkers',{}).get('nativeLifecycleControls',{}).get('passed',False)
        if args.adq_cargo:
            report['passed'] = report['passed'] and report['adqCargo'].get('complete',False)
        if args.adq_search:
            report['passed'] = report['passed'] and report['adqSearch'].get('observed',False) and report['adqSearch'].get('nativeInvocationReturned',False)
            if args.adq_search == 'route':
                report['passed'] = report['passed'] and (report['adqSearch'].get('lifecycleControl',{}).get('passed',False) if args.adq_stop else report['adqSearch'].get('faultControl',{}).get('passed',False) if args.adq_fault else report['adqSearch'].get('routeRegistered',False))
                if not args.adq_fault and not args.adq_stop:
                    proof=report['adqSearch'];stored=proof.get('finalPersistence',{})
                    report['passed']=report['passed'] and stored.get('storedQuestCount',-1)==proof.get('nativeQuestCount',-2)
                    if args.adq_world:
                        report['passed']=report['passed'] and proof.get('initialPersistence',{}).get('sha256')==report['adqWorldInput']['questSha256'] and proof.get('initialQuestCount',0)>0
                    if args.adq_lifetime:report['passed']=report['passed'] and proof.get('lifecycleControl',{}).get('passed',False)
        if args.cookery == 'steamer-world-write':
            stop_path = run / 'steamer-world-stop.json'
            stop = json.loads(stop_path.read_text()) if stop_path.is_file() else {'passed': False}
            report['steamerWorldStop'] = stop
            if stop_path.is_file(): copy_owned(stop_path, output / stop_path.name, output)
            if report['passed']:
                try:
                    snapshot, metadata = capture_steamer_world(run, output, steamer_cohort, report['cookery'], stop, process.pid, process.returncode, args.minimum_free_bytes)
                    report['steamerWorldSnapshot'] = {'path': str(snapshot), 'metadata': metadata}
                except (ValueError, OSError) as failure:
                    report['passed'] = False
                    report['steamerWorldSnapshotError'] = str(failure)
        if args.cookery == 'steamer-world-read':
            source, metadata = steamer_input
            if (report['cookery'].get('writerPid') != metadata['writerPid']
                    or report['cookery'].get('expectedSha256') != metadata['files']['steamer-world-expected.nbt']
                    or report['cookery'].get('nativeReadTick') != 0 or report['cookery'].get('ownedTicketRetired') is not True
                    or steamer_world_snapshot(source)[1] != metadata):
                report['passed'] = False
                report['steamerWorldReadError'] = 'Native reader/source identity or before-first-tick comparison failed'
            else:
                report['steamerWorldSourceUnchanged'] = True
        if args.free_anvil:
            proof = json.loads((run / 'free-anvil-proof.json').read_text())
            (output / 'free-anvil-proof.json').write_text(json.dumps(proof, indent=2) + '\n')
            assert proof['status'] == 'PASS', proof
            assert proof['repaired'] is (args.free_anvil == 'repaired'), proof
        if args.prison_spatial and not args.prison_spatial_refuse_profile_change:
            if courts and (not report['passed'] or report.get('resourceGuard', {}).get('stoppedForCapacity', False)):
                spatial = {'passed': False, 'error': 'Court startup or capacity check failed before capture'}
            else:
                spatial = prison_spatial_fixture.finish(run, output, spatial_cohort, process.pid, process.returncode,
                                                       spatial_input, args.minimum_free_bytes)
            report['prisonSpatial'] = spatial
            report['passed'] = report['passed'] and spatial['passed']
        if args.prison_spatial_refuse_profile_change:
            refusal = prison_spatial_fixture.finish_refusal(run, output, process.pid, spatial_input,
                spatial_protected, spatial_change, log_path.read_text(errors='replace'))
            report['prisonSpatialProfileRefusal'] = refusal
            report['passed'] = (not report['startup'] and refusal['passed']
                and not report.get('resourceGuard', {}).get('stoppedForCapacity', False))
        (output / f'startup-{args.scenario}.json').write_text(json.dumps(report, indent=2) + '\n')
        print(json.dumps({key: report[key] for key in ['scenario', 'sha256', 'startup', 'exit_code', 'seconds', 'active_lines', 'passed']}, indent=2), flush=True)
        if not report['passed']:
            raise SystemExit(f'Startup check failed; inspect {log_path}')


if __name__ == '__main__':
    main()
