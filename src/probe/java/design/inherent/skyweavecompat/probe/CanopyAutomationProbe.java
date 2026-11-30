/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.parachutist.CanopyModule;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/** Original vanilla Crafter transaction; trigger timing and published item pickup are separate consumers. */
final class CanopyAutomationProbe {
    private final MinecraftServer server;
    private final BlockPos pos = new BlockPos(32, 80, 0);
    private final JsonArray rows = new JsonArray();
    private CanopyAutomationProbe(MinecraftServer server) { this.server = server; }

    static JsonObject run(MinecraftServer server, JsonObject parent) throws Exception {
        var probe = new CanopyAutomationProbe(server);
        var report = new JsonObject(); report.addProperty("passed", false); report.add("cases", probe.rows); parent.add("nativeAutomation", report);
        var level = server.overworld();
        level.setBlockAndUpdate(probe.pos, Blocks.CRAFTER.defaultBlockState());
        var arranged = (CrafterBlockEntity) level.getBlockEntity(probe.pos);
        var oversized = item("parachutist:parachute"); oversized.setCount(3); arranged.setItem(0, oversized.copy());
        var setup = new JsonObject(); setup.addProperty("offered", 3); setup.addProperty("itemMax", oversized.getMaxStackSize());
        setup.addProperty("stored", arranged.getItem(0).getCount()); report.add("nativeArrangementLimit", setup);
        check(arranged.getItem(0).getCount() == Math.min(3, oversized.getMaxStackSize()) && oversized.getCount() == 3, "Native arrangement limit/caller control");
        arranged.clearContent();
        for (String name : java.util.stream.Stream.concat(java.util.stream.Stream.of("parachute"),
                java.util.Arrays.stream(net.minecraft.world.item.DyeColor.values()).map(color -> color.getName() + "_parachute")).toList()) {
            var canopy = item("parachutist:" + name); canopy.setCount(Math.min(3, canopy.getMaxStackSize()));
            canopy.set(DataComponents.CUSTOM_NAME, Component.literal("Automated " + name));
            var blank = item("travelersbackpack:blank_upgrade"); blank.setCount(Math.min(5, blank.getMaxStackSize()));
            blank.set(DataComponents.CUSTOM_NAME, Component.literal("Automated blank"));
            var module = CanopyModule.create(canopy, blank);
            probe.craft("combine-" + name, List.of(canopy, blank),
                    List.of(canopy.copyWithCount(canopy.getCount() - 1), blank.copyWithCount(blank.getCount() - 1)), List.of(module), false);
            probe.craft("recover-" + name, List.of(module), List.of(), List.of(blank.copyWithCount(1), canopy.copyWithCount(1)), false);
        }
        var canopy = item("parachutist:red_parachute"); var blank = item("travelersbackpack:blank_upgrade");
        var dyeInput = net.minecraft.world.item.crafting.CraftingInput.of(3, 1,
                List.of(canopy, new ItemStack(Items.YELLOW_DYE), new ItemStack(Items.BLUE_DYE)));
        var painted = server.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, dyeInput, server.overworld()).orElseThrow()
                .value().assemble(dyeInput, server.registryAccess());
        check(com.diggydwarff.parachutist.FabricData.painted(painted), "Missing native automated pattern");
        var paintedModule = CanopyModule.create(painted, blank);
        probe.craft("patterned-combine", List.of(painted, blank), List.of(), List.of(paintedModule), false);
        probe.craft("patterned-recover", List.of(paintedModule), List.of(), List.of(blank, painted), false);
        var module = CanopyModule.create(canopy, blank);
        probe.craft("full-output-combine", List.of(canopy, blank), List.of(), List.of(module), true);
        probe.craft("full-output-recover", List.of(module), List.of(), List.of(blank, canopy), true);
        for (var input : List.of(List.of(new ItemStack(CanopyModule.item())), List.of(module, module.copy()),
                List.of(canopy, blank, new ItemStack(Items.STONE))))
            probe.craft("invalid-" + probe.rows.size(), input, input, List.of(), false);
        report.addProperty("passed", true);
        report.addProperty("scope", "Actual placed vanilla Crafter inventory, recipe lookup, native protected dispenseFrom transaction, barrel insertion and captured full-output item-spawn requests. Arranged inputs; no natural redstone trigger/cadence, item pickup, Create machine or fake-player claim.");
        return report;
    }

    private void craft(String name, List<ItemStack> input, List<ItemStack> remaining, List<ItemStack> expected, boolean full) throws Exception {
        var level = server.overworld();
        if (level.getBlockEntity(pos) instanceof CrafterBlockEntity old) old.clearContent();
        level.removeBlock(pos, false); level.setBlockAndUpdate(pos, Blocks.CRAFTER.defaultBlockState());
        var crafter = (CrafterBlockEntity) level.getBlockEntity(pos);
        for (int i = 0; i < input.size(); i++) {
            crafter.setItem(i, input.get(i).copy());
            check(ItemStack.matches(crafter.getItem(i), input.get(i)), name + " fixture input exceeds native slot limit");
        }
        var front = pos.relative(level.getBlockState(pos).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.ORIENTATION).front());
        if (level.getBlockEntity(front) instanceof BarrelBlockEntity old) old.clearContent();
        level.removeBlock(front, false); level.setBlockAndUpdate(front, Blocks.BARREL.defaultBlockState());
        var barrel = (BarrelBlockEntity) level.getBlockEntity(front);
        if (full) for (int i = 0; i < barrel.getContainerSize(); i++) barrel.setItem(i, new ItemStack(Items.STONE, 64));
        var beforeOutput = barrel.saveWithoutMetadata(level.registryAccess());
        var drops = new ArrayList<ItemStack>();
        Consumer<EntityJoinLevelEvent> observer = event -> {
            if (event.getLevel() == level && event.getEntity() instanceof ItemEntity item
                    && item.position().distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos)) < 9) {
                drops.add(item.getItem().copy()); event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(observer);
        try {
            var method = CrafterBlock.class.getDeclaredMethod("dispenseFrom", net.minecraft.world.level.block.state.BlockState.class,
                    net.minecraft.server.level.ServerLevel.class, BlockPos.class);
            method.setAccessible(true); method.invoke(Blocks.CRAFTER, level.getBlockState(pos), level, pos);
        } finally { NeoForge.EVENT_BUS.unregister(observer); }
        for (int i = 0; i < 9; i++) check(ItemStack.matches(crafter.getItem(i), i < remaining.size() ? remaining.get(i) : ItemStack.EMPTY), name + " source slot" + i);
        var actual = new ArrayList<ItemStack>();
        if (!full) {
            for (int i = 0; i < barrel.getContainerSize(); i++) if (!barrel.getItem(i).isEmpty()) actual.add(barrel.getItem(i).copy());
        } else check(beforeOutput.equals(barrel.saveWithoutMetadata(level.registryAccess())), name + " changed full output");
        if (full) actual.addAll(drops); else check(drops.isEmpty(), name + " dropped an insertable result");
        check(actual.size() == expected.size(), name + " output cardinality");
        for (int i = 0; i < expected.size(); i++) check(ItemStack.matches(actual.get(i), expected.get(i)), name + " output component custody" + i);
        var row = new JsonObject(); row.addProperty("case", name); row.addProperty("fullOutput", full); row.addProperty("passed", true); rows.add(row);
    }
    private static ItemStack item(String id) {
        var value = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)); check(value != Items.AIR, "Missing automation input " + id); return new ItemStack(value);
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
