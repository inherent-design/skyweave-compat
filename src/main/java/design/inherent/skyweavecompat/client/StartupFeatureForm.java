package design.inherent.skyweavecompat.client;

import design.inherent.reform.minecraft.client.ClientReform;
import design.inherent.reform.minecraft.client.StartupChoices;
import design.inherent.reform.minecraft.client.ClientForm;
import design.inherent.reform.minecraft.client.ClientFormOptions;
import design.inherent.reform.presentation.FormPresentation;
import design.inherent.skyweavecompat.FeatureSettings;
import design.inherent.skyweavecompat.OptionalIntegrations;
import design.inherent.skyweavecompat.configuration.ReformDocuments;
import design.inherent.skyweavecompat.configuration.SettingsCatalog;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.fml.loading.LoadingModList;

/** All feature placements share the actual next-process document and its draft. */
final class StartupFeatureForm {
    private final StartupChoices<FeatureSettings> binding;

    StartupFeatureForm(IEventBus bus, ModContainer container) {
        var active = OptionalIntegrations.startupSettings();
        var versions = new LinkedHashMap<String, String>();
        LoadingModList.get().getMods().forEach(mod -> versions.put(mod.getModId(), mod.getVersion().toString()));
        var store = ReformDocuments.startup(FMLPaths.CONFIGDIR.get(), active, versions, true);
        binding = ClientReform.using(design.inherent.reform.neoforge.client.NeoForgeClientRegistration.of(bus, container)).startupChoices( store,
                Optional.of(ReformDocuments.selectedStartup(store.schema(), active)));
    }

    design.inherent.reform.definition.Schema<FeatureSettings> schema() { return binding.schema(); }

    ClientForm form(Map<String, ClientForm> relatedForms) {
        var title = Component.translatable(SettingsCatalog.file(FeatureSettings.FILE).labelKey());
        var options = new ClientFormOptions<FeatureSettings>(FormPresentation.EMPTY.withCatalog(SettingsCatalog.startupCatalog()), Map.of())
                .withInformation(definition -> Optional.of(AdaptationInformation.describe(definition, relatedForms)))
                .withDefaults(Component.translatable("skyweave_compat.settings.startup.restore_loaded"),
                        Component.translatable("skyweave_compat.settings.startup.restore_loaded.help"));
        return binding.form(design.inherent.reform.minecraft.client.FormSpec.forSchema(binding.schema())
                .title(title).options(options).build());
    }

}
