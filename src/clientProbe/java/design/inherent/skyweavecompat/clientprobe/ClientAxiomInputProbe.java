package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.neoforged.fml.ModList;
import org.lwjgl.glfw.GLFW;

/** Original Axiom/Effortless consumers with fixture-supplied physical polling, never a runtime hook. */
final class ClientAxiomInputProbe {
    private ClientAxiomInputProbe() {}

    /** Read-only registration evidence. Does not poll input, change bindings, or suppress warnings. */
    static JsonObject bindings(Minecraft mc) throws Exception {
        var result = new JsonObject();
        result.addProperty("scope", "Actual Axiom conflict checker and registered mappings; no input dispatch claim");
        var events = Class.forName("com.moulberry.axiom.ClientEvents");
        var editor = (KeyMapping) events.getField("toggleEditorUiKeyBind").get(null);
        var context = (KeyMapping) events.getField("contextMenuKeyBind").get(null);
        result.add("editor", binding(editor));
        result.add("contextMenu", binding(context));
        var mappings = new com.google.gson.JsonArray();
        for (var mapping : mc.options.keyMappings) {
            var value = binding(mapping);
            value.addProperty("sameObjectAsEditor", mapping == editor);
            value.addProperty("editorReportsSame", editor.same(mapping));
            value.addProperty("reverseReportsSame", mapping.same(editor));
            mappings.add(value);
        }
        result.add("mappings", mappings);
        var method = Class.forName("com.moulberry.axiom.AxiomClient")
                .getDeclaredMethod("getEditorUiKeybindConflicts", Minecraft.class);
        method.setAccessible(true);
        Object conflicts = method.invoke(null, mc);
        result.addProperty("originalConflictText", conflicts == null ? "" : ((net.minecraft.network.chat.Component) conflicts).getString());
        return result;
    }

    private static JsonObject binding(KeyMapping mapping) {
        var value = new JsonObject();
        value.addProperty("name", mapping.getName());
        value.addProperty("label", net.minecraft.network.chat.Component.translatable(mapping.getName()).getString());
        value.addProperty("class", mapping.getClass().getName());
        value.addProperty("key", mapping.getKey().getName());
        value.addProperty("keyCode", mapping.getKey().getValue());
        value.addProperty("modifier", mapping.getKeyModifier().name());
        value.addProperty("defaultKey", mapping.getDefaultKey().getName());
        value.addProperty("defaultModifier", mapping.getDefaultKeyModifier().name());
        value.addProperty("context", String.valueOf(mapping.getKeyConflictContext()));
        return value;
    }

    static void action(Path root, Minecraft mc, JsonObject command) throws Exception {
        if (!Files.isRegularFile(root.resolve("axiom-input-fixture.json"))
                || !Boolean.getBoolean("skyweave_compat.probe.modifiers")
                || mc.player == null || mc.getSingleplayerServer() == null
                || !ModList.get().isLoaded("axiom"))
            throw new IllegalStateException("Expected a marked Axiom integrated input fixture");
        switch (command.get("action").getAsString()) {
            case "begin" -> {
                GLFW.glfwFocusWindow(mc.getWindow().getWindow());
                mc.setScreen(null);
                ClientModifierProbe.controlledInput = true;
            }
            case "press", "release", "repeat" -> {
                int code = command.get("key").getAsInt();
                boolean down = !command.get("action").getAsString().equals("release");
                if (!java.util.Set.of(65, 87, 296, 340, 344, 341, 342, 345, 346).contains(code))
                    throw new IllegalArgumentException("Only this fixture's input cases are admitted");
                if (down) ClientModifierProbe.heldKeys.add(code); else ClientModifierProbe.heldKeys.remove(code);
                mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), code, 0, command.get("action").getAsString().equals("repeat") ? 2 : down ? 1 : 0, 0);
            }
            case "mouse-press", "mouse-release" -> {
                var method = net.minecraft.client.MouseHandler.class.getDeclaredMethod("onPress", long.class, int.class, int.class, int.class);
                method.setAccessible(true);
                method.invoke(mc.mouseHandler, mc.getWindow().getWindow(), 4,
                        command.get("action").getAsString().equals("mouse-press") ? 1 : 0, 0);
            }
            case "scroll" -> {
                var method = net.minecraft.client.MouseHandler.class.getDeclaredMethod("onScroll", long.class, double.class, double.class);
                method.setAccessible(true); method.invoke(mc.mouseHandler, mc.getWindow().getWindow(), 0., 1.);
            }
            case "focus" -> mc.setWindowActive(command.get("active").getAsBoolean());
            case "editor-binding" -> {
                int code = command.get("key").getAsInt();
                if (code != 344 && code != 296) throw new IllegalArgumentException("Unexpected editor test binding");
                var binding = (KeyMapping) Class.forName("com.moulberry.axiom.ClientEvents").getField("toggleEditorUiKeyBind").get(null);
                binding.setKeyModifierAndCode(net.neoforged.neoforge.client.settings.KeyModifier.NONE,
                        com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(code));
                KeyMapping.resetMapping();
            }
            case "chat" -> mc.setScreen(new ChatScreen(""));
            case "close" -> mc.setScreen(null);
            case "clear", "finish" -> {
                for (int code : java.util.Set.copyOf(ClientModifierProbe.heldKeys)) {
                    ClientModifierProbe.heldKeys.remove(code);
                    mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), code, 0, 0, 0);
                }
                KeyMapping.releaseAll();
                if (command.get("action").getAsString().equals("finish")) {
                    ClientModifierProbe.controlledInput = false;
                    mc.setScreen(null);
                }
            }
            case "state", "conflicts" -> { }
            default -> throw new IllegalArgumentException("Unknown Axiom input fixture action");
        }
        var events = Class.forName("com.moulberry.axiom.ClientEvents");
        var mapping = (KeyMapping) events.getField("contextMenuKeyBind").get(null);
        var editor = (KeyMapping) events.getField("toggleEditorUiKeyBind").get(null);
        var manager = Class.forName("com.moulberry.axiom.ContextMenuManager");
        var config = Class.forName("com.moulberry.axiom.Axiom").getField("configuration").get(null);
        var context = config.getClass().getField("contextMenu").get(config);
        var result = new JsonObject();
        result.addProperty("scope", "Original natural Axiom/Effortless ticks and keyboard dispatcher; fixture physical polling, not OS keyboard qualification");
        result.addProperty("contextActive", (boolean) manager.getMethod("isActive").invoke(manager.getMethod("getInstance").invoke(null)));
        result.addProperty("editorActive", (boolean) Class.forName("com.moulberry.axiom.editor.EditorUI").getMethod("isActive").invoke(null));
        result.addProperty("screen", mc.screen == null ? "none" : mc.screen.getClass().getName());
        result.addProperty("autoSwapToCreative", context.getClass().getField("autoSwapToCreative").getBoolean(context));
        result.addProperty("contextKey", mapping.getKey().getName());
        result.addProperty("contextModifier", mapping.getKeyModifier().name());
        result.addProperty("editorKey", editor.getKey().getName());
        result.addProperty("editorModifier", editor.getKeyModifier().name());
        result.addProperty("controlledInput", ClientModifierProbe.controlledInput);
        if (command.get("action").getAsString().equals("conflicts")) {
            var method = Class.forName("com.moulberry.axiom.AxiomClient")
                    .getDeclaredMethod("getEditorUiKeybindConflicts", Minecraft.class);
            method.setAccessible(true);
            long wrappers = java.util.Arrays.stream(events.getDeclaredMethods())
                    .filter(candidate -> candidate.getName().endsWith("$firstEditor") || candidate.getName().endsWith("$secondEditor")).count();
            result.addProperty("editorConsumeWrappers", wrappers);
            Object conflict = method.invoke(null, mc);
            result.addProperty("originalConflictText", conflict == null ? "" : ((net.minecraft.network.chat.Component) conflict).getString());
            var oldKey = mapping.getKey(); var oldModifier = mapping.getKeyModifier();
            try {
                mapping.setKeyModifierAndCode(net.neoforged.neoforge.client.settings.KeyModifier.NONE, editor.getKey());
                KeyMapping.resetMapping();
                Object duplicate = method.invoke(null, mc);
                result.addProperty("duplicateConflictText", duplicate == null ? "" : ((net.minecraft.network.chat.Component) duplicate).getString());
                result.addProperty("duplicateExpectedLabel", net.minecraft.network.chat.Component.translatable(mapping.getName()).getString());
            } finally { mapping.setKeyModifierAndCode(oldModifier, oldKey); KeyMapping.resetMapping(); }
        }
        ProbeStateFiles.write(root.resolve("axiom-input-proof.json"), result.toString());
    }
}
