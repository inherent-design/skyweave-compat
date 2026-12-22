package design.inherent.skyweavecompat.mixin;

import design.inherent.skyweavecompat.terrain.OreSlots;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(PlacementContext.class)
public abstract class OreSlotsMixin implements OreSlots {
    @Unique private int skyweave$oreSlot;
    @Override public int skyweave$nextOreSlot() { return skyweave$oreSlot++; }
}
