/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;

/** Original registered item capabilities; deliberately has no Accessories API dependency. */
final class ParachutistCurioContextProbe {
    static JsonObject run(MinecraftServer server, boolean repaired) {
        var result = new JsonObject(); var cases = new JsonArray(); result.add("cases", cases);
        var player = FakePlayerFactory.getMinecraft(server.overworld());
        var ids = java.util.stream.Stream.concat(java.util.stream.Stream.of("wingsuit"),
                java.util.Arrays.stream(DyeColor.values()).map(color -> color.getName() + "_wingsuit")).toList();
        for (String name : ids) {
            var item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("parachutist", name));
            check(item != Items.AIR, "Missing native wingsuit variant");
            var curio = CuriosApi.getCurio(item.getDefaultInstance()).orElseThrow();
            var body = new SlotContext("body", player, 0, false, true);
            var back = new SlotContext("back", player, 0, false, true);
            var cosmetic = new SlotContext("body", player, 0, true, true);
            check(curio.canEquip(body) && !curio.canEquip(back), "Native Body-only admission changed");
            check(curio.canEquipFromUse(body) && !curio.canEquipFromUse(back) && !curio.canEquipFromUse(cosmetic),
                    "Native non-null slot/cosmetic use checks changed");
            boolean allowed = false, threw = false;
            try { allowed = curio.canEquipFromUse(null); } catch (NullPointerException originalFailure) { threw = true; }
            check(allowed == repaired && threw != repaired, "Native preliminary context result differs");
            var row = new JsonObject(); row.addProperty("item", name); row.addProperty("nullAllowed", allowed);
            row.addProperty("nullThrew", threw); row.addProperty("bodyOnlyAndCosmeticChecksPreserved", true); cases.add(row);
        }
        result.addProperty("scope", "All17 original registered Curios item capabilities and actual SlotContexts; no Accessories classes required, no GUI/equip mutation/transport claim");
        result.addProperty("passed", true); return result;
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
