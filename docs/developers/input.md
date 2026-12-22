# Input ownership

The optional `inventory_profiles_next.text_input_protection` adapter guards IPN-owned shortcuts on the physical client. [Configuration](../configuration/features.md#adaptation-switches) owns its supported versions and opt-out. Inventory defaults, refill ranking, continuous crafting, and Mouse Tweaks gesture policy retain their existing owners.

## Native keybinding consumers

`NativeInputAdmission` queries NeoForge's registered `KeyMappingLookup`. It neither builds another index nor consumes a click. The native lookup owns conflict contexts, current modifiers, and preference for a matching modified mapping before unmodified fallback. A raw `matches` comparison identifies a key; it does not establish this admission. The adapter is called only at the selected consumers, never as a global replacement or tick-time mapping scan.

### Exposure

The integrating pack's authored input map, options, and custom input owners define its control choices. Inspect those before choosing a default or a temporary test binding, then compare the affected loaded mappings with that source. A retained registration snapshot may be historical; native defaults in an older bench do not establish the current pack's controls. Preserve unrelated and personal preferences rather than replacing the map or inventing another input registry.

`exposure.keybinding_modifiers` uses the same `NativeInputAdmission` path as the other native binding consumers. Exposure 1.9.21's gameplay mapped keyboard press and viewfinder mouse comparisons retain their original identity/action checks, then query NeoForge's modifier, conflict-context, and modified-owner priority. The shared key factory also serves inventory-key closing in the native photograph, film-inspection, and album screens; those screen-owned procedures keep their original raw match rather than borrowing gameplay admission. An inventory E match therefore cannot preempt an admitted modified camera-controls E. Bindings remain native and rebindable; the adapter stores no keys or press state.

An active screen or overlay owns keyboard, mouse, and scrolling before the viewfinder. The native controls screen retains text, zoom controls, Escape, and base-key release handling. Release identity is deliberately kept native instead of being treated as a fresh modified press, including modifier-first release. The native middle-click fallback and its configuration remain separate from a declared mouse binding. Window focus is required for a new viewfinder input.

The independent client adaptation admits the inspected Exposure 1.9.21 hooks. Explicit false, absence, and dedicated servers select no input hook; The original foreign dispatcher has a retained component-level counterexample: modified E events execute its earlier inventory-close handler. Private dev.48 qualification covers nine focused macOS input contexts using the pack-authored bindings: modified and plain E, both long-release orders, native middle-click, Chat text, modified and bare mouse controls, and native unbound Sneak fallback. Explicit Off restores the four observed routing faults. Separate On and Off photo/upload, no-film refusal, saved pixels, typed custody, and cleanup checks pass. This is scoped input qualification; other platforms, lost focus, every screen/device, attachment menus, stand operation, and complete fitting remain separate.

### Effortless Building

`effortlessbuilding.keybinding_modifiers` retains one fresh natively admitted radial press across the radial screen's deliberate `KeyMapping.releaseAll`. This is necessary because replacing the raw poll with `isDown` would close the menu immediately. The original keyboard or mouse dispatcher completes before that press is admitted. Repeat events do not establish a new origin. Its own radial screen is explicitly marked; actual transitions to other screens, native close/cancellation, window focus loss, disconnect, rebinding, base release, or lost modifier/context admission retire the origin. State contains only the immutable bound key and modifier. Placement, selection, and close behavior remain with the native radial.

Undo/redo still consume their own native click queues. A declared modifier is authorized by that native press; Compat removes the additional hidden physical-Control check. With no declared modifier, the existing physical-Control requirement remains. History actions require an active world, focused game window, and no screen. The original packet transport, placement pipeline, history, and server handlers remain authoritative.

### Power Grid

`powergrid.keybinding_modifiers` gives circuit tool bindings the actual native editor context and alternate wiring the native in-game context. The editor marker does not replace focused-child handling, hotbar tool selection, or native Use. Its editor context retains semantic Shift, including reverse rotation. Alternate wiring admits fresh keyboard/mouse presses through the native lookup; it retains only the originating key and modifier after the native wire handler actually becomes active. Base or modifier release, window focus loss, another screen, or disconnect ends that owned press through the original handler. Only disconnected local cleanup writes the native flag directly, without sending a stale packet. The original handler remains responsible for wire eligibility and its existing server packets.

### Device and modifier boundaries

Native key tokens, scancodes, and mouse bindings retain the native dispatcher's own supported semantics. A control accepting a numeric code does not prove it can poll that device type correctly. Keep physical-Control fallbacks distinct from NeoForge's configurable platform Control modifier; do not silently change semantic tool modifiers to Command on macOS. Every additional consumer needs its own activation, release, capture, and text-focus qualification.

## Dispatch and activation

`GlobalInputHandler.onKey` and `onMouseButton` update libIPN's pressed/previous-key sets before its private `onInput(NativeInputContextBase)` dispatcher. `IpnInputDispatchMixin` observes that boundary and retires released origins in `finally`. It does not cancel the dispatcher, edit its sets, or consume the original event.

`IpnKeybindMixin` guards `MainKeybind.isActivated/isPressing` and `AlternativeKeybind.isActivated/isPressing`. `IpnTextInput` captures the actual primary keybind identities from IPN's `ConfigScreenSettings` declarations. Alternatives follow their native parent identity. Other libIPN consumers retain native behavior. This query boundary covers IPN's regular handler, cancellable handler, the independent configuration listener's toggles/open shortcut, and direct polling through those owned keybinds. Guarding only `InputHandler.onInput` would miss the other paths.

The native inventory handler has an earlier blanket text-focus check. `IpnInventoryInputMixin` preserves it for keyboard actions and mouse events outside active slots. Deliberate slot mouse events may reach the owned binding checks, which still reject keyboard chords belonging to text. The exception neither directly sorts nor consumes the original event.

Text-owned keys remain suppressed until native release processing completes, including release-triggered chords and closing the editor while a key is held. Window focus loss and disconnect quarantine held origins; they do not clear upstream keys or manufacture a release. Active native keybinding assignment retains deliberate capture. Opening a configuration screen alone does not exempt its text fields. Shutdown clears local policy state. Retained state contains bounded key codes and configuration identities, with no screen, player, world, or chunk references.

## Focus and mouse ownership

Focus follows one native focused-child path, bounded to 32 nodes with cycle refusal. Supported text owners include visible focused `EditBox` and `MultiLineEditBox` widgets, native book/sign editors, and the visible recipe-book search field. `RecipeSearchAccess` reads the latter because it is outside the screen's ordinary focused-child path. libIPN screens use their own focused-widget path and public text-field state; their configuration search has an explicit owner. The optional admitted EMI public `isSearchFocused` API is resolved once; no reflective widget walk runs during input or rendering.

A focused text widget does not disable every inventory interaction. Mouse-only and modifier-plus-mouse shortcuts can act over a real active inventory slot. Letter-plus-mouse chords remain protected while typing. The adapter checks the current pointer against native slot geometry through `IpnContainerAccess`; a previous render's stale hovered slot cannot authorize a click over text. Direct toolbar clicks keep their native button path.

Custom editors that neither use these native focus contracts nor expose the admitted search API need separate qualification. The adapter does not infer text ownership from screen class names, scan whole widget trees, or promise universal IME/input-layout support.

## Veil editor shortcut

`veil.keybinding_modifiers` wraps only Veil’s editor-key comparisons in its keyboard and mouse press handlers. The original match must succeed, then `NativeInputAdmission` checks NeoForge’s current binding lookup. This honors modifiers, conflict context, modified-binding priority, and window focus without consuming clicks or changing Veil’s editor/toggle owner. Veil retains its ImGui availability and press-only gates. No game/world requirement is added to the editor shortcut.

The released handler is byte-identical in the admitted Veil 4.3.2 and 4.4.0 artifacts. Keep this private-hook exception narrow. Recheck both handlers, actual binding lookup, modifier release, rebinding, unbound inputs, and editor availability before widening admission or retiring the repair. Explicit false, provider absence, and dedicated servers select no hook. Transformed-wrapper tests use controlled input admission; they do not prove physical keyboard or editor rendering behavior.

## Create toolbox shortcut priority

`create.toolbox_key_priority` adds the loader's active binding priority to Create 6.0.10's toolbox-opening admission. Native `AllKeys.doesModifierAndCodeMatch` checks the base code and its own modifier, but accepts an unmodified mapping even while another modifier is held. It does not consider a competing modified binding. The adapter keeps that result and requires `NativeInputAdmission.active` for the original toolbox mapping before the opener proceeds.

This lets a modified shortcut own the same base key without also opening Create's toolbox. Only the `ToolboxHandlerClient.onKeyInput` call is wrapped; native toolbox eligibility, nearby searches, selection, permissions, release, and screen behavior remain unchanged. Schematic/tool-menu input, semantic alternate keys, and other Create bindings are separate owners. The independently switchable client adapter admits exactly Create 6.0.10 and Minecraft 1.21.1; Off, absence, unsupported providers, and dedicated servers install no hooks.

## Axiom editor history shortcuts

`axiom.editor_history` confines Axiom's Undo and Redo keyboard actions to its active editor. The adapter wraps the two `Keybind.isPressed(boolean)` results between the native `Keybinds.UNDO` and `Keybinds.COPY_INGAME` reads in Axiom 6.2.1's `ClientEvents` tick callback. Each native poll runs first, including its press/release bookkeeping; only an eligible result is gated by `EditorUI.isActive()`, the native input-active state rather than its remembered enabled preference.

Axiom retains action dispatch, permission checks, history contents, editor shortcuts, copy/paste, and other input consumers. Outside the editor it does not receive history shortcut actions, allowing Effortless Building's own shortcuts to retain their world-editing role. This does not merge histories or alter Effortless bindings. Axiom's native editor callback already owns keyboard input while its editor is active.

This independently switchable client adapter admits only Axiom 6.2.1 and Minecraft 1.21.1. Off, absence, unsupported providers, and dedicated-server selection install neither the history wrapper nor its editor-state invoker. The provider trace establishes the scoped consumers; no new native input run was selected for this change.

## Axiom editor modifier tap

`axiom.editor_modifier_tap` defers Axiom’s editor click when its editor key is a bare Shift, Control, or Alt key. Release it alone to run the original editor action once. Another key, mouse button, or scroll cancels the held tap, including a chord whose editor click was already consumed. A non-modifier, modified, mouse, or unbound editor binding retains Axiom’s original behavior.

The adapter observes native keyboard and mouse dispatch and wraps only the two editor-owned click consumers in Axiom 6.2.1’s tick callback. It retains Axiom’s permissions, action, and native click origin. Focus loss, screens, disconnect, rebinding, and native key release-all retire pending taps. Local state contains bounded input identities and the native binding, with no retained player, screen, or world. The context-menu binding and creative-mode preference are unchanged.

Axiom’s conflict report uses NeoForge’s `KeyMapping.same`, which includes modifier overlaps as well as duplicate base keys. For the admitted bare-modifier editor binding, the adapter omits only the overlaps resolved by tap cancellation. Genuine duplicate base keys remain warnings. It does not change global conflict rules, the Controls screen, other Axiom bindings, or other mods’ input consumers.

This private-hook adapter admits only the inspected Axiom 6.2.1 and Minecraft 1.21.1. Absent, disabled, incompatible, and dedicated-server selections install no hooks. Inspect the original tick callback, both editor consumers, and conflict report before widening admission. Unit checks, transformed hooks, and native input qualification establish separate facts; source implementation alone does not qualify the installed client.

## Dependency updates

Inspect both IPN and libIPN artifacts before changing their exact gates and compile-only hashes. Recheck primary/alternative keybind methods, declaration ownership, configuration-listener registration, pressed/previous-key timing, assignment, release and polling paths, native/libIPN text focus, and window callbacks. Search the new IPN bytecode for all activation/polling consumers; a new direct dispatcher query may need a different boundary. Verify the optional EMI API and metadata separately. The compile-only Kotlin standard library matches the qualified optional runtime's API; Compat does not bundle it. Disabled or server-side admission must resolve none of these client targets.

Retire the repair only after an unmodified supported release passes the same typing, nested-focus, explicit mouse, capture, and lifecycle controls. Keep the independently owned defaults/refill work separate.

## Qualification

[Testing](testing/settings-and-input.md#settings-refinements-and-input-consumers) owns runner inputs and scenarios; [verification](verification.md) owns qualified artifacts and limits. Use the actual dispatcher, native buttons, and original inventory/server transport. Distinguish activation counts, native event admission, client prediction, authoritative custody, and persisted readback. A failed launch cannot qualify input behavior.

The fixtures use synthetic event delivery and explicitly scoped physical polling. They do not qualify OS composition, every keyboard layout, or arbitrary custom widgets. Complete mod-set coexistence, authored input settings, and targeted optional-provider controls retain their separate receipts. No personal settings or credentials are copied implicitly.

<a id="moves"></a>

The former player-rig integrations are absent from Main. Historical qualification remains in the verification history; archived source is retained on the modpack’s `punched-3D` branch.

## Optional onboarding policies

`axiom.hide_onboarding` hides the automatic introduction, opening hints, Quick Replace hint, and tool tutorials in Axiom 6.2.1. Its scoped field reads acknowledge the introduction for the native opening paths and suppress only the selected hint checks. Axiom’s actual conflict warnings, editor restoration, editing, and permissions remain native. Tutorial initiation returns before stage selection; the adapter does not mark tutorials completed or write dismissal/history flags. Turning the adaptation off after restart restores native behavior with the retained history.

`effortlessbuilding.hide_welcome_message` suppresses only `WelcomeMessageStorage.showIfNeeded` in Effortless Building 4.2, before it adds a player to the per-world shown set or writes `welcome_messages.json`. It works on the logical server, including an integrated server; client input repair is an independent adaptation. The native world-owned server config, tools, permissions, and other feedback are unchanged. Off, absent, incompatible, and wrong-side selections follow each adapter’s declared native fallback.

The modpack separately disables Analoglib’s `dependencyWelcomeScreen`, Analog Audio’s `lavaplayerWelcomeScreen`, and IPN’s native `ModSettings.enable_updates_check`. These are pack-owned initial preferences, not hard-coded Compat settings. IPN’s response callback checks that boolean before creating its version-message timer; it does not stop every network/session task. Do not add a duplicate runtime switch for a native setting that already provides the selected behavior.
