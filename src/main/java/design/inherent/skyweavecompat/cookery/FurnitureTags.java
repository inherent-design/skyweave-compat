/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.cookery;

import java.util.Set;

/** Only Cookery 1.7's nine unregistered Quark furniture references are optional. */
public final class FurnitureTags {
    private static final Set<String> ENTRIES = Set.of(
            "kaleidoscope_cookery:kalc/quark/cook_stool_blossom",
            "kaleidoscope_cookery:kalc/quark/cook_stool_ancient",
            "kaleidoscope_cookery:kalc/quark/cook_stool_azalea",
            "kaleidoscope_cookery:kalc/quark/chair_blossom",
            "kaleidoscope_cookery:kalc/quark/chair_ancient",
            "kaleidoscope_cookery:kalc/quark/chair_azalea",
            "kaleidoscope_cookery:kalc/quark/table_blossom",
            "kaleidoscope_cookery:kalc/quark/table_ancient",
            "kaleidoscope_cookery:kalc/quark/table_azalea");

    public static boolean makeOptional(String sourcePack, String tag, String entry,
            boolean tagReference, boolean required, boolean quarkPresent) {
        return !quarkPresent && required && !tagReference
                && sourcePack.equals("mod/kaleidoscope_cookery")
                && (tag.equals("kaleidoscope_cookery:cookery_mod_items") || tag.equals("carryon:block_blacklist"))
                && ENTRIES.contains(entry);
    }

    private FurnitureTags() { }
}
