package design.inherent.skyweavecompat.mixin.client.fwa;

import design.inherent.skyweavecompat.client.fwa.JukeboxContents;
import design.inherent.skyweavecompat.client.fwa.JukeboxTransitions;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = JukeboxBlockEntity.class, remap = false)
abstract class JukeboxDataMixin implements JukeboxContents {
    @Unique private ItemStack skyweave$decodedSource = ItemStack.EMPTY;
    @Override public ItemStack skyweave$recordSource() { return skyweave$decodedSource; }
    @Override public void skyweave$recordSource(ItemStack source) { skyweave$decodedSource = source.copy(); }

    @Inject(method = "loadAdditional", at = @At("TAIL"), require = 1, allow = 1)
    private void skyweave$decodedRecord(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        var tile = (JukeboxBlockEntity) (Object) this;
        if (tile.getLevel() != null && !tile.getLevel().isClientSide) return;
        skyweave$recordSource(tag.contains("RecordItem", Tag.TAG_COMPOUND) ? tile.getTheItem() : ItemStack.EMPTY);
        JukeboxTransitions.dataReady(tile);
    }
}
