package design.inherent.skyweavecompat.client;

import design.inherent.reform.definition.DocumentId;
import design.inherent.reform.definition.FieldPath;
import design.inherent.reform.minecraft.client.ClientCustomView;
import design.inherent.reform.minecraft.client.ClientViewContent;
import design.inherent.reform.minecraft.client.ClientEditingWorkflow;
import design.inherent.reform.minecraft.client.ClientForm;
import design.inherent.reform.minecraft.client.ClientFormOptions;
import design.inherent.reform.minecraft.client.ClientKeyBindings;
import design.inherent.reform.minecraft.client.ClientWorkflowLayout;
import design.inherent.reform.minecraft.client.ClientWorkspacePresentation;
import design.inherent.reform.minecraft.client.HomePage;
import design.inherent.reform.minecraft.client.IntegratedSettings;
import design.inherent.reform.minecraft.client.WorkspaceIdentity;
import design.inherent.reform.owner.ApplicationEffects;
import design.inherent.reform.presentation.DestinationId;
import design.inherent.reform.presentation.FormSelection;
import design.inherent.reform.presentation.ViewKey;
import design.inherent.reform.presentation.ViewStateKey;
import design.inherent.reform.value.ValueTypes;
import design.inherent.reform.owner.PolicyRefusal;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.FeatureSettings;
import design.inherent.skyweavecompat.OptionalIntegrations;
import design.inherent.skyweavecompat.SkyweaveCompat;
import design.inherent.skyweavecompat.configuration.NativeSettingsPolicy;
import design.inherent.skyweavecompat.configuration.IntegrationCatalog;
import design.inherent.skyweavecompat.configuration.NativeFields;
import design.inherent.skyweavecompat.configuration.PolicyDefinitions;
import design.inherent.skyweavecompat.configuration.SettingsCatalog;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** Config opens the local workspace; guarded child workflows retain their own context and owner. */
final class ClientSettingsMenus {
    private final TerrainProfileForms terrain;
    private final StartupFeatureForm startup;
    private final NativePreferences nativePreferences;
    private final JsonPreferences json;
    private final design.inherent.skyweavecompat.configuration.IntegrationCatalog integrations;
    private final ClientKeyBindings keys;
    private SettingsFiles files;
    private ShaderOperation shaders;

    ClientSettingsMenus(IEventBus bus, ModContainer container, TerrainProfileForms terrain,
            StartupFeatureForm startup, NativePreferences nativePreferences) {
        integrations = design.inherent.skyweavecompat.configuration.IntegrationCatalog.load();
        this.terrain = terrain;
        this.startup = startup;
        this.nativePreferences = nativePreferences;
        json = new JsonPreferences(bus, container);
        keys = ClientKeyBindings.clientKeys(design.inherent.reform.neoforge.client.NeoForgeClientRegistration.of(bus, container), id("controls"), () ->
                Arrays.stream(Minecraft.getInstance().options.keyMappings)
                        .filter(key -> key.getName().startsWith("key.skyweave_compat.")).toList());
        if (OptionalIntegrations.enabled(Feature.SHADER_PATCHES))
            bus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() -> shaders = new ShaderOperation()));
    }

    Screen screen(Screen parent) {
        return local(parent);
    }

    private Optional<Component> serverBlocked() {
        var client = Minecraft.getInstance();
        if (client.getSingleplayerServer() == null || client.player == null)
            return Optional.of(text("server_requires_world"));
        if (!client.player.hasPermissions(3)) return Optional.of(text("server_requires_operator"));
        return Optional.empty();
    }

    private Screen local(Screen parent) {
        if (files == null) files = new SettingsFiles();
        var related = new LinkedHashMap<String, ClientForm>();
        for (var entry : SettingsCatalog.FILES) {
            if (entry.filename().equals(FeatureSettings.FILE)) continue;
            ClientForm form;
            if (TerrainProfileForms.owns(entry.filename()) && terrain != null)
                form = terrain.forms().stream().filter(value -> value.route().equals(DocumentId.parse(entry.id()))).findFirst().orElseThrow();
            else if (entry.filename().endsWith(".toml")) form = nativePreferences.form(entry);
            else form = json.form(entry);
            related.put(entry.filename(), form);
        }
        var forms = new LinkedHashMap<String, ClientForm>();
        forms.put(FeatureSettings.FILE, startup.form(related));
        forms.putAll(related);
        var controlForm = keys.form(text("controls"));
        forms.put("controls", controlForm);
        var groups = new ArrayList<>(integrationGroups(integrations, forms, nativePreferences::fields, SettingsPresentation::documentHelp));
        if (net.neoforged.fml.ModList.get().isLoaded("reflection")) {
            var mirrors = design.inherent.reflection.ReflectionSettings.form();
            forms.put("mirrors", mirrors);
            var help = Component.translatable("reflection.settings.mirrors.help");
            var category = new ClientWorkflowLayout.Category(new DocumentId("reflection", "settings"),
                    Component.translatable("reflection.settings.title"), help);
            groups.add(new ClientWorkflowLayout.Group(List.of(category),
                    List.of(placement(new DocumentId("reflection", "mirrors"), mirrors, mirrors.title(), help,
                            Optional.empty(), Set.of(ApplicationEffects.Timing.OWNER_MANAGED))), List.of()));
        }
        groups.add(new ClientWorkflowLayout.Group(List.of(
                category("catalog/files", "status_files", "files_status_help")), List.of(), files.actions()));
        if (shaders != null) groups.add(new ClientWorkflowLayout.Group(
                integrationPath(integrations, "iris", IntegrationCatalog.Host.CLIENT), List.of(),
                List.of(shaders.action(), shaders.statusAction())));
        var reviews = terrain == null ? List.<ClientWorkflowLayout.ReviewScope>of() : List.of(terrain.review());
        var world = category("context/running_world", "running_server", "world_entry_help");
        groups.add(new ClientWorkflowLayout.Group(List.of(world), List.of(), List.of()));
        var layout = new ClientWorkflowLayout(coalesce(groups), reviews);
        // Custom bodies open lazily, after the workflow reference has been assigned.
        var retained = new ClientEditingWorkflow[1];
        var worldView = new ClientCustomView<>(
                new ViewKey<>(new DestinationId(world.id()), new ViewStateKey<>(id("workspace/world_entry"), ValueTypes.bool())),
                false, (context, state) -> {
                    var open = new ClientViewContent.Action("world/open", text("world_open"), text("world_open_help"), () -> {
                        context.requireCurrent();
                        serverBlocked().ifPresent(reason -> { throw new PolicyRefusal("compat.world_unavailable", reason.getString()); });
                        retained[0].openChild(this::server);
                    });
                    return () -> new ClientViewContent(List.of(
                            new ClientViewContent.Text("world/scope", text("running_server"), text("world_entry_help")),
                            serverBlocked().<ClientViewContent.Entry>map(reason ->
                                    new ClientViewContent.Text("world/unavailable", text("world_unavailable"), reason)).orElse(open)));
                });
        var presentation = workspace("local_files", "local_home_help", layout).withView(worldView);
        retained[0] = ClientEditingWorkflow.open(parent, List.copyOf(forms.values()), layout, presentation);
        return retained[0].screen();
    }

    /** Native routes borrow existing forms; navigation never creates another editor or source. */
    static List<ClientWorkflowLayout.Group> integrationGroups(IntegrationCatalog catalog, Map<String, ClientForm> forms,
            java.util.function.Function<SettingsCatalog.FileEntry, List<NativeFields.Field>> nativeFields,
            java.util.function.Function<SettingsCatalog.FileEntry, Component> fileHelp) {
        var groups = new ArrayList<ClientWorkflowLayout.Group>();
        for (var mod : catalog.mods()) for (var host : IntegrationCatalog.Host.values()) {
            var path = integrationPath(catalog, mod, host);
            for (var kind : SettingsCatalog.SectionKind.values()) {
                var placements = new ArrayList<ClientWorkflowLayout.Placement>();
                if (kind == SettingsCatalog.SectionKind.FIXES) for (var item : catalog.features(host, mod, catalog.entries())) {
                    var feature = item.feature();
                    placements.add(placement(id("features/" + feature.key), forms.get(FeatureSettings.FILE),
                            Component.translatable(SettingsCatalog.entry(feature).labelKey()),
                            Component.translatable("skyweave_compat.settings.integration_participants",
                                    String.join(", ", item.mods().stream().map(catalog::modName).toList())),
                            Optional.of(FieldPath.ROOT.field(feature.key)), Set.of(ApplicationEffects.Timing.GAME_RESTART)));
                }
                for (var entry : SettingsCatalog.FILES) {
                    if (entry.filename().equals(FeatureSettings.FILE) || entry.section() != kind) continue;
                    var form = forms.get(entry.filename());
                    if (form == null) throw new IllegalArgumentException("Missing original settings owner: " + entry.filename());
                    var fields = nativeFields.apply(entry);
                    if (entry.help().equals("rendering_client") && !fields.isEmpty()) {
                        for (var field : fields) {
                            var owner = catalog.entry(entry.fieldOwner(field.key()).key);
                            if (!owner.primary().equals(mod) || host != IntegrationCatalog.Host.CLIENT) continue;
                            var page = SettingsCatalog.page(SettingsCatalog.group(owner.feature()));
                            placements.add(placement(id("files/" + page.id() + "/" + entry.help() + "/" + field.key().toLowerCase(Locale.ROOT)),
                                    form, field.spec().getTranslationKey() == null ? Component.literal(field.key())
                                            : Component.translatable(field.spec().getTranslationKey()), Component.empty(),
                                    Optional.of(NativeSettingsPolicy.path(field)),
                                    Set.of(NativeSettingsPolicy.timing(field.timing(entry.filename())))));
                        }
                    } else {
                        var owner = catalog.entry(entry.owners().getFirst().key);
                        var fileHost = entry.section() == SettingsCatalog.SectionKind.PREFERENCES
                                ? IntegrationCatalog.Host.CLIENT : owner.host();
                        if (!owner.primary().equals(mod) || fileHost != host) continue;
                        var timings = fields.isEmpty() ? Set.of(NativeSettingsPolicy.timing(entry.timing()))
                                : fields.stream().map(field -> NativeSettingsPolicy.timing(field.timing(entry.filename())))
                                        .collect(java.util.stream.Collectors.toSet());
                        placements.add(placement(id("files/" + entry.help()), form, form.title(),
                                fileHelp.apply(entry), Optional.empty(), timings));
                    }
                }
                if (!placements.isEmpty()) {
                    var section = new ClientWorkflowLayout.Section(id("section/mod/" + mod + "/" + host.id() + "/" + kind.name().toLowerCase(Locale.ROOT)),
                            text(kind.label), Component.empty()).withEyebrow(Component.literal(catalog.modName(mod)));
                    groups.add(new ClientWorkflowLayout.Group(path,
                            placements.stream().map(item -> item.inSection(section)).toList(), List.of()));
                }
            }
        }
        if (forms.containsKey("controls")) {
            var controls = forms.get("controls");
            groups.add(new ClientWorkflowLayout.Group(integrationPath(catalog, "skyweave_compat", IntegrationCatalog.Host.CLIENT),
                    List.of(placement(id("controls/keys"), controls, controls.title(), Component.empty(), Optional.empty(), Set.of())
                            .inSection(new ClientWorkflowLayout.Section(id("section/controls"), text("controls"), Component.empty())
                                    .withEyebrow(text("mod.skyweave_compat")))), List.of()));
        }
        return coalesce(groups);
    }

    private static List<ClientWorkflowLayout.Category> integrationPath(IntegrationCatalog catalog, String mod, IntegrationCatalog.Host host) {
        var title = mod.equals("skyweave_compat") ? text("mod.skyweave_compat")
                : Component.translatableWithFallback("skyweave_compat.settings.mod." + mod, catalog.modName(mod));
        return List.of(new ClientWorkflowLayout.Category(id("catalog/mod/" + mod), title, Component.empty()),
                new ClientWorkflowLayout.Category(id("catalog/mod/" + mod + "/" + host.id()),
                        Component.translatable("skyweave_compat.catalog.host." + host.id()), Component.empty()));
    }

    /** One navigation destination may contain many sections, without creating another editor. */
    static List<ClientWorkflowLayout.Group> coalesce(List<ClientWorkflowLayout.Group> declared) {
        var result = new LinkedHashMap<List<DocumentId>, ClientWorkflowLayout.Group>();
        for (var group : declared) {
            var key = group.path().stream().map(ClientWorkflowLayout.Category::id).toList();
            var previous = result.get(key);
            if (previous == null) result.put(key, group);
            else {
                if (!previous.path().equals(group.path()))
                    throw new IllegalArgumentException("A task destination has inconsistent labels or help: " + key);
                var placements = new ArrayList<>(previous.placements());
                placements.addAll(group.placements());
                var actions = new ArrayList<ClientWorkflowLayout.Action<?>>(previous.actions());
                actions.addAll(group.actions());
                result.put(key, new ClientWorkflowLayout.Group(previous.path(), placements, actions));
            }
        }
        return List.copyOf(result.values());
    }

    private Screen server(Screen parent) {
        var forms = List.of(
                policy("skyweave_compat-wayfinder.json", PolicyDefinitions.WAYFINDER),
                policy("skyweave_compat-search.json", PolicyDefinitions.SEARCH));
        var groups = new ArrayList<ClientWorkflowLayout.Group>();
        for (var form : forms) {
            var entry = SettingsCatalog.document(form.route().toString());
            var page = SettingsCatalog.page(entry.group());
            groups.add(new ClientWorkflowLayout.Group(List.of(
                    category("server/" + page.id(), "mod." + page.label(), "")),
                    List.of(placement(id("server/" + entry.help()), form, form.title(), Component.empty(),
                            Optional.empty(), Set.of(ApplicationEffects.Timing.OWNER_PUBLICATION))
                            .inSection(new ClientWorkflowLayout.Section(id("section/server/" + entry.help()),
                                    form.title(), Component.empty())
                                    .withEyebrow(Component.translatable("skyweave_compat.settings.document_context",
                                            text("mod." + page.label()), text("server_policy"))))), List.of()));
        }
        var layout = new ClientWorkflowLayout(groups, List.of());
        return ClientEditingWorkflow.open(parent, forms, layout,
                workspace("running_server", "server_home_help", layout)).screen();
    }

    /** Home links follow the actual authored navigation and admit no owner until selected. */
    private static ClientWorkspacePresentation workspace(String context, String help, ClientWorkflowLayout layout) {
        var featured = layout.groups().stream().filter(group -> !group.path().isEmpty())
                .map(group -> new DestinationId(group.path().getFirst().id())).distinct().toList();
        var home = new HomePage(new DestinationId(id("workspace/" + context + "/home")),
                text("home"), text(help), featured);
        var subtitle = context.equals("local_files") ? Component.empty() : text(context);
        return ClientWorkspacePresentation.standard(new WorkspaceIdentity(id("workspace/" + context),
                Component.translatable("skyweave_compat.configuration.title"), subtitle)).withHome(home);
    }

    private static <T> ClientForm policy(String filename, design.inherent.reform.definition.Schema<T> definition) {
        var entry = SettingsCatalog.file(filename);
        return IntegratedSettings.form(Component.translatable(entry.labelKey()), DocumentId.parse(entry.id()), 3, definition,
                new ClientFormOptions<>(SettingsPresentation.policy(design.inherent.skyweavecompat.configuration.JsonSettings.find(filename)), Map.of()))
                .withEntryFacts(SettingsEntryMetadata.json(design.inherent.skyweavecompat.configuration.JsonSettings.find(filename), true));
    }

    private static ClientWorkflowLayout.Placement placement(DocumentId id, ClientForm form, Component title, Component help,
            Optional<FieldPath> field, Set<ApplicationEffects.Timing> timings) {
        var selection = field.<FormSelection>map(FormSelection.Subtree::new).orElseGet(FormSelection.All::new);
        return new ClientWorkflowLayout.Placement(id, form.route(), title, selection, help, timings);
    }

    private static ClientWorkflowLayout.Category category(String id, String label, String help) {
        return new ClientWorkflowLayout.Category(id(id), text(label), help.isEmpty() ? Component.empty() : text(help));
    }
    private static DocumentId id(String path) {
        try { return new DocumentId(SkyweaveCompat.ID, path); }
        catch (IllegalArgumentException invalid) { throw new IllegalArgumentException("Invalid settings navigation identity: " + path, invalid); }
    }
    private static Component text(String key) { return Component.translatable("skyweave_compat.settings." + key); }

}
