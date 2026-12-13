/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.diggydwarff.parachutist.ParachuteState;
import com.diggydwarff.parachutist.WingsuitRig;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import org.lwjgl.glfw.GLFW;
import top.theillusivec4.curios.api.CuriosApi;

/** Original client deployment and elapsed landing, using the existing owned flat world. */
public final class ClientDirectSourceLandingProbe {
    private static final boolean FLARE = Boolean.getBoolean("skyweave_compat.probe.directSourceFlare");
    private static final JsonArray FLARE_FRAMES = new JsonArray();
    private static int maximumFlareTravel;
    public static void observeFlare(boolean held, int travel, double reserve, double horizontal, double vertical) {
        if (!FLARE) return;
        maximumFlareTravel = Math.max(maximumFlareTravel, travel);
        if (FLARE_FRAMES.size() < 600) {
            var row = new JsonObject(); row.addProperty("held", held); row.addProperty("travel", travel);
            row.addProperty("reserve", reserve); row.addProperty("horizontal", horizontal); row.addProperty("vertical", vertical); FLARE_FRAMES.add(row);
        }
    }
    private final Minecraft mc = Minecraft.getInstance();
    private final JsonObject result = new JsonObject();
    private final JsonArray frames = new JsonArray();
    private int phase, ticks, grounded, key = -1;
    private boolean fullyOpened, previousFlying, jumpHeld;
    private float previousHealth;
    private ItemStack previousBody;
    private GameType previousMode;
    private net.minecraft.world.phys.Vec3 previousPosition;
    private float previousYaw, previousPitch;

    JsonObject tick() throws Exception {
        require(++ticks < 1000, "Actual landing deadline expired");
        if (phase == 0) {
            result.add("frames", frames); if (FLARE) result.add("nativeFlareFrames", FLARE_FRAMES); mc.options.pauseOnLostFocus = false; mc.setScreen(null);
            mc.getSingleplayerServer().submit(() -> {
                var actor = actor(); var body = body();
                previousBody = body.getStackInSlot(0).copy(); previousMode = actor.gameMode.getGameModeForPlayer();
                previousFlying = actor.getAbilities().flying; previousHealth = actor.getHealth();
                previousPosition = actor.position(); previousYaw = actor.getYRot(); previousPitch = actor.getXRot();
                var rig = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:wingsuit")));
                var canopy = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:parachute")));
                require(!rig.isEmpty() && !canopy.isEmpty() && WingsuitRig.attach(rig, canopy), "Original rig arrangement failed");
                rig.set(DataComponents.CUSTOM_NAME, Component.literal("Landing qualification"));
                result.addProperty("issuedRig", rig.save(actor.registryAccess()).toString());
                body.setStackInSlot(0, rig); actor.setGameMode(GameType.SURVIVAL); actor.setHealth(20);
                actor.getAbilities().flying = false; actor.onUpdateAbilities();
                actor.connection.teleport(256.5, -20, 128.5, 180, 10);
                return true;
            }).get();
            phase = 1; ticks = 0; return null;
        }
        if (ticks % 5 == 0) {
            var row = new JsonObject(); row.addProperty("tick", ticks); row.addProperty("phase", phase);
            row.addProperty("y", mc.player.getY()); row.addProperty("ground", mc.player.onGround());
            row.addProperty("health", mc.player.getHealth()); row.addProperty("open", ParachuteState.deployed(mc.player));
            row.addProperty("fullyOpen", ParachuteState.fullyOpen(mc.player)); frames.add(row);
            ProbeStateFiles.write(net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve("direct-source-landing-progress.json"), result.toString());
        }
        if (phase == 1) {
            if (ticks < 10 || mc.player.fallDistance <= .05) return null;
            require(mc.screen == null && mc.isWindowActive() && GLFW.glfwGetWindowAttrib(mc.getWindow().getWindow(), GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE, "Native landing input lost its owned window");
            var mapping = java.util.Arrays.stream(mc.options.keyMappings).filter(k -> k.getName().equals("key.parachutist.toggle")).findFirst().orElseThrow();
            key = mapping.getKey().getValue(); result.addProperty("actualDeploymentKey", mapping.saveString());
            mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), key, 0, GLFW.GLFW_PRESS, 0);
            phase = 2; return null;
        }
        if (phase == 2) {
            mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), key, 0, GLFW.GLFW_RELEASE, 0); key = -1; phase = 3;
            return null;
        }
        if (phase == 3) {
            fullyOpened |= ParachuteState.fullyOpen(mc.player);
            if (FLARE && fullyOpened && !jumpHeld) {
                require(mc.isWindowActive(), "Native flare input lost its owned window");
                mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), mc.options.keyJump.getKey().getValue(), 0, GLFW.GLFW_PRESS, 0);
                jumpHeld = true;
            }
            boolean supported = mc.getSingleplayerServer().submit(() -> actor().onGround()
                    && !actor().level().noCollision(actor(), actor().getBoundingBox().move(0, -.1, 0))).get();
            grounded = supported && mc.player.onGround() ? grounded + 1 : 0;
            if (grounded < 8) return null;
            require(fullyOpened, "Native canopy never fully opened before landing");
            if (FLARE) {
                mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), mc.options.keyJump.getKey().getValue(), 0, GLFW.GLFW_RELEASE, 0);
                require(maximumFlareTravel == 24, "Original Jump-held flare did not reach full native travel: " + maximumFlareTravel);
                result.addProperty("maximumNativeFlareTravel", maximumFlareTravel);
                result.addProperty("jumpReleased", !mc.options.keyJump.isDown());
            }
            require(!ParachuteState.deployed(mc.player), "Native canopy did not close after actual landing");
            require(mc.player.getHealth() == 20, "Protected native landing lost health");
            var finalState = mc.getSingleplayerServer().submit(() -> {
                var actor = actor(); var data = new JsonObject();
                data.addProperty("health", actor.getHealth()); data.addProperty("ground", actor.onGround());
                data.addProperty("open", ParachuteState.deployed(actor));
                data.addProperty("rig", body().getStackInSlot(0).save(actor.registryAccess()).toString());
                require(actor.getHealth() == 20 && !ParachuteState.deployed(actor), "Server landing/closure differs");
                require(body().getStackInSlot(0).getOrDefault(DataComponents.CUSTOM_NAME, Component.empty()).getString().equals("Landing qualification"), "Named rig component lost");
                return data;
            }).get();
            result.add("serverLanding", finalState); result.addProperty("stableSupportedTicks", grounded);
            net.minecraft.client.Screenshot.grab(mc.gameDirectory, "direct-source-landing.png", mc.getMainRenderTarget(), ignored -> {});
            mc.getSingleplayerServer().submit(() -> {
                var actor = actor(); body().setStackInSlot(0, previousBody); actor.setGameMode(previousMode);
                actor.getAbilities().flying = previousFlying; actor.setHealth(previousHealth); actor.onUpdateAbilities();
                actor.connection.teleport(previousPosition.x, previousPosition.y, previousPosition.z, previousYaw, previousPitch); return true;
            }).get();
            phase = 4; ticks = 0; return null;
        }
        if (ticks < 20) return null;
        require(mc.getSingleplayerServer().submit(() -> ItemStack.matches(body().getStackInSlot(0), previousBody)).get(), "Owned fixture equipment reset differs");
        result.addProperty("equipmentResetMatches", true);
        result.addProperty("passed", true);
        result.addProperty("scope", "Original KeyboardHandler deployment, native elapsed client/server descent, full-open observation, real supporting collision and eight stable grounded ticks, health and native closure, named rig retention; arranged survival rig/initial teleport. Integrated protocol only; no hardware, remote TCP, menu, partial-latency, or other-source acceptance.");
        return result;
    }
    private net.minecraft.server.level.ServerPlayer actor() { return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()); }
    private net.neoforged.neoforge.items.IItemHandlerModifiable body() {
        return CuriosApi.getCuriosInventory(actor()).orElseThrow().getStacksHandler("body").orElseThrow().getStacks();
    }
    private static void require(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
