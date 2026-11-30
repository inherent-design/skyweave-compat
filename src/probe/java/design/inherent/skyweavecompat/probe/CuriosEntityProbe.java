/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import top.theillusivec4.curios.common.data.CuriosEntityManager;
import top.theillusivec4.curios.common.data.CuriosSlotManager;

/** The probe JAR owns the two slot assignments and entity tag; no production or personal data. */
final class CuriosEntityProbe {
    static JsonObject run(MinecraftServer server) {
        var registry = server.registryAccess().registryOrThrow(Registries.ENTITY_TYPE);
        var subjects = registry.getTag(TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.parse("skyweave_probe:curio_subjects"))).orElseThrow();
        check(subjects.contains(registry.wrapAsHolder(EntityType.ZOMBIE))
                && !subjects.contains(registry.wrapAsHolder(EntityType.SKELETON)), "Native entity tag fixture differs");
        check(CuriosSlotManager.SERVER.getSlot("portfolio8_tag").isPresent()
                && CuriosSlotManager.SERVER.getSlot("portfolio8_direct").isPresent(), "Native slot definitions absent");
        var manager = CuriosEntityManager.SERVER;
        boolean tagged = manager.getEntitySlots(EntityType.ZOMBIE).containsKey("portfolio8_tag");
        boolean direct = manager.getEntitySlots(EntityType.SKELETON).containsKey("portfolio8_direct");
        boolean expected = !OptionalIntegrations.loaded("accessories_compat_layer")
                || OptionalIntegrations.enabled(Feature.ACCESSORIES_CURIOS_BINDINGS);
        check(direct, "Native direct entity assignment missing");
        check(tagged == expected, "Native tagged entity assignment differs from selected original/repaired control");
        check(!manager.getEntitySlots(EntityType.SKELETON).containsKey("portfolio8_tag")
                && !manager.getEntitySlots(EntityType.ZOMBIE).containsKey("portfolio8_direct"), "Foreign entity gained slot");
        var out = new JsonObject(); out.addProperty("nativeTagResolved", true);
        out.addProperty("directAssignment", direct); out.addProperty("taggedAssignment", tagged);
        out.addProperty("bridgeEnabled", OptionalIntegrations.enabled(Feature.ACCESSORIES_CURIOS_BINDINGS));
        out.addProperty("foreignAssignmentsAbsent", true); out.addProperty("passed", true);
        return out;
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
