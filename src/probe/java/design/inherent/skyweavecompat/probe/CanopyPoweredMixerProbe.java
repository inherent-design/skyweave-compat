/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.simibubi.create.content.kinetics.mixer.MechanicalMixerBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import design.inherent.skyweavecompat.parachutist.CanopyModule;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

/** Actual block ticks and kinetic propagation; never calls mixer ticks or recipe application. */
final class CanopyPoweredMixerProbe {
    private final MinecraftServer server;
    private final ServerLevel level;
    private final BlockPos base = new BlockPos(48, 80, 8);
    private final Consumer<ServerTickEvent.Post> ticker;
    private final JsonObject report = new JsonObject();
    private final JsonArray cases = new JsonArray();
    private BasinBlockEntity basin;
    private MechanicalMixerBlockEntity mixer;
    private CreativeMotorBlockEntity motor;
    private IItemHandlerModifiable input, output;
    private final List<ItemStack> offers = new ArrayList<>();
    private ItemStack expected = ItemStack.EMPTY;
    private boolean ownedTicket, configured, awaitingRetraction;
    private int current = -1, started, runningSamples, totalTicks;

    private CanopyPoweredMixerProbe(MinecraftServer server) {
        this.server = server;
        level = server.overworld();
        ticker = event -> { if (event.getServer() == this.server) tick(); };
        report.add("cases", cases);
    }

    static void install() {
        check(FMLEnvironment.dist.isDedicatedServer(), "Owned dedicated canopy fixture required");
        check(Files.isRegularFile(FMLPaths.GAMEDIR.get().resolve(".canopy-powered-fixture")), "Missing owned fixture marker");
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
            var probe = new CanopyPoweredMixerProbe(event.getServer());
            try {
                probe.setup();
                NeoForge.EVENT_BUS.addListener(probe.ticker);
            } catch (Throwable failure) {
                probe.finish(failure);
            }
        });
    }

    private void setup() {
        var chunk = new ChunkPos(base);
        check(!level.getForcedChunks().contains(chunk.toLong()), "Fixture chunk already owned");
        ownedTicket = level.setChunkForced(chunk.x, chunk.z, true);
        check(ownedTicket, "Could not acquire fixture ticket");
        for (int x = 0; x <= 1; x++) for (int y = -1; y <= 3; y++)
            check(level.getBlockState(base.offset(x, y, 0)).isAir(), "Fixture would replace existing blocks");
        level.setBlockAndUpdate(base.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(base, block("create:basin").defaultBlockState());
        level.setBlockAndUpdate(base.above(2), block("create:mechanical_mixer").defaultBlockState());
        level.setBlockAndUpdate(base.east().above(2), block("create:cogwheel").defaultBlockState()
                .setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        level.setBlockAndUpdate(base.east().above(3), block("create:creative_motor").defaultBlockState()
                .setValue(BlockStateProperties.FACING, Direction.DOWN));
        check(level.getBlockEntity(base) instanceof BasinBlockEntity, "Native basin missing");
        check(level.getBlockEntity(base.above(2)) instanceof MechanicalMixerBlockEntity, "Native mixer missing");
        check(level.getBlockEntity(base.east().above(3)) instanceof CreativeMotorBlockEntity, "Native motor missing");
        basin = (BasinBlockEntity) level.getBlockEntity(base);
        mixer = (MechanicalMixerBlockEntity) level.getBlockEntity(base.above(2));
        motor = (CreativeMotorBlockEntity) level.getBlockEntity(base.east().above(3));
        input = basin.getInputInventory();
        output = basin.getOutputInventory();
        started = server.getTickCount();
    }

    private void tick() {
        try {
            totalTicks++;
            int elapsed = server.getTickCount() - started;
            check(totalTicks < 1600, "Bounded powered canopy fixture expired");
            if (!configured) {
                check(elapsed < 100, "Native kinetic network did not reach mixer speed");
                if (!level.shouldTickBlocksAt(ChunkPos.asLong(base)) || motor.generatedSpeed == null) return;
                // Configure the original power source, not the mixer or its processing state.
                motor.generatedSpeed.setValue(64);
                if (Math.abs(mixer.getSpeed()) < 32) return;
                configured = true;
                report.addProperty("nativeMotorRpm", motor.getGeneratedSpeed());
                report.addProperty("nativeMixerRpm", mixer.getSpeed());
                beginCase(0);
                return;
            }
            check(Math.abs(mixer.getSpeed()) >= 32, "Mixer lost native kinetic supply");
            if (mixer.running) runningSamples++;
            check(elapsed < 320, "Native mixer did not complete case " + current);
            if (awaitingRetraction) {
                assertResult();
                if (mixer.running) return;
                recordCase(elapsed);
                if (current == 3) finish(null);
                else beginCase(current + 1);
                return;
            }
            if (current == 2) {
                assertFullOutputRefusal();
                if (elapsed < 120) return;
                recordCase(elapsed);
                beginCase(3);
            } else if (!nonempty(output).isEmpty()) {
                check(runningSamples > 0, "Output appeared without observed native mixer processing");
                assertResult();
                awaitingRetraction = true;
            }
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void beginCase(int index) {
        check(!mixer.running, "Cannot replace inputs during native processing");
        current = index;
        started = server.getTickCount();
        runningSamples = 0;
        awaitingRetraction = false;
        clear(input); clear(output); offers.clear();
        if (index == 3) {
            var recipe = server.getRecipeManager().byKey(ResourceLocation.parse("minecraft:fire_charge")).orElseThrow().value();
            for (var ingredient : recipe.getIngredients()) offers.add(ingredient.getItems()[0].copyWithCount(1));
            expected = recipe.getResultItem(server.registryAccess()).copy();
        } else {
            var canopy = item(index == 0 ? "parachutist:parachute" : "parachutist:red_parachute");
            var blank = item("travelersbackpack:blank_upgrade"); blank.setCount(3);
            if (index != 0) {
                canopy.set(DataComponents.CUSTOM_NAME, Component.literal("Powered red canopy"));
                blank.set(DataComponents.CUSTOM_NAME, Component.literal("Powered blank"));
            }
            offers.add(canopy); offers.add(blank);
            expected = CanopyModule.create(canopy, blank.copyWithCount(1));
            if (index == 2) for (int i = 0; i < output.getSlots(); i++) output.setStackInSlot(i, new ItemStack(Items.STONE, 64));
        }
        for (int i = 0; i < offers.size(); i++) input.setStackInSlot(i, offers.get(i).copy());
        report.addProperty("activeCase", current);
    }

    private void assertResult() {
        var actual = nonempty(output);
        check(actual.size() == 1 && ItemStack.matches(actual.getFirst(), expected), "Powered output lost count/components: " + current);
        for (int i = 0; i < input.getSlots(); i++) {
            var remaining = current != 3 && i == 1 ? offers.get(1).copyWithCount(2) : ItemStack.EMPTY;
            check(ItemStack.matches(input.getStackInSlot(i), remaining), "Powered ingredient debit differs: " + current + "/" + i);
        }
    }

    private void assertFullOutputRefusal() {
        for (int i = 0; i < input.getSlots(); i++)
            check(ItemStack.matches(input.getStackInSlot(i), i < offers.size() ? offers.get(i) : ItemStack.EMPTY), "Full output debited input");
        for (int i = 0; i < output.getSlots(); i++)
            check(ItemStack.matches(output.getStackInSlot(i), new ItemStack(Items.STONE, 64)), "Full output changed");
        check(!mixer.running, "Full output began native processing");
    }

    private void recordCase(int elapsed) {
        var row = new JsonObject();
        row.addProperty("case", List.of("plain", "named-components", "full-output-refusal", "foreign-fire-charge").get(current));
        row.addProperty("serverTicks", elapsed);
        row.addProperty("nativeRunningSamples", runningSamples);
        row.addProperty("expectedOutput", expected.saveOptional(level.registryAccess()).toString());
        row.addProperty("exactNativeInventories", true);
        cases.add(row);
    }

    private void finish(Throwable failure) {
        NeoForge.EVENT_BUS.unregister(ticker);
        if (ownedTicket) {
            var chunk = new ChunkPos(base);
            level.setChunkForced(chunk.x, chunk.z, false);
            report.addProperty("fixtureTicketReleased", !level.getForcedChunks().contains(chunk.toLong()));
        }
        report.addProperty("passed", failure == null);
        report.addProperty("nativeServerTicksObserved", totalTicks);
        report.addProperty("scope", "Owned flat dedicated world; original CreativeMotor setting, cogwheel network, scheduled mixer/basin ticks and exact item custody. Arranged inputs; no player acquisition, mechanical-crafter chain, client/TCP or moving-machine claim.");
        if (failure != null) { report.addProperty("error", failure.toString()); failure.printStackTrace(); }
        try { Files.writeString(FMLPaths.GAMEDIR.get().resolve("canopy-powered-proof.json"), report.toString()); }
        catch (Exception error) { throw new IllegalStateException(error); }
    }

    private static List<ItemStack> nonempty(IItemHandlerModifiable inventory) {
        var result = new ArrayList<ItemStack>();
        for (int i = 0; i < inventory.getSlots(); i++) if (!inventory.getStackInSlot(i).isEmpty()) result.add(inventory.getStackInSlot(i).copy());
        return result;
    }
    private static void clear(IItemHandlerModifiable inventory) {
        for (int i = 0; i < inventory.getSlots(); i++) inventory.setStackInSlot(i, ItemStack.EMPTY);
    }
    private static net.minecraft.world.level.block.Block block(String id) {
        var value = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)); check(value != Blocks.AIR, "Missing block " + id); return value;
    }
    private static ItemStack item(String id) {
        var value = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)); check(value != Items.AIR, "Missing item " + id); return new ItemStack(value);
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
