# Native chunk unload ownership

The experimental adaptation checks the exact pending `ChunkHolder` identity before a queued unload callback retries or saves. A chunk can become active again while an older callback is queued. A completed save future does not establish readiness while generation references remain. Retire only a callback whose holder no longer owns that pending unload; keep current-owner work unchanged.

The adapter does not complete or cancel shared futures, alter tickets, reset generation references, or mark chunks ready. [Configuration](../configuration/features.md#adaptation-switches) owns its startup key, exact supported versions, default-off policy, and C2ME refusal. Sable is not a dependency. Do not infer support for a different chunk engine from ordinary Minecraft class names.

## Qualification and maintenance

Check the actual compiled `ChunkMap.scheduleUnload` callback descriptor and pending/updating ownership when changing Minecraft or NeoForge. The contract test binds the native argument order; do not carry a synthetic method suffix forward from source appearance alone. Retain current-owner completion, a held-reference obsolete callback, nonempty native save/readback, actual process retirement, minimum installation, and explicit-off/version/side controls. An uneventful close with zero obsolete callbacks cannot qualify that branch.

A fixture-controlled pending-owner transition tests the callback predicate, rather than natural unload/reacquisition timing. Keep those observations separate from normal world lifecycle controls. Neither a matching symptom nor one successful save proves universal shutdown reliability, full modpack compatibility, or numerical performance. Verify an upstream replacement before retiring the adaptation or widening engine/version admission.
