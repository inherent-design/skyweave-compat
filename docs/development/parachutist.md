# Parachutist wingsuit replacement

The selected candidate replaces Reliable Gliders with Parachutist 1.1.0 wingsuits, worn in native Body equipment alongside a backpack in Back. Native chest equipment precedence remains. Standalone/attached canopy gameplay and Red Bull are retired; instruments, suit components, native configurable momentum flight, and native suit wear remain. Sneak + Use and deliberate wingsuit/grappling combinations must stay available. There is no new canopy deployment key or dedicated glider slot. This development branch does not adopt the provider into a playing pack.

## Exact input and optional policy

The official NeoForge 1.21.1 file is CurseForge project `1736997`, file `9365528`, SHA256 `3b47787eb97cff3b5f3ef92592ff55c19c8fea4af893091a110c5234f4c01cdb`. Private release inspection supports interoperability facts; recovered code, animations, assets, and provider binaries are not shipping Compat payloads. Exact optional version/side selection occurs before foreign classes load. Both policy switches remain experimental and default off.

`parachutist.red_bull_removal` independently refuses drinking through the real right-click and native use-start owners and removes creative entries. `parachutist.wingsuit_only` removes effective canopy equipment/state and activation, refuses the original canopy item Use before it can attach/debit/equip, and refuses new rig attachment at its native owner. It preserves the original registry and component identities, wing roll, suit lookup, flight math, wear, and existing-rig detachment. The pack owns corresponding recipe/advancement/viewer removal. Runtime OFF and removal of that optional data policy restore native behavior.

The old dedicated-canopy-key adapter is retired. The provider's original client tick, including banking and roll synchronization, remains intact. Its H and Sneak + Use paths query effective canopy equipment, so canopy retirement must be qualified at that shared eligibility boundary rather than cancelling the whole tick handler. A stale native canopy-state message must not stop a separate wing flight. Actual key, per-hand action, and network acceptance still require their native controls.

## Native content controls

The original dedicated-server content kernel reproduces direct native canopy attachment and debit, native equipment/toggle state, and saved-rig recovery. A named canopy is returned with its components while suit damage remains intact. Red Bull's original effect/remainder and an ordinary potion control remain separate. These controls use a fake server player and actual provider/item/event/recipe operations; they do not establish timed client input, real-network authority, flight, or final appearance.

The candidate's isolated pack-data proposal removes acquisition and discovery for the base canopy, sixteen dyed variants, and Red Bull. It retains the native custom rig recipe for saved-data recovery; the runtime attachment guard denies the creation branch. No whole-recipe deletion may strand a saved attachment. Creative/viewer controls and negative equipment/data cases must be proved against the exact candidate, not inferred from recipe filenames.

## Equipment, flight, and landing

Native Curios lookup uses Body for wingsuits, Back for canopies, and Head for goggles, excluding cosmetic equipment. Wingsuit lookup chooses chest equipment first. Actual merged slots/Accessories binding, duplicate sources, armor/backpack combinations, source replacement, wear, persistence, and recovery remain separate qualification gates. The former Reliable Gliders slot and synthetic held-item renderer are retired and provide no new-provider acceptance.

The suit uses native fall-flying state and `WingsuitMath`, with native gravity, momentum, steering, braking, and a configurable total-speed cap. Its native 864-point durability stops being usable at the final reserved point; ordinary exhaustion need not destroy it. The chest enum in its wear call alone does not prove an accessory-break defect. Preserve original wall collision and damage.

Safe landing is approved only after a qualified server-observed flight episode, through that continuous airborne episode's first real landing, including native stall/withdrawal or exhaustion while the selected source remains equipped. Merely wearing a stowed suit grants no protection. Equipment/source loss, actor/session/level replacement, invalid lifecycle, or incompatible movement ownership retires the episode. Native `Entity.move` and accepted server movement set grounded state before the fall callback: checking only active flight at impact is insufficient. Actual native order, severe-dive OFF damage, matching ON protection, ordinary falls, source/lifecycle negatives, wall damage, and integrated/TCP behavior remain required before acceptance. No safe-landing implementation or gameplay proof is claimed by the content policy.

## Instruments and world frames

The altimeter's clearance is a native collision/fluid ray from feet toward the dimension minimum; world Y and descent speed are separate meanings. Do not subtract an island sea offset, use DH LODs as collision truth, generate chunks, or invent tickets. A player-chunk check does not prove the full vertical/native/Sable query is resident or cheap. Measure actual query work and preserve truthful unavailable results.

`InstrumentHud` retains level/Y/next-sample state without actor/session identity. Same-level replacement with a reset tick count is a concrete reproduction target, not a claimed native failure or completed fix. Native teleport/reset/GUI rules remain. Goggles' actual parent-head transform, equipment eligibility, reload and observer behavior need independent qualification.

## Rendering and remaining acceptance

Native wingsuit cloth copies parent body/limb poses, while membranes use body-relative geometry and render during flight. Actual Moves/Fluid & Foolish/Touch/native poses, armor/backpack/cape, both skin models, held actions, tracked actors, reload, and relevant shader/material consumers must be inspected. No private renderer, copied animation, global arm restoration, or inherited synthetic-glider acceptance is selected. The native fabric cache already has bounded eviction and reload/logout cleanup; source does not establish a missing-cleanup leak.

The current public re:form 0.4.0 and Styled 0.2.0 admission stays unchanged. The startup catalog remains within its real capacity; do not raise hidden limits or migrate to an unrelated private UI cohort to make this work coinstall. An immutable useful replacement still requires equipment/state/input, safe landing, collisions/placements, instruments, lifecycle, current-cohort and explicit migration evidence. Publication, pack pins/exports, personal installation, and existing-world conversion are separate operations.
