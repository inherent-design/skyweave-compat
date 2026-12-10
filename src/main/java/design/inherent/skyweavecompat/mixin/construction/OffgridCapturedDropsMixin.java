package design.inherent.skyweavecompat.mixin.construction;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.tazer.offgrid.world.EffectOffset;
import java.util.List;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Apply Offgrid's native drop translation to NeoForge's captured branch too. */
@Mixin(Block.class)
public abstract class OffgridCapturedDropsMixin {
    @WrapOperation(method = "popResource(Lnet/minecraft/world/level/Level;Ljava/util/function/Supplier;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z"))
    private static boolean skyweave$translateCapturedDrop(List<?> captured, Object value,
            Operation<Boolean> original, @Local(argsOnly = true) Level level) {
        // Offgrid already handles the other branch's direct Level.addFreshEntity call.
        // NeoForge captures first and spawns later, bypassing that native hook.
        if (value instanceof ItemEntity entity) {
            Vec3 offset = EffectOffset.at(level, entity.getX(), entity.getY(), entity.getZ());
            if (!offset.equals(Vec3.ZERO)) entity.setPos(entity.position().add(offset));
        }
        return original.call(captured, value);
    }
}
