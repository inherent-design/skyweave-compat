# Interface writing and composition

Start with the player's task and the result they need to understand. Use familiar words, sentence case, complete help sentences, and the same names in controls, help, commands, and results. Aim for five or six words per routine sentence when meaning permits. Keep necessary conditions, units, and recovery detail, using additional short sentences rather than a misleading abbreviation. Keep stable IDs, translation keys, interpolation arguments, serialized values, and diagnostic codes separate from editable prose.

<a id="actions-and-outcomes"></a>

## Describe actions and outcomes

Name an action for its effect: Inspect, Edit, Validate, Save, Apply, Reload, and Verify are different operations. Keep action labels short; explain surprising consequences near the affected control.

**Defaults** stages declared defaults. **Restore loaded choices** stages startup choices captured by the current process. **Revert** restores the editor's observed starting values, and **Reload saved** reads the saved source while retaining dirty edits for conflict review. None of those actions saves a file.

Lead feedback with the outcome and affected target. “Settings saved; application failed” retains two distinct results. Keep useful causes, completed effects, uncertainty, and an available recovery action; inspect an uncertain write before retrying it. A cancellation request proves neither rollback nor completed shutdown.

Keep actionable errors available near their control after a notification disappears. Preserve the draft, invalid raw input, selection, caret, and focus. An ordinary “Inventory full” need not repeat a procedure, but a failed or partial write must not disappear behind routine success feedback.

Use Inspect result to open retained facts, not to repeat the operation. Missing, empty, unavailable, invalid, stale, unknown, and deliberately Off states have different meanings. Do not invent a default, successful observation, or usable Retry route when the owner cannot provide one.

## Bind presentation to facts

Trace consequential text from its producer through selection and normalization to the renderer. Use structured facts rather than parsing translated captions or treating a nonempty string as proof that an operation ran. A fabricated complete report tests rendering, not whether the real producer supplies the data.

`FeatureSelection` owns each feature's dependency contract. Information uses that same feature-specific description, including reviewed alternatives; a generic baseline description must not contradict the admission decision. Keep exact IDs, provider versions, paths, and causes available in technical disclosure when they help diagnosis.

Routine facts should be quiet and readable. Name provider-specific settings for their actual provider, such as BlueMap viewer. A navigation umbrella does not make that editor generic. Show the outcome before its output path and diagnostic reason; separate a retained verified output from a successful rebuild. An empty result list alone does not distinguish an unattempted operation from absent input.

Gameplay feedback stays in the player's context. Catch feedback identifies the fish and useful measurements; calibration, specimen IDs, and model provenance belong in collection detail or advanced information. Preserve the selected `Length XX.XX cm Weight XX.XX lb` wording, gray labels, white values, and shadow. Keep progression messages distinct and avoid ornamental dot separators.

## Facts, context, and information

re:form owns the rendering, wrapping, tooltips, narration, and optional labeled-facts preference. Compat supplies field meaning and captured observations. Put routine applicability and application timing below the entry, pending/failure state on a persistent status line, and supporting details in Information.

| Dimension                 | What it explains                                                                                                       |
| ------------------------- | ---------------------------------------------------------------------------------------------------------------------- |
| Physical applicability    | Client, server, or both installations; common does not imply synchronized files                                        |
| Editing context           | Local preferences, next-server defaults, or an authorized running world's policy; a world is not a third physical side |
| Application requirement   | Live apply, resource reload, world reopen, process restart, or new world; mixed or unverified timing stays explicit    |
| Observed state            | Draft, last observed saved choice, loaded startup choice, and running selection                                        |
| Availability and recovery | Missing providers, unsupported versions, denied context, failed operations, and the action actually available          |

Derive compact facts and detailed Information from the same catalog and editor/startup observations. Do not repeat every fact in field help: help explains purpose, facts give routine conditions, and Information supplies dependency decisions, related settings, exact identities, and recovery.

Config uses the existing workflow navigation tree: mod → host → feature or settings entry. Client, Server, and World describe the primary concern; they do not redefine physical applicability, configuration ownership, or permissions. Preserve the original Preferences, Fixes, Tuning, and Shader recipes split and the native forms, Information, and scoped document actions. Do not add a second selector/browser or duplicate every owner in a separate document inventory. Guarded world destinations retain their context and permission checks.

Information retains its detailed sidebar and compact shared-panel behavior. Opening it must not save, activate an adapter, read files during rendering, or replace the original editor owner.

## Choose controls and groups

Choose controls by value semantics and the complete accepted domain. Independent switches use independent toggles, finite alternatives use choices, exact quantities use numeric input, and collections or structures retain their appropriate editors. Preserve precision, units, open endpoints, and sentinels; a slider or friendly label does not redefine validation.

Collect related integrations under a participating mod that best expresses their target and the pack identity. Prefer Sky Archipelago, Create, Copycats+, Iris, and Sodium where those targets explain the feature; use another participant when it is the clearer owner. Retain every participant for search and attribution, and do not turn a conditional navigation umbrella into an installation requirement. Each integration appears once under its primary host and mod, while application timing and dependency decisions remain explicit.

Use a compound control only when values have a real relationship, such as ordered endpoints or coordinated variants; nearby declarations, matching types, and spare width are not enough.

Use the shared workflow’s normal routes, search, and form controls. A navigation umbrella changes discovery, not the field’s owner, draft, history, validation, or persistence. Independently saved settings retain explicit owner-scoped results and actions; grouping must not make Save, Defaults, or Retry ambiguous.

<a id="responsive-composition-and-ownership"></a>

## Preserve layout and lifetime

Compose through public re:form APIs. It owns shared controls, navigation, focus, review, conflict handling, and measured layout; Compat owns domains, permissions, facts, and application semantics. Do not add a second renderer, draft, history, or save path to obtain a different caption or auxiliary view.

Use shared text/control columns when they fit and stack in reading order at narrow widths without shrinking the font. Keep each label, control, help, facts, and status together through wrapping. Color and icons supplement readable text.

Ordinary help should remain stable when a dependency changes. Do not add or remove prose just because a control becomes disabled. Keep the guard and disabled styling, and retain the reason through the shared availability/Information and narration surfaces. Genuine errors, uncertain writes, and validation issues still require persistent, actionable feedback. Shared row geometry, disclosure, and selection styling belong to re:form; do not remove domain rules or override global toolkit text to work around them.

Preserve the actual parent, active document, draft, focus, and lifetime through opening, closing, disclosure, and resize. A focused scalar helper can reuse its control; structural editing and complete-document review retain their original editor. Check invalid input, narrow/reflow, save/reopen, and recovery when those paths change. A successful mount or screenshot alone does not establish them.

<a id="maintained-documentation"></a>

## Review writing and evidence

Keep ordinary prose in short connected paragraphs, usually about two sentences. Use lists for parallel actions and tables for real comparisons. Remove filler, repeated caveats, dramatic fragments, and implementation vocabulary that does not help the reader decide.

Maintain one complete explanation for each task or contract and link supporting detail. This does not assign documents to people or make repeated subject matter disposable: accepted decisions, verification, and checkpoints have distinct provenance.

Keep procedures current. Use versions for pins, admission ranges, migrations, or actual historical observations; [verification](verification.md) owns tested subjects and limits. Label source reconstruction, automated checks, native execution, visible output, and user acceptance accurately. Supported admission is an attempt, not proof that every matching binary was tested.

### Review a changed journey

Follow the actual entry point through the action, result, and next available step. Check an ordinary task, a plausible misunderstanding, and a return after interruption or a later launch. Include only the branches affected by the change; a broad configuration matrix does not replace checking the real producer and consumer.

For each consequential message, establish what happened, which target it affected, which effects completed, and which facts remain unknown. Confirm that the offered next step exists and preserves the user's work. Use the same operation result for visible feedback, retained detail, and machine output; keep structured fields, codes, and translation arguments stable.

Assess the revised surface from the reader's available information, then correct any gap before moving to the next document or interface. Record the tested source and method: source-informed reconstruction, an automated journey, and an independent user observation are different evidence. Retain an accurate no-change assessment when the existing surface already supports the task; neither a wording change nor a successful screenshot establishes the underlying behavior.

These principles also inform [Lootr: Styled's interface guide](https://github.com/inherent-design/lootr-styled/blob/main/docs/developers/interface.md). Apply the writing principles to Compat's own model rather than importing sibling product behavior or release authority.
