package design.inherent.skyweavecompat;

import design.inherent.skyweavecompat.cookery.FurnitureTags;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FurnitureTagsTest {
    @Test void allNineObservedReferencesAreOptionalOnlyInTheTwoCookeryFiles() {
        for (String furniture : new String[]{"cook_stool", "chair", "table"})
            for (String wood : new String[]{"blossom", "ancient", "azalea"})
                for (String tag : new String[]{"kaleidoscope_cookery:cookery_mod_items", "carryon:block_blacklist"}) {
                    String id = "kaleidoscope_cookery:kalc/quark/" + furniture + "_" + wood;
                    assertTrue(FurnitureTags.makeOptional("mod/kaleidoscope_cookery", tag, id, false, true, false));
                    assertFalse(FurnitureTags.makeOptional("mod/kaleidoscope_cookery", tag, id, false, true, true));
                    assertFalse(FurnitureTags.makeOptional("mod/other", tag, id, false, true, false));
                    assertFalse(FurnitureTags.makeOptional("mod/kaleidoscope_cookery", "other:tag", id, false, true, false));
                    assertFalse(FurnitureTags.makeOptional("mod/kaleidoscope_cookery", tag, id, true, true, false));
                    assertFalse(FurnitureTags.makeOptional("mod/kaleidoscope_cookery", tag, id, false, false, false));
                }
    }

    @Test void ordinaryAndUnknownFurnitureStillRequireNativeResolution() {
        for (String id : new String[]{"minecraft:spawner", "kaleidoscope_cookery:pot",
                "kaleidoscope_cookery:table_oak", "kaleidoscope_cookery:kalc/quark/chair_future"})
            assertFalse(FurnitureTags.makeOptional("mod/kaleidoscope_cookery", "carryon:block_blacklist", id, false, true, false));
    }
}
