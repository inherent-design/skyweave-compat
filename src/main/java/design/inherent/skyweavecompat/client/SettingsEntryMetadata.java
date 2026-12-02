package design.inherent.skyweavecompat.client;

import design.inherent.reform.definition.FieldPath;
import design.inherent.reform.minecraft.client.ClientEntryMetadata;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.configuration.JsonSettings;
import design.inherent.skyweavecompat.configuration.NativeFields;
import design.inherent.skyweavecompat.configuration.NativeSettingsPolicy;
import design.inherent.skyweavecompat.configuration.ReformDocuments;
import design.inherent.skyweavecompat.configuration.SettingsCatalog;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;

/** Static catalog facts only; live permission, availability and observed effects keep their owners. */
final class SettingsEntryMetadata {
    private SettingsEntryMetadata() {}

    static Map<FieldPath, ClientEntryMetadata> json(JsonSettings.Definition source, boolean runningWorld) {
        var entry = SettingsCatalog.file(source.filename());
        var facts = new LinkedHashMap<FieldPath, ClientEntryMetadata>();
        for (var field : source.fields()) facts.put(ReformDocuments.path(field.key()),
                entry(runningWorld ? SettingsCatalog.Scope.SERVER : entry.scope(),
                        runningWorld ? text("world_apply") : requirement(entry.timing(field.key()))));
        return Map.copyOf(facts);
    }

    static Map<FieldPath, ClientEntryMetadata> nativeFields(SettingsCatalog.FileEntry source, List<NativeFields.Field> fields) {
        var facts = new LinkedHashMap<FieldPath, ClientEntryMetadata>();
        for (var field : fields) facts.put(NativeSettingsPolicy.path(field),
                entry(source.scope(), requirement(field.timing(source.filename()))));
        return Map.copyOf(facts);
    }

    static Map<FieldPath, ClientEntryMetadata> startup() {
        var facts = new LinkedHashMap<FieldPath, ClientEntryMetadata>();
        for (var feature : Feature.values()) facts.put(FieldPath.ROOT.field(feature.key),
                entry(SettingsCatalog.scope(feature), requirement(SettingsCatalog.Timing.GAME_RESTART)));
        return Map.copyOf(facts);
    }

    private static ClientEntryMetadata entry(SettingsCatalog.Scope scope, Component requirement) {
        return new ClientEntryMetadata(List.of(
                new ClientEntryMetadata.Fact(ClientEntryMetadata.Kind.APPLICABILITY,
                        text("scope." + scope.name().toLowerCase(java.util.Locale.ROOT))),
                new ClientEntryMetadata.Fact(ClientEntryMetadata.Kind.APPLICATION_REQUIREMENT, requirement)));
    }

    private static Component requirement(SettingsCatalog.Timing timing) {
        // Keep original catalog timing: OWNER_MANAGED cannot recover mixed or unverified effects.
        return text("requirement." + timing.name().toLowerCase(java.util.Locale.ROOT));
    }

    private static Component text(String key) {
        return Component.translatable("skyweave_compat.settings.metadata." + key);
    }
}
