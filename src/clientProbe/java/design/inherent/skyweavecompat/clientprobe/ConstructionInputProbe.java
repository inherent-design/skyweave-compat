package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import dev.tazer.clutternomore.client.ClutterNoMoreClient;
import design.inherent.skyweavecompat.client.input.NativeInputAdmission;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.settings.KeyModifier;

/** Native CNM callbacks and native key-owner lookup, with explicit fixture physical input. */
final class ConstructionInputProbe {
    private ConstructionInputProbe() {}

    static JsonObject observe(Minecraft mc, String id) throws Exception {
        if (!Boolean.getBoolean("skyweave_compat.probe.modifiers") || !mc.isWindowActive()
                || mc.screen != null || ClientModifierProbe.controlledInput || !ClientModifierProbe.heldKeys.isEmpty()
                || ClutterNoMoreClient.getOverlay() != null)
            throw new IllegalStateException("Expected clean owned input fixture and admitted polling observer");
        if (!ClutterNoMoreClient.CONFIG.hold.value().name().equals("HOLD"))
            throw new IllegalStateException("This explicit case covers native HOLD mode only");
        var mapping = ClutterNoMoreClient.SHAPE_KEY;
        var savedKey = mapping.getKey(); var savedModifier = mapping.getKeyModifier();
        var result = new JsonObject();
        result.addProperty("scope", "Actual native public callbacks/KeyMappingLookup; injected physical-key state, no OS keyboard or Jade consumer claim");
        result.addProperty("originalKey", savedKey.getName());
        var before = mc.player.getMainHandItem().copy();
        try {
            mapping.setKeyModifierAndCode(KeyModifier.NONE, InputConstants.Type.KEYSYM.getOrCreate(93));
            KeyMapping.resetMapping();
            ClientModifierProbe.controlledInput = true; ClientModifierProbe.heldKeys.add(93);
            if (id.equals("input_cnm_modified")) ClientModifierProbe.heldKeys.add(340);
            if (id.equals("input_cnm_text")) mc.setScreen(new TextScreen());
            result.addProperty("nativeMappingAdmitted", NativeInputAdmission.active(mapping));
            result.addProperty("focusedText", mc.screen instanceof TextScreen text && text.field.isFocused());
            if (mc.screen == null) ClutterNoMoreClient.onKeyInput(93, 1);
            else ClutterNoMoreClient.onKeyPress(mc.screen, 93);
            ClutterNoMoreClient.onClientTick(mc);
            result.addProperty("overlayOpened", ClutterNoMoreClient.getOverlay() != null);
            result.addProperty("iconsVisible", ClutterNoMoreClient.isRenderingIcons());
            result.addProperty("heldItemUnchanged", net.minecraft.world.item.ItemStack.matches(before, mc.player.getMainHandItem()));
        } finally {
            ClientModifierProbe.heldKeys.clear();
            ClutterNoMoreClient.onKeyInput(93, 0); ClutterNoMoreClient.onKeyReleased(93);
            if (mc.screen instanceof TextScreen) mc.setScreen(null);
            ClutterNoMoreClient.onClientTick(mc);
            ClientModifierProbe.controlledInput = false;
            mapping.setKeyModifierAndCode(savedModifier, savedKey); KeyMapping.resetMapping();
        }
        result.addProperty("overlayReleased", ClutterNoMoreClient.getOverlay() == null);
        result.addProperty("iconsReleased", !ClutterNoMoreClient.isRenderingIcons());
        result.addProperty("mappingRestored", mapping.getKey().equals(savedKey) && mapping.getKeyModifier() == savedModifier);
        result.addProperty("physicalInputRestored", !ClientModifierProbe.controlledInput && ClientModifierProbe.heldKeys.isEmpty());
        return result;
    }

    static JsonObject observeAltOwners(Minecraft mc) throws Exception {
        if (!Boolean.getBoolean("skyweave_compat.probe.modifiers") || !mc.isWindowActive() || mc.screen != null
                || ClientModifierProbe.controlledInput || !ClientModifierProbe.heldKeys.isEmpty() || ClutterNoMoreClient.getOverlay() != null)
            throw new IllegalStateException("Expected clean owned input fixture");
        var cnm = ClutterNoMoreClient.SHAPE_KEY;
        var effortless = (KeyMapping) Class.forName("neoforge.nl.requios.effortlessbuilding.utilities.KeyBindings").getField("openRadialMenu").get(null);
        if (cnm.getKey().getValue() != 342 || cnm.getKeyModifier() != KeyModifier.NONE
                || effortless.getKey().getValue() != 342 || effortless.getKeyModifier() != KeyModifier.CONTROL)
            throw new IllegalStateException("Expected actual loaded CNM LeftAlt / Effortless Mod+LeftAlt seeds");
        var tick = Class.forName("neoforge.nl.requios.effortlessbuilding.NeoForgeClientSetup$GameEvents")
                .getMethod("onClientTick", net.neoforged.neoforge.client.event.ClientTickEvent.Post.class);
        var out = new JsonObject(); var before = mc.player.getMainHandItem().copy();
        int mod = Minecraft.ON_OSX ? 343 : 341;
        out.addProperty("scope", "Actual loaded mappings, native keyboard callbacks and original Effortless radial ticks; controlled physical polling, no OS key injection or personal preference writes");
        out.addProperty("platformModifier", Minecraft.ON_OSX ? "Command" : "Control");
        var conflicts = new com.google.gson.JsonArray();
        for (var k : mc.options.keyMappings) if (k != effortless && k.getKey().getValue() == 342 && k.getKeyModifier() == KeyModifier.CONTROL) conflicts.add(k.getName());
        out.add("otherRegisteredModLeftAltOwners", conflicts);
        ClientModifierProbe.controlledInput = true;
        try {
            event(mc, 342, 1); ClutterNoMoreClient.onClientTick(mc); tick.invoke(null, new net.neoforged.neoforge.client.event.ClientTickEvent.Post());
            out.addProperty("nativeMappingAdmitted", NativeInputAdmission.active(cnm));
            out.addProperty("overlayOpened", ClutterNoMoreClient.getOverlay() != null);
            out.addProperty("plainEffortlessClosed", mc.screen == null);
            event(mc, 342, 0); ClutterNoMoreClient.onClientTick(mc);
            out.addProperty("plainReleaseClean", mc.screen == null && ClutterNoMoreClient.getOverlay() == null);
            for (boolean modifierFirst : new boolean[]{true, false}) {
                event(mc, mod, 1); event(mc, 342, 1); ClutterNoMoreClient.onClientTick(mc);
                var route = new JsonObject(); route.addProperty("cnmAdmitted", NativeInputAdmission.active(cnm)); route.addProperty("effortlessAdmitted", NativeInputAdmission.active(effortless)); route.addProperty("cnmOverlayPresent", ClutterNoMoreClient.getOverlay() != null); route.addProperty("radialMappingDown", effortless.isDown()); route.addProperty("modifierActive", KeyModifier.CONTROL.isActive(null));
                boolean onlyEffortless = !NativeInputAdmission.active(cnm) && NativeInputAdmission.active(effortless) && ClutterNoMoreClient.getOverlay() == null;
                tick.invoke(null, new net.neoforged.neoforge.client.event.ClientTickEvent.Post());
                boolean opened = radial(mc); route.addProperty("opened", opened); route.addProperty("screenClass", mc.screen == null ? "none" : mc.screen.getClass().getName()); if (radial(mc)) mc.screen.tick(); route.addProperty("retained", radial(mc)); out.add(modifierFirst ? "modifierFirstRouteDetails" : "primaryFirstRouteDetails", route);
                out.addProperty(modifierFirst ? "modifierRouteExclusive" : "repeatModifierRouteExclusive", onlyEffortless && opened && radial(mc));
                event(mc, modifierFirst ? mod : 342, 0); if (radial(mc)) mc.screen.tick();
                out.addProperty(modifierFirst ? "modifierFirstReleaseClean" : "primaryFirstReleaseClean", mc.screen == null);
                event(mc, modifierFirst ? 342 : mod, 0); ClutterNoMoreClient.onClientTick(mc);
                if (mc.screen != null) throw new IllegalStateException("Original radial did not release");
            }
            event(mc, 342, 1); ClutterNoMoreClient.onClientTick(mc);
            out.addProperty("plainReopensAfterModified", ClutterNoMoreClient.getOverlay() != null && mc.screen == null);
            event(mc, 342, 0); ClutterNoMoreClient.onClientTick(mc);
            mc.setScreen(new TextScreen()); event(mc, 342, 1); ClutterNoMoreClient.onClientTick(mc);
            var text = new JsonObject(); text.addProperty("isTextScreen", mc.screen instanceof TextScreen); text.addProperty("focused", mc.screen instanceof TextScreen t && t.field.isFocused()); text.addProperty("cnmAdmitted", NativeInputAdmission.active(cnm)); text.addProperty("overlayPresent", ClutterNoMoreClient.getOverlay() != null); text.addProperty("iconsVisible", ClutterNoMoreClient.isRenderingIcons()); out.add("textDetails", text);
            out.addProperty("focusedTextProtected", mc.screen instanceof TextScreen && ClutterNoMoreClient.getOverlay() == null && !ClutterNoMoreClient.isRenderingIcons());
            event(mc, 342, 0); mc.setScreen(null); ClutterNoMoreClient.onClientTick(mc);
            out.addProperty("heldItemUnchanged", net.minecraft.world.item.ItemStack.matches(before, mc.player.getMainHandItem()));
        } finally {
            for (int held : java.util.Set.copyOf(ClientModifierProbe.heldKeys)) event(mc, held, 0);
            ClutterNoMoreClient.onKeyReleased(342); mc.setScreen(null); ClutterNoMoreClient.onClientTick(mc);
            ClientModifierProbe.controlledInput = false; ClientModifierProbe.heldKeys.clear();
        }
        out.addProperty("overlayReleased", ClutterNoMoreClient.getOverlay() == null);
        out.addProperty("iconsReleased", !ClutterNoMoreClient.isRenderingIcons());
        out.addProperty("mappingRestored", cnm.getKey().getValue() == 342 && cnm.getKeyModifier() == KeyModifier.NONE && effortless.getKey().getValue() == 342 && effortless.getKeyModifier() == KeyModifier.CONTROL);
        out.addProperty("physicalInputRestored", !ClientModifierProbe.controlledInput && ClientModifierProbe.heldKeys.isEmpty());
        out.addProperty("noRegisteredChordConflict", conflicts.isEmpty());
        return out;
    }
    private static boolean radial(Minecraft mc) { return mc.screen != null && mc.screen.getClass().getName().equals("neoforge.nl.requios.effortlessbuilding.screen.RadialMenu"); }
    private static void event(Minecraft mc, int key, int action) {
        if (action == 0) ClientModifierProbe.heldKeys.remove(key); else ClientModifierProbe.heldKeys.add(key);
        mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), key, 0, action, 0);
    }

    private static final class TextScreen extends Screen {
        private EditBox field;
        TextScreen() { super(Component.literal("Owned construction text-input control")); }
        @Override protected void init() {
            field = addRenderableWidget(new EditBox(font, 20, 20, 180, 20, Component.literal("Query")));
            setInitialFocus(field); field.setFocused(true);
        }
        @Override public boolean isPauseScreen() { return false; }
    }
}
