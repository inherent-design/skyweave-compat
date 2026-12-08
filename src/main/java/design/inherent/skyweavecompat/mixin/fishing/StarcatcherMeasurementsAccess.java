package design.inherent.skyweavecompat.mixin.fishing;

import com.wdiscute.starcatcher.fish.FishProperties;
import com.wdiscute.starcatcher.fish.SizeAndWeight;
import java.util.Map;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Read the actual native selected profile without removing it or rerolling a catch. */
@Mixin(targets = "com.pockyl.handson_fishing.compat.starcatcher.StarcatcherBridge", remap = false)
public interface StarcatcherMeasurementsAccess {
    @Accessor("ROLLED") static Map<ItemStack, FishProperties> skyweave$rolled() { throw new AssertionError(); }
    @Invoker("of") static FishProperties skyweave$profile(Level level, Item item) { throw new AssertionError(); }
    @Invoker("percentile") static float skyweave$grade(SizeAndWeight size, float grams) { throw new AssertionError(); }
}
