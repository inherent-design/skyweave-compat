package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;

/** Original Controlling screen and keyboard callbacks in an owned, disposable client. */
final class ClientSelectedBindingsProbe {
    private ClientSelectedBindingsProbe() {}

    static void observe(Path root, Minecraft mc) throws Exception {
        if (!Files.isRegularFile(root.resolve("misc-review-fixture.json")) || mc.player == null
                || mc.getSingleplayerServer() == null)
            throw new IllegalStateException("Expected an owned integrated binding fixture");
        var mapping = mc.options.keySprint;
        var originalKey = mapping.getKey();
        var originalModifier = mapping.getKeyModifier();
        var previousScreen = mc.screen;
        var rows = new JsonArray();
        try {
            for (int code : new int[]{340, 344, 341, 345, 342, 346, 75}) {
                var screen = (KeyBindsScreen) Class.forName("com.blamejared.controlling.client.NewKeyBindsScreen")
                        .getConstructor(Screen.class, net.minecraft.client.Options.class)
                        .newInstance(previousScreen, mc.options);
                mc.setScreen(screen);
                screen.selectedKey = mapping;
                // Establish the ordinary rebind state, then deliver the original native press/release.
                mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), code, 0, 1, 0);
                mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), code, 0, 0, 0);
                var row = new JsonObject();
                row.addProperty("requested", code);
                row.addProperty("actualKey", mapping.getKey().getValue());
                row.addProperty("actualModifier", mapping.getKeyModifier().name());
                row.addProperty("selectionRetired", screen.selectedKey == null);
                row.addProperty("screen", screen.getClass().getName());
                rows.add(row);
                if (!mapping.getKey().equals(InputConstants.Type.KEYSYM.getOrCreate(code))
                        || mapping.getKeyModifier() != net.neoforged.neoforge.client.settings.KeyModifier.NONE
                        || screen.selectedKey != null)
                    throw new IllegalStateException("Controlling native modifier binding differs: " + row);
            }
        } finally {
            mapping.setKeyModifierAndCode(originalModifier, originalKey);
            KeyMapping.resetMapping();
            mc.setScreen(previousScreen);
            var report = new JsonObject();
            report.add("bindings", rows);
            report.addProperty("originalBindingRestored", mapping.getKey().equals(originalKey)
                    && mapping.getKeyModifier() == originalModifier);
            ProbeStateFiles.write(root.resolve("selected-bindings-proof.json"), report.toString());
        }
    }
}
