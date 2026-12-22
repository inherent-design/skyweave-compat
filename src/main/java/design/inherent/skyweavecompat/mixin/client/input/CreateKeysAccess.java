package design.inherent.skyweavecompat.mixin.client.input;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "com.simibubi.create.AllKeys", remap = false)
public interface CreateKeysAccess {
    @Accessor("keybind") KeyMapping skyweave$mapping();
}
