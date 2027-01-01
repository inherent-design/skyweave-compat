package design.inherent.skyweavecompat.terrain;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import java.util.*;

/** Server messages remain readable when a recipient lacks matching client language assets. */
public final class LocatorText {
    private static final Map<String, String> ENGLISH = english();
    private LocatorText() {}
    public static Component text(String domain, String key, Object... args) {
        String full = "skyweave_compat." + domain + "." + key;
        return Component.translatableWithFallback(full, Objects.requireNonNull(ENGLISH.get(full), full), args);
    }
    /** Retain the translation and any explicit action styles on nested components. */
    public static MutableComponent fields(String domain, String key, Object... args) {
        Object[] values = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            values[i] = args[i] instanceof Component c ? c
                    : Component.literal(String.valueOf(args[i])).withStyle(ChatFormatting.WHITE);
        }
        return text(domain, key, values).copy().withStyle(ChatFormatting.GRAY);
    }

    public static Component action(String domain, String label, String suffix) {
        var color = suffix.startsWith("cancel ") ? ChatFormatting.RED : ChatFormatting.AQUA;
        var command = "/skyweave " + domain + " " + suffix;
        return text(domain, label).copy().withStyle(style -> style.withColor(color)
                .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, command)));
    }

    private static Map<String, String> english() {
        try (var stream = LocatorText.class.getResourceAsStream("/assets/skyweave_compat/lang/en_us.json")) {
            if (stream == null) throw new IllegalStateException("Locator language is missing");
            var object = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(stream,
                    java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            var result = new HashMap<String, String>();
            object.entrySet().forEach(entry -> result.put(entry.getKey(), entry.getValue().getAsString()));
            return Map.copyOf(result);
        } catch (java.io.IOException failure) { throw new IllegalStateException("Cannot read locator language", failure); }
    }
}
