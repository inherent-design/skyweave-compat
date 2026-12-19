#!/usr/bin/env python3
"""Run the packaged Compat settings client against isolated local settings fixtures."""
import argparse
import hashlib
import json
from pathlib import Path
import shutil
import signal
import subprocess
import tempfile
import time
import tomllib
import zipfile
import re

from client_bootstrap import REPOSITORY, argument_file, connector_bootstrap, packaged_bootstrap


def digest(path):
    with path.open('rb') as source:
        return hashlib.file_digest(source, 'sha256').hexdigest()


def packaged_command(root, java, clean=None, gameplay=True):
    vm, program = packaged_bootstrap(root)
    vm.extend(['-Xms512M', '-Xmx2G', '-Dskyweave_compat.probe.configuration=true'])
    connector_bootstrap(vm, clean)
    if gameplay:
        vm.append('-Dskyweave_compat.probe.misc=true')
    argument_file(root / 'vm.args', vm)
    argument_file(root / 'program.args', program)
    return [str(java), '@classpath.args', '@vm.args', 'net.neoforged.devlaunch.Main', '@program.args']


class Client:
    def __init__(self, root, process):
        self.root = root
        self.process = process
        self.deadline = time.monotonic() + 115
        self.sequence = 0
        self.context_title = 'Skyweave: Compatibility Patches'

    def until(self, predicate, reason):
        limit = min(self.deadline, time.monotonic() + 45)
        while time.monotonic() < limit:
            result = predicate()
            if result:
                return result
            if self.process.poll() is not None:
                break
            time.sleep(.12)
        raise RuntimeError(f'{reason} (client exit {self.process.poll()})')

    def state(self, probe='config'):
        try:
            return json.loads((self.root / f'{probe}-review-state.json').read_text())
        except (FileNotFoundError, json.JSONDecodeError):
            return {}

    def ready_context(self):
        return self.until(lambda: state if (state := self.state()).get('screen') ==
                          'design.inherent.reform.minecraft.client.ClientEditingWorkflow$Overview'
                          and state.get('screenTitle') == self.context_title else None,
                          'The actual Compat workspace Home did not arrive')

    def request(self, operation, probe='config', **arguments):
        self.sequence += 1
        control = self.root / f'{probe}-review-control.json'
        pending = control.with_suffix('.pending')
        pending.write_text(json.dumps(dict(sequence=self.sequence, operation=operation, **arguments)))
        pending.replace(control)

        def seen():
            state = self.state(probe)
            return state if state.get('sequence') == self.sequence else None

        return self.until(seen, f'control {operation!r} was not observed')

    def act(self, operation, probe='config', **arguments):
        state = self.request(operation, probe, **arguments)
        if state.get('error'):
            raise RuntimeError(f'{operation} {arguments}: {state["error"]}')
        return state

    def click(self, label):
        return self.act('click', label=label)

    def reveal(self, label, index=None):
        """Scroll the native viewport; never bypass its clipping or click checks."""
        for _ in range(12):
            state = self.act('snapshot')
            matches = [widget for widget in state['widgets'] if widget['label'] == label]
            if (index is None and len(matches) != 1) or (index is not None and not 0 <= index < len(matches)):
                raise RuntimeError(f'Expected one native control {label!r}, found {len(matches)}')
            widget = matches[0 if index is None else index]
            if widget['reachable']:
                return
            self.act('scroll', x=widget['x'] + widget['width'] / 2,
                     y=state['height'] / 2, amount=-4 if widget['y'] >= state['height'] / 2 else 4)
        raise RuntimeError(f'Native scrolling did not reveal {label!r}')

    def wait_active(self, label):
        return self.until(lambda: any(widget['label'] == label and widget['active']
                                      for widget in self.state().get('widgets', [])),
                          f'button {label!r} did not activate')

    def field(self, before, after, label=None):
        inputs = [w for w in self.state()['widgets'] if 'value' in w]
        matching = [i for i, widget in enumerate(inputs) if widget['value'] == before
                    and (label is None or widget['label'] == label)]
        if len(matching) != 1:
            raise RuntimeError(f'Expected one native input with {before!r}: {[w["value"] for w in inputs]}')
        return self.act('field', index=matching[0], value=after)

    def edit_field(self, path, before, after):
        self.act('reform-focus-field', field=path)
        inputs = [widget for widget in self.state()['widgets'] if 'value' in widget]
        matches = [index for index, widget in enumerate(inputs)
                   if widget.get('focused') and widget['value'] == before]
        if len(matches) != 1:
            raise RuntimeError(f'The selected native field {path!r} does not contain {before!r}')
        return self.act('field', index=matches[0], value=after)

    def map(self):
        self.act('hoofprint-proof')
        return json.loads((self.root / 'hoofprint-observation.json').read_text())

    def open_form(self, query, context='This installation'):
        self.act('open')
        self.ready_context()
        if context in ('This world', 'Running singleplayer server'):
            self.act('reform-category', id='skyweave_compat:context/running_world')
            self.wait_active('Edit world policies')
            self.click('Edit world policies')
            self.ready_context()
        self.act('reform-catalog-proof')
        self.act('reform-show-placement', id=query)
        self.ready_editor()

    def ready_editor(self):
        def ready():
            response = self.request('reform-editor-proof')
            if response.get('error'):
                return None
            value = json.loads((self.root / 'reform-editor-proof.json').read_text())
            return value if value['availability'] == 'READY' else None
        return self.until(ready, 'the actual selected owner did not become ready')

    def document_actions(self):
        self.click('Document actions…')
        def opened():
            value = self.state()
            name = value.get('screen', '')
            if name.endswith('DocumentActionsScreen'):
                return value
            if name.endswith('ClientEditingWorkflow$Overview') and any(
                    widget['label'] == 'Back to settings' for widget in value.get('widgets', [])):
                return value
            return None
        return self.until(opened, 'Document actions did not open its native body')

    def navigate(self, query, actions=('Open', 'Resume')):
        if not self.state().get('screen', '').endswith('ClientEditingWorkflow$Overview'):
            self.act('key', key=256)
        self.until(lambda: self.state().get('screen', '').endswith('ClientEditingWorkflow$Overview'),
                   'the retained editor did not return to its workflow')
        catalog = self.proof('reform-catalog-proof', 'reform-catalog-proof.json')
        if query in catalog['placementIds']:
            self.act('reform-show-placement', id=query)
            self.ready_editor()
        elif query in {action['id'] for action in catalog['actions']}:
            self.act('reform-reveal-operation', id=query, again='Run again…' in actions)
            focused = [widget for widget in self.state()['widgets'] if widget.get('focused')]
            declared_title = next(action['title'] for action in catalog['actions'] if action['id'] == query)
            if len(focused) != 1 or focused[0]['label'] not in (declared_title, 'Start…', 'View operation', 'Run again…'):
                raise RuntimeError('The contributed operation did not focus its native action')
            label = focused[0]['label']
            matching = [widget for widget in self.state()['widgets'] if widget['label'] == label]
            self.act('click', label=label, index=next(i for i, widget in enumerate(matching) if widget.get('focused')))
        else:
            raise ValueError('Select a declared placement or contributed operation')

    def proof(self, operation, filename):
        self.act(operation)
        return json.loads((self.root / filename).read_text())


def verify_owner_surfaces(client, config):
    client.until(lambda: client.state('misc').get('loaded'), 'integrated fixture did not join')
    native = lambda: client.proof('native-owner-readers', 'native-owner-readers.json')
    editor = lambda: client.proof('reform-editor-proof', 'reform-editor-proof.json')
    before = native()
    water_id = 'skyweave_compat:dynamic_waters'
    render_id = 'skyweave_compat:rendering_client'
    journal_id = 'skyweave_compat:journal'
    village_id = 'skyweave_compat:sky_villages'
    assert len(before[water_id]) == 46 and len(before[journal_id]) == 3, before
    observations = dict(initial=before)
    client.partial = observations

    client.open_form('skyweave_compat:files/world/dynamic_waters/watersheds')
    client.edit_field(['River Flow Speeds', 'itemSpeed'], '0.2', '0.35')
    assert native()[water_id] == before[water_id]
    client.wait_active('Save native settings')
    client.click('Save native settings')
    water = client.until(lambda: value if (value := native())[water_id]['River Flow Speeds.itemSpeed'] == .35 else None,
                         'the native water field did not observe its saved value')
    expected_water = dict(before[water_id], **{'River Flow Speeds.itemSpeed': .35})
    assert water[water_id] == expected_water, water[water_id]
    observations['waterReceipt'] = client.proof('reform-receipt', 'reform-receipt.json')
    observations['waterFields'] = water[water_id]

    def add_biome():
        # Both lists render inline. Select the registered field, then use its
        # focused real button rather than inventing a navigation row.
        client.act('reform-focus-field', field=['Generation', 'biomeBlacklist'])
        additions = [widget for widget in client.state()['widgets'] if widget['label'] == 'Add entry']
        selected = [index for index, widget in enumerate(additions) if widget.get('focused')]
        assert len(selected) == 1 and additions[selected[0]]['reachable'], additions
        client.act('click', label='Add entry', index=selected[0])
        client.until(lambda: any(widget['label'] == 'Entry 1' and widget.get('value') == ''
                                 for widget in client.state()['widgets']),
                     'The actual native list row did not mount its text control')
        client.field('', 'minecraft:desert', 'Entry 1')

    def remove_biome():
        # Declaration order places the unchanged customEntitySpeeds row first.
        client.act('reform-focus-field', field=['Generation', 'biomeBlacklist'])
        removals = [widget for widget in client.act('snapshot')['widgets'] if widget['label'] == 'Remove']
        assert len(removals) == 2, removals
        client.reveal('Remove', index=1)
        client.act('click', label='Remove', index=1)

    def save_biomes(expected, stage):
        baseline = native()[water_id]
        source = config.parent / 'dynamicwaters-common.toml'
        source_before = source.read_bytes()
        stage()
        for retry in range(2):
            assert native()[water_id] == baseline
            client.wait_active('Save native settings')
            client.click('Save native settings')
            attempt = client.until(lambda: value if (value := editor()).get('attemptTerminal')
                                   and not value['busy'] else None, 'Native list save did not settle')
            if not attempt.get('attemptRefused'):
                assert attempt['persistence'] == 'SAVED', attempt
                return client.until(lambda: value if (value := native())[water_id]['Generation.biomeBlacklist'] == expected else None,
                                    'The real native list reader did not observe its saved value')
            # A native file-watch reload retires the captured native identity.
            # Exercise explicit reload/review, never bypass or silently retry it.
            assert retry == 0 and attempt['persistence'] == 'REFUSED', attempt
            assert 'code=native.context_changed' in attempt['persistenceReport'], attempt
            assert 'Native source was reloaded; reload and review' in attempt['persistenceReport'], attempt
            assert native()[water_id] == baseline and source.read_bytes() == source_before
            observations.setdefault('nativeReloadRefusals', []).append(attempt)
            client.document_actions()
            client.reveal('Reload saved')
            client.click('Reload saved')
            client.wait_active('Review conflict…')
            client.click('Review conflict…')
            client.until(lambda: client.proof('reform-task-proof', 'reform-task-proof.json')['conflict'],
                         'The explicit native conflict review did not open')
            client.until(lambda: any(widget['active'] and widget['label'] in ('Choose a value', 'Resolve draft')
                                     for widget in client.act('snapshot')['widgets']),
                         'The actual source comparison did not become ready')
            selected = 0
            for _ in range(64):
                if not any(widget['label'] == 'Choose a value' for widget in client.act('snapshot')['widgets']):
                    break
                for label in ('Choose a value', 'Earlier saved value', 'Observed saved value'):
                    client.reveal(label, index=0)
                    client.act('click', label=label, index=0)
                selected += 1
            assert not any(widget['label'] == 'Choose a value' for widget in client.act('snapshot')['widgets'])
            client.wait_active('Resolve draft')
            client.click('Resolve draft')
            client.until(lambda: client.act('snapshot')['screen'].endswith('ClientEditingWorkflow$Overview'),
                         'The resolved native comparison did not return to its retained editor')
            reviewed = editor()
            assert reviewed['valid'] and reviewed['dirty']
            assert reviewed['draft'] == attempt['draft']
            assert native()[water_id] == baseline and source.read_bytes() == source_before
            observations.setdefault('nativeReloadResolutions', []).append(dict(
                selectedDraftChoices=selected, preservedDraft=True, sourceUnchanged=True))

    listed = save_biomes(['minecraft:desert'], add_biome)
    assert listed[water_id] == {**water[water_id], 'Generation.biomeBlacklist': ['minecraft:desert']}
    restored = save_biomes([], remove_biome)
    assert restored[water_id] == water[water_id], restored
    observations['waterCollection'] = dict(saved=listed[water_id]['Generation.biomeBlacklist'], restored=[],
                                           receipt=client.proof('reform-receipt', 'reform-receipt.json'))

    client.navigate('skyweave_compat:files/rendering/sky_archipelago/rendering_client/clouds.offset')
    client.until(lambda: any(w.get('value') == '0.0' for w in client.state().get('widgets', [])), 'cloud offset did not load')
    client.edit_field(['clouds', 'offset'], '0.0', '12.5')
    first = editor()
    assert first['dirty'] and first['draft']['clouds']['offset'] == 12.5, first
    assert native()[render_id]['clouds.offset'] == 0
    client.navigate('skyweave_compat:files/rendering/iris/rendering_client/worldtext.unlittextdisplays')
    second = editor()
    assert second['context'] == first['context'] and second['draft'] == first['draft'], (first, second)
    client.wait_active('Save native settings')
    client.click('Save native settings')
    rendering = client.until(lambda: values if (values := native())[render_id]['clouds.offset'] == 12.5 else None,
                             'the shared rendering save did not update its real native reader')
    observations['sharedRendering'] = dict(first=first, second=second, native=rendering[render_id])

    client.navigate('skyweave_compat:files/world/sky_villages/villages')
    source = config / 'skyweave_compat-common.toml'
    source_before = digest(source)
    client.edit_field('minimumGap', '64', '129')
    invalid = client.until(lambda: value if not (value := editor())['valid'] else None,
                           'the complete village min/max rule did not reject the draft')
    assert digest(source) == source_before and native()[village_id] == before[village_id]
    client.edit_field('minimumGap', '129', '65')
    client.wait_active('Save native settings')
    client.click('Save native settings')
    client.until(lambda: tomllib.loads(source.read_text())['minimumGap'] == 65, 'village native save did not complete')
    # Native worldRestart fields retain their existing runtime cache while this world is running.
    assert native()[village_id] == before[village_id]
    observations['village'] = dict(invalid=invalid, saved=tomllib.loads(source.read_text()),
                                   native=native()[village_id], receipt=client.proof('reform-receipt', 'reform-receipt.json'))

    client.navigate('skyweave_compat:journal/images')
    client.act('reform-focus-field', field='itemImages')
    client.act('reform-field-click', field='itemImages')
    staged = editor()
    assert staged['draft']['itemImages'] is False and staged['dirty'], staged
    assert native()[journal_id]['itemImages'] is True
    client.act('journal-shortcut', action='symbols')
    client.until(lambda: (client.root / 'journal-shortcut.json').exists(), 'journal shortcut did not settle')
    shortcut = json.loads((client.root / 'journal-shortcut.json').read_text())
    assert 'error' not in shortcut, shortcut
    current = native()[journal_id]
    assert current['itemImages'] is True and current['conditionSymbols'] is False, current
    retained = editor()
    assert retained['context'] == staged['context'] and retained['draft']['itemImages'] is False, retained
    journal_source = config / 'skyweave_compat-journal-client.toml'
    journal_bytes = journal_source.read_bytes()
    client.wait_active('Save native settings')
    client.click('Save native settings')
    refused = client.until(lambda: value if (value := editor()).get('attemptTerminal') else None,
                           'the retained stale journal save did not settle')
    assert refused['dirty'] and refused.get('attemptRefused'), refused
    assert journal_source.read_bytes() == journal_bytes and native()[journal_id] == current
    observations['journal'] = dict(staged=staged, shortcut=shortcut, native=current, retained=retained, refusal=refused)
    client.navigate('skyweave_compat:files/maps/skyweave_compat/wayfinder_client')
    client.act('reform-focus-field', field='debugMessages')
    client.act('reform-field-click', field='debugMessages')
    debug_id = 'skyweave_compat:wayfinder_client'
    assert native()[debug_id]['debugMessages'] is False
    client.wait_active('Save native settings')
    client.click('Save native settings')
    debug = client.until(lambda: value if (value := native())[debug_id]['debugMessages'] is True else None,
                         'The actual client debug preference reader did not change')
    observations['wayfinderDebug'] = dict(native=debug[debug_id], receipt=client.proof('reform-receipt', 'reform-receipt.json'),
                                          scope='Native CLIENT preference reader; operator-message transport is unchanged and not exercised here')
    return observations


def verify_action_surfaces(client, config):
    client.until(lambda: client.state('misc').get('loaded'), 'integrated fixture did not join')
    options = client.root / 'options.txt'
    before = options.read_bytes()
    client.open_form('skyweave_compat:controls/keys')
    proof = client.proof('reform-editor-proof', 'reform-editor-proof.json')
    readers = client.proof('native-owner-readers', 'native-owner-readers.json')
    assert proof['document'] == 'skyweave_compat:controls' and proof['valid'] and not proof['dirty'], proof
    assert readers['skyweave_compat:controls'] and all(key.startswith('key.skyweave_compat.')
                                                    for key in readers['skyweave_compat:controls'])
    assert options.read_bytes() == before, 'opening native key settings rewrote Options'
    results = dict(controls=proof, nativeKeys=readers['skyweave_compat:controls'])
    client.partial = results

    client.navigate('skyweave_compat:shaders/rebuild', ('Start…',))
    operation = lambda: client.proof('reform-operation-proof', 'reform-operation-proof.json')
    initial = client.until(lambda: value if (value := operation())['terminal'] else None, 'native shader operation did not settle')
    assert initial['operation'] == 'skyweave_compat:shaders/rebuild' and initial['state'] == 'COMPLETED', initial
    results['initialShaderReload'] = initial
    broken = config / 'shaders/recipes/broken.json'
    broken.parent.mkdir(parents=True, exist_ok=True)
    broken.write_text('{malformed fixture\n')
    client.navigate('skyweave_compat:shaders/rebuild', ('Run again…',))
    failed = client.until(lambda: value if (value := operation())['terminal'] else None, 'invalid recipe operation did not settle')
    assert failed['state'] == 'FAILED' and not failed['hasResult'], failed
    results['malformedRecipeFailure'] = failed
    client.navigate('skyweave_compat:shaders/status', ('Start…',))
    status = client.until(lambda: value if (value := operation())['terminal'] else None, 'cached shader status did not settle')
    assert status['state'] == 'COMPLETED' and any(row['state'] == 'failed' and row['detail'] for row in status['result']), status
    assert broken.is_file(), 'read-only status altered the malformed recipe'
    results['readOnlyFailureStatus'] = status
    broken.unlink()
    client.navigate('skyweave_compat:shaders/rebuild', ('Run again…',))
    retry = client.until(lambda: value if (value := operation())['terminal'] else None, 'explicit native shader retry did not settle')
    assert retry['state'] == 'COMPLETED' and retry['hasResult'], retry
    results['explicitRetry'] = retry
    return results


def verify(client, config, migrated):
    client.until(lambda: client.state('misc').get('loaded'), 'integrated fixture did not join')
    client.act('map', 'misc')
    before = client.map()
    assert before['preferences']['zoomMaximum'] == 32 and before['skyweave$scale'] > .75, before
    live_connection = before['connectionIdentity']
    initial = digest(config)
    if migrated:
        client.open_form('skyweave_compat:files/maps/hoofprint/hoofprint_zoom')
        client.until(lambda: any(w.get('value') == '32' for w in client.state().get('widgets', [])),
                     'the authored bare JSON did not load in the shared form')
    else:
        client.act('open')
        client.field('', 'Hoofprint', 'Search settings…')
        client.wait_active('Hoofprint')
        client.click('Hoofprint')
    save = 'Save and apply' if migrated else 'Save changes'
    if migrated:
        client.edit_field('zoomMaximum', '32', '0.75')
    else:
        client.field('32', '0.75')
    client.wait_active(save)
    assert digest(config) == initial, 'staging changed the source'
    client.click(save)
    saved = client.until(lambda: digest(config) != initial and json.loads(config.read_text()),
                         'the native save did not persist')
    receipt = None
    if migrated:
        client.act('reform-receipt')
        receipt = json.loads((client.root / 'reform-receipt.json').read_text())
        assert receipt['persistence'] == 'SAVED' and receipt['application'] == 'APPLIED', receipt
        assert Path(receipt['source']).resolve() == config.resolve(), receipt
        assert receipt['savedRevision'] == 'sha256:' + digest(config), receipt
        client.click('Done')
    else:
        client.act('key', key=256)
    after = client.map()
    assert after['connectionIdentity'] == live_connection, after
    assert after['preferences'] == saved and saved['zoomMaximum'] == .75, after
    assert after['skyweave$scale'] == .75 and after['nativeScaleFactor'] == .75 / after['windowGuiScale'], after
    assert all(before[name] == after[name] for name in ('centreX', 'centreZ', 'dim')), after
    if migrated:
        assert after['screenIdentity'] == before['screenIdentity'], (before, after)
    return dict(before=before, after=after, saved=saved, beforeSha256=initial, savedSha256=digest(config),
                receipt=receipt, loadedMods=client.state()['loadedMods'])


def verify_terrain_pair(client, config):
    client.until(lambda: client.state('misc').get('loaded'), 'integrated fixture did not join')
    generation = config / 'skyweave_compat-generation.json'
    shapes = config / 'skyweave_compat-shapes.json'
    before = {path.name: digest(path) for path in (generation, shapes)}
    original = json.loads(generation.read_text())
    client.open_form('skyweave_compat:files/world/sky_archipelago/generation')
    previous = str(original['spacing'])
    client.until(lambda: any(w.get('value') == previous for w in client.state().get('widgets', [])),
                 'the authored generation profile did not load in the shared form')
    client.edit_field('spacing', previous, str(original['spacing'] + 100))
    review_action = 'Review Generation and shapes…'
    client.wait_active(review_action)
    assert digest(generation) == before[generation.name]
    client.click(review_action)
    submit = 'Save reviewed documents'
    client.wait_active(submit)
    client.act('reform-batch-proof')
    receipt = json.loads((client.root / 'reform-batch-proof.json').read_text())
    assert receipt == {'intents': {'skyweave_compat:generation': 'COMMIT', 'skyweave_compat:shapes': 'CHECK'},
                       'valid': True}, receipt
    client.click(submit)
    saved = client.until(lambda: digest(generation) != before[generation.name] and json.loads(generation.read_text()),
                         'the reviewed generation profile did not save')
    assert saved == {**original, 'spacing': original['spacing'] + 100}, saved
    assert digest(shapes) == before[shapes.name]
    return dict(before=before, after={path.name: digest(path) for path in (generation, shapes)},
                reviewed=receipt, spacingBefore=original['spacing'], spacingAfter=saved['spacing'])


def verify_integrated_policy(client, config):
    client.until(lambda: client.state('misc').get('loaded'), 'integrated fixture did not join')
    path = config / 'skyweave_compat-wayfinder.json'
    before = json.loads(path.read_text())
    original_hash = digest(path)

    def effective():
        response = client.act('server-proof')
        sequence = response['sequence']
        return client.until(lambda: (state if state.get('sequence') == sequence else None)
                            if (state := client.state().get('serverProof', {})) else None,
                            'actual integrated policy was not observed')

    original = effective()
    assert before == original['wayfinder'], original
    client.open_form('skyweave_compat:server/wayfinder', 'This world')
    client.until(lambda: any(w.get('value') == str(before['stepsPerTick']) for w in client.state().get('widgets', [])),
                 'integrated re:form did not load the saved Wayfinder policy')
    client.edit_field('stepsPerTick', str(before['stepsPerTick']), '128')
    client.wait_active('Save and apply')
    assert digest(path) == original_hash and effective()['wayfinder'] == before
    client.click('Save and apply')
    saved = client.until(lambda: digest(path) != original_hash and json.loads(path.read_text()),
                         'native integrated settings did not save')
    client.act('reform-receipt')
    receipt = json.loads((client.root / 'reform-receipt.json').read_text())
    assert receipt['persistence'] == 'SAVED' and receipt['application'] == 'APPLIED', receipt
    assert receipt['savedRevision'] == 'sha256:' + digest(path)
    after = effective()
    assert saved == {**before, 'stepsPerTick': 128} == after['wayfinder'], after
    assert original['serverIdentity'] == after['serverIdentity'] and original['revisionIdentity'] != after['revisionIdentity']
    return dict(before=original, after=after, saved=saved, receipt=receipt, originalSha256=original_hash)


def verify_integrated_permission(client, config):
    observations = verify_integrated_policy(client, config)
    path = config / 'skyweave_compat-wayfinder.json'
    saved_hash = digest(path)
    client.edit_field('stepsPerTick', '128', '129')
    client.wait_active('Save and apply')

    def permission(action, allowed):
        response = client.act('reform-permission', action=action)
        sequence = response['sequence']
        proof = client.until(lambda: value if (value := client.state().get('permissionProof', {}))
                             .get('sequence') == sequence else None, 'Native permission change did not settle')
        assert 'error' not in proof, proof
        assert proof['sourceCanAdmin'] is allowed, proof
        client.until(lambda: client.state().get('clientCanAdmin') is allowed,
                     'The native permission packet did not update the client')
        return proof

    denied = permission('revoke', False)
    assert denied['nativeLevel'] == 0 and denied['nativeReadRefused'] and denied['nativeApplyRefused'], denied
    client.until(lambda: not any(widget['label'] == 'Save and apply' and widget['active']
                                 for widget in client.act('snapshot')['widgets']),
                 'The retained UI still admitted submission without native permission')
    assert digest(path) == saved_hash
    observations['permissionLoss'] = denied
    observations['deniedUi'] = client.state()
    restored = permission('restore', True)
    assert restored['server'] == denied['server'] and restored['actor'] == denied['actor']
    client.open_form('skyweave_compat:server/wayfinder', 'This world')
    client.until(lambda: any(widget.get('value') == '128' for widget in client.state()['widgets']),
                 'Explicit reopening did not retain the saved policy after permission restoration')
    assert digest(path) == saved_hash
    observations['permissionRestore'] = restored
    observations['refusedDraftDidNotPersist'] = json.loads(path.read_text())['stepsPerTick'] == 128
    return observations


def verify_startup_property(client, config):
    client.until(lambda: client.state('misc').get('loaded'), 'integrated fixture did not join')
    path = config / 'skyweave_compat-features.properties'
    before = path.read_bytes()
    client.open_form('skyweave_compat:features/navigation.wayfinder')
    captions = client.proof('reform-startup-proof', 'reform-startup-proof.json')
    assert captions['passed'] and len(captions['fields']) >= 129, captions
    client.act('reform-focus-field', field='navigation.wayfinder')
    client.act('reform-field-click', field='navigation.wayfinder')
    client.wait_active('Save for restart')
    assert path.read_bytes() == before
    client.click('Save for restart')
    after = client.until(lambda: path.read_bytes() if path.read_bytes() != before else None,
                         'native startup property did not save')
    client.act('reform-receipt')
    receipt = json.loads((client.root / 'reform-receipt.json').read_text())
    assert receipt['persistence'] == 'SAVED' and receipt['application'] == 'STAGED', receipt
    assert receipt['savedRevision'] == 'sha256:' + digest(path)
    assert after == b'# Retained startup comment\r\n  navigation.wayfinder=false\r\n', after
    assert 'navigation.wayfinder' in client.state()['active']
    return dict(before=before.decode(), after=after.decode(), receipt=receipt, remainsActive=True,
                startupCaptions=captions)


def verify_chalk_settings(client, config):
    client.ready_context()
    path = config / 'skyweave_compat-features.properties'
    before = path.read_bytes()
    assert b'invmove.sneak_release=true\n' in before, before
    client.open_form('skyweave_compat:features/invmove.sneak_release')
    captions = client.proof('reform-startup-proof', 'reform-startup-proof.json')
    # The native proof requires every Feature in the running candidate's enum, not a fixed historical count.
    assert captions['passed'] and len({row['key'] for row in captions['fields']}) == len(captions['fields']), captions
    field = next(row for row in captions['fields'] if row['key'] == 'invmove.sneak_release')
    assert field['label'] == 'Release Sneak after closing menus' and 'Toggle Sneak' in field['help'], field
    client.act('reform-focus-field', field='invmove.sneak_release')
    screenshot = 'reform-invmove-startup131.png'
    client.act('reform-capture', name=screenshot)
    client.until(lambda: (client.root / 'screenshots' / screenshot).is_file(), 'native InvMove field capture did not finish')
    client.act('reform-field-click', field='invmove.sneak_release')
    client.wait_active('Save for restart')
    assert path.read_bytes() == before
    client.click('Save for restart')
    after = client.until(lambda: value if (value := path.read_bytes()) != before else None, 'native InvMove choice did not save')
    assert after == before.replace(b'invmove.sneak_release=true\n', b'invmove.sneak_release=false\n'), after
    receipt = client.proof('reform-receipt', 'reform-receipt.json')
    assert receipt['persistence'] == 'SAVED' and receipt['application'] == 'STAGED', receipt
    assert receipt['savedRevision'] == 'sha256:' + digest(path), receipt
    assert 'invmove.sneak_release' in client.state()['active'] and client.state('chalk')['adapterEnabled'], client.state()
    saved = client.root / 'chalk-saved-features.properties'
    saved.write_bytes(after)
    return dict(startupCaptions=captions, screenshot=screenshot, before=before.decode(), after=after.decode(), savedSha256=digest(saved),
                receipt=receipt, remainsActive=True,
                scope=f'Native public04 Configure{len(captions["fields"])} captions/help and actual saveSTAGED; other{len(captions["fields"]) - 1} fields/comments exact. Runtime remains ON until restart.')


def verify_chalk_input(client, extended=False, enabled=True, lifetime=False, inventory_only=False):
    """Original native interaction; OS events are addressed only to the owned, focused JVM."""
    import ctypes
    import sys
    if sys.platform != 'darwin':
        raise RuntimeError('Chalk original input control currently requires the macOS event adapter')
    graphics = ctypes.CDLL('/System/Library/Frameworks/ApplicationServices.framework/ApplicationServices')
    core = ctypes.CDLL('/System/Library/Frameworks/CoreFoundation.framework/CoreFoundation')
    graphics.CGEventCreateKeyboardEvent.argtypes = [ctypes.c_void_p, ctypes.c_ushort, ctypes.c_bool]
    graphics.CGEventCreateKeyboardEvent.restype = ctypes.c_void_p
    graphics.CGEventSetType.argtypes = [ctypes.c_void_p, ctypes.c_uint32]
    graphics.CGEventSetFlags.argtypes = [ctypes.c_void_p, ctypes.c_uint64]
    graphics.CGEventPostToPid.argtypes = [ctypes.c_int, ctypes.c_void_p]
    core.CFRelease.argtypes = [ctypes.c_void_p]

    def state():
        return client.state('chalk')

    def advance(ticks=4):
        before = state().get('tick', 0)
        return client.until(lambda: value if (value := state()).get('tick', 0) >= before + ticks else None,
                            'native Chalk fixture stopped advancing')

    held = set()

    def post_shift(down):
        event = graphics.CGEventCreateKeyboardEvent(None, 56, down)
        if not event:
            raise RuntimeError('Native keyboard event allocation failed')
        try:
            graphics.CGEventSetType(event, 12)  # Native macOS modifier flags-changed event.
            graphics.CGEventSetFlags(event, (1 << 17) if down else 0)
            graphics.CGEventPostToPid(client.process.pid, event)
            if down:
                held.add(56)
            else:
                held.discard(56)
        finally:
            core.CFRelease(event)

    def release_keys():
        if client.process.poll() is None:
            if 8 in held:
                post_c(False)
            if 56 in held:
                post_shift(False)

    client.chalk_release = release_keys

    def shift(down):
        value = state()
        if (not value.get('focus') or value.get('pid') != client.process.pid or value.get('key') != 340):
            raise RuntimeError('Owned focused JVM and native default Left Shift required: ' + str(value))
        post_shift(down)
        return client.until(lambda: value if (value := state()).get('nativeKeyDown') is down else None,
                            'target JVM did not observe the native Shift transition')

    rows = []
    client.ready_context()
    client.act('world', slot=1)
    client.until(lambda: state().get('player'), 'owned Chalk world did not join')
    client.act('chalk-prepare')
    client.until(lambda: (client.root / 'chalk-prepared.json').exists(), 'native Chalk setup did not finish')
    item = 'stick' if inventory_only else 'chalk'
    client.until(lambda: value if (value := state()).get('held', '').find(item) >= 0 and abs(value.get('y', 0) - 64) < .1 else None,
                 'original Chalk item/teleport did not synchronize')
    client.until(lambda: state().get('screen') == 'none', 'owned Chalk world is not ready for native input')
    client.act('chalk-action', action='focus')
    client.until(lambda: state().get('focus'), 'owned Chalk window did not receive focus')
    # First actual non-sneaking Use draws an ordinary mark on the controlled stone wall.
    if not inventory_only:
        client.act('chalk-action', action='use')
        advance(20)
    if lifetime:
        states = []

        def selector():
            client.act('chalk-action', action='use')
            return client.until(lambda: value if 'SymbolSelectScreen' in (value := state()).get('screen', '') and value.get('screenFrames', 0) >= 3 else None,
                                'native lifetime selector did not open')

        def fresh_press():
            pressed = shift(True)
            pressed = advance()
            assert pressed['inputSneak'] and pressed['shift'], pressed
            shift(False)
            released = advance()
            assert all(not released[key] for key in ('nativeKeyDown', 'keyDown', 'inputSneak', 'shift', 'crouching')), released
            return dict(pressed=pressed, released=released)

        client.act('chalk-action', action='mode', toggle=False)
        advance()
        shift(True)
        advance()
        opened = selector()
        try:
            client.act('chalk-action', action='focus-away')
            away = client.until(lambda: value if not (value := state()).get('focus', True) else None,
                                'owned secondary window did not take native focus')
            # The modifier release is still addressed to this owned PID, never globally.
            post_shift(False)
            released_away = advance()
            client.act('chalk-action', action='escape')
            closed_away = client.until(lambda: value if (value := state()).get('screen') == 'none' else None,
                                      'native focus-loss menu did not close')
        finally:
            client.act('chalk-action', action='focus-return')
        client.until(lambda: state().get('focus'), 'owned primary window did not regain focus')
        returned = advance(6)
        assert all(not returned[key] for key in ('nativeKeyDown', 'keyDown', 'inputSneak', 'shift', 'crouching')), returned
        states.append(dict(case='native-owned-window-focus-loss', opened=opened, away=away, releasedAway=released_away,
                           closedAway=closed_away, returned=returned, fresh=fresh_press()))
        client.partial = dict(lifetime=states)

        shift(True)
        advance()
        opened = selector()
        shift(False)
        before_disconnect = advance()
        client.act('chalk-action', action='disconnect-queued')
        disconnected = client.until(lambda: value if not (value := state()).get('player', True) and not value.get('world', True)
                                    and value.get('screen', '').endswith('TitleScreen') else None,
                                    'native owned world did not disconnect')
        client.act('load-world', slot=1)
        rejoined = client.until(lambda: value if (value := state()).get('player') and value.get('screen') == 'none' else None,
                                'native owned saved world did not reopen')
        rejoined = advance(8)
        assert rejoined['actor'] == opened['actor'] and not rejoined['toggleCrouch'], (opened, rejoined)
        assert all(not rejoined[key] for key in ('nativeKeyDown', 'keyDown', 'inputSneak', 'shift', 'crouching')), rejoined
        states.append(dict(case='queued-disconnect-saved-world-reopen', opened=opened, beforeDisconnect=before_disconnect,
                           disconnected=disconnected, rejoined=rejoined, fresh=fresh_press()))
        return dict(lifetime=states, scope='Actual focus transfer between two owned GLFW windows, released hold-mode input, queued native disconnect and saved-world reopen with same actor UUID, fresh native Shift afterward. Integrated only; not human Alt-Tab, TCP, mouse/scancode or whole-cohort acceptance.')
    for toggle in (False, True):
        for screen in (('inventory',) if inventory_only else ('inventory', 'chalk')):
            client.act('chalk-action', action='mode', toggle=toggle)
            advance()
            before = state()
            pressed = shift(True)
            advance()
            client.act('chalk-action', action='inventory' if screen == 'inventory' else 'use')
            expected = 'SymbolSelectScreen' if screen == 'chalk' else 'InventoryScreen'
            opened = client.until(lambda: value if expected in (value := state()).get('screen', '') and value.get('screenFrames', 0) >= 3 else None,
                                  'original native ' + screen + ' screen did not open')
            screenshot = f'reform-chalk-{"toggle" if toggle else "hold"}-{screen}.png'
            client.act('reform-capture', name=screenshot)
            client.until(lambda: (client.root / 'screenshots' / screenshot).is_file(), 'native Chalk capture did not finish')
            released = shift(False)
            during = advance()
            client.act('chalk-action', action='escape')
            client.until(lambda: state().get('screen') == 'none', 'native screen did not close')
            after = advance(6)
            row = dict(toggle=toggle, screen=screen, before=before, pressed=pressed,
                       opened=opened, released=released, during=during, after=after, screenshot=screenshot)
            rows.append(row)
            client.partial = dict(rows=rows)
    if not extended:
        return dict(rows=rows, inventoryOnly=inventory_only, scope='Integrated native input/screens; inventoryOnly omits Chalk/mark Use. PID-targeted OS modifier events observed through GLFW, hold/toggle and inventory comparator. No human-hardware/selection/focus-loss/TCP acceptance.')

    for row in rows:
        after = row['after']
        expected = row['toggle'] or not enabled
        assert not after['nativeKeyDown'] and after['toggleCrouch'] is row['toggle'], row
        assert all(after[key] is expected for key in ('keyDown', 'inputSneak', 'shift', 'crouching')), row

    def post_c(down):
        value = state()
        if not value.get('focus') or value.get('pid') != client.process.pid:
            raise RuntimeError('Owned focused JVM required for rebound C: ' + str(value))
        event = graphics.CGEventCreateKeyboardEvent(None, 8, down)
        if not event:
            raise RuntimeError('Native rebound keyboard event allocation failed')
        try:
            graphics.CGEventSetFlags(event, (1 << 17) if 56 in held else 0)
            graphics.CGEventPostToPid(client.process.pid, event)
            if down:
                held.add(8)
            else:
                held.discard(8)
        finally:
            core.CFRelease(event)
        return client.until(lambda: value if (value := state()).get('nativeKeyDown') is down else None,
                            'target JVM did not observe the native rebound C transition')

    extras = []

    def mode(key=340, modifier='NONE'):
        client.act('chalk-action', action='binding', key=key, modifier=modifier)
        client.act('chalk-action', action='mode', toggle=False)
        advance()

    def open_screen(kind):
        client.act('chalk-action', action='inventory' if kind == 'inventory' else 'use')
        expected = 'InventoryScreen' if kind == 'inventory' else 'SymbolSelectScreen'
        return client.until(lambda: value if expected in (value := state()).get('screen', '') and value.get('screenFrames', 0) >= 3 else None,
                            'native extra screen did not open: ' + kind)

    def close(action='escape'):
        client.act('chalk-action', action=action)
        client.until(lambda: state().get('screen') == 'none', 'native extra screen did not close')
        return advance(6)

    for screen in ('inventory', 'chalk'):
        mode()
        shift(True)
        advance()
        opened = open_screen(screen)
        after = close()
        assert after['nativeKeyDown'] and all(after[key] for key in ('keyDown', 'inputSneak', 'shift', 'crouching')), after
        shift(False)
        released = advance()
        assert all(not released[key] for key in ('nativeKeyDown', 'keyDown', 'inputSneak', 'shift', 'crouching')), released
        extras.append(dict(case='continued-hold-' + screen, opened=opened, after=after, released=released))

    mode()
    shift(True)
    advance()
    open_screen('chalk')
    shift(False)
    during = advance()
    client.act('chalk-action', action='inventory')
    replacement = client.until(lambda: value if 'InventoryScreen' in (value := state()).get('screen', '') else None,
                               'native replacement screen did not open')
    replacement = advance()
    assert replacement['inputSneak'] == during['inputSneak'], (during, replacement)
    after = close()
    assert after['inputSneak'] is (not enabled) and after['keyDown'] is (not enabled), after
    extras.append(dict(case='screen-replacement', during=during, replacement=replacement, after=after))

    mode()
    shift(True)
    advance()
    opened = open_screen('chalk')
    shift(False)
    advance()
    after = close('selection')
    assert after['mark'] != opened['mark'], (opened, after)
    assert after['inputSneak'] is (not enabled) and after['keyDown'] is (not enabled), after
    extras.append(dict(case='native-symbol-release-and-packet', opened=opened, after=after))

    for modifier, keep_shift in (('NONE', False), ('SHIFT', False), ('SHIFT', True)):
        mode(67, modifier)
        if modifier == 'SHIFT':
            post_shift(True)
        post_c(True)
        advance()
        opened = open_screen('chalk')
        if not keep_shift:
            if modifier == 'SHIFT':
                post_shift(False)  # C stays physically down; the modifier ends.
            else:
                post_c(False)
        advance()
        after = close()
        expected = keep_shift or not enabled
        if enabled or modifier == 'NONE' or keep_shift:
            assert after['inputSneak'] is expected and after['keyDown'] is expected, after
        release_keys()
        released = advance()
        remains_latched = not enabled and modifier == 'NONE' and not keep_shift
        assert released['inputSneak'] is remains_latched and released['keyDown'] is remains_latched, released
        extras.append(dict(case='rebound-c-' + modifier.lower() + ('-held' if keep_shift else '-released'), opened=opened, after=after, released=released))
    mode()
    return dict(rows=rows, extras=extras, enabled=enabled,
                scope='Integrated native Use, ESC and original symbol-release packet, continued hold, screen replacement, C and Shift+C rebound controls. PID-targeted OS input observed through GLFW; selection hover is fixture-selected. No human-hardware/focus-loss/TCP/whole-cohort claim.')


def verify_native_preferences(client, config):
    client.until(lambda: client.state('misc').get('loaded'), 'integrated fixture did not join')

    def native():
        client.act('native-preferences-proof')
        return json.loads((client.root / 'native-preferences-proof.json').read_text())

    before = native()
    client.open_form('skyweave_compat:files/machines/redstone_link_gui/link_gui_client')
    client.wait_active(before['clientClickMode'])
    client.click(before['clientClickMode'])
    client.wait_active('Save native settings')
    assert native() == before
    client.click('Save native settings')
    changed = client.until(lambda: state if (state := native()) != before else None,
                           'the real registered client reader did not observe its native save')
    client.act('reform-receipt')
    receipt = json.loads((client.root / 'reform-receipt.json').read_text())
    assert receipt['persistence'] == 'SAVED' and receipt['application'] == 'STAGED', receipt
    source = client.root / 'config/createredstonelinkgui-client.toml'
    assert receipt['savedRevision'] == 'sha256:' + digest(source)
    catalog = json.loads((client.root / 'reform-catalog-proof.json').read_text())
    assert {owner['route'] for owner in catalog['owners']} == set(catalog['expectedRoutes']), catalog
    assert catalog['documents'] == len(catalog['expectedRoutes']) and catalog['placements'] > 120, catalog
    # The retained workspace initially displays startup switches. Other owners
    # remain unopened until the explicit native-document selection.
    assert {owner['route'] for owner in catalog['owners'] if owner['opened']} == {'skyweave_compat:features'}, catalog
    client.navigate('skyweave_compat:files/machines/redstone_link_gui/link_gui_common')
    client.until(lambda: any(w.get('value') == '24' for w in client.state().get('widgets', [])), 'native COMMON input did not load')
    client.edit_field('moveRange', '24', '25')
    assert native() == changed
    client.wait_active('Save native settings')
    client.click('Save native settings')
    common = client.until(lambda: value if (value := native())['commonMoveRange'] == 25 else None,
                          'native COMMON reader did not observe the saved value')
    common_receipt = client.proof('reform-receipt', 'reform-receipt.json')
    assert common['clientClickMode'] == changed['clientClickMode']
    assert common_receipt['savedRevision'] == 'sha256:' + digest(client.root / 'config/createredstonelinkgui-common.toml')
    return dict(before=before, after=changed, receipt=receipt, reader='Native ClientConfig.CLICK_MODE.get',
                common=common, commonReceipt=common_receipt, catalog=catalog)


def verify_canopy_index(proof, viewer):
    combine, recover = 'skyweave_compat:canopy_upgrade', 'skyweave_compat:canopy_upgrade_dismantle'
    assert proof['viewerEnabled'] == viewer, 'Actual viewer feature differs from fixture selection'
    assert proof['blank']['uses'].count(combine) == 1, 'EMI blank-upgrade usage omits/duplicates canopy crafting'
    assert proof['blank']['crafting'].count(recover) == 1, 'EMI blank-upgrade crafting omits/duplicates recovery'
    assert proof['module']['crafting'].count(combine) == 1, 'EMI module crafting omits/duplicates combination'
    assert proof['module']['uses'].count(recover) == 1, 'EMI module usage omits/duplicates recovery'
    assert proof['componentModule']['uses'].count(recover) == 1, 'EMI named/dyed module usage omits/duplicates recovery'
    assert proof['module']['modelResourcePresent'], 'Canopy module has no native item model resource'
    assert len(proof['declarations']) == 2 and {r['id'] for r in proof['declarations']} == {combine, recover}, 'Native viewer recipe identities duplicated'
    recovery = next(entry for entry in proof['declarations'] if entry['id'] == recover)
    shown = recovery['displayedInputs']
    if viewer:
        if 'jemiWrappers' in proof:
            assert not proof['jemiWrappers'], 'JEI bridge duplicates canopy crafting/recovery pages'
        assert all(r['class'].startswith('design.inherent.skyweavecompat.client.emi.CanopyRecipePlugin$') for r in proof['declarations']), 'Custom presentation not selected'
        assert len(shown) == 17 and all(entry['moduleContainsCanopy'] and entry['remainderCount'] == 1 for entry in shown), 'EMI recovery omits component-bearing inputs/remainders'
        assert {entry['remainder'] for entry in shown} == {'parachutist:' + name for name in proof['assemblies']}, 'EMI recovery remainder variants differ'
    else:
        assert all(r['class'] == 'dev.emi.emi.recipe.EmiShapelessRecipe' for r in proof['declarations']), 'Disabled adapter replaced generic recipes'
    assert len(proof['assemblies']) == 17
    for name, entry in proof['assemblies'].items():
        assert entry['uses'].count(combine) == 1, f'EMI {name} usage omits/duplicates module crafting'


def verify_canopy_emi(client, viewer=True, reloads=False):
    client.until(lambda: client.state('misc').get('loaded'), 'owned canopy recipe world did not load')
    def indexed():
        value = client.proof('canopy-emi-proof', 'canopy-emi-proof.json')
        return value if value.get('loaded') else None
    proof = client.until(indexed, 'the actual EMI index did not finish loading')
    client.partial = {'nativeEmiIndex': proof}
    verify_canopy_index(proof, viewer)
    combine, recover = 'skyweave_compat:canopy_upgrade', 'skyweave_compat:canopy_upgrade_dismantle'
    panels = []
    for name, mode, item, expected in [
        ('module-crafting', 'crafting', 'module', combine),
        ('module-usage', 'uses', 'module', recover),
        ('blank-usage', 'uses', 'travelersbackpack:blank_upgrade', combine),
        ('red-assembly-usage', 'uses', 'parachutist:red_parachute', combine),
    ]:
        client.act('canopy-emi-show', mode=mode, item=item)
        def rendered():
            value = client.proof('canopy-emi-screen', 'canopy-emi-screen.json')
            return value if value.get('renderedFrames', 0) >= 3 else None
        panel = client.until(rendered, 'native EMI recipe screen did not render')
        assert panel['screen'] == 'dev.emi.emi.screen.RecipeScreen' and expected in panel['recipes'], panel
        screenshot = f'reform-canopy-{name}.png'
        client.act('reform-capture', name=screenshot)
        client.until(lambda: (client.root / 'screenshots' / screenshot).is_file(), 'native recipe screenshot did not finish')
        panels.append(dict(name=name, screenshot=screenshot, **panel))
    epochs = []
    client.partial['reloadEpochs'] = epochs
    if reloads:
        before = proof['clientRecipeIdentity']
        assert before, 'Native synchronized recipe identity missing'
        for kind in ['data', 'resources']:
            client.act('canopy-emi-reload', kind=kind)
            def reloaded():
                value = indexed()
                if not value or not value.get('dataReloadComplete' if kind == 'data' else 'resourceReloadComplete'):
                    return None
                return value if kind != 'data' or value['clientRecipeIdentity'] != before else None
            current = client.until(reloaded, f'Native {kind} reload/synchronization did not complete')
            verify_canopy_index(current, viewer)
            client.act('canopy-emi-show', mode='uses', item='module')
            panel = client.until(rendered, 'reloaded native EMI screen did not render')
            assert panel.get('recipes', []).count(recover) == 1, panel
            screenshot = f'reform-canopy-after-{kind}.png'
            client.act('reform-capture', name=screenshot)
            client.until(lambda: (client.root / 'screenshots' / screenshot).is_file(), 'reloaded recipe screenshot did not finish')
            epochs.append(dict(owner=kind, proof=current, panel=panel, screenshot=screenshot))
    return {'nativeEmiIndex': proof, 'panels': panels, 'reloadEpochs': epochs,
            'scope': 'Actual installed EMI index/input-output queries and rendered native screens; crafting transactions qualify separately'}


def verify_journal_migration(client, enabled, native_sorting=False):
    client.until(lambda: state if (state := client.act('snapshot')).get('screen') ==
                 'org.infernalstudios.questlog.client.gui.screen.QuestDetails' else None,
                 'Native journal details did not open')
    client.until(lambda: (client.root / 'journal-claims.json').is_file(), 'Integrated native claims did not settle')
    claims = json.loads((client.root / 'journal-claims.json').read_text())
    assert claims and all(value is True for value in claims.values()), claims

    def proof():
        client.act('journal-migration-proof')
        return json.loads((client.root / 'journal-migration-proof.json').read_text())

    epochs = []
    for epoch, expected in [('initial', 'Journal component reward'), ('reloaded', 'Reloaded component reward')]:
        if epoch == 'reloaded':
            client.act('journal-migration-reload')
            client.until(lambda: (client.root / 'journal-migration-reload.json').is_file(), 'Native journal reload did not settle')
            reload = json.loads((client.root / 'journal-migration-reload.json').read_text())
            assert 'error' not in reload and reload.get('definitionWritten') and reload.get('commandSucceeded'), reload
            client.until(lambda: current if (current := proof()).get('name') == expected else None,
                         'Changed component definition did not synchronize to the actual client')
            client.act('journal-migration-proof', reopen=True)
        state = client.act('snapshot')
        if enabled and any(widget.get('label') == 'Rewards' for widget in state.get('widgets', [])):
            client.click('Rewards')
        current = client.until(lambda: current if (current := proof()).get('screenFrames', 0) >= 3 else None,
                               'Native journal page did not render')
        assert current['name'] == expected and current['marker'] == 7 and current['count'] == 2, current
        assert current['shownQuest'] == 'questlog:portfolio8/claims' and current['interfaceEnabled'] is enabled, current
        assert current['informationPane'].endswith('JournalScrollPane') is enabled, current
        assert expected in current['nativeTooltip'], current
        name = f'reform-journal-{epoch}.png'
        client.act('reform-capture', name=name)
        client.until(lambda: (client.root / 'screenshots' / name).is_file(), 'Native journal capture did not finish')
        epochs.append(dict(epoch=epoch, screenshot=name, **current))
    lists = []
    if native_sorting:
        for index, sorted_values in enumerate((False, True, False)):
            client.act('journal-migration-proof', main=True, sorted=sorted_values)
            original = json.loads((client.root / 'journal-migration-proof.json').read_text())
            assert original['completedQuestsLast'] is sorted_values and original['uncollectedQuestsFirst'] is sorted_values
            state = client.act('snapshot')
            assert state['screen'] == 'org.infernalstudios.questlog.client.gui.screen.QuestlogScreen', state
            assert sum(row['label'] == 'Settings' for row in state['widgets']) == int(enabled), state
            if enabled:
                client.click('Settings')
                assert client.act('snapshot')['screen'].endswith('.JournalSettingsScreen')
                client.click('Back')
                client.act('journal-migration-proof')
                returned = json.loads((client.root / 'journal-migration-proof.json').read_text())
                assert returned['screenIdentity'] == original['screenIdentity'], returned
                assert sum(row['label'] == 'Settings' for row in client.act('snapshot')['widgets']) == 1
            name = f'reform-journal-main-sort-{index}.png'
            client.act('reform-capture', name=name)
            client.until(lambda: (client.root / 'screenshots' / name).is_file(), 'Native journal list capture did not finish')
            lists.append(dict(sorted=sorted_values, screenshot=name, **original))
    return dict(integratedClaims=claims, epochs=epochs, nativeLists=lists,
                scope='Actual native client component/tooltip and rendered page, native server definition reload/client synchronization, close/reopen and independent interface OFF. Not in-place open-page replacement, authenticated TCP or whole-pack acceptance.')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ('java', 'clean', 'output', 'compat', 'probe'):
        parser.add_argument('--' + name, required=True, type=Path)
    parser.add_argument('--reform', type=Path)
    parser.add_argument('--canopy-equipment-pack', type=Path)
    parser.add_argument('--canopy-icons', type=Path)
    parser.add_argument('--canopy-viewer-off', action='store_true')
    parser.add_argument('--canopy-emi-reloads', action='store_true')
    parser.add_argument('--canopy-emi-metadata-version', choices=['1.1.25'], help='Copied EMI metadata refusal control inside the library range; original code and input artifact remain unchanged')
    scenario = parser.add_mutually_exclusive_group()
    scenario.add_argument('--terrain-pair', action='store_true')
    scenario.add_argument('--integrated-policy', action='store_true')
    scenario.add_argument('--integrated-permission', action='store_true')
    scenario.add_argument('--startup-property', action='store_true')
    scenario.add_argument('--native-preferences', action='store_true')
    scenario.add_argument('--owner-surfaces', action='store_true')
    scenario.add_argument('--action-surfaces', action='store_true')
    scenario.add_argument('--canopy-emi', action='store_true')
    scenario.add_argument('--journal-migration', action='store_true')
    scenario.add_argument('--chalk-input', action='store_true')
    parser.add_argument('--chalk-extended', action='store_true')
    parser.add_argument('--chalk-sneak-off', action='store_true')
    parser.add_argument('--chalk-lifetime', action='store_true')
    parser.add_argument('--chalk-inventory-only', action='store_true')
    parser.add_argument('--chalk-settings-only', action='store_true')
    parser.add_argument('--chalk-features-in', type=Path)
    parser.add_argument('--chalk-invmove-metadata-version', choices=['999.0.0'])
    parser.add_argument('--journal-interface-off', action='store_true')
    parser.add_argument('--journal-native-sorting', action='store_true', help='Current Questlog sorting preferences, native main-list bookmark and same-parent settings return')
    parser.add_argument('--mod', action='append', required=True, type=Path)
    args = parser.parse_args()
    if any((args.chalk_extended, args.chalk_sneak_off, args.chalk_lifetime, args.chalk_inventory_only,
            args.chalk_settings_only, args.chalk_features_in, args.chalk_invmove_metadata_version)) and not args.chalk_input:
        parser.error('Chalk controls require --chalk-input')
    if args.chalk_lifetime and (args.chalk_extended or args.chalk_sneak_off):
        parser.error('Chalk lifetime is a separate enabled control')
    if args.chalk_inventory_only and (args.chalk_extended or args.chalk_lifetime or args.chalk_settings_only):
        parser.error('Inventory-only is a separate input control')
    if args.chalk_settings_only and (args.chalk_extended or args.chalk_lifetime or args.chalk_sneak_off or args.chalk_features_in):
        parser.error('Settings-only is a separate enabled save control')
    if args.chalk_features_in and (args.chalk_sneak_off or args.chalk_features_in.is_symlink()
                                   or not args.chalk_features_in.is_file() or args.chalk_features_in.stat().st_size > 131072):
        parser.error('Existing bounded regular startup file required, without --chalk-sneak-off')
    if (args.canopy_viewer_off or args.canopy_emi_reloads or args.canopy_emi_metadata_version) and not args.canopy_emi:
        parser.error('Canopy controls require --canopy-emi')
    if args.canopy_emi:
        if (not args.canopy_equipment_pack or digest(args.canopy_equipment_pack) != '899ebae03ca03509c53ed104f5f00c7dd657bda8534a22ef5f313699d0843eda'
                or not args.canopy_icons or digest(args.canopy_icons) != '4841e17e68d50c9f50f89c28be0f8ddaf9578c31a9b24c595765bd4ea69dad95'):
            parser.error('Canopy EMI requires exact published equipment policy and icon resources')
    elif args.canopy_equipment_pack or args.canopy_icons:
        parser.error('Canopy resources require --canopy-emi')
    if args.journal_interface_off and not args.journal_migration:
        parser.error('--journal-interface-off requires --journal-migration')
    if args.journal_native_sorting and not args.journal_migration:
        parser.error('--journal-native-sorting requires --journal-migration')
    if args.output.exists():
        parser.error('Choose a new receipt path')
    if any((args.terrain_pair, args.integrated_policy, args.integrated_permission, args.startup_property, args.native_preferences,
            args.owner_surfaces, args.action_surfaces, args.canopy_emi, args.journal_migration, args.chalk_input)) and not args.reform:
        parser.error('This settings scenario requires a re:form artifact')
    artifacts = [args.compat, args.probe, *args.mod]
    if args.reform:
        artifacts.append(args.reform)
    evidence = {'artifacts': {path.name: digest(path) for path in artifacts},
                'connectorCleanSha256': digest(args.clean),
                'scenario': ('chalk-input' if args.chalk_input else 'journal-migration' if args.journal_migration else 'canopy-emi' if args.canopy_emi else 'action-surfaces' if args.action_surfaces else 'owner-surfaces' if args.owner_surfaces else 'native-preferences' if args.native_preferences else 'startup-property' if args.startup_property else 'terrain-pair' if args.terrain_pair
                             else 'integrated-permission' if args.integrated_permission else 'integrated-policy' if args.integrated_policy
                             else 'migrated' if args.reform else 'baseline')}
    started = time.monotonic()
    with tempfile.TemporaryDirectory(prefix='skyweave-reform-client-') as directory:
        root = Path(directory)
        (root / 'mods').mkdir()
        for path in artifacts:
            shutil.copy2(path, root / 'mods' / path.name)
        if args.chalk_invmove_metadata_version:
            matches = []
            for path in (root / 'mods').glob('*.jar'):
                with zipfile.ZipFile(path) as archive:
                    if 'META-INF/neoforge.mods.toml' in archive.namelist():
                        metadata = tomllib.loads(archive.read('META-INF/neoforge.mods.toml').decode())
                        if [entry['modId'] for entry in metadata.get('mods', [])] == ['invmove']:
                            matches.append(path)
            if len(matches) != 1:
                parser.error('InvMove metadata control requires exactly one copied InvMove archive')
            path = matches[0]
            source_sha = digest(path)
            with zipfile.ZipFile(path) as archive:
                entries = [(entry, archive.read(entry.filename)) for entry in archive.infolist()]
            with zipfile.ZipFile(path, 'w') as archive:
                for entry, data in entries:
                    if entry.filename == 'META-INF/neoforge.mods.toml':
                        changed, count = re.subn(r'(?m)^(version\s*=\s*)"[^"\n]+"',
                                                lambda match: match[1] + '"999.0.0"', data.decode())
                        if count != 1:
                            parser.error('Ambiguous copied InvMove version metadata')
                        data = changed.encode()
                    archive.writestr(entry, data)
            evidence['invmoveMetadataFixture'] = {'advertised': '999.0.0', 'sourceSha256': source_sha,
                                                  'stagedSha256': digest(path), 'scope': 'Copied metadata only, not a future binary/API qualification'}
        if args.canopy_emi_metadata_version:
            targets = []
            for path in (root / 'mods').glob('*.jar'):
                with zipfile.ZipFile(path) as archive:
                    if 'META-INF/neoforge.mods.toml' not in archive.namelist():
                        continue
                    metadata = tomllib.loads(archive.read('META-INF/neoforge.mods.toml').decode())
                    if [entry['modId'] for entry in metadata.get('mods', [])] == ['emi']:
                        targets.append(path)
            if len(targets) != 1:
                parser.error('EMI metadata control needs exactly one copied NeoForge EMI archive')
            path = targets[0]
            source_sha = digest(path)
            with zipfile.ZipFile(path) as archive:
                entries = [(entry, archive.read(entry.filename)) for entry in archive.infolist()]
            with zipfile.ZipFile(path, 'w') as archive:
                for entry, data in entries:
                    if entry.filename == 'META-INF/neoforge.mods.toml':
                        changed, count = re.subn(r'(?m)^(version\s*=\s*)"[^"\n]+"',
                                                lambda match: match[1] + '"' + args.canopy_emi_metadata_version + '"', data.decode())
                        if count != 1:
                            parser.error('Ambiguous copied EMI version metadata')
                        data = changed.encode()
                    archive.writestr(entry, data)
            evidence['emiMetadataFixture'] = {'advertised': args.canopy_emi_metadata_version,
                                               'sourceSha256': source_sha, 'stagedSha256': digest(path),
                                               'scope': 'Metadata only; not a future EMI binary/API qualification'}
        for marker in ('config-review-fixture.json', 'misc-review-fixture.json'):
            (root / marker).write_text('{}\n')
        (root / 'options.txt').write_text('onboardAccessibility:false\nguiScale:2\nfullscreen:false\n'
                                         'overrideWidth:1024\noverrideHeight:768\n'
                                         'renderDistance:2\nsimulationDistance:5\nmaxFps:40\n')
        config = root / 'config/skyweave/skyweave_compat-hoofprint.json'
        config.parent.mkdir(parents=True)
        if args.canopy_emi:
            packs = config.parent / 'data-packs'; packs.mkdir()
            shutil.copy2(args.canopy_equipment_pack, packs / 'parachutist-equipment.zip')
            shutil.copy2(args.canopy_icons, packs / 'canopy-assembly-icons.zip')
            (config.parent / 'skyweave_compat-features.properties').write_text('parachutist.equipment=true\nparachutist.backpack_canopy=true\nparachutist.red_bull_removal=false\n')
            with (config.parent / 'skyweave_compat-features.properties').open('a') as stream:
                stream.write('parachutist.recipe_viewer=' + str(not args.canopy_viewer_off).lower() + '\n')
            evidence['canopyResources'] = {p.name: digest(p) for p in packs.iterdir()}
        config.write_text('{"zoomMinimum":0.125,"zoomMaximum":32,"zoomInitial":0,"zoomStep":1.25}\n')
        if args.startup_property:
            (config.parent / 'skyweave_compat-features.properties').write_bytes(
                b'# Retained startup comment\r\n  navigation\\.wayfinder = tr\\\r\n  ue\r\n')
        if args.journal_migration:
            quest_root = root / 'config/questlog/quests'
            shutil.copytree(REPOSITORY / 'tools/fixtures/questlog/quests', quest_root)
            shutil.copytree(REPOSITORY / 'tools/fixtures/questlog-migration/questlog/quests/portfolio8', quest_root / 'portfolio8')
            page = quest_root / 'portfolio8/claims.json'
            document = json.loads(page.read_text())
            document['details_open_by_default'] = True
            page.write_text(json.dumps(document, indent=2) + '\n')
            (config.parent / 'skyweave_compat-features.properties').write_text(
                'questlog.interface=' + str(not args.journal_interface_off).lower() + '\n')
        log = root / 'console.log'
        if args.chalk_sneak_off:
            (config.parent / 'skyweave_compat-features.properties').write_text('invmove.sneak_release=false\n')
        if args.chalk_features_in:
            path = args.chalk_features_in.resolve(strict=True)
            (config.parent / 'skyweave_compat-features.properties').write_bytes(path.read_bytes())
            evidence['startupFileInput'] = {'path': str(path), 'sha256': digest(path)}
        command = packaged_command(root, args.java, args.clean.resolve(strict=True), gameplay=not (args.journal_migration or args.chalk_input))
        if args.chalk_input:
            with (root / 'vm.args').open('a') as stream:
                stream.write('\n-Dskyweave_compat.probe.chalkInput=true\n')
                if args.chalk_inventory_only:
                    stream.write('-Dskyweave_compat.probe.chalkInventoryOnly=true\n')
        if args.journal_migration:
            with (root / 'vm.args').open('a') as stream:
                stream.write('\n-Dskyweave_compat.probe.configuration.journal=true\n-Dskyweave_compat.probe.journalMigration=true\n-Dskyweave_compat.probe.journal.entry=questlog:portfolio8/claims\n')
        with log.open('wb') as console:
            process = subprocess.Popen(command, cwd=root, stdout=console, stderr=subprocess.STDOUT)
            client = Client(root, process)
            try:
                if args.chalk_input:
                    evidence['observations'] = (verify_chalk_settings(client, config.parent) if args.chalk_settings_only else
                        verify_chalk_input(client, args.chalk_extended, not (args.chalk_sneak_off or args.chalk_features_in), args.chalk_lifetime, args.chalk_inventory_only))
                elif args.journal_migration:
                    evidence['observations'] = verify_journal_migration(client, not args.journal_interface_off, args.journal_native_sorting)
                elif args.canopy_emi:
                    evidence['observations'] = verify_canopy_emi(client, not args.canopy_viewer_off, args.canopy_emi_reloads)
                elif args.action_surfaces:
                    evidence['observations'] = verify_action_surfaces(client, config.parent)
                elif args.owner_surfaces:
                    evidence['observations'] = verify_owner_surfaces(client, config.parent)
                elif args.terrain_pair:
                    evidence['observations'] = verify_terrain_pair(client, config.parent)
                elif args.integrated_permission:
                    evidence['observations'] = verify_integrated_permission(client, config.parent)
                elif args.integrated_policy:
                    evidence['observations'] = verify_integrated_policy(client, config.parent)
                elif args.startup_property:
                    evidence['observations'] = verify_startup_property(client, config.parent)
                elif args.native_preferences:
                    evidence['observations'] = verify_native_preferences(client, config.parent)
                else:
                    evidence['observations'] = verify(client, config, bool(args.reform))
                client.act('quit')
                if process.wait(timeout=20):
                    raise RuntimeError('Native client exit failed')
                evidence['status'] = 'PASS'
            except Exception as failure:
                evidence.update(status='FAIL', error=str(failure), state=client.state(), misc=client.state('misc'),
                                partial=getattr(client, 'partial', None))
                if args.chalk_input:
                    evidence['chalkFailure'] = client.state('chalk')
                if args.owner_surfaces and process.poll() is None:
                    try:
                        evidence['nativeFailure'] = client.proof('native-owner-readers', 'native-owner-readers.json')
                        evidence['editorFailure'] = client.proof('reform-editor-proof', 'reform-editor-proof.json')
                        evidence['savedVillageFailure'] = (config.parent / 'skyweave_compat-common.toml').read_text()
                    except Exception as diagnostic:
                        evidence['diagnosticFailure'] = str(diagnostic)
                raise
            finally:
                if args.chalk_input and getattr(client, 'chalk_release', None):
                    try:
                        client.chalk_release()
                    except Exception as failure:
                        evidence.update(status='FAIL', inputReleaseError=str(failure))
                if process.poll() is None:
                    process.terminate()
                    try:
                        process.wait(timeout=5)
                    except subprocess.TimeoutExpired:
                        process.kill()
                        process.wait()
                if evidence.get('status') != 'PASS':
                    with log.open('rb') as stream:
                        prefix = stream.read(131072).decode('utf-8', errors='replace').splitlines()
                        failures = [index for index, line in enumerate(prefix)
                                    if any(marker in line for marker in ('[ERROR]', '/ERROR]', 'Caused by:', 'ShaderOperation'))]
                        evidence['earlyDiagnostics'] = '\n'.join('\n'.join(prefix[max(0, index - 1):index + 12])
                                                                 for index in failures[:18])[:32768]
                        stream.seek(max(0, log.stat().st_size - 12500))
                        evidence['consoleTail'] = stream.read().decode('utf-8', errors='replace')
                evidence.update(exitCode=process.returncode, seconds=round(time.monotonic() - started, 3),
                                command=[Path(command[0]).name, *command[1:]])
                if args.canopy_emi or args.journal_migration or args.chalk_input:
                    retained = args.output.parent / (args.output.stem + '-native')
                    retained.mkdir(exist_ok=False)
                    for pattern in ['screenshots/*.png', 'canopy-emi-*.json', 'journal-*.json', 'chalk-*.json', 'chalk-*.properties', 'console.log']:
                        for path in root.glob(pattern):
                            shutil.copy2(path, retained / path.name)
                    evidence['nativeEvidence'] = str(retained)
                args.output.write_text(json.dumps(evidence, indent=2) + '\n')


def stop(_signum, _frame):
    # subprocess.wait retries InterruptedError; SystemExit reaches the caller's finally cleanup.
    raise SystemExit(128 + _signum)


if __name__ == '__main__':
    signal.signal(signal.SIGTERM, stop)
    signal.signal(signal.SIGINT, stop)
    main()
