/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import com.diggydwarff.parachutist.WingsuitItem;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = WingsuitItem.class, remap = false)
public abstract class WingsuitItemTooltipMixin {
    @WrapOperation(method = "appendHoverText", at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z"),
            require = 3, allow = 3)
    private boolean skyweave$noCanopyInstruction(List<Component> lines, Object value, Operation<Boolean> original) {
        if (value instanceof Component component && component.getContents() instanceof TranslatableContents contents
                && contents.getKey().equals("tooltip.parachutist.wingsuit_chute")) return false;
        return original.call(lines, value);
    }
}
