package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.neoforged.fml.ModList;

/** Real native message/tutorial owners in a separately marked disposable input fixture. */
final class ClientOnboardingProbe {
    private ClientOnboardingProbe() {}

    static void run(Path root, Minecraft mc) throws Exception {
        if (!Files.isRegularFile(root.resolve("onboarding-review-fixture.json"))
                || !Files.isRegularFile(root.resolve("axiom-input-fixture.json"))
                || mc.player == null || mc.getSingleplayerServer() == null)
            throw new IllegalStateException("Expected an isolated onboarding input fixture");
        var result = new JsonObject();
        result.addProperty("scope", "Original Axiom callbacks/tutorial owner and native IPN option; temporary fixture flags only, no personal instance");
        var axiom = Class.forName("com.moulberry.axiom.Axiom");
        Object config = axiom.getField("configuration").get(null);
        Object internal = config.getClass().getField("internal").get(config);
        var flags = new java.util.LinkedHashMap<String, Boolean>();
        for (String name : List.of("shownIntroduction", "hadEditorUIOpen", "showOpenConfigTip", "showOpenContextMenuTip", "showOpenEditorTip"))
            flags.put(name, internal.getClass().getField(name).getBoolean(internal));
        var history = Set.copyOf((Set<?>) internal.getClass().getField("completedTutorials").get(internal));
        var owner = Class.forName("com.moulberry.axiom.AxiomClient");
        var callback = owner.getMethod("onAxiomEnabled", Minecraft.class);
        var messages = new JsonObject();
        try {
            internal.getClass().getField("shownIntroduction").setBoolean(internal, true);
            internal.getClass().getField("hadEditorUIOpen").setBoolean(internal, false);
            for (String selected : List.of("showOpenConfigTip", "showOpenContextMenuTip", "showOpenEditorTip")) {
                for (String name : List.of("showOpenConfigTip", "showOpenContextMenuTip", "showOpenEditorTip"))
                    internal.getClass().getField(name).setBoolean(internal, name.equals(selected));
                int before = chat(mc).size(); callback.invoke(null, mc);
                messages.add(selected, addedChat(mc, before));
                if (!internal.getClass().getField(selected).getBoolean(internal))
                    throw new IllegalStateException("Onboarding suppression consumed native hint history");
            }
            // Genuine duplicates must still go through Axiom's actual warning callback.
            var events = Class.forName("com.moulberry.axiom.ClientEvents");
            var context = (KeyMapping) events.getField("contextMenuKeyBind").get(null);
            var editor = (KeyMapping) events.getField("toggleEditorUiKeyBind").get(null);
            var oldKey = context.getKey(); var oldModifier = context.getKeyModifier();
            try {
                context.setKeyModifierAndCode(net.neoforged.neoforge.client.settings.KeyModifier.NONE, editor.getKey());
                KeyMapping.resetMapping(); int before = chat(mc).size(); callback.invoke(null, mc);
                result.add("duplicateWarnings", addedChat(mc, before));
            } finally { context.setKeyModifierAndCode(oldModifier, oldKey); KeyMapping.resetMapping(); }
        } finally {
            for (var flag : flags.entrySet()) internal.getClass().getField(flag.getKey()).setBoolean(internal, flag.getValue());
        }
        result.add("openingHints", messages);
        result.addProperty("savedFlagsRestored", flags.entrySet().stream().allMatch(flag -> {
            try { return internal.getClass().getField(flag.getKey()).getBoolean(internal) == flag.getValue(); }
            catch (ReflectiveOperationException error) { throw new IllegalStateException(error); }
        }));

        var manager = Class.forName("com.moulberry.axiom.editor.tutorial.TutorialManager");
        var stage = Class.forName("com.moulberry.axiom.editor.tutorial.TutorialStage");
        var tutorial = Class.forName("com.moulberry.axiom.editor.tutorial.Tutorial");
        Object oldStage = manager.getMethod("getCurrentStage").invoke(null);
        try {
            manager.getMethod("setStage", stage).invoke(null, new Object[]{null});
            Object selected = tutorial.getField("MAGIC_SELECT_TOOL").get(null);
            var completed = tutorial.getDeclaredField("completed"); completed.setAccessible(true);
            if (completed.getBoolean(selected)) throw new IllegalStateException("Fresh control tutorial was already completed");
            tutorial.getMethod("initiateIfNotCompleted").invoke(selected);
            result.addProperty("tutorialStarted", manager.getMethod("getCurrentStage").invoke(null) != null);
        } finally { manager.getMethod("setStage", stage).invoke(null, oldStage); }
        result.addProperty("tutorialHistoryUnchanged", history.equals(internal.getClass().getField("completedTutorials").get(internal)));

        result.addProperty("introHookCount", hookCount("com.moulberry.axiom.ClientEvents", "$introduction"));
        result.addProperty("openingHookCount", hookCount("com.moulberry.axiom.AxiomClient", "$configuration"));
        var quick = Class.forName("com.moulberry.axiom.editor.windows.operations.QuickReplaceWindow");
        var hints = java.util.Arrays.stream(quick.getDeclaredMethods()).filter(m -> m.getName().endsWith("$hint")).toList();
        result.addProperty("quickReplaceHookCount", hints.size());
        if (hints.size() == 1) {
            var hint = hints.getFirst(); hint.setAccessible(true);
            result.addProperty("quickReplaceEffectiveHint", (boolean) hint.invoke(null, true));
        }
        var ledger = mc.getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                .resolve("effortlessbuilding/welcome_messages.json");
        result.addProperty("effortlessLedgerExists", Files.isRegularFile(ledger));
        result.addProperty("ipnPresent", ModList.get().isLoaded("inventoryprofilesnext"));
        if (ModList.get().isLoaded("inventoryprofilesnext")) {
            var settings = Class.forName("org.anti_ad.mc.ipnext.config.ModSettings");
            Object flag = settings.getMethod("getENABLE_UPDATES_CHECK").invoke(settings.getField("INSTANCE").get(null));
            boolean saved = (boolean) flag.getClass().getMethod("getValue").invoke(flag);
            result.addProperty("ipnUpdatesCheck", saved);
            var version = Class.forName("org.anti_ad.mc.common.moreinfo.SemVer");
            Object newer = version.getMethod("parse", String.class).invoke(null, "999.0.0");
            Object current = version.getMethod("parse", String.class).invoke(null, "2.2.5");
            var callbackType = Class.forName("org.anti_ad.mc.ipnext.IPNInfoManager$doCheckVersion$1$1");
            var instance = callbackType.getDeclaredField("INSTANCE"); instance.setAccessible(true);
            var invoke = callbackType.getDeclaredMethod("invoke", version, version, boolean.class); invoke.setAccessible(true);
            long before = versionMessageTimers(); invoke.invoke(instance.get(null), newer, current, true);
            result.addProperty("ipnQuietCreatedTimer", versionMessageTimers() > before);
            try {
                flag.getClass().getMethod("setValue", Object.class).invoke(flag, true);
                before = versionMessageTimers(); invoke.invoke(instance.get(null), newer, current, true);
                result.addProperty("ipnEnabledCreatedTimer", versionMessageTimers() > before);
            } finally { flag.getClass().getMethod("setValue", Object.class).invoke(flag, saved); }
            result.addProperty("ipnOptionRestored", saved == (boolean) flag.getClass().getMethod("getValue").invoke(flag));
        }
        ProbeStateFiles.write(root.resolve("onboarding-proof.json"), result.toString());
    }

    static void chatState(Path root, Minecraft mc) throws Exception {
        if (!Files.isRegularFile(root.resolve("onboarding-review-fixture.json")))
            throw new IllegalStateException("Expected isolated onboarding fixture");
        var messages = new JsonArray();
        for (var message : chat(mc)) {
            String text = ((net.minecraft.network.chat.Component) message.getClass().getMethod("content").invoke(message)).getString();
            if (text.contains("Inventory Profiles Next:")) messages.add(text);
        }
        ProbeStateFiles.write(root.resolve("onboarding-chat-proof.json"), messages.toString());
    }
    private static long versionMessageTimers() {
        return Thread.getAllStackTraces().keySet().stream().filter(t -> t.isAlive() && t.getName().equals("versionMessage")).count();
    }
    private static long hookCount(String owner, String suffix) throws Exception {
        return java.util.Arrays.stream(Class.forName(owner).getDeclaredMethods()).filter(m -> m.getName().endsWith(suffix)).count();
    }
    private static List<?> chat(Minecraft mc) throws Exception {
        var field = net.minecraft.client.gui.components.ChatComponent.class.getDeclaredField("allMessages");
        field.setAccessible(true); return (List<?>) field.get(mc.gui.getChat());
    }
    private static JsonArray addedChat(Minecraft mc, int previous) throws Exception {
        var messages = chat(mc); var added = new JsonArray();
        if (messages.size() < previous) throw new IllegalStateException("Unexpected chat retirement in bounded message fixture");
        for (var message : messages.subList(0, messages.size() - previous))
            added.add(((net.minecraft.network.chat.Component) message.getClass().getMethod("content").invoke(message)).getString());
        return added;
    }
}
