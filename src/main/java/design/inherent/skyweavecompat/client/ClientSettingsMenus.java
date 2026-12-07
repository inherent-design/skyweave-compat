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
import design.inherent.reform.presentation.ViewKey;
import design.inherent.reform.presentation.ViewStateKey;
import design.inherent.reform.value.ValueTypes;
import design.inherent.reform.owner.PolicyRefusal;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.FeatureSettings;
import design.inherent.skyweavecompat.OptionalIntegrations;
import design.inherent.skyweavecompat.SkyweaveCompat;
import design.inherent.skyweavecompat.configuration.NativeSettingsPolicy;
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
    private final ClientKeyBindings keys;
    private SettingsFiles files;
    private ShaderOperation shaders;

    ClientSettingsMenus(IEventBus bus, ModContainer container, TerrainProfileForms terrain,
            StartupFeatureForm startup, NativePreferences nativePreferences) {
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
        if (!client.player.hasPermissions(2)) return Optional.of(text("server_requires_operator"));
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
        var groups = catalog(forms);
        groups.add(new ClientWorkflowLayout.Group(List.of(
                category("catalog/files", "status_files", "files_status_help")), List.of(), files.actions()));
        var controlForm = keys.form(text("controls"));
        forms.put("controls", controlForm);
        groups.add(new ClientWorkflowLayout.Group(List.of(
                category("catalog/interface", "category.interface", "category_help.interface"),
                category("catalog/interface/task/controls", "task.controls", "task_help.controls")),
                List.of(placement(id("controls/keys"), controlForm, controlForm.title(), Component.empty(), Optional.empty(), Set.of())
                        .inSection(new ClientWorkflowLayout.Section(id("section/controls"), text("controls"), Component.empty())
                                .withEyebrow(text("mod.skyweave_compat")))), List.of()));
        var reviews = terrain == null ? List.<ClientWorkflowLayout.ReviewScope>of() : List.of(terrain.review());
        var world = category("context/running_world", "running_server", "world_entry_help");
        groups.add(new ClientWorkflowLayout.Group(List.of(world), List.of(), List.of()));
        var layout = new ClientWorkflowLayout(coalesce(documentDestinations(groups, List.copyOf(forms.values()))), reviews);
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
        retained[0] = ClientEditingWorkflow.open(parent, List.copyOf(forms.values()), layout,
                workspace("local_files", "local_home_help", layout).withView(worldView));
        return retained[0].screen();
    }

    private ArrayList<ClientWorkflowLayout.Group> catalog(Map<String, ClientForm> forms) {
        var groups = new ArrayList<ClientWorkflowLayout.Group>();
        for (var page : SettingsCatalog.pages()) for (var section : page.sections()) {
            var placements = new ArrayList<ClientWorkflowLayout.Placement>();
            var actions = new ArrayList<ClientWorkflowLayout.Action<?>>();
            var task = SettingsCatalog.task(page.groups().getFirst());
            String prefix = "catalog/" + task.id();
            for (var item : section.items()) {
                if (item instanceof SettingsCatalog.Fix fix) {
                    var entry = SettingsCatalog.entry(fix.feature());
                    placements.add(placement(id("features/" + fix.feature().key), forms.get(FeatureSettings.FILE),
                            Component.translatable(entry.labelKey()), Component.empty(),
                            Optional.of(FieldPath.ROOT.field(fix.feature().key)), Set.of(ApplicationEffects.Timing.GAME_RESTART)));
                } else if (item instanceof SettingsCatalog.Preference preference) {
                    String key = switch (preference.key()) {
                        case "images" -> "itemImages";
                        case "symbols" -> "conditionSymbols";
                        case "notifications" -> "notifications";
                        default -> throw new IllegalArgumentException("Unknown journal preference");
                    };
                    placements.add(placement(id("journal/" + preference.key()), forms.get("skyweave_compat-journal-client.toml"),
                            Component.translatable("skyweave_compat.journal." + preference.key()),
                            Component.translatable("skyweave_compat.journal." + preference.key() + "_description"),
                            Optional.of(FieldPath.ROOT.field(key)), Set.of(ApplicationEffects.Timing.OWNER_MANAGED)));
                } else if (item instanceof SettingsCatalog.File file) {
                    var entry = file.entry();
                    var form = forms.get(entry.filename());
                    if (entry.help().equals("rendering_client") && !nativePreferences.fields(entry).isEmpty()) {
                        nativePreferences.fields(entry).stream().filter(field -> entry.presents(page, field.key())).forEach(field ->
                                placements.add(placement(id("files/" + page.id() + "/" + entry.help() + "/" + field.key().toLowerCase(Locale.ROOT)), form,
                                        field.spec().getTranslationKey() == null ? Component.literal(field.key())
                                                : Component.translatable(field.spec().getTranslationKey()),
                                        Component.empty(),
                                        Optional.of(NativeSettingsPolicy.path(field)), Set.of(NativeSettingsPolicy.timing(entry.timing(field.key()))))));
                    } else {
                        var documentFrame = new ClientWorkflowLayout.Section(id(section.id() + "/" + entry.help()),
                                Component.translatable(entry.labelKey()), Component.empty()).withEyebrow(
                                Component.translatable("skyweave_compat.settings.document_context",
                                        text("mod." + page.label()), text(section.kind().label)));
                        placements.add(placement(id("files/" + page.id() + "/" + entry.help()), form,
                                Component.translatable(entry.labelKey()), SettingsPresentation.documentHelp(entry),
                                Optional.empty(), nativePreferences.fields(entry).isEmpty()
                                        ? Set.of(NativeSettingsPolicy.timing(entry.timing()))
                                        : nativePreferences.fields(entry).stream().map(field -> NativeSettingsPolicy.timing(field.timing(entry.filename())))
                                                .collect(java.util.stream.Collectors.toSet())).inSection(documentFrame));
                    }
                } else if (item instanceof SettingsCatalog.ShaderWorkspace && shaders != null) {
                    actions.add(shaders.action());
                    actions.add(shaders.statusAction());
                }
            }
            var frame = new ClientWorkflowLayout.Section(id(section.id()), text(section.kind().label),
                    Component.empty())
                    .withEyebrow(text("mod." + page.label()));
            if (!placements.isEmpty() || !actions.isEmpty()) groups.add(new ClientWorkflowLayout.Group(List.of(
                    category("catalog/" + task.category.name().toLowerCase(Locale.ROOT),
                            "category." + task.category.name().toLowerCase(Locale.ROOT), "category_help." + task.category.name().toLowerCase(Locale.ROOT)),
                    category(prefix, "task." + task.key, "task_help." + task.key)),
                    placements.stream().map(placement -> placement.section().isPresent() ? placement : placement.inSection(frame)).toList(), actions));
        }
        return groups;
    }

    /** Tasks organize discovery; independently saved documents retain explicit action scope. */
    static List<ClientWorkflowLayout.Group> documentDestinations(List<ClientWorkflowLayout.Group> declared,
            List<ClientForm> forms) {
        var titles = new LinkedHashMap<DocumentId, Component>();
        forms.forEach(form -> titles.put(form.route(), form.title()));
        var result = new ArrayList<ClientWorkflowLayout.Group>();
        for (var group : declared) {
            if (group.placements().isEmpty()) { result.add(group); continue; }
            var owners = new LinkedHashMap<DocumentId, List<ClientWorkflowLayout.Placement>>();
            group.placements().forEach(placement -> owners.computeIfAbsent(placement.route(), ignored -> new ArrayList<>()).add(placement));
            for (var owner : owners.entrySet()) {
                var path = new ArrayList<>(group.path());
                var title = titles.get(owner.getKey());
                if (title == null) throw new IllegalArgumentException("Task placement has no declared document: " + owner.getKey());
                var prefix = path.isEmpty() ? "catalog" : path.getLast().id().path();
                path.add(new ClientWorkflowLayout.Category(id(prefix + "/document/" + owner.getKey().namespace() + "/" + owner.getKey().path()),
                        title, Component.empty()));
                result.add(new ClientWorkflowLayout.Group(path, owner.getValue(), List.of()));
            }
            if (!group.actions().isEmpty())
                result.add(new ClientWorkflowLayout.Group(group.path(), List.of(), group.actions()));
        }
        return List.copyOf(result);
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
        return IntegratedSettings.form(Component.translatable(entry.labelKey()), DocumentId.parse(entry.id()), 2, definition,
                new ClientFormOptions<>(SettingsPresentation.policy(design.inherent.skyweavecompat.configuration.JsonSettings.find(filename)), Map.of()))
                .withEntryFacts(SettingsEntryMetadata.json(design.inherent.skyweavecompat.configuration.JsonSettings.find(filename), true));
    }

    private static ClientWorkflowLayout.Placement placement(DocumentId id, ClientForm form, Component title, Component help,
            Optional<FieldPath> field, Set<ApplicationEffects.Timing> timings) {
        return new ClientWorkflowLayout.Placement(id, form.route(), title, field, help, timings);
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
