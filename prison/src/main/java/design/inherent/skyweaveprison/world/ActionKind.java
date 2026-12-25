/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

/** A saved position is necessary for all of these transitions. Removing a
 * block ends the chain, even if another block of the same type follows. */
enum ActionKind {
    NONE, PANEL, CRAFT, WORKBENCH, LOOM, SMITH, FURNACE, ANVIL, CHIPPED, DAMAGED, BARREL, LOOTR, CHEST, PERSONAL_CHEST, POT, PERSONAL_POT, SHULKER, PERSONAL_SHULKER;

    boolean storage() { return this==BARREL || this==LOOTR || this==CHEST || this==PERSONAL_CHEST || this==POT || this==PERSONAL_POT
            || this==SHULKER || this==PERSONAL_SHULKER; }

    boolean menu() { return this!=NONE && this!=PANEL; }

    boolean matchesPlan(ActionKind actual) {
        return this!=NONE && (actual==this
                || this==BARREL && actual==LOOTR || this==CHEST && actual==PERSONAL_CHEST || this==POT && actual==PERSONAL_POT
                || this==SHULKER && actual==PERSONAL_SHULKER
                || this==CRAFT && actual==WORKBENCH
                || this==ANVIL && (actual==CHIPPED || actual==DAMAGED));
    }

    enum Change { REPLACEMENT, CRAFT_USE, ANVIL_WEAR }

    // Called only across different blocks. An ordinary property update
    // does not replace a station, even when its native facing changes.
    boolean retains(ActionKind next,Change cause) {
        if (this==NONE) return false;
        if (this==CRAFT && next==WORKBENCH) return cause==Change.CRAFT_USE;
        if (this==WORKBENCH) return false;
        if (this==next || this==BARREL && next==LOOTR || this==CHEST && next==PERSONAL_CHEST || this==POT && next==PERSONAL_POT
                || this==SHULKER && next==PERSONAL_SHULKER) return true;
        return cause==Change.ANVIL_WEAR && (this==ANVIL && next==CHIPPED || this==CHIPPED && next==DAMAGED);
    }
}
