package design.inherent.skyweavecompat.mixin.fishing;

import com.pockyl.handson_fishing.compat.CatchPool;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = CatchPool.class, remap = false)
public interface CatchPoolAccess {
    @Accessor("results") List<Supplier<ItemStack>> skyweave$results();
    @Accessor("weights") List<Double> skyweave$weights();
}
