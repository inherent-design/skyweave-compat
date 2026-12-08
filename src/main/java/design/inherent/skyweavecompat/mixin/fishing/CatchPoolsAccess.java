package design.inherent.skyweavecompat.mixin.fishing;

import com.pockyl.handson_fishing.compat.CatchPool;
import java.util.function.Supplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "com.pockyl.handson_fishing.tackle.CatchRoll$Pools", remap = false)
public interface CatchPoolsAccess {
    @Accessor("tide") Supplier<CatchPool> skyweave$tide();
    @Accessor("tideVoid") Supplier<CatchPool> skyweave$tideVoid();
    @Accessor("starcatcher") Supplier<CatchPool> skyweave$starcatcher();
}
