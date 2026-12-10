package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.client.CopycatDoorInterfaces;
import design.inherent.skyweavecompat.client.GlassMesh;
import design.inherent.skyweavecompat.client.GlassSurfaceContacts;
import design.inherent.skyweavecompat.clientprobe.ConstructionDoorMeshTrace;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = CopycatDoorInterfaces.class, remap = false)
abstract class ConstructionDoorFilterWitnessMixin {
    @WrapMethod(method = "removeCoveredCaps")
    private static List<GlassMesh.Face> filter(List<GlassMesh.Face> faces, CopycatDoorInterfaces.Snapshot pair,
            GlassSurfaceContacts contacts, Operation<List<GlassMesh.Face>> original) {
        var result = original.call(faces, pair, contacts);
        ConstructionDoorMeshTrace.filtered(faces, pair, result); return result;
    }
}
