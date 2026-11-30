# Replay recording adapters

Recording adapters preserve Flashback's archive, packet, and recorder ownership. They do not reinterpret shader cue files or edit replay camera tracks. Recording and playback capabilities must be qualified separately for the selected provider cohort.

## Synthetic client sounds

`flashback.synthetic_sounds` is a client-only startup switch, enabled by default for Flashback 0.39.10 and, when present, NeoForge bridge 1.0.19 or 1.0.21. These versions select the same sound adapter; other recording, replay, and authoring features retain their own admission requirements. It does not require Iris, Distant Horizons, or the experimental shader-control switches. Explicit false selects no recording-sound hooks and imposes no provider-version constraint for this adaptation.

The adapter handles locally synthesized positional and entity sound events at the recorder boundary. It follows the recorder's current registry context. An already direct sound or a reference encodable by the native holder ID map retains its original representation. Otherwise, the recording receives a direct holder containing the original sound value. Matching resource keys alone do not justify substituting a different registered value or numeric ID.

The native direct form retains the sound identifier and fixed/variable range. Native packet construction retains source, entity attachment or coordinates, volume, pitch, and seed. Gameplay sounds and registries are not modified, and incoming network packets are not rewritten. Playback still needs the referenced sound resource; encoding a sound identifier does not supply an absent audio asset.

This fallback addresses a registry-context mismatch in synthetic sound encoding. It is not general recorder failure isolation, queue admission, transactional action framing, or recovery of unrecorded events. Those paths require their own failure, finalization, and recovery evidence.

## Qualification surfaces

`RecordingSoundsTest` exercises Minecraft's actual holder and positional/entity packet codecs, including a foreign value that the recording registry cannot encode, valid references, a foreign holder whose value is encodable, inline sounds, and a missing registry. It checks parameters, range, source, attachment/coordinates, seed, and optional-provider/side/opt-out selection. A codec test alone does not prove native mixin application or saved recording output.

`tools/rendering_probe.py --scene recording-sounds` uses the existing owned rendering-stage contract. It creates a disposable flat world, starts the native recorder, writes reference/foreign/inline sounds through both recorder methods, finishes the worker, and decodes the actual saved chunk through the native packet codec. It checks six distinct events and original parameters. The fixture disables shaders locally and leaves personal instances untouched. This witness does not claim speaker output, audio-device behavior, playback/seek parity, or injected recorder-failure recovery.

`--recording-sounds-control` explicitly disables this adapter in the disposable fixture and expects the original holder-encoding failure. The witness detaches only its own recorder before flushing, catches the expected error, and observes the native worker stopping. This isolates the negative case from the running game; it is not a production recovery mechanism or a successful recording. An unexpected error or a missing expected failure fails the witness. The fixture retains its output rather than invoking Flashback's cancellation path, which deletes the recording folder.

`--early-window-off` disables NeoForge's native loading window only in the disposable fixture. It retains actual game rendering. Record its use separately from default-startup qualification.
