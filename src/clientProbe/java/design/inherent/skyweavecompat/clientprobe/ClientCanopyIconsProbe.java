/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import com.diggydwarff.parachutist.*;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.*;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Title-only native model/color/reload check; no gameplay or world writes. */
final class ClientCanopyIconsProbe {
    private final Minecraft mc = Minecraft.getInstance();
    private final Path root = FMLPaths.GAMEDIR.get();
    private final JsonObject report = new JsonObject();
    private final List<ItemStack> stacks = new ArrayList<>();
    private int ticks, epoch, frames;
    private boolean reloading, shot;
    private volatile boolean captured;
    private final boolean enabled;
    ClientCanopyIconsProbe() {
        try {
            var marker = JsonParser.parseString(Files.readString(root.resolve("canopy-icons-fixture.json"))).getAsJsonObject();
            check(marker.get("owner").getAsString().equals("skyweave-canopy-icons"), "Missing owned marker");
            enabled = marker.get("enabled").getAsBoolean();
            check(enabled == OptionalIntegrations.enabled(Feature.PARACHUTIST_EQUIPMENT), "Wrong equipment admission");
            var loaded = net.neoforged.fml.ModList.get().getModFileById("skyweave_compat").getFile().getFilePath();
            check(java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(loaded)))
                    .equals(marker.get("productSha256").getAsString()), "Wrong loaded product");
            report.add("marker", marker);
        } catch (Exception e) { throw new IllegalStateException(e); }
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
    }
    private void tick() {
        try {
            check(++ticks < 1200, "Icon check timeout");
            if (mc.getOverlay() != null || reloading) return;
            if (epoch == 0 && !(mc.screen instanceof TitleScreen)) return;
            if (epoch == 0 || epoch == 1 && frames >= 8) {
                observe();
                if (epoch++ == 0) {
                    mc.setScreen(new Screen(Component.literal("Canopy Assembly placeholders")) {
                        @Override public void render(GuiGraphics graphics, int x, int y, float delta) {
                            graphics.fill(0, 0, width, height, 0xff303030);
                            graphics.drawCenteredString(font, title, width / 2, 24, 0xffffffff);
                            for (int i = 0; i < stacks.size(); i++) graphics.renderItem(stacks.get(i), 32 + i % 9 * 28, 60 + i / 9 * 32);
                            frames++;
                        }
                    });
                    reloading = true;
                    mc.reloadResourcePacks().whenComplete((unused, error) -> mc.execute(() -> {
                        if (error != null) { fail(error); return; }
                        frames = 0; reloading = false;
                    }));
                    return;
                }
            }
            if (epoch == 2 && frames > 12 && !shot) {
                shot = true;
                net.minecraft.client.Screenshot.grab(root.toFile(), "canopy-icons.png", mc.getMainRenderTarget(), message -> {
                    if (!(message.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t)
                            || !t.getKey().equals("screenshot.success")) report.addProperty("captureError", message.getString());
                    captured = true;
                });
            }
            if (captured && frames > 16) {
                check(!report.has("captureError"), "Native capture failed");
                report.addProperty("passed", true); finish();
            }
        } catch (Throwable e) { fail(e); }
    }
    private void observe() {
        String pack = "skyweave_compat/canopy-assembly-icons";
        check(mc.getResourcePackRepository().getSelectedIds().contains(pack) == enabled, "Wrong actual icon pack selection");
        if (enabled) check(mc.getResourceManager().getResource(ResourceLocation.parse("create_skyweave:models/item/canopy_assembly.json"))
                .orElseThrow().sourcePackId().equals(pack), "Wrong effective model source");
        stacks.clear();
        var names = new ArrayList<String>(); names.add("parachute");
        for (DyeColor color : DyeColor.values()) names.add(color.getName() + "_parachute");
        for (String name : names) stacks.add(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:" + name))));
        var patterned = stacks.get(0).copy();
        FabricData.pattern(patterned, new DyePattern(new int[]{0xff0000, 0x00ff00, 0x0000ff, 0xffffff, 0, 0xffff00, 0x00ffff, 0xff00ff, 0xff8800}));
        stacks.add(patterned);
        var rows = new JsonArray();
        for (var stack : stacks) {
            var model = mc.getItemRenderer().getModel(stack, null, null, 0);
            check(model != mc.getModelManager().getMissingModel(), "Missing item model");
            var quads = model.getQuads(null, null, RandomSource.create(0));
            var indices = new HashSet<Integer>();
            for (var quad : quads) if (quad.isTinted()) indices.add(quad.getTintIndex());
            if (enabled) { check(indices.size() == 256 && quads.size() == 1536, "Square geometry incomplete: " + quads.size() + " quads, " + indices.size() + " indices"); }
            for (int i : indices) check(mc.getItemColors().getColor(stack, i) == FabricData.itemColor(stack, i), "Native dye/pattern changed");
            var row = new JsonObject(); row.addProperty("id", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
            row.addProperty("patterned", FabricData.painted(stack)); row.addProperty("quads", quads.size()); row.addProperty("tintIndices", indices.size()); rows.add(row);
        }
        report.add("epoch" + epoch, rows);
        report.addProperty("worldAbsent", mc.level == null && mc.getSingleplayerServer() == null);
    }
    private void fail(Throwable e) { e.printStackTrace(); report.addProperty("passed", false); report.addProperty("error", e.toString()); finish(); }
    private void finish() {
        ticks = -100000;
        try { Files.writeString(root.resolve("canopy-icons-result.json"), new GsonBuilder().setPrettyPrinting().create().toJson(report)); }
        catch (Exception e) { throw new IllegalStateException(e); }
        mc.stop();
    }
    private static void check(boolean ok, String message) { if (!ok) throw new IllegalStateException(message); }
}
