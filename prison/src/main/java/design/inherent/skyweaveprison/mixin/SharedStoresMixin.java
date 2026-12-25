/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.mixin;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Exclude only C16 shared supplies from automatic conversion. Keep older tables and player config intact. */
@Pseudo
@Mixin(targets="noobanidus.mods.lootr.neoforge.config.ConfigManager",remap=false)
abstract class SharedStoresMixin {
    @Inject(method="isLootTableBlacklisted",at=@At("HEAD"),cancellable=true)
    private static void prison$shared(ResourceKey<LootTable> key,CallbackInfoReturnable<Boolean> result) {
        if (key==null || !key.location().getNamespace().equals("skyweave_prison")) return;
        var path=key.location().getPath();
        if (path.startsWith("reserves/") && (path.endsWith("_0") || path.endsWith("_1")))
            result.setReturnValue(true);
    }
}
