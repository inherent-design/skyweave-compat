package design.inherent.skyweavecompat.client;

import design.inherent.reform.minecraft.client.ClientReform;
import design.inherent.reform.minecraft.client.ClientPreferences;
import design.inherent.reform.minecraft.client.ClientForm;
import design.inherent.reform.owner.ApplicationEffects;
import design.inherent.skyweavecompat.configuration.ReformDocuments;
import design.inherent.skyweavecompat.maps.MapZoomSettings;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.loading.FMLPaths;

/** Binds the admitted Hoofprint settings to their actual re:form publication. */
public final class HoofprintPreferences {
    // This owner publishes the complete preference immediately. The map's existing
    // view/connection rules, also described by entry facts, govern when it consumes
    // opening zoom; they are not a second unfinished owner-publication operation.
    private static final ApplicationEffects EFFECTS = ApplicationEffects.OWNER_PUBLICATION;

    private static ClientPreferences<MapZoomSettings> owner;

    private HoofprintPreferences() {}

    static void register(IEventBus bus, ModContainer container) {
        owner = ClientReform.using(design.inherent.reform.neoforge.client.NeoForgeClientRegistration.of(bus, container)).preferences(
                ReformDocuments.json(FMLPaths.CONFIGDIR.get(), MapZoomSettings.FILE, MapZoomSettings.definition()), EFFECTS);
    }

    static ClientForm form() {
        var source = design.inherent.skyweavecompat.configuration.JsonSettings.find(MapZoomSettings.FILE);
        return owner.form(specification(owner.schema(), source)).withEntryFacts(SettingsEntryMetadata.json(source, false));
    }

    static design.inherent.reform.minecraft.client.FormSpec<MapZoomSettings> specification(
            design.inherent.reform.definition.Schema<MapZoomSettings> schema,
            design.inherent.skyweavecompat.configuration.JsonSettings.Definition source) {
        var initial = schema.field("zoomInitial", Double.class);
        var step = schema.field("zoomStep", Double.class);
        var spec = design.inherent.reform.minecraft.client.FormSpec.forSchema(schema)
                .title(Component.translatable("skyweave_compat.settings.document.hoofprint"))
                .options(new design.inherent.reform.minecraft.client.ClientFormOptions<>(SettingsPresentation.json(source), java.util.Map.of()))
                .section("map_opening", Component.translatable("skyweave_compat.settings.section.hoofprint.opening"),
                        design.inherent.reform.minecraft.client.ui.FieldViews.number(initial))
                .section("map_scroll", Component.translatable("skyweave_compat.settings.section.hoofprint.scrolling"),
                        design.inherent.reform.minecraft.client.ui.FieldViews.number(step))
                .build();
        return spec;
    }

    /** Render-thread projection. Unchanged owner observations require neither a copy nor a disk read. */
    public static MapZoomSettings current() {
        return owner == null ? MapZoomSettings.DEFAULT : owner.active().value().orElse(MapZoomSettings.DEFAULT);
    }
}
