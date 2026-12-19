#!/usr/bin/env python3
"""Qualify current settings through the packaged Configure factory and its native controls."""
import argparse
import json
from pathlib import Path
import shutil
import signal
import subprocess
import sys
import tempfile
import time

from reform_probe import Client, digest, packaged_command, stop
from reform_workspace_probe import capture


def field(client, path):
    # Observe the existing mounted field; a scalar is not a generated section.
    # Section navigation can also refuse while the preceding edit is pending.
    client.act('reform-field-proof', field=path.split('.'))
    return json.loads((client.root / 'reform-field-proof.json').read_text())


def edit(client, path, before, after):
    client.edit_field(path.split('.'), before, after)
    return client.ready_editor()


def route(client, suffix):
    if not client.state().get('screen', '').endswith('ClientEditingWorkflow$Overview'):
        client.act('key', key=256)
    catalog = client.proof('reform-catalog-proof', 'reform-catalog-proof.json')
    matches = [item for item in catalog['placementIds'] if item.endswith('/' + suffix)]
    if len(matches) != 1:
        raise AssertionError(('Expected one declared placement', suffix, matches))
    client.navigate(matches[0])
    first_field = {'shapes': 'strengthVariation', 'generation': 'spacing', 'climate': 'bottomDepth',
                   'wayfinder': 'cooldownTicks'}
    if suffix in first_field:
        client.act('reform-focus-field', document='skyweave_compat:' + suffix, field=first_field[suffix])
    return client.until(lambda: value if (value := client.ready_editor())['document'] == 'skyweave_compat:' + suffix else None,
                        'The selected document did not become the actual editor')


def verify(client, output):
    result = {}
    client.ready_context()
    initial = route(client, 'shapes')
    assert initial['draft']['strengthVariation'] == .15, initial
    result['shapeInput'] = edit(client, 'strengthVariation', '0.15', '.16')
    result['shapeField'] = field(client, 'strengthVariation')
    assert result['shapeInput']['draft']['strengthVariation'] == .16
    assert 'step=0.01' in result['shapeField']['shape'], result['shapeField']
    client.act('reform-focus-field', field=['strengthVariation'])
    state = client.act('snapshot')
    focused = [widget for widget in state['widgets'] if widget.get('focused') and 'value' in widget]
    assert len(focused) == 1, state
    increases = [index for index, widget in enumerate(widget for widget in state['widgets'] if widget['label'] == '+')
                 if widget['y'] == focused[0]['y']]
    assert len(increases) == 1, state
    client.act('click', label='+', index=increases[0])
    stepped = client.ready_editor()
    assert stepped['draft']['strengthVariation'] == .17, stepped
    result['nativeStep'] = stepped

    original = stepped['draft']['fringe']['minimumSmoothFraction']
    invalid = edit(client, 'fringe.minimumSmoothFraction', str(original), '.99')
    assert not invalid['valid'], invalid
    result['coupledFailure'] = field(client, 'fringe.minimumSmoothFraction')
    assert any(issue.get('related') for issue in result['coupledFailure']['issues']), result
    edit(client, 'fringe.minimumSmoothFraction', '.99', str(original))
    client.act('reform-focus-field', field=['fringe', 'enabled'])
    client.act('reform-field-click', field=['fringe', 'enabled'])
    result['inactiveFringe'] = field(client, 'fringe.density')
    assert not result['inactiveFringe']['editable'], result['inactiveFringe']
    assert result['inactiveFringe']['node'], result['inactiveFringe']
    client.act('text', value='9')
    result['inactiveTyping'] = field(client, 'fringe.density')
    assert result['inactiveTyping']['node'] == result['inactiveFringe']['node'], result
    result['capture'] = capture(client, output, 'reform-inactive-fringe.png')
    client.act('reform-focus-field', field=['fringe', 'enabled'])
    client.act('reform-field-click', field=['fringe', 'enabled'])
    result['restoredFringe'] = field(client, 'fringe.density')
    assert result['restoredFringe']['editable'], result
    assert result['restoredFringe']['node'] == result['inactiveFringe']['node'], result
    client.wait_active('Review Generation and shapes…')
    client.click('Review Generation and shapes…')
    client.wait_active('Save reviewed documents')
    client.click('Save reviewed documents')
    saved = client.root / 'config/skyweave/skyweave_compat-shapes.json'
    client.until(lambda: saved.is_file() and json.loads(saved.read_text())['strengthVariation'] == .17,
                 'The real paired owner did not save the refined value')
    result['savedShape'] = json.loads(saved.read_text())
    result['savedShapeSha256'] = digest(saved)
    return result


def verify_numeric(client, output):
    result = {}
    def save_staged():
        labels = ('Save staged values', 'Save settings')
        def admitted():
            choices = [widget['label'] for widget in client.state().get('widgets', [])
                       if widget['active'] and widget['label'] in labels]
            return choices[0] if len(choices) == 1 else None
        label = client.until(admitted, 'The actual local-file save action did not activate')
        assert not any(widget['active'] and widget['label'] == 'Save and apply'
                       for widget in client.state()['widgets'])
        client.click(label)
    client.ready_context()
    for document, name in (('generation', 'activation'), ('climate', 'bottomDepth')):
        initial = route(client, document)
        before = field(client, name)['text']
        observations = {'initial': initial}
        for raw in ('0', '-0.0'):
            invalid = edit(client, name, before, raw)
            observations[raw] = field(client, name)
            assert not invalid['valid'], invalid
            assert observations[raw]['node']['raw'] in ('0', '-0.0'), observations
            assert observations[raw]['issues'], observations
            before = raw
        tiny = edit(client, name, before, '1e-300')
        observations['tiny'] = field(client, name)
        assert tiny['valid'], tiny
        assert observations['tiny']['node']['rawAfterThumbRead'] == '1e-300', observations
        assert observations['tiny']['text'] == '1e-300', observations
        # Return to the default through actual input; do not leave an extreme world policy behind.
        observations['restored'] = edit(client, name, '1e-300', str(initial['draft'][name]))
        result[document] = observations
    initial = route(client, 'wayfinder')
    proof = field(client, 'cooldownTicks')
    assert proof['node']['caption'] == 'Off' and proof['text'] == '0', proof
    result['zeroCaption'] = proof
    result['oneTick'] = edit(client, 'cooldownTicks', '0', '1')
    assert 'caption' not in field(client, 'cooldownTicks')['node']
    result['zeroRestored'] = edit(client, 'cooldownTicks', '1', '0')
    result['ticks'] = edit(client, 'cooldownTicks', '0', '20')
    def unit_next(label):
        client.act('reform-focus-field', field=['cooldownTicks'])
        state = client.act('snapshot')
        focused = [widget for widget in state['widgets'] if widget.get('focused') and 'value' in widget]
        assert len(focused) == 1, state
        matches = [widget for widget in state['widgets'] if widget['label'] == label]
        selected = [i for i, widget in enumerate(matches) if widget['y'] == focused[0]['y']]
        assert len(selected) == 1, state
        client.act('click', label=label, index=selected[0])
        return field(client, 'cooldownTicks')
    result['secondsView'] = unit_next('ticks')
    assert result['secondsView']['text'] == '1' and client.ready_editor()['draft']['cooldownTicks'] == 20, result
    result['secondsEdit'] = edit(client, 'cooldownTicks', '1', '1.5')
    assert result['secondsEdit']['draft']['cooldownTicks'] == 30, result
    result['millisecondsView'] = unit_next('seconds')
    assert result['millisecondsView']['text'] == '1500' and client.ready_editor()['draft']['cooldownTicks'] == 30, result
    result['ticksView'] = unit_next('milliseconds')
    assert result['ticksView']['text'] == '30', result
    saved = client.root / 'config/skyweave/skyweave_compat-wayfinder.json'
    save_staged()
    client.until(lambda: saved.is_file() and json.loads(saved.read_text())['cooldownTicks'] == 30, 'Actual staged owner did not save30ticks')
    def saved_receipt():
        value = client.ready_editor()
        return value if value.get('attemptTerminal') and value.get('persistence') == 'SAVED' and not value['busy'] and not value['dirty'] else None
    result['unitSaveReceipt'] = client.until(saved_receipt, 'Staged save did not complete')
    result['unitCommitReceipt'] = client.proof('reform-receipt', 'reform-receipt.json')
    assert result['unitCommitReceipt']['application'] == 'STAGED', result
    result['savedUnits'] = json.loads(saved.read_text())
    client.act('world', slot=1)
    client.until(lambda: client.state().get('playerReady') and client.state().get('integrated'), 'Saved-policy fixture did not join')
    def policy(ticks):
        request = client.act('server-proof')['sequence']
        def observed():
            value = client.state().get('serverProof', {})
            return value if value.get('sequence') == request and value.get('wayfinder', {}).get('cooldownTicks') == ticks else None
        return client.until(observed, 'Actual server policy did not report expected cooldown')
    result['firstServer'] = policy(30)
    # Inspect the actual live owner before returning to next-server defaults. A
    # running policy must not inherit the local file's next-start help caption.
    original_source = saved.read_bytes()
    client.act('open')
    client.ready_context()
    client.act('reform-category', id='skyweave_compat:context/running_world')
    client.wait_active('Edit world policies')
    client.click('Edit world policies')
    client.ready_context()
    client.navigate('skyweave_compat:server/wayfinder')
    running = client.until(lambda: value if (value := client.ready_editor())['document'] == 'skyweave_compat:wayfinder'
                           else None, 'The actual running policy did not open')
    assert running['draft']['cooldownTicks'] == 30, running
    result['runningPolicyView'] = running
    result['runningPolicyCapture'] = capture(client, output, 'reform-running-policy.png')
    layout = client.proof('reform-layout-proof', 'reform-layout-proof.json')
    fields = [row for panel in layout['panels'] for row in panel['rows']]
    assert fields and not any('next local server start' in row['help'] for row in fields), fields
    assert saved.read_bytes() == original_source
    client.act('open'); client.ready_context(); route(client, 'wayfinder')
    before = field(client, 'cooldownTicks')['text']
    result['stagedZero'] = edit(client, 'cooldownTicks', before, '0')
    save_staged()
    client.until(lambda: json.loads(saved.read_text())['cooldownTicks'] == 0, 'Actual staged owner did not save0ticks')
    result['zeroSaveReceipt'] = client.until(saved_receipt, 'Second staged save did not complete')
    result['zeroCommitReceipt'] = client.proof('reform-receipt', 'reform-receipt.json')
    assert result['zeroCommitReceipt']['application'] == 'STAGED', result
    result['runningPolicyUnchanged'] = policy(30)
    result['capture'] = capture(client, output, 'reform-zero-caption.png')
    result['widgets'] = [widget for widget in client.act('snapshot')['widgets'] if widget.get('reachable')]
    client.act('disconnect'); client.until(lambda: not client.state().get('integrated'), 'Saved-policy fixture did not disconnect')
    client.act('world', slot=2)
    client.until(lambda: client.state().get('playerReady') and client.state().get('integrated'), 'New server policy fixture did not join')
    result['secondServer'] = policy(0)
    assert result['secondServer']['previousStopped'] and result['secondServer']['oldEffectiveRevisionRefused'], result
    client.act('disconnect'); client.until(lambda: not client.state().get('integrated'), 'New policy fixture did not disconnect')
    return result


def verify_references(client, output):
    result = {}
    client.partial = result
    client.ready_context()

    def browser():
        route(client, 'wayfinder')
        client.act('reform-select-section', field=['blockedBlocks'])
        client.reveal('Choose values…')
        client.click('Choose values…')
        return client.until(lambda: value if 'page' in (value := client.proof(
            'reform-reference-proof', 'reform-reference-proof.json')) else None, 'Reference source did not settle')

    result['title'] = browser()
    assert result['title']['page']['availability'] == 'UNAVAILABLE_CONTEXT', result
    client.act('world', slot=1)
    client.until(lambda: client.state().get('playerReady') and client.state().get('integrated'), 'Disposable reference world did not join')
    pack = client.root / 'saves/config-review-world-1/datapacks/reference-review'
    (pack / 'data/skyweave_review/tags/block').mkdir(parents=True)
    (pack / 'pack.mcmeta').write_text(json.dumps({'pack': {'pack_format': 48, 'description': 'Disposable reference reload witness'}}))
    tag = pack / 'data/skyweave_review/tags/block/empty.json'
    tag.write_text('{"values": []}\n')
    client.act('reference-command', action='reload')
    def tag_ready(matches):
        value = client.proof('reference-tag-proof', 'reference-tag-proof.json')
        return value if value['exists'] and value['matches'] == matches else None
    result['emptyTagNative'] = client.until(lambda: tag_ready(0), 'Native reload did not publish the empty tag')
    client.act('open')
    client.ready_context()
    result['world'] = browser()
    assert result['world']['page']['availability'] == 'READY', result
    def inspect(index, expected):
        client.reveal('Inspect', index=index)
        client.act('click', label='Inspect', index=index)
        def settled():
            value = client.proof('reform-reference-proof', 'reform-reference-proof.json')
            return value if value.get('resolution', {}).get('status') == expected else None
        return client.until(settled, 'Native reference resolution did not settle: ' + expected)
    result['empty'] = inspect(0, 'RESOLVED')
    assert result['empty']['resolution']['value'] == [] and result['empty']['resolution']['preview']['matches'] == '0', result
    result['unknown'] = inspect(1, 'UNKNOWN_REFERENCE')
    tag.write_text('{"values": ["minecraft:stone"]}\n')
    client.act('reference-command', action='reload')
    result['reloadedTagNative'] = client.until(lambda: tag_ready(1), 'Native reload did not publish the changed tag')
    client.click('Refresh views')
    result['reloaded'] = inspect(0, 'RESOLVED')
    assert result['reloaded']['resolution']['value'] == ['minecraft:stone'], result
    assert result['empty']['page']['stamp'] != result['reloaded']['page']['stamp'], result
    client.field('', 'minecraft:stone', 'Search choices')
    client.reveal('Search choices', index=1)
    client.act('click', label='Search choices', index=1)
    def stone_ready():
        value = client.proof('reform-reference-proof', 'reform-reference-proof.json')
        return value if any(choice['key'] == 'minecraft:stone' for choice in value.get('page', {}).get('choices', [])) else None
    result['stone'] = client.until(stone_ready, 'Registry search did not include stone')
    result['capture'] = capture(client, output, 'reform-world-references.png')
    client.act('disconnect')
    client.until(lambda: not client.state().get('integrated') and not client.state().get('playerReady'), 'Reference world did not disconnect')
    client.act('open')
    client.ready_context()
    result['disconnected'] = browser()
    assert result['disconnected']['page']['availability'] == 'UNAVAILABLE_CONTEXT', result
    return result


def verify_effortless(client, output, expected):
    client.act('world', slot=1)
    client.until(lambda: client.state().get('playerReady') and client.state().get('integrated'), 'Disposable building world did not join')
    client.act('focus-window')
    client.until(lambda: client.state().get('windowActive'), 'Building fixture did not receive native focus')
    result = client.proof('modifier-effortless', 'modifier-effortless-proof.json')
    assert result['wrongModifierOpened'] is (expected == 'baseline'), result
    for key in ('plainOpened', 'plainRetainedAcrossScreenReset', 'plainClosedAfterRelease', 'configuredModifierOpened'):
        assert result[key], (key, result)
    assert result['modifierFirstReleaseClosed'] is (expected == 'protected'), result
    history = result['history']
    assert history['wrongModifierUndo'] == 0 and history['plainWithoutPhysicalControlUndo'] == 0, result
    assert history['plainPhysicalControlUndo'] == 1, result
    assert history['configuredShiftUndo'] == (1 if expected == 'protected' else 0), result
    assert history['configuredAltRedo'] == (1 if expected == 'protected' else 0), result
    if expected == 'protected':
        for key in ('mouseOpened', 'mouseRetained', 'mouseReleasedClosed', 'scancodeOpened', 'scancodeReleasedClosed', 'focusLossClosed', 'otherScreenRetained'):
            assert result[key], (key, result)
        assert not result['repeatReopenedAfterFocusLoss'] and not result['staleScreenHoldReopened'], result
    client.act('effortless-build', action='setup')
    def block_ready(block):
        path = client.root / 'effortless-build-proof.json'
        path.unlink(missing_ok=True)
        client.act('effortless-build', action='state')
        value = client.until(lambda: json.loads(path.read_text()) if path.is_file() else None, 'Native build state did not publish')
        return value if value['serverBlock'] == value['clientBlock'] == block and value['clientHeldDirt'] else None
    result['buildInitial'] = client.until(lambda: block_ready('minecraft:air'), 'Native build fixture did not synchronize')
    client.act('effortless-build', action='place')
    result['built'] = client.until(lambda: block_ready('minecraft:dirt'), 'Native placement packet did not place its block')
    for operation, block in (('undo', 'minecraft:air'), ('redo', 'minecraft:dirt')):
        client.act('effortless-build', action=operation, configured=(expected == 'protected'))
        result[operation] = client.until(lambda: block_ready(block), 'Native ' + operation + ' did not restore the block')
    assert all(result[key]['serverHeldCount'] == 64 and result[key]['serverCarriedEmpty'] for key in ('built', 'undo', 'redo')), result
    client.act('disconnect')
    client.until(lambda: not client.state().get('integrated'), 'Building world did not disconnect')
    return result


def verify_persistence(client, output):
    client.act('modifier-persistence', save=True)
    saved = json.loads((client.root / 'modifier-persistence-proof.json').read_text())
    assert saved['wayfinder'] == {'key': 'key.keyboard.f8', 'defaultKey': 'key.keyboard.x', 'defaultModifier': 'CONTROL'}, saved
    client.act('modifier-reload')
    client.act('modifier-persistence', save=False)
    reloaded = json.loads((client.root / 'modifier-persistence-proof.json').read_text())
    assert reloaded == saved, (saved, reloaded)
    return {'saved': saved, 'resourceReload': reloaded}


def verify_powergrid(client, output, expected):
    result = {}
    client.partial = result
    client.act('world', slot=1)
    client.until(lambda: client.state().get('playerReady') and client.state().get('integrated'), 'Disposable Power Grid world did not join')
    client.act('focus-window')
    client.until(lambda: client.state().get('windowActive'), 'Power Grid fixture did not receive native focus')
    client.act('powergrid-setup')
    def setup_ready():
        path = client.root / 'powergrid-setup-proof.json'
        return json.loads(path.read_text()) if path.is_file() else None
    result['setup'] = client.until(setup_ready, 'Native table/menu setup did not settle')
    assert 'error' not in result['setup'], result
    client.until(lambda: client.state().get('powergridTableReady'), 'Native table block entity did not synchronize')
    result['open'] = client.proof('powergrid-open', 'powergrid-open-proof.json')
    assert result['open']['serverMenu'].endswith('.CircuitDesignTableMenu'), result
    client.until(lambda: client.state().get('screen', '').endswith('.CircuitDesignTableScreen'), 'Native table menu did not synchronize')
    client.act('powergrid-editor')
    client.until(lambda: client.state().get('screen', '').endswith('.CircuitDesignTableEditScreen'), 'Native editor packet did not synchronize')
    result['input'] = client.proof('powergrid-input-proof', 'powergrid-input-proof.json')
    assert result['input']['wrongModifierFlipped'] is (expected == 'baseline'), result
    assert result['input']['configuredModifierFlipped'] and result['input']['plainFlipped'], result
    assert not result['input']['focusedTextFlipped'] and result['input']['typedTextRetained'] and result['input']['screenRetained'], result
    result['capture'] = capture(client, output, 'reform-powergrid-editor.png')
    client.act('powergrid-seed-wire')
    client.until(lambda: client.state().get('powergridWireReady') and client.state().get('screen') == 'none', 'Native wire/component did not synchronize')
    result['wire'] = client.proof('powergrid-wire-proof', 'powergrid-wire-proof.json')
    wire = result['wire']
    assert wire['configuredActive'] and wire['plainActive'] and wire['modifiedMouseActive'], result
    assert wire['wrongModifierActive'] is (expected == 'baseline') and wire['wrongMouseActive'] is (expected == 'baseline'), result
    assert wire['modifierReleaseActive'] is (expected == 'baseline') and wire['mouseModifierReleaseActive'] is (expected == 'baseline'), result
    assert not wire['plainReleaseActive'] and not wire['finalActive'] and not wire['repeatActive'], result
    if expected == 'protected':
        assert not wire['focusLossActive'] and not wire['screenActive'], result
    def server_state(active):
        path = client.root / 'powergrid-server-proof.json'
        path.unlink(missing_ok=True)
        client.act('powergrid-server-proof')
        value = client.until(lambda: json.loads(path.read_text()) if path.is_file() else None, 'Native server flag did not publish')
        assert 'error' not in value, value
        return value if value['clientActive'] is active and value['serverActive'] is active else None
    client.act('powergrid-held', down=True)
    result['serverPress'] = client.until(lambda: server_state(True), 'Native wire press did not reach the server')
    client.act('powergrid-held', down=False)
    result['serverRelease'] = client.until(lambda: server_state(False), 'Native wire release did not reach the server')
    client.act('disconnect')
    client.until(lambda: not client.state().get('integrated'), 'Power Grid world did not disconnect')
    return result


def verify_axiom(client, output, expected):
    """Original consumer ticks, with the existing explicitly controlled physical-input fixture."""
    def act(action, **kwargs):
        client.act('axiom-input', action=action, **kwargs)
        return json.loads((client.root / 'axiom-input-proof.json').read_text())
    def observed(predicate, label):
        def read():
            value = act('state')
            return value if predicate(value) else None
        return client.until(read, label)
    client.act('world', slot=1)
    client.until(lambda: client.state().get('integrated') and client.state().get('playerReady'), 'Axiom fixture did not join')
    result = {}
    client.partial = result
    try:
        initial = act('begin')
        assert initial['contextKey'] == 'key.keyboard.left.alt' and initial['contextModifier'] == 'SHIFT', initial
        assert initial['editorKey'] == 'key.keyboard.right.shift' and initial['editorModifier'] == 'NONE', initial
        assert initial['autoSwapToCreative'] is False, initial
        result['loaded'] = initial
        act('press', key=342)
        result['plainAlt'] = observed(lambda v: v['screen'].endswith('.RadialMenu') and not v['contextActive'], 'Plain Alt did not select only Effortless')
        act('release', key=342)
        observed(lambda v: v['screen'] == 'none' and not v['contextActive'], 'Effortless did not close on Alt release')
        # Right Shift is separately the editor key; use Left Shift for the builder chord.
        for shift in (340,):
            act('press', key=shift); act('press', key=342)
            result['shiftAlt' + str(shift)] = observed(lambda v: v['contextActive'] and v['screen'] == 'none', 'Shift+Alt did not select only Axiom')
            act('release', key=shift)
            result['shiftRelease' + str(shift)] = observed(lambda v: not v['contextActive'], 'Axiom retained a released Shift')
            act('release', key=342)
        act('press', key=340); act('press', key=342)
        observed(lambda v: v['contextActive'], 'Axiom second hold did not open')
        act('release', key=342)
        result['altRelease'] = observed(lambda v: not v['contextActive'], 'Axiom retained a released Alt')
        act('release', key=340)
        act('chat'); act('press', key=340); act('press', key=342)
        result['chat'] = observed(lambda v: v['screen'].endswith('.ChatScreen') and not v['contextActive'], 'Axiom stole chat input')
        act('clear'); act('close')
        conflicts = act('conflicts')
        assert conflicts['editorConsumeWrappers'] == (0 if expected == 'baseline' else 2), conflicts
        assert conflicts['duplicateExpectedLabel'] in conflicts['duplicateConflictText'], conflicts
        assert bool(conflicts['originalConflictText']) == (expected == 'baseline'), conflicts
        result['conflicts'] = conflicts
        def stable_closed(label):
            samples = []
            for _ in range(4):
                time.sleep(.08)
                value = act('state'); assert not value['editorActive'], (label, value)
                samples.append(value)
            return samples
        act('press', key=344)
        if expected == 'protected':
            result['soloHeld'] = stable_closed('Editor opened before solo release')
            act('repeat', key=344)
            stable_closed('Repeat opened the editor')
        else:
            result['baselineImmediate'] = observed(lambda v: v['editorActive'], 'Original editor did not reproduce immediate opening')
        act('release', key=344)
        result['editor'] = observed(lambda v: v['editorActive'], 'Original Right Shift editor did not open')
        client.act('reform-capture', name='reform-axiom-editor.png')
        frame = client.root / 'screenshots/reform-axiom-editor.png'
        client.until(lambda: frame.is_file() and frame.read_bytes().endswith(bytes.fromhex('0000000049454e44ae426082')),
                     'Axiom native frame did not finish writing')
        shutil.copy2(frame, output / 'axiom-editor.png')
        act('press', key=344); act('release', key=344)
        observed(lambda v: not v['editorActive'], 'Right Shift editor did not close')
        if expected == 'protected':
            # The original context owner works with either Shift; no editor toggle leaks from the chord.
            act('press', key=344); stable_closed('Held Right Shift opened the editor')
            act('press', key=342)
            observed(lambda v: v['contextActive'] and not v['editorActive'], 'Right Shift+Alt lost the original context owner')
            act('release', key=342); act('release', key=344)
            result['rightShiftContext'] = stable_closed('Context chord leaked an editor click')
            for action in ('keyboard', 'mouse', 'scroll', 'chat', 'focus', 'clear'):
                act('press', key=344); stable_closed('Deferred tap opened early')
                if action == 'keyboard': act('press', key=87); act('release', key=87)
                elif action == 'mouse': act('mouse-press'); act('mouse-release')
                elif action == 'scroll': act('scroll')
                elif action == 'chat': act('chat'); act('close')
                elif action == 'focus': act('focus', active=False); act('focus', active=True); act('close')
                elif action == 'clear': act('clear')
                act('release', key=344)
                result['cancel-' + action] = stable_closed('Retired/chord tap opened the editor')
            for action in ('keyboard', 'mouse'):
                if action == 'keyboard': act('press', key=87)
                else: act('mouse-press')
                act('press', key=344); act('release', key=344)
                if action == 'keyboard': act('release', key=87)
                else: act('mouse-release')
                result['already-held-' + action] = stable_closed('An existing chord opened the editor')
            # Rebinding retires a pending modifier gesture; ordinary keys retain press behavior.
            act('press', key=344); act('editor-binding', key=296); act('release', key=344)
            result['rebindCancelled'] = stable_closed('Old binding retained a pending tap')
            act('press', key=296)
            result['ordinaryKeyImmediate'] = observed(lambda v: v['editorActive'], 'Ordinary editor key was deferred')
            act('release', key=296); act('press', key=296); act('release', key=296)
            observed(lambda v: not v['editorActive'], 'Ordinary editor key did not close')
            act('editor-binding', key=344)
            act('press', key=344); act('release', key=344)
            observed(lambda v: v['editorActive'], 'Solo tap did not recover after cancellation/rebind')
            act('press', key=344); act('release', key=344)
            result['recovered'] = observed(lambda v: not v['editorActive'], 'Recovered solo tap did not close')
        act('press', key=340); act('press', key=342)
        observed(lambda v: v['contextActive'], 'Axiom final hold did not open')
        act('clear')
        result['nativeReleaseAll'] = observed(lambda v: not v['contextActive'] and v['screen'] == 'none', 'Native focus-release cleanup did not close Axiom')
        if (client.root / 'onboarding-review-fixture.json').is_file():
            client.act('onboarding-proof')
            proof = json.loads((client.root / 'onboarding-proof.json').read_text())
            quiet = json.loads((client.root / 'onboarding-review-fixture.json').read_text())['quiet']
            assert proof['savedFlagsRestored'] and proof['tutorialHistoryUnchanged'], proof
            assert proof['tutorialStarted'] != quiet, proof
            assert proof['introHookCount'] == int(quiet) and proof['openingHookCount'] == int(quiet), proof
            assert proof['quickReplaceHookCount'] == int(quiet), proof
            if quiet: assert proof['quickReplaceEffectiveHint'] is False, proof
            for values in proof['openingHints'].values():
                assert bool(values) != quiet, proof
                if not quiet: assert any('Tip:' in text for text in values), proof
            assert any('keybind has conflicts' in text for text in proof['duplicateWarnings']), proof
            assert proof['effortlessLedgerExists'] != quiet, proof
            assert proof['ipnPresent'] and proof['ipnUpdatesCheck'] is False, proof
            assert proof['ipnQuietCreatedTimer'] is False and proof['ipnEnabledCreatedTimer'] is True and proof['ipnOptionRestored'], proof
            def version_notice():
                client.act('onboarding-chat-state')
                values = json.loads((client.root / 'onboarding-chat-proof.json').read_text())
                return values if any('999.0.0' in text for text in values) else None
            proof['originalEnabledVersionNotice'] = client.until(version_notice, 'Original IPN enabled callback did not emit its synthetic new-version notice')
            result['onboarding'] = proof
        return result
    finally:
        act('finish')


def run(args):
    if args.output.exists():
        raise ValueError('Choose a new evidence directory')
    args.output.mkdir(parents=True)
    artifacts = [path.resolve(strict=True) for path in args.mod]
    report = {'status': 'FAIL', 'suite': args.suite,
              'invocation': sys.argv, 'probeScriptSha256': digest(Path(__file__)),
              'disabledFeatures': args.feature_off,
              'artifacts': {path.name: digest(path) for path in artifacts},
              'scope': ('Native input consumers and saved bindings; synthetic delivery/polling as stated in each observation, no OS layout qualification'
                        if args.suite in ('effortless', 'persistence', 'powergrid', 'axiom')
                        else 'Native Configure controls and owner bindings in disposable fixtures; no personal operations')}
    process = None
    with tempfile.TemporaryDirectory(prefix='skyweave-refinement-') as temporary:
        root = Path(temporary)
        (root / 'mods').mkdir()
        for artifact in artifacts:
            target = root / 'mods' / artifact.name
            if target.exists():
                raise ValueError('Duplicate staged artifact filename: ' + artifact.name)
            shutil.copy2(artifact, target)
            if digest(target) != report['artifacts'][artifact.name]:
                raise RuntimeError('Artifact changed while staging: ' + artifact.name)
        (root / 'config-review-fixture.json').write_text('{}\n')
        if args.suite in ('effortless', 'persistence', 'powergrid', 'axiom'):
            (root / 'modifier-review-fixture.json').write_text('{}\n')
        if args.suite == 'references':
            (root / 'reference-review-fixture.json').write_text('{}\n')
        (root / 'options.txt').write_text('version:3955\nonboardAccessibility:false\nrenderDistance:2\nsimulationDistance:2\nguiScale:2\noverrideWidth:1100\noverrideHeight:760\nmaxFps:30\n')
        if args.suite == 'axiom':
            if args.axiom_config is None or args.input_options is None or args.connector_clean is None:
                raise ValueError('Axiom requires explicit authored config, options, and Connector clean inputs')
            (root / 'axiom-input-fixture.json').write_text('{}\n')
            axiom = root / 'config/axiom'
            axiom.mkdir(parents=True)
            shutil.copy2(args.axiom_config, axiom / 'axiom.json')
            with (root / 'options.txt').open('a') as target:
                target.write('\n'.join(line for line in args.input_options.read_text().splitlines()
                                       if line.startswith(('key_axiom.', 'key_key.effortlessbuilding.open_radial_menu:'))) + '\n')
        config = root / 'config/skyweave'
        config.mkdir(parents=True)
        (config / 'skyweave_compat-features.properties').write_text('terrain.preset=false\n' + ''.join(key + '=false\n' for key in args.feature_off))
        if args.suite == 'references':
            (config / 'skyweave_compat-wayfinder.json').write_text(json.dumps({
                'operatorsOnly': True, 'cooldownTicks': 0, 'placementLookupHeight': 16,
                'stepsPerTick': 256, 'concurrentRequests': 4, 'requestTimeoutTicks': 200,
                'blockedBlocks': ['#skyweave_review:empty', 'skyweave_review:future_block', 'minecraft:stone']}))
        try:
            command = packaged_command(root, args.java, clean=args.connector_clean, gameplay=False)
            if args.suite in ('effortless', 'persistence', 'powergrid', 'axiom'):
                with (root / 'vm.args').open('a') as vm:
                    vm.write('\n-Dskyweave_compat.probe.modifiers=true\n')
                    if args.suite == 'axiom':
                        vm.write('-XX:+UseZGC\n-XX:+ZGenerational\n')
            with (args.output / 'console.log').open('wb') as console:
                process = subprocess.Popen(command, cwd=root, stdout=console, stderr=subprocess.STDOUT)
                client = Client(root, process)
                client.deadline = time.monotonic() + 240
                client.ready_context()
                if args.suite in ('effortless', 'powergrid', 'axiom'):
                    report['observations'] = {'effortless': verify_effortless,
                                              'powergrid': verify_powergrid, 'axiom': verify_axiom}[args.suite](client, args.output, args.expected)
                else:
                    report['observations'] = {'staged': verify, 'numeric': verify_numeric,
                                              'references': verify_references, 'persistence': verify_persistence}[args.suite](client, args.output)
                client.act('quit')
                report['exit'] = process.wait(timeout=20)
                assert report['exit'] == 0
                report['status'] = 'PASS'
            if args.suite == 'persistence':
                report['status'] = 'FAIL'
                shutil.copy2(root / 'options.txt', args.output / 'saved-options.txt')
                for name in ('config-review-control.json', 'config-review-state.json'):
                    (root / name).unlink(missing_ok=True)
                with (args.output / 'console-restart.log').open('wb') as console:
                    process = subprocess.Popen(command, cwd=root, stdout=console, stderr=subprocess.STDOUT)
                    client = Client(root, process)
                    client.deadline = time.monotonic() + 180
                    client.ready_context()
                    client.act('modifier-persistence', save=False)
                    restarted = json.loads((root / 'modifier-persistence-proof.json').read_text())
                    report['restarted'] = restarted
                    expected = args.expected == 'protected'
                    assert restarted['wayfinder'] == {'key': 'key.keyboard.f8', 'defaultKey': 'key.keyboard.x', 'defaultModifier': 'CONTROL'}, restarted
                    client.act('quit')
                    report['restartExit'] = process.wait(timeout=20)
                    assert report['restartExit'] == 0
                    report['status'] = 'PASS'
        except BaseException as failure:
            report['error'] = str(failure)
            if process is not None:
                report['lastState'] = client.state()
                if hasattr(client, 'partial'):
                    report['partialObservations'] = client.partial
            raise
        finally:
            if process is not None and process.poll() is None:
                process.terminate()
                try:
                    process.wait(timeout=10)
                except subprocess.TimeoutExpired:
                    process.kill(); process.wait(timeout=10)
            for name in ('reform-editor-proof.json', 'reform-field-proof.json', 'reform-catalog-proof.json',
                         'reform-reference-proof.json', 'modifier-proof.json', 'modifier-effortless-proof.json',
                         'onboarding-proof.json', 'onboarding-chat-proof.json', 'modifier-persistence-proof.json', 'powergrid-setup-proof.json', 'powergrid-open-proof.json', 'powergrid-input-proof.json', 'powergrid-wire-proof.json', 'powergrid-server-proof.json', 'effortless-build-proof.json', 'axiom-input-proof.json'):
                if (root / name).is_file():
                    shutil.copy2(root / name, args.output / name)
            if args.suite == 'axiom':
                for target in ('ClientEvents', 'AxiomClient'):
                    exported = root / '.mixin.out/class/com/moulberry/axiom' / (target + '.class')
                    if exported.is_file():
                        destination = args.output / 'transformed'
                        destination.mkdir(exist_ok=True)
                        shutil.copy2(exported, destination / exported.name)
            (args.output / 'report.json').write_text(json.dumps(report, indent=2) + '\n')
    return report


if __name__ == '__main__':
    signal.signal(signal.SIGTERM, stop)
    signal.signal(signal.SIGINT, stop)
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--java', type=Path, required=True)
    parser.add_argument('--mod', type=Path, action='append', required=True)
    parser.add_argument('--output', type=Path, required=True)
    parser.add_argument('--suite', choices=('staged', 'numeric', 'references', 'effortless', 'persistence', 'powergrid', 'axiom'), default='staged')
    parser.add_argument('--connector-clean', type=Path)
    parser.add_argument('--axiom-config', type=Path)
    parser.add_argument('--input-options', type=Path)
    parser.add_argument('--feature-off', action='append', default=[], choices=(
        'effortlessbuilding.keybinding_modifiers', 'powergrid.keybinding_modifiers', 'axiom.editor_modifier_tap'),
        help='Explicitly disable an input adapter in this disposable fixture')
    parser.add_argument('--expected', choices=('baseline', 'protected'), default='protected')
    args = parser.parse_args()
    report = run(args)
    print(json.dumps({'status': report['status'], 'suite': args.suite, 'report': str(args.output / 'report.json')}))
