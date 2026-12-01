package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.simibubi.create.content.redstone.DirectedDirectionalBlock;
import java.nio.file.Files;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Native Connected capability transactions and rotated block-entity save/load. */
final class ConnectedInventoryProbe {
    private final MinecraftServer server;
    private final ServerLevel level;
    private final BlockPos base = new BlockPos(48, 80, 8);
    private final Consumer<ServerTickEvent.Post> ticker;
    private final JsonObject report = new JsonObject();
    private final JsonArray rows = new JsonArray();
    private BlockState state;
    private Direction negative, positive;
    private CompoundTag saved;
    private boolean ticket;
    private int test, phase, elapsed, total;

    private ConnectedInventoryProbe(MinecraftServer server) {
        this.server = server;
        level = server.overworld();
        ticker = e -> { if (e.getServer() == this.server) tick(); };
        report.add("cases", rows);
    }

    static void install() {
        check(FMLEnvironment.dist.isDedicatedServer(), "Dedicated fixture required");
        check(Files.isRegularFile(FMLPaths.GAMEDIR.get().resolve(".connected-inventory-fixture")), "Missing fixture marker");
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
            var fixture = new ConnectedInventoryProbe(event.getServer());
            try {
                var chunk = new ChunkPos(fixture.base);
                check(!fixture.level.getForcedChunks().contains(chunk.toLong()), "Fixture ticket already owned");
                fixture.ticket = fixture.level.setChunkForced(chunk.x, chunk.z, true);
                check(fixture.ticket, "Fixture chunk ticket refused");
                fixture.setup();
                NeoForge.EVENT_BUS.addListener(fixture.ticker);
            } catch (Throwable failure) { fixture.finish(failure); }
        });
    }

    private void setup() throws Exception {
        String id = test < 2 ? "inventory_access_port" : "inventory_bridge";
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create_connected:" + id));
        check(block != Blocks.AIR, "Selected Connected block absent: " + id);
        state = block.defaultBlockState().rotate(test % 2 == 0 ? Rotation.NONE : Rotation.CLOCKWISE_90);
        if (test < 2) {
            negative = DirectedDirectionalBlock.getTargetDirection(state);
            positive = null;
        } else {
            negative = (Direction) block.getClass().getMethod("getNegativeTarget", BlockState.class).invoke(null, state);
            positive = (Direction) block.getClass().getMethod("getPositiveTarget", BlockState.class).invoke(null, state);
        }
        for (var direction : Direction.values()) check(level.getBlockState(base.relative(direction)).isAir(), "Fixture would replace foreign block");
        check(level.getBlockState(base).isAir(), "Fixture position occupied");
        level.setBlockAndUpdate(base.relative(negative), Blocks.CHEST.defaultBlockState());
        if (positive != null) level.setBlockAndUpdate(base.relative(positive), Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(base, state);
        phase = 0;
        elapsed = 0;
    }

    private ItemStack named(int count) {
        var stack = new ItemStack(Items.DIAMOND, count);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Connected custody"));
        return stack;
    }

    private void tick() {
        try {
            check(++total < 600, "Connected fixture exceeded tick bound");
            check(++elapsed < 100, "Connected capability did not become available");
            if (!level.shouldTickBlocksAt(ChunkPos.asLong(base))) return;
            var cap = level.getCapability(Capabilities.ItemHandler.BLOCK, base, Direction.UP);
            if (cap == null || cap.getSlots() == 0) return;
            if (phase == 0) {
                check(cap.getSlots() == (positive == null ? 27 : 54), "Connected slot projection differs");
                var input = named(17);
                check(cap.insertItem(0, input, true).isEmpty() && input.getCount() == 17
                        && cap.getStackInSlot(0).isEmpty(), "Simulated insertion changed source or inventory");
                check(cap.insertItem(0, input, false).isEmpty() && input.getCount() == 17
                        && ItemStack.matches(cap.getStackInSlot(0), input), "Native insertion custody differs");
                check(ItemStack.matches(cap.extractItem(0, 9, true), named(9))
                        && cap.getStackInSlot(0).getCount() == 17, "Simulated extraction mutated inventory");
                check(ItemStack.matches(cap.extractItem(0, 9, false), named(9))
                        && ItemStack.matches(cap.getStackInSlot(0), named(8)), "Native extraction custody differs");
                state = level.getBlockState(base);
                saved = level.getBlockEntity(base).saveWithFullMetadata(level.registryAccess());
                level.removeBlock(base, false);
                level.setBlockAndUpdate(base, state);
                var restored = BlockEntity.loadStatic(base, state, saved, level.registryAccess());
                check(restored != null, "Native block entity failed to load");
                level.setBlockEntity(restored);
                phase = 1;
                elapsed = 0;
                return;
            }
            check(level.getBlockState(base).equals(state) && ItemStack.matches(cap.getStackInSlot(0), named(8)),
                    "Rotated save/load changed native inventory projection");
            var chest = (ChestBlockEntity) level.getBlockEntity(base.relative(negative));
            chest.setItem(0, new ItemStack(Items.STONE, 64));
            check(ItemStack.matches(cap.insertItem(0, named(3), false), named(3))
                    && cap.getStackInSlot(0).is(Items.STONE) && cap.getStackInSlot(0).getCount() == 64,
                    "Full native slot consumed an input or changed the resident");
            var row = new JsonObject();
            row.addProperty("block", BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
            row.addProperty("rotation", test % 2 == 0 ? "NONE" : "CLOCKWISE_90");
            row.addProperty("slots", cap.getSlots());
            row.addProperty("passed", true);
            rows.add(row);
            clear();
            if (++test == 4) finish(null); else setup();
        } catch (Throwable failure) { finish(failure); }
    }

    private void clear() {
        level.removeBlock(base, false);
        if (negative != null) level.removeBlock(base.relative(negative), false);
        if (positive != null) level.removeBlock(base.relative(positive), false);
    }

    private void finish(Throwable failure) {
        NeoForge.EVENT_BUS.unregister(ticker);
        if (ticket) {
            var chunk = new ChunkPos(base);
            level.setChunkForced(chunk.x, chunk.z, false);
        }
        report.addProperty("passed", failure == null);
        report.addProperty("serverTicks", total);
        report.addProperty("fixtureTicketReleased", !level.getForcedChunks().contains(ChunkPos.asLong(base)));
        if (failure != null) report.addProperty("error", failure.toString());
        try { Files.writeString(FMLPaths.GAMEDIR.get().resolve("connected-inventory-proof.json"), report.toString()); }
        catch (java.io.IOException e) { throw new IllegalStateException("Cannot retain Connected fixture result", e); }
    }

    private static void check(boolean ok, String reason) {
        if (!ok) throw new IllegalStateException(reason);
    }
}
