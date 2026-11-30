package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ToggleKeyMapping;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/** Original Chalk/keyboard lifetime observation in a marked, disposable native client only. */
final class ClientChalkInputProbe {
    private static final BlockPos WALL = new BlockPos(0, 66, 0);
    private static int screenFrames;
    private static Object previousScreen;
    private static Path root;
    private static long focusWindow;
    private static boolean previousPauseOnLostFocus;
    private ClientChalkInputProbe() {}

    static void install(Path directory) {
        if (!Boolean.getBoolean("skyweave_compat.probe.chalkInput")) return;
        root = directory;
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) -> {
            var mc = Minecraft.getInstance();
            if (previousScreen != mc.screen) { previousScreen = mc.screen; screenFrames = 0; }
            screenFrames++;
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post event) -> {
            try { ProbeStateFiles.write(root.resolve("chalk-review-state.json"), snapshot().toString()); }
            catch (Exception failure) { throw new IllegalStateException("Owned Chalk input observer failed", failure); }
        });
    }

    private static Minecraft require() {
        if (root == null || !Boolean.getBoolean("skyweave_compat.probe.chalkInput")) throw new IllegalStateException("Owned Chalk fixture required");
        return Minecraft.getInstance();
    }

    static JsonObject snapshot() {
        var mc = require(); var result = new JsonObject();
        result.addProperty("player", mc.player != null); result.addProperty("world", mc.level != null);
        result.addProperty("screen", mc.screen == null ? "none" : mc.screen.getClass().getName());
        result.addProperty("screenFrames", screenFrames);
        result.addProperty("window", mc.getWindow().getWindow());
        result.addProperty("focus", GLFW.glfwGetWindowAttrib(mc.getWindow().getWindow(), GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE);
        result.addProperty("pid", ProcessHandle.current().pid());
        result.addProperty("toggleCrouch", mc.options.toggleCrouch().get());
        result.addProperty("adapterEnabled", design.inherent.skyweavecompat.OptionalIntegrations.enabled(
                design.inherent.skyweavecompat.Feature.INVMOVE_SNEAK_RELEASE));
        result.addProperty("keyDown", mc.options.keyShift.isDown());
        var key = mc.options.keyShift.getKey(); result.addProperty("key", key.getValue());
        result.addProperty("keyType", key.getType().name());
        result.addProperty("modifier", mc.options.keyShift.getKeyModifier().name());
        result.addProperty("nativeKeyDown", key.getType() == InputConstants.Type.KEYSYM
                && InputConstants.isKeyDown(mc.getWindow().getWindow(), key.getValue()));
        if (mc.player != null) {
            result.addProperty("actor", mc.player.getUUID().toString());
            result.addProperty("tick", mc.player.tickCount);
            result.addProperty("inputSneak", mc.player.input.shiftKeyDown);
            result.addProperty("shift", mc.player.isShiftKeyDown());
            result.addProperty("crouching", mc.player.isCrouching());
            result.addProperty("pose", mc.player.getPose().name());
            result.addProperty("x", mc.player.getX()); result.addProperty("y", mc.player.getY()); result.addProperty("z", mc.player.getZ());
            result.addProperty("held", mc.player.getMainHandItem().toString());
            var mark = mc.level.getBlockEntity(WALL.relative(Direction.NORTH));
            result.addProperty("mark", mark == null ? "none" : mark.saveWithoutMetadata(mc.level.registryAccess()).toString());
        }
        return result;
    }

    static void prepare() {
        var mc = require(); var server = mc.getSingleplayerServer();
        if (server == null || mc.player == null || mc.level == null) throw new IllegalStateException("Expected own integrated flat world");
        var actor = mc.player.getUUID();
        server.execute(() -> {
            var player = server.getPlayerList().getPlayer(actor);
            if (player == null) throw new IllegalStateException("Original native actor missing");
            var level = player.serverLevel();
            level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
            level.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(0, server);
            for (int x = -4; x <= 4; x++) for (int z = -5; z <= 2; z++) {
                level.setBlock(new BlockPos(x, 63, z), Blocks.STONE.defaultBlockState(), 3);
                for (int y = 64; y <= 68; y++) level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 3);
            }
            for (int x = -1; x <= 1; x++) for (int y = 64; y <= 67; y++)
                level.setBlock(new BlockPos(x, y, 0), Blocks.STONE.defaultBlockState(), 3);
            var key = Boolean.getBoolean("skyweave_compat.probe.chalkInventoryOnly")
                    ? ResourceLocation.withDefaultNamespace("stick") : ResourceLocation.parse("chalk:chalk");
            if (!BuiltInRegistries.ITEM.containsKey(key)) throw new IllegalStateException("Original Chalk item missing");
            player.getInventory().clearContent(); player.getInventory().selected = 0;
            player.getInventory().setItem(0, new ItemStack(BuiltInRegistries.ITEM.get(key)));
            player.getInventory().setChanged(); player.containerMenu.broadcastChanges();
            player.connection.teleport(.5, 64, -2.5, 0, 0);
            var out = new JsonObject(); out.addProperty("prepared", true); out.addProperty("actor", actor.toString());
            try { ProbeStateFiles.write(root.resolve("chalk-prepared.json"), out.toString()); }
            catch (Exception failure) { throw new IllegalStateException(failure); }
        });
    }

    static void action(JsonObject command) throws Exception {
        var mc = require();
        switch (command.get("action").getAsString()) {
            case "mode" -> {
                if (mc.screen != null || mc.player == null) throw new IllegalStateException("Expected ordinary fixture play");
                mc.options.toggleCrouch().set(command.get("toggle").getAsBoolean());
                var reset = ToggleKeyMapping.class.getDeclaredMethod("reset"); reset.setAccessible(true); reset.invoke(mc.options.keyShift);
            }
            case "focus" -> GLFW.glfwFocusWindow(mc.getWindow().getWindow());
            case "focus-away" -> {
                if (focusWindow != 0 || mc.screen == null || mc.player == null) throw new IllegalStateException("Expected connected native screen and no owned focus window");
                previousPauseOnLostFocus = mc.options.pauseOnLostFocus;
                mc.options.pauseOnLostFocus = false;
                GLFW.glfwDefaultWindowHints();
                GLFW.glfwWindowHint(GLFW.GLFW_CLIENT_API, GLFW.GLFW_NO_API);
                focusWindow = GLFW.glfwCreateWindow(180, 80, "Owned Sneak focus control", 0, 0);
                GLFW.glfwDefaultWindowHints();
                if (focusWindow == 0) throw new IllegalStateException("Owned focus window creation failed");
                GLFW.glfwFocusWindow(focusWindow);
            }
            case "focus-return" -> {
                if (focusWindow != 0) {
                    GLFW.glfwDestroyWindow(focusWindow); focusWindow = 0;
                    mc.options.pauseOnLostFocus = previousPauseOnLostFocus;
                }
                GLFW.glfwFocusWindow(mc.getWindow().getWindow());
            }
            case "binding" -> {
                if (mc.screen != null || mc.player == null) throw new IllegalStateException("Expected ordinary fixture play");
                mc.options.keyShift.setKeyModifierAndCode(
                        net.neoforged.neoforge.client.settings.KeyModifier.valueOf(command.get("modifier").getAsString()),
                        InputConstants.Type.KEYSYM.getOrCreate(command.get("key").getAsInt()));
                net.minecraft.client.KeyMapping.resetMapping();
            }
            case "use" -> {
                if (mc.screen != null || mc.player == null || !BuiltInRegistries.ITEM.getKey(mc.player.getMainHandItem().getItem()).equals(ResourceLocation.parse("chalk:chalk")))
                    throw new IllegalStateException("Expected original held Chalk and ordinary play");
                mc.hitResult = new BlockHitResult(new Vec3(.5, 66.5, 0), Direction.NORTH, WALL, false);
                var method = Minecraft.class.getDeclaredMethod("startUseItem"); method.setAccessible(true); method.invoke(mc);
            }
            case "inventory" -> mc.setScreen(new InventoryScreen(java.util.Objects.requireNonNull(mc.player)));
            case "escape" -> { if (mc.screen == null) throw new IllegalStateException("Expected native screen"); mc.screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0); }
            case "selection" -> {
                if (mc.screen == null || !mc.screen.getClass().getName().equals("io.github.mortuusars.chalk.client.gui.screens.SymbolSelectScreen"))
                    throw new IllegalStateException("Expected native Chalk selector");
                // Select an existing native symbol, then exercise its original release/packet/close path.
                var marks = mc.screen.getClass().getDeclaredField("marks"); marks.setAccessible(true);
                var choices = (java.util.List<?>) marks.get(mc.screen);
                if (choices.size() < 2) throw new IllegalStateException("Expected native symbol choices");
                var hovered = mc.screen.getClass().getDeclaredField("hoveredMark"); hovered.setAccessible(true);
                hovered.set(mc.screen, choices.get(1));
                mc.screen.mouseReleased(0, 0, 0);
            }
            case "close" -> { if (mc.screen != null) mc.screen.onClose(); }
            case "disconnect-queued" -> {
                if (mc.player == null || mc.level == null || focusWindow != 0) throw new IllegalStateException("Expected native owned world and no focus window");
                // Leave the observer tick before native integrated-server shutdown.
                mc.tell(() -> {
                    if (mc.level != null) mc.level.disconnect();
                    mc.disconnect(new net.minecraft.client.gui.screens.TitleScreen());
                });
            }
            default -> throw new IllegalArgumentException("Unknown owned Chalk operation");
        }
    }
}
