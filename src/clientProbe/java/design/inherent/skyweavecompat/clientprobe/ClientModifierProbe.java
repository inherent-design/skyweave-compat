package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.settings.KeyModifier;

/** Exact native caller observations, restricted to a marked disposable integrated client. */
public final class ClientModifierProbe {
    public static int undoPackets, redoPackets;
    public static boolean controlledInput;
    public static final java.util.Set<Integer> heldKeys = new java.util.HashSet<>();
    private ClientModifierProbe() {}

    private static void key(Minecraft mc, int code) {
        mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), code, 0, 1, 0);
        mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), code, 0, 0, 0);
    }

    static void effortless(Path root, Minecraft mc) throws Exception {
        if (!Files.isRegularFile(root.resolve("modifier-review-fixture.json")) || mc.player == null
                || mc.getSingleplayerServer() == null)
            throw new IllegalStateException("Expected a marked integrated modifier fixture");
        var type = Class.forName("neoforge.nl.requios.effortlessbuilding.utilities.KeyBindings");
        var mapping = (KeyMapping) type.getField("openRadialMenu").get(null);
        var tick = Class.forName("neoforge.nl.requios.effortlessbuilding.NeoForgeClientSetup$GameEvents")
                .getMethod("onClientTick", net.neoforged.neoforge.client.event.ClientTickEvent.Post.class);
        var key = mapping.getKey(); var modifier = mapping.getKeyModifier();
        var result = new JsonObject();
        result.addProperty("scope", "Actual keyboard dispatcher, Effortless tick and radial lifecycle; fixture supplies physical key polling, not OS qualification");
        controlledInput = true;
        try {
            mc.setScreen(null);
            mapping.setKeyModifierAndCode(KeyModifier.SHIFT, InputConstants.Type.KEYSYM.getOrCreate(75)); KeyMapping.resetMapping();
            event(mc, 75, 1);
            tick.invoke(null, new net.neoforged.neoforge.client.event.ClientTickEvent.Post());
            result.addProperty("wrongModifierOpened", radial(mc));
            event(mc, 75, 0);
            if (radial(mc)) mc.screen.tick();
            mc.setScreen(null);
            mapping.setKeyModifierAndCode(KeyModifier.NONE, InputConstants.Type.KEYSYM.getOrCreate(75)); KeyMapping.resetMapping();
            event(mc, 75, 1);
            tick.invoke(null, new net.neoforged.neoforge.client.event.ClientTickEvent.Post());
            result.addProperty("plainOpened", radial(mc));
            if (radial(mc)) mc.screen.tick();
            result.addProperty("plainRetainedAcrossScreenReset", radial(mc));
            event(mc, 75, 0);
            if (radial(mc)) mc.screen.tick();
            result.addProperty("plainClosedAfterRelease", mc.screen == null);
            mc.setScreen(null);
            mapping.setKeyModifierAndCode(KeyModifier.SHIFT, InputConstants.Type.KEYSYM.getOrCreate(75)); KeyMapping.resetMapping();
            event(mc, 340, 1); event(mc, 75, 1);
            tick.invoke(null, new net.neoforged.neoforge.client.event.ClientTickEvent.Post());
            result.addProperty("configuredModifierOpened", radial(mc));
            event(mc, 340, 0);
            if (radial(mc)) mc.screen.tick();
            result.addProperty("modifierFirstReleaseClosed", mc.screen == null);
            event(mc, 75, 0);
            mc.setScreen(null);
            mapping.setKeyModifierAndCode(KeyModifier.NONE, InputConstants.Type.MOUSE.getOrCreate(4)); KeyMapping.resetMapping();
            mouse(mc, 4, 1); tick.invoke(null, new net.neoforged.neoforge.client.event.ClientTickEvent.Post());
            result.addProperty("mouseOpened", radial(mc));
            if (radial(mc)) mc.screen.tick();
            result.addProperty("mouseRetained", radial(mc));
            mouse(mc, 4, 0); if (radial(mc)) mc.screen.tick();
            result.addProperty("mouseReleasedClosed", mc.screen == null);
            mc.setScreen(null);
            mapping.setKeyModifierAndCode(KeyModifier.NONE, InputConstants.Type.SCANCODE.getOrCreate(65)); KeyMapping.resetMapping();
            mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), -1, 65, 1, 0);
            tick.invoke(null, new net.neoforged.neoforge.client.event.ClientTickEvent.Post());
            result.addProperty("scancodeOpened", radial(mc));
            mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), -1, 65, 0, 0);
            if (radial(mc)) mc.screen.tick(); result.addProperty("scancodeReleasedClosed", mc.screen == null);
            mc.setScreen(null);
            mapping.setKeyModifierAndCode(KeyModifier.NONE, InputConstants.Type.KEYSYM.getOrCreate(75)); KeyMapping.resetMapping();
            event(mc, 75, 1); tick.invoke(null, new net.neoforged.neoforge.client.event.ClientTickEvent.Post());
            mc.setWindowActive(false); if (radial(mc)) mc.screen.tick();
            result.addProperty("focusLossClosed", mc.screen == null);
            mc.setWindowActive(true); mc.setScreen(null); event(mc, 75, 2);
            tick.invoke(null, new net.neoforged.neoforge.client.event.ClientTickEvent.Post());
            result.addProperty("repeatReopenedAfterFocusLoss", radial(mc)); event(mc, 75, 0);
            mc.setScreen(null); event(mc, 75, 1); tick.invoke(null, new net.neoforged.neoforge.client.event.ClientTickEvent.Post());
            mc.setScreen(new net.minecraft.client.gui.screens.ChatScreen("")); event(mc, 75, 0); mc.screen.charTyped('k', 0);
            result.addProperty("otherScreenRetained", mc.screen instanceof net.minecraft.client.gui.screens.ChatScreen);
            mc.setScreen(null); tick.invoke(null, new net.neoforged.neoforge.client.event.ClientTickEvent.Post());
            result.addProperty("staleScreenHoldReopened", radial(mc));
            mc.setScreen(null); mapping.setKeyModifierAndCode(KeyModifier.NONE, InputConstants.UNKNOWN); KeyMapping.resetMapping();
            result.add("history", effortlessHistory(mc, type, tick));
        } finally {
            for (int held : java.util.Set.copyOf(heldKeys)) event(mc, held, 0);
            controlledInput = false; heldKeys.clear(); mc.setScreen(null);
            mapping.setKeyModifierAndCode(modifier, key); KeyMapping.resetMapping();
        }
        ProbeStateFiles.write(root.resolve("modifier-effortless-proof.json"), result.toString());
    }

    private static boolean radial(Minecraft mc) {
        return mc.screen != null && mc.screen.getClass().getName().equals("neoforge.nl.requios.effortlessbuilding.screen.RadialMenu");
    }

    private static void event(Minecraft mc, int key, int action) {
        if (action == 0) heldKeys.remove(key); else heldKeys.add(key);
        mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), key, 0, action, 0);
    }

    private static void mouse(Minecraft mc, int button, int action) throws Exception {
        var method = net.minecraft.client.MouseHandler.class.getDeclaredMethod("onPress", long.class, int.class, int.class, int.class);
        method.setAccessible(true); method.invoke(mc.mouseHandler, mc.getWindow().getWindow(), button, action, 0);
    }

    private static JsonObject effortlessHistory(Minecraft mc, Class<?> type, java.lang.reflect.Method tick) throws Exception {
        var undo = (KeyMapping) type.getField("undo").get(null);
        var redo = (KeyMapping) type.getField("redo").get(null);
        var undoKey = undo.getKey(); var undoModifier = undo.getKeyModifier();
        var redoKey = redo.getKey(); var redoModifier = redo.getKeyModifier();
        var result = new JsonObject();
        try {
            undo.setKeyModifierAndCode(KeyModifier.SHIFT, InputConstants.Type.KEYSYM.getOrCreate(302));
            redo.setKeyModifierAndCode(KeyModifier.ALT, InputConstants.Type.KEYSYM.getOrCreate(303)); KeyMapping.resetMapping();
            int before = undoPackets;
            event(mc, 302, 1); tick.invoke(null, new net.neoforged.neoforge.client.event.ClientTickEvent.Post()); event(mc, 302, 0);
            result.addProperty("wrongModifierUndo", undoPackets - before);
            before = undoPackets;
            event(mc, 340, 1); event(mc, 302, 1); tick.invoke(null, new net.neoforged.neoforge.client.event.ClientTickEvent.Post());
            event(mc, 302, 0); event(mc, 340, 0); result.addProperty("configuredShiftUndo", undoPackets - before);
            before = redoPackets;
            event(mc, 346, 1); event(mc, 303, 1); tick.invoke(null, new net.neoforged.neoforge.client.event.ClientTickEvent.Post());
            event(mc, 303, 0); event(mc, 346, 0); result.addProperty("configuredAltRedo", redoPackets - before);
            undo.setKeyModifierAndCode(KeyModifier.CONTROL, InputConstants.Type.KEYSYM.getOrCreate(302)); KeyMapping.resetMapping();
            int control = Minecraft.ON_OSX ? 343 : 341;
            before = undoPackets;
            event(mc, control, 1); event(mc, 302, 1); tick.invoke(null, new net.neoforged.neoforge.client.event.ClientTickEvent.Post());
            event(mc, 302, 0); event(mc, control, 0); result.addProperty("platformControlUndo", undoPackets - before);
            undo.setKeyModifierAndCode(KeyModifier.NONE, InputConstants.Type.KEYSYM.getOrCreate(302)); KeyMapping.resetMapping();
            before = undoPackets;
            event(mc, 302, 1); tick.invoke(null, new net.neoforged.neoforge.client.event.ClientTickEvent.Post()); event(mc, 302, 0);
            result.addProperty("plainWithoutPhysicalControlUndo", undoPackets - before);
            before = undoPackets;
            event(mc, 345, 1); event(mc, 302, 1); tick.invoke(null, new net.neoforged.neoforge.client.event.ClientTickEvent.Post());
            event(mc, 302, 0); event(mc, 345, 0); result.addProperty("plainPhysicalControlUndo", undoPackets - before);
        } finally {
            undo.setKeyModifierAndCode(undoModifier, undoKey); redo.setKeyModifierAndCode(redoModifier, redoKey); KeyMapping.resetMapping();
        }
        return result;
    }

    static void persistence(Path root, Minecraft mc, boolean save) throws Exception {
        if (!Files.isRegularFile(root.resolve("modifier-review-fixture.json")))
            throw new IllegalStateException("Expected a disposable modifier fixture");
        var result = new JsonObject();
        for (var mapping : mc.options.keyMappings) if (mapping.getName().equals("key.skyweave_compat.wayfinder")) {
            if (save) mapping.setKeyModifierAndCode(KeyModifier.NONE, InputConstants.Type.KEYSYM.getOrCreate(297));
            var state = new JsonObject(); state.addProperty("key", mapping.getKey().getName());
            state.addProperty("defaultKey", mapping.getDefaultKey().getName());
            state.addProperty("defaultModifier", mapping.getDefaultKeyModifier().name()); result.add("wayfinder", state);
        }
        if (save) { KeyMapping.resetMapping(); mc.options.save(); }
        var saved = new com.google.gson.JsonArray();
        for (String line : Files.readAllLines(root.resolve("options.txt")))
            if (line.startsWith("key_key.skyweave_compat.wayfinder:")) saved.add(line);
        result.add("nativeOptions", saved);
        ProbeStateFiles.write(root.resolve("modifier-persistence-proof.json"), result.toString());
    }
}
