package design.inherent.skyweavecompat.probe;

import com.diggydwarff.parachutist.ParachuteConfig;
import com.diggydwarff.parachutist.ParachuteEvents;
import com.diggydwarff.parachutist.ParachuteState;
import com.diggydwarff.parachutist.WingsuitRig;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import design.inherent.skyweavecompat.parachutist.CanopySources;
import design.inherent.skyweavecompat.parachutist.ResponsiveDeployment;
import java.nio.file.Files;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import top.theillusivec4.curios.api.CuriosApi;

/** Native toggle/state/event checks; explicit actor ticks are not an elapsed jump/packet trace. */
final class DeploymentProbe {
    private MinecraftServer pending;
    private FakePlayer player;
    private net.neoforged.neoforge.items.IItemHandlerModifiable body;
    private ItemStack rig;
    private final JsonArray cases = new JsonArray();
    DeploymentProbe() {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> pending = event.getServer());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            if (pending == null) return;
            var server = pending; pending = null; run(server);
        });
    }
    private void run(MinecraftServer server) {
        var report = new JsonObject(); int opening = ParachuteConfig.DEPLOYMENT_TICKS.get();
        try {
            ParachuteConfig.DEPLOYMENT_TICKS.set(0);
            player = FakePlayerFactory.get(server.overworld(), new GameProfile(UUID.fromString("5e26a32b-7378-439e-b840-aaad6d7288c0"), "DeployFixture"));
            player.setGameMode(GameType.SURVIVAL); player.setPos(200.5, 100, 200.5);
            body = CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("body").orElseThrow().getStacks();
            rig = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:wingsuit")));
            var canopy = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:parachute")));
            check(!rig.isEmpty() && !canopy.isEmpty() && WingsuitRig.attach(rig, canopy), "Missing native attached rig");
            body.setStackInSlot(0, rig);
            boolean responsive = System.getProperty("neighbors.probe.deployment").equals("responsive");
            if (responsive) responsive(report); else original();
            report.addProperty("passed", true);
        } catch (Throwable failure) {
            report.addProperty("passed", false); report.addProperty("error", failure.toString()); failure.printStackTrace();
        } finally { ParachuteConfig.DEPLOYMENT_TICKS.set(opening); }
        report.add("cases", cases);
        report.addProperty("scope", "Original native toggle/set and event bus with arranged real support blocks, Curios FakePlayer source and explicit actor tick counts; no physical H, client prediction, elapsed jump physics or full playing cohort claim");
        try { Files.writeString(FMLPaths.GAMEDIR.get().resolve("deployment-proof.json"), report.toString()); }
        catch (Exception failure) { throw new IllegalStateException(failure); }
    }
    private void fresh() {
        ParachuteState.reset(player); body.setStackInSlot(0, rig); player.tickCount = 100;
        player.stopRiding(); player.stopFallFlying(); player.getAbilities().flying = false;
        airborne(); player.fallDistance = 0; player.setDeltaMovement(0, .3, 0);
        player.setPos(200.5, 100, 200.5);
    }
    private static final net.minecraft.core.BlockPos SUPPORT = new net.minecraft.core.BlockPos(200, 99, 200);
    private void ground() {
        player.serverLevel().setBlockAndUpdate(SUPPORT, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        player.setPos(200.5, 100, 200.5); player.setOnGround(true);
        check(!player.level().noCollision(player, player.getBoundingBox().move(0, -.1, 0)), "Arranged ground has no native support collision");
    }
    private void airborne() {
        player.serverLevel().setBlockAndUpdate(SUPPORT, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        player.setOnGround(false);
    }
    private void tick(int value) {
        player.tickCount = value; NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
    }
    private CanopySources.Owner owner() { return (CanopySources.Owner) player; }
    private void responsive(JsonObject report) {
        fresh(); ParachuteState.toggle(player);
        check(ParachuteState.deployed(player) && ParachuteState.fullyOpen(player), "Ascending zero-fall deployment refused");
        check(player.fallDistance == 0 && player.getDeltaMovement().y == .3, "Eligibility read mutated movement/fall distance");
        report.addProperty("ascendingYBeforeNativeTick", player.getDeltaMovement().y);
        ParachuteEvents.tick(new PlayerTickEvent.Pre(player));
        report.addProperty("ascendingYAfterNativeTick", player.getDeltaMovement().y);
        check(Double.isFinite(player.getDeltaMovement().y), "Native ascent output nonfinite"); mark("ascending-zero-fall-native-movement");
        tick(101); ParachuteState.toggle(player); check(ParachuteState.deployed(player), "Successful-toggle debounce lost");
        tick(105); ParachuteState.toggle(player); check(!ParachuteState.deployed(player), "Native close after five ticks refused"); mark("successful-open-close-debounce");
        fresh(); ground(); ParachuteState.toggle(player);
        check(!ParachuteState.deployed(player) && owner().skyweave$deploymentRequest() != null
                && !player.getPersistentData().contains("parachutist.last_toggle"), "Ground attempt consumed debounce or opened");
        check(player.onGround() && ParachuteState.invalidEnvironment(player), "Scoped ground query changed or escaped native ground state");
        airborne(); tick(101);
        check(ParachuteState.deployed(player) && owner().skyweave$deploymentRequest() == null, "Takeoff event did not consume exactly one request");
        tick(102); check(ParachuteState.deployed(player), "Buffered open became a queued close"); mark("ground-to-takeoff-three-tick-buffer");
        fresh(); ground(); ParachuteState.toggle(player); tick(102); airborne(); tick(103);
        check(ParachuteState.deployed(player), "Third-tick takeoff was refused"); mark("third-tick-takeoff-boundary");
        fresh(); ground(); player.getPersistentData().putInt("parachutist.last_toggle", 70); ParachuteState.toggle(player);
        check(player.getPersistentData().getInt("parachutist.last_toggle") == 70, "Failed attempt changed previous native debounce value"); mark("failed-attempt-retains-old-native-timestamp");
        fresh(); ground(); ParachuteState.toggle(player); tick(102); ParachuteState.toggle(player);
        tick(104); check(owner().skyweave$deploymentRequest() == null && !ParachuteState.deployed(player), "Repeated H extended request expiry");
        airborne(); tick(105); check(!ParachuteState.deployed(player), "Expired request opened on a later jump"); mark("expiry-no-refresh-no-later-jump");
        fresh(); ground(); ParachuteState.toggle(player); body.setStackInSlot(0, rig.copy());
        airborne(); tick(101); check(!ParachuteState.deployed(player) && owner().skyweave$deploymentRequest() == null, "Pending source replacement admitted"); mark("source-identity-replacement-cancels");
        fresh(); ground(); ParachuteState.toggle(player); body.setStackInSlot(0, ItemStack.EMPTY);
        airborne(); tick(101); check(!ParachuteState.deployed(player) && owner().skyweave$deploymentRequest() == null, "Pending source loss admitted"); mark("source-loss-cancels");
        fresh(); ground(); ParachuteState.toggle(player);
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(player));
        check(owner().skyweave$deploymentRequest() == null, "Logout retained pending request"); mark("native-logout-event-cancels");
        fresh(); ground(); ParachuteState.toggle(player); ParachuteState.reset(player);
        check(owner().skyweave$deploymentRequest() == null, "Native reset retained request"); mark("native-reset-cancels");
        fresh(); ground(); ParachuteState.toggle(player);
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(player, net.minecraft.world.level.Level.OVERWORLD, net.minecraft.world.level.Level.NETHER));
        check(owner().skyweave$deploymentRequest() == null, "Dimension event retained request"); mark("native-dimension-event-cancels");
        fresh(); ground(); ParachuteState.toggle(player); player.getAbilities().flying = true; tick(101);
        check(owner().skyweave$deploymentRequest() == null && !ParachuteState.deployed(player), "Creative flight pending request retained"); mark("invalid-environment-cancels");
        fresh(); player.getAbilities().flying = true; ParachuteState.toggle(player);
        check(!ParachuteState.deployed(player) && !player.getPersistentData().contains("parachutist.last_toggle"), "Invalid environment admitted/spent debounce"); mark("invalid-immediate-attempt-no-debounce");
        fresh(); body.setStackInSlot(0, ItemStack.EMPTY); ground(); ParachuteState.toggle(player);
        check(owner().skyweave$deploymentRequest() == null, "Missing source armed deployment"); mark("missing-source-no-buffer");
        fresh(); ground(); ParachuteState.toggle(player); player.setHealth(0); check(!player.isAlive(), "Fixture did not become dead"); tick(101);
        check(owner().skyweave$deploymentRequest() == null, "Death retained request"); mark("death-cancels");
    }
    private void original() {
        fresh(); ParachuteState.toggle(player);
        check(!ParachuteState.deployed(player) && player.getPersistentData().getInt("parachutist.last_toggle") == 100, "OFF did not preserve original ascending refusal/debounce"); mark("off-ascent-refusal-spends-native-debounce");
        player.fallDistance = 1; tick(101); ParachuteState.toggle(player);
        check(!ParachuteState.deployed(player), "OFF lost native failed-attempt debounce");
        tick(105); ParachuteState.toggle(player); check(ParachuteState.deployed(player), "OFF native falling deployment unavailable"); mark("off-native-falling-after-five-ticks");
        fresh(); ground(); ParachuteState.toggle(player); airborne(); player.fallDistance = 1; tick(106);
        check(!ParachuteState.deployed(player) && owner().skyweave$deploymentRequest() == null, "OFF acquired automatic buffered deployment"); mark("off-no-takeoff-buffer");
    }
    private void mark(String value) { cases.add(value); }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
