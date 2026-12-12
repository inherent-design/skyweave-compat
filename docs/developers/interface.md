# Interface writing and composition

Describe the setting's observable purpose in familiar words. Use sentence case, complete sentences in help, and the same captions in editing, review, commands, and diagnostics. Keep serialized keys, enum values, translation keys, and diagnostic codes stable when changing presentation. Exact IDs and paths belong in technical details unless they help the user act.

Keep gameplay feedback in the player's context. A catch notification should identify the fish and show its useful measurements; put calibration, specimen IDs, and diagnostic detail in the collection or advanced tooltip. Reuse the existing presentation and preference when its facts can be corrected, and preserve progression messages separately. Do not join unrelated facts with dot separators. Use ordinary punctuation, separate lines, or labeled details as appropriate.

## Actions and outcomes

Name an action for its actual effect. Inspecting, editing, validating, saving, applying, reloading, and verifying are separate operations. Defaults stages the declared defaults; Restore loaded choices stages the process's loaded startup selection. Neither saves. Revert restores the editor's observed starting values. Reload saved reads the source and retains dirty edits for conflict review. A successful save establishes persistence, not a changed running adapter or a verified gameplay effect.

Use short outcome-first feedback. For example, “Settings saved; application failed” preserves both results. Explain the affected setting or document, useful cause, and available recovery. Keep confirmed partial saves and uncertain writes explicit; if persistence is unknown, offer inspection before another write. A cancellation request does not establish rollback or completed shutdown. Inspect result opens the retained result without repeating the operation.

Keep errors available near the affected control after a notification disappears. Preserve the draft, invalid raw input, caret, and keyboard focus. Unavailable, missing, invalid, stale, and deliberately disabled values need distinct explanations. Diagnostics and Retry remain available through the existing owner; do not manufacture defaults, an editor, or successful availability after a failed read. Recovery actions require current authority and source checks.

## Facts, context, and information

Use quiet icon-and-text facts below the measured entry for routine applicability and application timing. re:form owns their rendering, wrapping, tooltips, narration, and optional labeled-facts preference. Keep pending application and failure guidance on a separate persistent status line. Color or an icon supplements text; it does not replace the meaning. Derive compact facts and detailed information from the same catalog and captured editor/startup observations.

Keep these dimensions separate:

| Dimension                 | What it explains                                                                                                                                       |
| ------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Physical applicability    | Whether the adaptation runs on the client, server, or both installations. Common does not imply synchronized files.                                    |
| Editing context           | Whether the document edits local preferences, next-server defaults, or an authorized running world's policy. A world is not a third physical side.     |
| Application requirement   | Whether saved values need a live apply, resource reload, world reopen, process restart, or new world. Mixed or unverified timing must remain explicit. |
| Observed state            | The edited draft, last observed saved choice, loaded startup choice, and running selection. A saved choice awaiting restart is not effective yet.      |
| Availability and recovery | Missing dependencies, denied context or permission, failed operations, and the safe action actually available now.                                     |

Compat's multi-document configuration opens Home within persistent navigation. A sole-document surface may enter that document directly through the public initial-destination API; a redundant Home is not required. Keep the local workspace subtitle empty; guarded running-world destinations retain their context and permission checks. A local common file does not administer a remote server. Explain installation or world scope where it matters rather than repeating it above every group.

The Information action retains its detailed sidebar and compact shared-panel behavior. Short facts do not replace that disclosure. Put purpose in field help, routine applicability/timing in facts, and dependency decisions, related settings, exact identities, and recovery details in contextual information. Say each fact once. Inspection never saves, activates an adapter, or reads a file during rendering.

## Responsive composition and ownership

re:form owns shared controls, navigation, focus, review, conflict handling, and measured layout. Compat declares field purpose, grouping, complete domains, permissions, facts, and application semantics. Use the shared text/control columns when measured content fits; stack in reading order at narrow widths without reducing the font. Keep descriptions, controls, and their footers together. Title and navigation share an aligned baseline. Keep essential help visible, support keyboard operation and narration, and preserve the same owner and draft through reflow and disclosure.

Do not change a schema, field order, or runtime value to obtain a caption or layout. Do not add a second renderer, editor, or persistence path for an alias or auxiliary view. Match controls to the whole accepted domain, including precision, units, sentinels, and open endpoints. Friendly captions must preserve invalid or unknown input for repair. The [binding contract](configuration.md) owns definitions, storage, native callbacks, and shared owners.

## Choose controls and groups

Choose a control from the value's meaning and complete accepted domain. Use independent toggles for independent switches, choices for finite alternatives, numeric inputs for exact quantities, and the original collection or structural editor for compound data. Keep precision, units, open endpoints, and sentinels visible and valid; a slider or friendly caption does not redefine storage or validation.

Group by the player's task, system, and relevant application boundary. Keep provider names available for attribution and search without forcing the player to understand dependency architecture. Use a shared row or compound control only when the values have a real relationship, such as ordered endpoints or coordinated variants. Keep independently saved documents in explicit destinations beneath their task; shared task membership must not make the target of Save, Defaults, or Retry ambiguous. Similar types, nearby declarations, and available horizontal space are insufficient reasons. Independent budgets remain independent even inside one group.

Compose through public form and navigation APIs. Retain one original owner, draft, history, save route, and recovery path across aliases, disclosure, and auxiliary controls. Keep the actual parent, lifetime, active document, and focus through opening, closing, resize, and reflow. A focused scalar helper can borrow its existing control; complex structures and complete-document review retain their shared full editor. Verify affected invalid input, narrow/reflow, save/reopen, and recovery paths rather than relying on a successful mount or screenshot alone.

## Maintained documentation

Write reusable procedures against the checked-in properties, commands, and owning contracts. Keep versions where they specify an actual API floor, admission range, exact private hook, migration boundary, or historical observation. Keep exact executed artifacts and results in [verification](verification.md); published release history remains unchanged. Link to each fact's owner instead of repeating a release narrative throughout the guides.

Summarize current verification coverage and limits before linking original historical records at an immutable revision. Keep per-candidate transcripts in the task store instead of accumulating them in maintained guides.

Distinguish implemented behavior, proposed policy, source inspection, automated checks, native execution, visual observations, and user acceptance. A supported version window is an admission attempt, not proof that every binary or feature has been tested. Keep limitations useful and attributable. Remove filler, repeated cautions, implementation-first explanations, and private task vocabulary from routine copy.

These rules share the action, outcome, and recovery conventions in [Lootr: Styled's interface guide](https://github.com/inherent-design/lootr-styled/blob/main/docs/developers/interface.md). They apply to Compat's own semantics; sibling application behavior and release authority remain separate.
