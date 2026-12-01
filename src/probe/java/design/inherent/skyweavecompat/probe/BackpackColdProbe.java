/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.tiviacz.travelersbackpack.blockentity.BackpackBlockEntity;
import com.tiviacz.travelersbackpack.inventory.BackpackWrapper;
import com.tiviacz.travelersbackpack.inventory.OpenContext;
import com.tiviacz.travelersbackpack.inventory.upgrades.tanks.TanksUpgrade;
import design.inherent.skyweavecompat.parachutist.CanopyModule;
import design.inherent.skyweavecompat.parachutist.backpack.BackpackCanopies;
import io.netty.channel.embedded.EmbeddedChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

/** Closed owned flat-world block persistence; native placement, fluid handlers, menus and real drop publication. */
final class BackpackColdProbe {
    private static final BlockPos POSITION = new BlockPos(48, 80, 0);

    static void run(MinecraftServer server, JsonObject parent) throws Exception {
        check(server.isSameThread(), "Backpack cold fixture left the server thread");
        var root = Path.of("").toRealPath();
        var world = server.getWorldPath(LevelResource.ROOT).toRealPath();
        check(world.startsWith(root) && world.getFileName().toString().equals("probe-world")
                && server.overworld().getChunkSource().getGenerator() instanceof FlatLevelSource, "Owned flat fixture world required");
        var marker = JsonParser.parseString(Files.readString(root.resolve("owned-startup-fixture.json"))).getAsJsonObject();
        check(marker.get("owner").getAsString().equals("startup_probe.py")
                && marker.get("artifactSha256").equals(parent.get("runtimeSha256")), "Backpack cold fixture runtime owner differs");
        String mode = System.getProperty("neighbors.probe.backpackCold");
        check(List.of("write", "read").contains(mode), "Explicit backpack cold mode required");
        var report = new JsonObject(); parent.add("backpackCold", report);
        report.addProperty("mode", mode); report.addProperty("pid", ProcessHandle.current().pid());
        report.addProperty("passed", false); report.addProperty("worldGenerator", server.overworld().getChunkSource().getGenerator().getClass().getName());
        report.addProperty("scope", "Owned closed-world/native fresh-JVM block read. Constructed survival actors with mock outbound connections; original placement/fluid handlers and block menu/close/break with actual entity publication. No client/TCP, pickup, hardware, other tank upgrades or personal saved-world migration claim.");
        var actors = new ArrayList<ServerPlayer>(); var channels = new ArrayList<EmbeddedChannel>();
        try {
            for (String name : List.of("ColdPackOwner", "ColdPackVisitor")) {
                var profile = new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name);
                var actor = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
                var connection = new Connection(PacketFlow.SERVERBOUND); channels.add(new EmbeddedChannel(connection));
                net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
                new ServerGamePacketListenerImpl(server, connection, actor, CommonListenerCookie.createInitial(profile, false));
                actor.setPos(47.5, 81, .5); actor.setGameMode(GameType.SURVIVAL); actors.add(actor);
            }
            if (mode.equals("write")) write(server, root, actors.getFirst(), report);
            else read(server, root, actors, report);
            report.addProperty("passed", true);
        } finally {
            for (var actor : actors) if (actor.containerMenu != actor.inventoryMenu) actor.closeContainer();
            for (var channel : channels) channel.finishAndReleaseAll();
        }
    }

    private static void write(MinecraftServer server, Path root, ServerPlayer owner, JsonObject report) throws Exception {
        var expectedFile = root.resolve("backpack-cold-expected.nbt");
        check(!Files.exists(expectedFile) && server.overworld().getBlockState(POSITION).isAir(), "Preserve original backpack cold inputs");
        var canopy = named("parachutist:blue_parachute", "Cold canopy payload");
        var custom = new CompoundTag(); custom.putString("cold_fixture_payload", "independent canopy component");
        canopy.set(DataComponents.CUSTOM_DATA, CustomData.of(custom));
        var module = CanopyModule.create(canopy, named("travelersbackpack:blank_upgrade", "Cold blank payload"));
        module.set(DataComponents.CUSTOM_NAME, Component.literal("Cold canopy module"));
        var backpack = named("travelersbackpack:standard", "Cold placed backpack");
        var wrapper = BackpackWrapper.fromStack(backpack);
        check(wrapper.getUpgrades().getSlots() == 2, "Original backpack upgrade capacity differs");
        wrapper.getUpgrades().setStackInSlot(0, module.copy());
        wrapper.getUpgrades().setStackInSlot(1, named("travelersbackpack:tanks_upgrade", "Cold tank upgrade"));
        var cargo = named("minecraft:diamond", "Cold unrelated cargo"); cargo.setCount(7);
        wrapper.getStorage().setStackInSlot(0, cargo);
        wrapper = new BackpackWrapper(backpack, OpenContext.ITEM, server.overworld());
        var tanks = wrapper.getUpgrade(TanksUpgrade.class).orElseThrow();
        int leftAccepted = tanks.getLeftTank().fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
        int rightAccepted = tanks.getRightTank().fill(new FluidStack(Fluids.LAVA, 500), FluidAction.EXECUTE);
        report.addProperty("leftFillAcceptedMb", leftAccepted); report.addProperty("rightFillAcceptedMb", rightAccepted);
        check(leftAccepted == 1000 && rightAccepted == 500, "Original tank handlers refused fixture fluids");
        report.addProperty("stage", "native-placement");
        server.overworld().setBlockAndUpdate(POSITION.below(), Blocks.STONE.defaultBlockState());
        owner.setShiftKeyDown(true); owner.setItemInHand(InteractionHand.MAIN_HAND, backpack.copy());
        var floor = new BlockHitResult(Vec3.atBottomCenterOf(POSITION), Direction.UP, POSITION.below(), false);
        var action = owner.gameMode.useItemOn(owner, server.overworld(), owner.getMainHandItem(), InteractionHand.MAIN_HAND, floor);
        check(action.consumesAction() && owner.getMainHandItem().isEmpty(), "Native placed backpack did not debit exactly one input");
        owner.setShiftKeyDown(false);
        check(server.overworld().getBlockEntity(POSITION) instanceof BackpackBlockEntity, "Native placed backpack block entity missing");
        var block = (BackpackBlockEntity) server.overworld().getBlockEntity(POSITION);
        custody(block.getWrapper(), module, server, report);
        check(BackpackCanopies.choose(owner) == null, "Placed backpack became a worn source");
        var expected = new CompoundTag(); expected.put("backpack", block.getWrapper().getBackpackStack().saveOptional(server.registryAccess()));
        expected.put("module", module.saveOptional(server.registryAccess()));
        expected.putLong("position", POSITION.asLong()); expected.putLong("writerPid", ProcessHandle.current().pid());
        NbtIo.writeCompressed(expected, expectedFile); block.setChanged();
        report.addProperty("expectedSha256", sha(expectedFile)); report.addProperty("placementInputDebited", true);
        report.addProperty("stage", "await-normal-save-and-close");
    }

    private static void read(MinecraftServer server, Path root, List<ServerPlayer> actors, JsonObject report) throws Exception {
        var expectedFile = root.resolve("backpack-cold-expected.nbt");
        var expected = NbtIo.readCompressed(expectedFile, NbtAccounter.create(1_048_576));
        check(expected.getLong("position") == POSITION.asLong() && expected.getLong("writerPid") != ProcessHandle.current().pid(), "Fresh-JVM backpack reader identity differs");
        report.addProperty("stage", "cold-native-block-read");
        check(server.overworld().getBlockEntity(POSITION) instanceof BackpackBlockEntity, "Cold chunk did not contain the original backpack block entity");
        var block = (BackpackBlockEntity) server.overworld().getBlockEntity(POSITION);
        var observed = new CompoundTag(); observed.put("backpack", block.getWrapper().getBackpackStack().saveOptional(server.registryAccess()));
        NbtIo.writeCompressed(observed, root.resolve("backpack-cold-observed.nbt"));
        check(expected.get("backpack").equals(observed.get("backpack")), "Cold native block load changed full backpack components");
        var module = ItemStack.parseOptional(server.registryAccess(), expected.getCompound("module"));
        custody(block.getWrapper(), module, server, report);
        report.addProperty("fullBackpackComponentsExactOnColdRead", true);
        var hit = new BlockHitResult(Vec3.atCenterOf(POSITION), Direction.WEST, POSITION, false);
        for (var actor : actors) {
            report.addProperty("stage", "cold-native-menu-" + actor.getName().getString());
            check(BackpackCanopies.choose(actor) == null, "Placed backpack became a worn source");
            var action = actor.gameMode.useItemOn(actor, server.overworld(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit);
            check(action.consumesAction() && actor.containerMenu != actor.inventoryMenu
                    && block.getWrapper().getPlayersUsing().contains(actor), "Cold original block Use did not retain native menu owner");
            custody(block.getWrapper(), module, server, report); actor.closeContainer();
            check(!block.getWrapper().getPlayersUsing().contains(actor), "Closed cold backpack menu retained its user");
            custody(block.getWrapper(), module, server, report);
        }
        var entities = new ArrayList<ItemEntity>();
        Consumer<EntityJoinLevelEvent> observe = event -> {
            if (event.getLevel() == server.overworld() && event.getEntity() instanceof ItemEntity entity
                    && entity.position().distanceToSqr(Vec3.atCenterOf(POSITION)) < 9) entities.add(entity);
        };
        NeoForge.EVENT_BUS.addListener(observe); report.addProperty("stage", "cold-native-break");
        try { check(actors.getFirst().gameMode.destroyBlock(POSITION), "Cold native backpack break was refused"); }
        finally { NeoForge.EVENT_BUS.unregister(observe); }
        check(server.overworld().getBlockState(POSITION).isAir() && entities.size() == 1, "Cold native break did not publish one backpack item entity");
        var entity = entities.getFirst();
        check(!entity.isRemoved() && server.overworld().getEntity(entity.getId()) == entity, "Backpack drop was not actually added to its native level");
        check(entity.getItem().is(BuiltInRegistries.ITEM.get(ResourceLocation.parse("travelersbackpack:standard")))
                && entity.getItem().getCount() == 1 && entity.getItem().getHoverName().getString().equals("Cold placed backpack"), "Native cold break changed item identity/name/count");
        custody(new BackpackWrapper(entity.getItem(), OpenContext.ITEM, server.overworld()), module, server, report);
        report.addProperty("nativeMenuActors", actors.size()); report.addProperty("nativePublishedBackpackEntities", entities.size());
        report.addProperty("publishedEntityUuid", entity.getUUID().toString()); report.addProperty("writerPid", expected.getLong("writerPid"));
        report.addProperty("expectedSha256", sha(expectedFile)); report.addProperty("stage", "complete");
    }

    private static void custody(BackpackWrapper wrapper, ItemStack module, MinecraftServer server, JsonObject report) {
        report.addProperty("lastObservedBackpackSnbt", wrapper.getBackpackStack().saveOptional(server.registryAccess()).toString());
        check(ItemStack.matches(wrapper.getUpgrades().getStackInSlot(0), module), "Cold backpack changed module components");
        check(wrapper.getStorage().getStackInSlot(0).is(Items.DIAMOND) && wrapper.getStorage().getStackInSlot(0).getCount() == 7
                && wrapper.getStorage().getStackInSlot(0).getHoverName().getString().equals("Cold unrelated cargo"), "Cold backpack changed unrelated cargo");
        var tanks = wrapper.getUpgrade(TanksUpgrade.class).orElseThrow();
        check(tanks.getLeftTank().getFluid().getFluid() == Fluids.WATER && tanks.getLeftTank().getFluidAmount() == 1000
                && tanks.getRightTank().getFluid().getFluid() == Fluids.LAVA && tanks.getRightTank().getFluidAmount() == 500, "Cold backpack changed tank fluids");
        report.addProperty("leftWaterMb", tanks.getLeftTank().getFluidAmount()); report.addProperty("rightLavaMb", tanks.getRightTank().getFluidAmount());
    }

    private static ItemStack named(String id, String label) {
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)); check(item != Items.AIR, "Missing cold fixture item: " + id);
        var stack = new ItemStack(item); stack.set(DataComponents.CUSTOM_NAME, Component.literal(label)); return stack;
    }
    private static String sha(Path path) throws Exception { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))); }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
