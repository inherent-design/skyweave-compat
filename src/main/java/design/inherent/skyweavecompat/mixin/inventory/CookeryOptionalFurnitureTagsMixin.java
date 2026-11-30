/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.inventory;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import design.inherent.skyweavecompat.cookery.FurnitureTags;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagLoader;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Preserve the original merged tag and every other provider's contribution. */
@Mixin(TagLoader.class)
abstract class CookeryOptionalFurnitureTagsMixin {
    @ModifyExpressionValue(method = "load", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/tags/TagFile;entries()Ljava/util/List;"), require = 1, allow = 1)
    private List<TagEntry> skyweave$optionalFurniture(List<TagEntry> entries,
            @Local Resource resource, @Local(ordinal = 1) ResourceLocation tagId) {
        if (!resource.sourcePackId().equals("mod/kaleidoscope_cookery")) return entries;
        boolean quarkPresent = ModList.get().isLoaded("quark");
        List<TagEntry> adjusted = null;
        for (int i = 0; i < entries.size(); i++) {
            var entry = entries.get(i);
            if (FurnitureTags.makeOptional(resource.sourcePackId(), tagId.toString(), entry.getId().toString(),
                    entry.isTag(), entry.isRequired(), quarkPresent)) {
                if (adjusted == null) adjusted = new ArrayList<>(entries);
                adjusted.set(i, TagEntry.optionalElement(entry.getId()));
            }
        }
        return adjusted == null ? entries : List.copyOf(adjusted);
    }
}
