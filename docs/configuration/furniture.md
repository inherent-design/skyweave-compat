# Furniture restrictions

[Configuration overview](../configuration.md)

Compat lets a modpack restrict selected Refurbished Furniture items, blocks, and electrical machinery without deleting their saved contents. The `refurbished_furniture.content_policy` startup switch defaults on for the supported provider. Restrictions come from pack data; enabling the switch alone does not select items to restrict.

## Use the selected pack policy

Restart the client and server after changing the startup switch. Keep the same policy resources on both sides so placement, item use, and creative-menu visibility agree.

Restricted items cannot perform their normal use actions or be placed, and they are removed from creative menus. Existing restricted container blocks keep their contents-recovery menu. Their items, block entities, and stored components are not converted or replaced.

A policy that disables the electricity generator also stops the native electricity-network path. Restricted machinery does not tick its normal processing, and existing powered or lit state is cleared when the loaded block is processed. There is no replacement Power Grid bridge. Do not infer a new production recipe from an item that remains visible in an old inventory.

Recipe availability is separate pack data. Turning the runtime switch off does not restore recipes removed by a data pack or remove restrictions supplied by another mod. Review your pack's recipe and content policy before changing it.

## Author or recover a policy

Pack authors select item and block IDs through the `skyweave_compat:disabled_furniture_items` and `skyweave_compat:disabled_furniture_blocks` tags. Keep those selections with their recipe/viewer changes. An empty or absent selection preserves ordinary furniture behavior.

If a restriction is unexpected, check the startup switch and the winning tag data before replacing settings. Preserve the original block and inventory while inspecting it; this adaptation cannot recover contents lost before it was installed. [The developer contract](../developers/construction.md) describes the hooks and their verification boundaries.
