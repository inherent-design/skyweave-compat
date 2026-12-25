/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.reflection;

import design.inherent.reform.definition.DocumentId;
import design.inherent.reform.definition.FieldPath;
import design.inherent.reform.minecraft.client.ClientEntryFacts;
import design.inherent.reform.minecraft.client.ClientForm;
import design.inherent.reform.neoforge.client.ClientRegisteredSettings;
import design.inherent.reform.neoforge.configuration.RegisteredConfig;
import design.inherent.reform.owner.ApplicationEffects;
import design.inherent.reform.presentation.FormDependencies;
import design.inherent.reform.presentation.FormPresentation;
import design.inherent.reform.validation.ValidationReport;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** One registered client document, shared by the Mods screen and embedding menus. */
@Mod(value = "reflection", dist = Dist.CLIENT)
public final class ReflectionSettings {
    private static final String TITLE = "reflection.settings.mirrors";
    private static ClientRegisteredSettings owner;

    public ReflectionSettings(IEventBus bus, ModContainer container) {
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            var config = ModConfigs.getConfigSet(ModConfig.Type.CLIENT).stream()
                    .filter(c -> c.getSpec() == MirrorOptions.SPEC && c.getModId().equals("reflection"))
                    .findFirst().orElseThrow();
            owner = ClientRegisteredSettings.registeredNeoForge(bus, container,
                    new DocumentId("reflection", "client"), config, Map.of(), RegisteredConfig.Limits.STANDARD,
                    new RegisteredConfig.Policy(candidate -> ValidationReport.VALID, ApplicationEffects.OWNER_PUBLICATION));
        }));
        container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> form().open(parent).screen());
    }

    public static ClientForm form() {
        var labels = new ArrayList<FormPresentation.FieldText>();
        var rules = new ArrayList<FormDependencies.Rule>();
        var facts = new LinkedHashMap<FieldPath, ClientEntryFacts>();
        String limit=Reflection.known() && net.minecraft.client.Minecraft.getInstance().level!=null
                ? Reflection.visibility().name().toLowerCase(java.util.Locale.ROOT) : "unknown";
        var local = new ClientEntryFacts(List.of(
                ClientEntryFacts.applicability(ClientEntryFacts.Applicability.CLIENT, text("client").copy().append("\n").append(text("visibility."+limit))),
                ClientEntryFacts.application(ClientEntryFacts.Application.IMMEDIATE, text("immediate"))));
        for (var key : List.of("enabled", "screenOnly", "reflectionDepth", "refreshRate", "resolution", "frameBackoff")) {
            var path = FieldPath.ROOT.field(key);
            labels.add(new FormPresentation.FieldText(path, TITLE + "." + key,
                    text(key).getString(), text(key + ".help").getString()));
            facts.put(path, local);
            if (key.equals("enabled")) continue;
            rules.add(rule(path, key, "enabled", "true", "enable"));
            if (!key.equals("screenOnly")) rules.add(rule(path, key, "screenOnly", "false", "camera"));
        }
        var display = new FormPresentation(List.of(), new FormDependencies(rules)).withFieldText(labels);
        return owner.form(Component.translatable(TITLE), display).withEntryFacts(facts);
    }

    private static FormDependencies.Rule rule(FieldPath path, String key, String input, String value, String reason) {
        return new FormDependencies.Rule(reason + "/" + key.toLowerCase(java.util.Locale.ROOT),
                path, FieldPath.ROOT.field(input), Set.of(value), TITLE + "." + reason, text(reason).getString());
    }

    private static Component text(String key) {
        return Component.translatable(TITLE + "." + key);
    }
}
