package design.inherent.skyweavecompat.mixin.client.cape;

import java.util.Map;
import java.util.UUID;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(targets = "strm.touchnmotion.cape.CapeAndElytra", remap = false)
public interface TouchCapeStateAccess {
    @Accessor("CARRIED")
    static Map<UUID, ?> skyweave$entries() { throw new AssertionError("Native cape cache accessor was not applied"); }

    @Invoker("carried")
    static Matrix4f skyweave$current(UUID actor) { throw new AssertionError("Native cape expiry accessor was not applied"); }
}
