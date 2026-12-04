package design.inherent.skyweavecompat.client;

import design.inherent.reform.definition.FieldPath;
import design.inherent.reform.minecraft.client.ClientEntryFacts;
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

/** Owner-declared facts; a world context is not an additional physical execution side. */
final class SettingsEntryMetadata {
    private SettingsEntryMetadata() {}

    static Map<FieldPath, ClientEntryFacts> json(JsonSettings.Definition source, boolean runningWorld) {
        var entry = SettingsCatalog.file(source.filename());
        var facts = new LinkedHashMap<FieldPath, ClientEntryFacts>();
        for (var field : source.fields()) facts.put(ReformDocuments.path(field.key()), runningWorld
                ? new ClientEntryFacts(List.of(side(SettingsCatalog.Scope.SERVER),
                        new ClientEntryFacts.Fact(ClientEntryMetadata.Kind.APPLICATION_REQUIREMENT,
                                ClientEntryFacts.Icon.IMMEDIATE, text("world_apply"), text("world_apply.help"))))
                : entry(entry.scope(), entry.timing(field.key())));
        return Map.copyOf(facts);
    }

    static Map<FieldPath, ClientEntryFacts> nativeFields(SettingsCatalog.FileEntry source, List<NativeFields.Field> fields) {
        var facts = new LinkedHashMap<FieldPath, ClientEntryFacts>();
        for (var field : fields) facts.put(NativeSettingsPolicy.path(field), entry(source.scope(), field.timing(source.filename())));
        return Map.copyOf(facts);
    }

    static Map<FieldPath, ClientEntryFacts> startup() {
        var facts = new LinkedHashMap<FieldPath, ClientEntryFacts>();
        for (var feature : Feature.values()) facts.put(FieldPath.ROOT.field(feature.key),
                entry(SettingsCatalog.scope(feature), SettingsCatalog.Timing.GAME_RESTART));
        return Map.copyOf(facts);
    }

    private static ClientEntryFacts.Fact side(SettingsCatalog.Scope scope) {
        return ClientEntryFacts.applicability(ClientEntryFacts.Applicability.valueOf(scope.name()),
                text("scope." + scope.name().toLowerCase(java.util.Locale.ROOT) + ".help"));
    }

    private static ClientEntryFacts entry(SettingsCatalog.Scope scope, SettingsCatalog.Timing timing) {
        var application = switch (timing) {
            case IMMEDIATE -> ClientEntryFacts.Application.IMMEDIATE;
            case SERVER_START -> ClientEntryFacts.Application.WORLD_REOPEN;
            case GAME_RESTART -> scope == SettingsCatalog.Scope.CLIENT
                    ? ClientEntryFacts.Application.MINECRAFT_RESTART : ClientEntryFacts.Application.INSTALLATIONS_RESTART;
            case NEW_WORLD -> ClientEntryFacts.Application.NEW_WORLDS_ONLY;
            case RELOAD -> ClientEntryFacts.Application.MOD_RELOAD;
            case SCREEN_OPEN -> ClientEntryFacts.Application.VIEW_REOPEN;
            case PLAYER_JOIN -> ClientEntryFacts.Application.NEXT_JOIN;
            case MIXED -> ClientEntryFacts.Application.MIXED;
            case UNVERIFIED -> ClientEntryFacts.Application.UNKNOWN;
            case NEW_VIEW, CONFIG_LOAD -> null;
        };
        // Preserve the original precise timing; OWNER_MANAGED loses mixed and unknown requirements.
        var help = text("requirement." + timing.name().toLowerCase(java.util.Locale.ROOT));
        var effect = application == null
                ? new ClientEntryFacts.Fact(ClientEntryMetadata.Kind.APPLICATION_REQUIREMENT,
                        timing == SettingsCatalog.Timing.NEW_VIEW ? ClientEntryFacts.Icon.REOPEN : ClientEntryFacts.Icon.RELOAD,
                        help, Component.empty())
                : ClientEntryFacts.application(application, help);
        return new ClientEntryFacts(List.of(side(scope), effect));
    }

    private static Component text(String key) {
        return Component.translatable("skyweave_compat.settings.metadata." + key);
    }
}
