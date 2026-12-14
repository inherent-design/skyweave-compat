package design.inherent.skyweavecompat.mixin.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Reuse native states for AP's complete property walk; keep its original callback and suppliers. */
@Pseudo
@Mixin(targets = "com.firemerald.additionalplacements.client.resources.APDynamicResources", remap = false)
abstract class AdditionalPlacementResourcesMixin {
    @Inject(method = "parseBlockstates", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void skyweave$reuseNativeStates(BlockState state, List<Property<?>> properties, int index,
            String prefix, BiConsumer<String, BlockState> output, CallbackInfo callback) {
        if (index != 0 || !properties.equals(new ArrayList<>(state.getProperties()))) return;
        for (var possible : state.getBlock().getStateDefinition().getPossibleStates()) {
            var path = new StringBuilder(prefix);
            for (var property : properties) path.append(skyweave$value(possible, property)).append('/');
            output.accept(path.append("model").toString(), possible);
        }
        callback.cancel();
    }

    private static <T extends Comparable<T>> String skyweave$value(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }
}
