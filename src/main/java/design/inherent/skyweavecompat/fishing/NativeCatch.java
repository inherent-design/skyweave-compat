package design.inherent.skyweavecompat.fishing;

import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Identity captured while the native eligible row is built; the factory still runs only when chosen. */
public record NativeCatch(String item, String provider, LocalCatchResolver.Budget budget,
        Supplier<ItemStack> original) implements Supplier<ItemStack> {
    public NativeCatch(Item item, String provider, LocalCatchResolver.Budget budget, Supplier<ItemStack> original) {
        this(BuiltInRegistries.ITEM.getKey(item).toString(), provider, budget, original);
    }
    @Override public ItemStack get() { return original.get(); }
}
