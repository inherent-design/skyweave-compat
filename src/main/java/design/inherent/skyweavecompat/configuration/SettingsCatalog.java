package design.inherent.skyweavecompat.configuration;

import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.FeatureSettings;
import design.inherent.skyweavecompat.FeatureSelection;
import java.util.Arrays;
import java.util.List;

/** Navigation metadata only: activation and dependency checks belong to FeatureSelection. */
public final class SettingsCatalog {
    public enum Category { INTERFACE, RENDERING, MAPS, SHIPS, MACHINES, INVENTORY, AUDIO, WORLD, MOVEMENT }
    /** Player tasks are navigation only; the original document remains its sole owner. */
    public enum Task {
        CONTROLS(Category.INTERFACE, "controls"), QUESTS(Category.INTERFACE, "quests"),
        VISUALS(Category.RENDERING, "visuals"), ANIMATION(Category.RENDERING, "animation"),
        BLOCK_EFFECTS(Category.RENDERING, "block_effects"),
        DISTANT_TERRAIN(Category.RENDERING, "distant_terrain"),
        NAVIGATION(Category.MAPS, "navigation"), SHIPS(Category.SHIPS, "ships"),
        MECHANISMS(Category.MACHINES, "mechanisms"), HARVESTING(Category.INVENTORY, "harvesting"),
        EQUIPMENT(Category.INVENTORY, "equipment"), SOUND(Category.AUDIO, "sound"), REPLAY(Category.AUDIO, "replay"),
        TERRAIN(Category.WORLD, "terrain"), POPULATION(Category.WORLD, "population"),
        HYDROLOGY(Category.WORLD, "hydrology"), FLIGHT(Category.MOVEMENT, "flight");
        public final Category category;
        public final String key;
        Task(Category category, String key) { this.category = category; this.key = key; }
        public String id() { return category.name().toLowerCase(java.util.Locale.ROOT) + "/task/" + key; }
    }

    public static Task task(Group group) {
        return switch (group) {
            case HARVEST, COOKERY, FISHING -> Task.HARVESTING;
            case COMBAT, ACCESSORIES_PREVIEW, ACCESSORIES, EASY_ANVILS, GRAVES, IPN, FTB_LIBRARY -> Task.EQUIPMENT;
            case DH, DH_CLIENT, SSRD -> Task.DISTANT_TERRAIN;
            case JOURNAL, QUESTLOG_SERVER, FTB_QUESTS -> Task.QUESTS;
            case PLAYER_ANIMATION, MODEFITE, DIEGESIS -> Task.ANIMATION;
            case FWA, AMENDMENTS, TOUCH -> Task.BLOCK_EFFECTS;

            case FLASHBACK -> Task.REPLAY;
            case WATERSHEDS -> Task.HYDROLOGY;
            case ENCOUNTERS, MINECRAFT_WORLD, BETTER_VILLAGE, VILLAGES -> Task.POPULATION;
            default -> switch (group.category) {
                case INTERFACE -> Task.CONTROLS;
                case RENDERING -> Task.VISUALS;
                case MAPS -> Task.NAVIGATION;
                case SHIPS -> Task.SHIPS;
                case MACHINES -> Task.MECHANISMS;
                case INVENTORY -> Task.EQUIPMENT;
                case AUDIO -> Task.SOUND;
                case WORLD -> Task.TERRAIN;
                case MOVEMENT -> Task.FLIGHT;
            };
        };
    }

    public enum Group {
        ACCESSORIES_PREVIEW(Category.RENDERING, "accessories"),
        EASY_ANVILS(Category.INVENTORY, "easyanvils"),
        HARVEST(Category.INVENTORY, "rightclickharvest"),
        FISHING(Category.INVENTORY, "fishing"),
        CONSTRUCTION(Category.INVENTORY, "clutternomore"),
        CARRY_ON(Category.INVENTORY, "carryon"),
        OFFGRID(Category.INVENTORY, "offgrid"),
        COMPAT_INTERFACE(Category.INTERFACE, "skyweave_compat"),
        VEIL_INPUT(Category.INTERFACE, "veil"),
        AXIOM_INPUT(Category.INTERFACE, "axiom"),
        CREATE_STARTUP(Category.MACHINES, "create"),
        CREATE_INPUT(Category.INTERFACE, "create"),
        EXPOSURE_INPUT(Category.INTERFACE, "exposure"),
        EXPOSURE_STORAGE(Category.INVENTORY, "exposure"),
        COPYCATS_STORAGE(Category.INVENTORY, "copycats"),
        FLASHBACK(Category.AUDIO, "flashback"),
        EFFORTLESS_INPUT(Category.INTERFACE, "effortlessbuilding"),
        POWER_GRID_INPUT(Category.INTERFACE, "powergrid"),
        INVMOVE_INPUT(Category.INTERFACE, "invmove"),
        ENCOUNTERS(Category.WORLD, "encounters"),
        MINECRAFT_WORLD(Category.WORLD, "minecraft"),
        NAVIGATION(Category.MAPS, "skyweave_compat"),
        FTB_QUESTS(Category.INTERFACE, "ftbquests"),
        FTB_LIBRARY(Category.INVENTORY, "ftblibrary"), JOURNAL(Category.INTERFACE, "questlog"), AUDIO_CLIENT(Category.AUDIO, "analog_audio"),
        DH_CLIENT(Category.MAPS, "distant_horizons"), SABLE_CLIENT(Category.RENDERING, "sable"),
        GRASSRISE(Category.RENDERING, "grassrise"), VEIL(Category.RENDERING, "veil"), IRIS(Category.RENDERING, "iris"),
        FWA(Category.RENDERING, "fwa"),
        AMENDMENTS(Category.RENDERING, "amendments"),
        AMENDMENTS_INTERACTIONS(Category.MACHINES, "amendments"),
        TOUCH(Category.RENDERING, "touch_n_motion"),
        DIEGESIS(Category.RENDERING, "diegesis"), PLAYER_ANIMATION(Category.RENDERING, "parachutist"), COMBAT(Category.RENDERING, "bettercombat"), MODEFITE(Category.RENDERING, "modefite"),
        SSRD(Category.MAPS, "ssrd"), COLORWHEEL(Category.RENDERING, "colorwheel"), LIGHTS(Category.RENDERING, "lighting"),
        CREATE_CLIENT(Category.RENDERING, "create"), FUSION(Category.RENDERING, "fusion"),
        RECHISELED(Category.RENDERING, "rechiseled"), MACAW_GLASS(Category.RENDERING, "mcwwindows"),
        CONFECTIONERY(Category.RENDERING, "confectionery"), DNDECOR(Category.RENDERING, "dndecor"),
        BITS_N_BOBS(Category.RENDERING, "bits_n_bobs"), GUI_CLIENT(Category.MACHINES, "redstone_link_gui"),
        LINEAR_GLASS(Category.RENDERING, "linear_bearing"), LINEAR_CLIENT(Category.MACHINES, "linear_bearing"), LINK_GUI(Category.MACHINES, "redstone_link_gui"), REDSTONE(Category.MACHINES, "redstone_additions"),
        LINKAGE(Category.MACHINES, "transmission_linkage"), LINEAR(Category.MACHINES, "linear_bearing"),
        MACAW(Category.SHIPS, "mcwbridges"),
        GRAVES(Category.INVENTORY, "yigd"), ACCESSORIES(Category.INVENTORY, "accessories_compat_layer"), AUDIO(Category.AUDIO, "analog_audio"),
        COOKERY(Category.MACHINES, "kaleidoscope_cookery"),
        ROPE_CONNECTOR(Category.SHIPS, "throwable_rope_connector"),
        SKYBOUND(Category.MOVEMENT, "grapplemod"),
        PARACHUTIST(Category.MOVEMENT, "parachutist"),
        IPN(Category.INVENTORY, "inventory_profiles_next"),
        DELIVERY(Category.SHIPS, "delivery"), QUESTLOG_SERVER(Category.INTERFACE, "questlog"),
        HOOFPRINT(Category.MAPS, "hoofprint"), DH(Category.MAPS, "distant_horizons"), BLUEMAP(Category.MAPS, "bluemap"), SURVEYOR(Category.MAPS, "surveyor"),
        BETTER_VILLAGE(Category.WORLD, "bettervillage"), C2ME(Category.WORLD, "c2me"), TERRAIN(Category.WORLD, "sky_archipelago"), LITHOSTITCHED(Category.WORLD, "lithostitched"), YUNG(Category.WORLD, "yungsapi"), YUNG_MINESHAFTS(Category.WORLD, "bettermineshafts"), YUNG_WITCH_HUTS(Category.WORLD, "betterwitchhuts"), WATERSHEDS(Category.WORLD, "dynamic_waters"), ISLAND_SKY(Category.RENDERING, "sky_archipelago"), VILLAGES(Category.WORLD, "sky_villages"),
        SNOW_REAL_MAGIC(Category.WORLD, "snow_real_magic"), SNOW_UNDER_TREES(Category.WORLD, "snow_under_trees"),
        PRESSURE(Category.SHIPS, "sable"), WATER_SHIPS(Category.SHIPS, "dynamic_waters"),
        BEYOND(Category.SHIPS, "sable_beyond");
        public final Category category;
        public final String label;
        Group(Category category, String label) { this.category = category; this.label = label; }
    }
    public record Page(Category category, String label, List<Group> groups) {
        public Page { groups = List.copyOf(groups); }
        public String id() { return category.name().toLowerCase(java.util.Locale.ROOT) + "/" + label; }
        public List<Feature> features() { return Arrays.stream(Feature.values()).filter(feature -> groups.contains(group(feature))).toList(); }
        public List<Section> sections() {
            var sections = new java.util.ArrayList<Section>();
            var preferences = new java.util.ArrayList<Item>();
            if (groups.contains(Group.JOURNAL)) preferences.addAll(List.of(new Preference("images"), new Preference("symbols"), new Preference("notifications")));
            files().stream().filter(file -> file.section() == SectionKind.PREFERENCES && !file.help().equals("journal"))
                    .map(file -> (Item) new File(file)).forEach(preferences::add);
            if (!preferences.isEmpty()) sections.add(new Section(this, SectionKind.PREFERENCES, preferences));
            if (!features().isEmpty()) sections.add(new Section(this, SectionKind.FIXES,
                    features().stream().map(feature -> (Item) new Fix(feature)).toList()));
            var tuning = files().stream().filter(file -> file.section() == SectionKind.TUNING).map(file -> (Item) new File(file)).toList();
            if (!tuning.isEmpty()) sections.add(new Section(this, SectionKind.TUNING, tuning));
            if (groups.contains(Group.IRIS)) sections.add(new Section(this, SectionKind.SHADERS, List.of(new ShaderWorkspace())));
            return List.copyOf(sections);
        }
        public List<FileEntry> files() { return FILES.stream().filter(file -> file.group() != null && file.presentOn(groups)).toList(); }
    }
    public enum SectionKind {
        PREFERENCES("preferences"), FIXES("fixes"), TUNING("tuning"), SHADERS("shaders.title");
        public final String label;
        SectionKind(String label) { this.label = label; }
    }
    public record Section(Page page, SectionKind kind, List<Item> items) {
        public Section { items = List.copyOf(items); }
        public String id() { return "section/" + page.id() + "/" + kind.name().toLowerCase(java.util.Locale.ROOT); }
    }
    public sealed interface Item permits Fix, Preference, File, ShaderWorkspace { String id(); }
    public record Fix(Feature feature) implements Item { public String id() { return "feature/" + feature.key; } }
    public record Preference(String key) implements Item { public String id() { return "preference/" + key; } }
    public record File(FileEntry entry) implements Item { public String id() { return "file/" + entry.id(); } }
    public record ShaderWorkspace() implements Item { public String id() { return "shaders/rebuild"; } }
    public static List<Page> pages(Category category) {
        return groups(category).stream().map(group -> group.label).distinct()
                .map(label -> new Page(category, label, groups(category).stream().filter(group -> group.label.equals(label)).toList())).toList();
    }
    public static List<Page> pages() { return Arrays.stream(Category.values()).flatMap(category -> pages(category).stream()).toList(); }
    public static Page page(Group group) { return pages(group.category).stream().filter(page -> page.groups.contains(group)).findFirst().orElseThrow(); }
    public enum Timing { IMMEDIATE, SERVER_START, GAME_RESTART, NEW_WORLD, RELOAD, SCREEN_OPEN, NEW_VIEW, PLAYER_JOIN, CONFIG_LOAD, MIXED, UNVERIFIED }
    /** Physical installation applicability, independent of editing context and live authority. */
    public enum Scope { CLIENT, SERVER, CLIENT_AND_SERVER, DEDICATED_SERVER }
    public static Scope scope(Feature feature) {
        return feature == Feature.BLUEMAP ? Scope.DEDICATED_SERVER
                : FeatureSelection.clientOnly(feature) ? Scope.CLIENT : Scope.CLIENT_AND_SERVER;
    }
    public record FeatureEntry(Feature feature, Group group, String labelKey, String summaryKey, String filename, Timing timing) {}
    public static FeatureEntry entry(Feature feature) {
        return new FeatureEntry(feature, group(feature), "skyweave_compat.configuration.feature." + feature.key,
                "skyweave_compat.settings.summary." + feature.key, FeatureSettings.FILE, Timing.GAME_RESTART);
    }
    /** Native field translations label switches without one structural section per switch. */
    public static design.inherent.reform.presentation.FormCatalog startupCatalog() {
        var file=file(FeatureSettings.FILE);
        return new design.inherent.reform.presentation.FormCatalog(List.of(
                new design.inherent.reform.presentation.FormCatalog.Section(
                        design.inherent.reform.definition.FieldPath.ROOT,file.labelKey(),"Startup switches","")));
    }
    public record FileEntry(String filename, String id, Group group, String help, List<Feature> owners, SectionKind section) {
        public FileEntry {
            owners = List.copyOf(owners);
            SettingId.validateDocument(id);
        }
        public boolean presentOn(List<Group> groups) {
            return groups.contains(group) || help.equals("rendering_client") && groups.contains(Group.IRIS);
        }
        public boolean presents(Page page, String key) {
            return !help.equals("rendering_client") || (key.startsWith("worldText.")
                    ? page.groups().contains(Group.IRIS) : page.groups().contains(Group.ISLAND_SKY));
        }
        public Feature fieldOwner(String key) {
            if (help.equals("encounters")) return key.startsWith("spawners.") ? Feature.VARIANT_SPAWNERS : Feature.PATROL_CHANCE;
            if (!help.equals("rendering_client")) return null;
            if (key.startsWith("clouds.")) return Feature.ISLAND_CLOUDS;
            if (key.startsWith("voidAtmosphere.")) return Feature.ISLAND_VOID;
            return switch (key) {
                case "worldText.unlitTextDisplays" -> Feature.TEXT_DISPLAY_LIGHTING;
                case "worldText.unlitNametags" -> Feature.NAMETAG_LIGHTING;
                case "worldText.excludeTextDisplayShadows" -> Feature.TEXT_DISPLAY_SHADOW;
                case "worldText.excludeNametagShadows" -> Feature.NAMETAG_SHADOW;
                default -> throw new IllegalArgumentException("Unowned rendering preference: " + key);
            };
        }
        public String valueHint(String field, Object value) {
            if (!(value instanceof Number number) || number.doubleValue()!=0) return null;
            if (help.equals("wayfinder") && field.equals("cooldownTicks")) return "value_off";
            if (help.equals("link_gui_common") && field.equals("moveRange")) return "value_off";
            if (help.equals("hoofprint_zoom") && field.equals("zoomInitial")) return "value_native";
            return null;
        }
        public SettingId field(String key) { return new SettingId(id, key); }
        public String labelKey() { return "skyweave_compat.settings.file." + help + ".title"; }
        public String summaryKey() { return "skyweave_compat.settings.file." + help; }
        public Scope scope() {
            switch (help) {
                case "rendering_client", "journal", "wayfinder_client", "hoofprint_zoom", "link_gui_client" -> { return Scope.CLIENT; }
                case "generation", "shapes", "interiors", "climate", "rivers", "oceans", "ancient_cities", "structures", "villages",
                        "wayfinder", "structure_search", "encounters" -> { return Scope.SERVER; }
                default -> {}
            }
            if (!owners.isEmpty() && owners.stream().allMatch(feature -> SettingsCatalog.scope(feature) == Scope.DEDICATED_SERVER))
                return Scope.DEDICATED_SERVER;
            return !owners.isEmpty() && owners.stream().allMatch(FeatureSelection::clientOnly)
                    ? Scope.CLIENT : Scope.CLIENT_AND_SERVER;
        }
        public Timing timing() {
            return switch (help) {
                case "rendering_client", "journal", "wayfinder_client", "link_gui_client", "link_gui_common" -> Timing.IMMEDIATE;
                case "hoofprint_zoom" -> Timing.IMMEDIATE;
                case "wayfinder", "structure_search" -> Timing.SERVER_START;
                case "villages" -> Timing.NEW_WORLD;
                case "generation", "shapes", "interiors", "climate", "rivers", "oceans", "ancient_cities", "structures" -> Timing.NEW_WORLD;
                case "watersheds" -> Timing.MIXED;
                case "bluemap" -> Timing.RELOAD;
                default -> Timing.GAME_RESTART;
            };
        }
        public Timing timing(String field) {
            if (help.equals("hoofprint_zoom") && field.equals("zoomInitial")) return Timing.NEW_VIEW;
            if (!help.equals("watersheds")) return timing();
            if (field.startsWith("Generation.")) return Timing.NEW_WORLD;
            return switch (field) {
                case "Visuals.showMainMenuButton" -> Timing.SCREEN_OPEN;
                case "General.showWelcomeMessage" -> Timing.PLAYER_JOIN;
                case "General.disableTectonicUndergroundRivers" -> Timing.CONFIG_LOAD;
                case "River Flow Speeds.playerSpeed", "River Flow Speeds.animalSpeed", "River Flow Speeds.waterMobSpeed",
                        "River Flow Speeds.itemSpeed", "River Flow Speeds.defaultSpeed", "River Flow Speeds.sableShipSpeed",
                        "River Flow Speeds.rainFlowBoost", "River Flow Speeds.thunderstormFlowBoost", "River Flow Speeds.vanillaRiverFlow",
                        "River Flow Speeds.customEntitySpeeds", "Visuals.enableRiverParticles", "Visuals.riverParticleDensity",
                        "Visuals.enableRiverVisualFlow", "Visuals.customMainMenuPanorama", "Sounds.enableRiverSound" -> Timing.IMMEDIATE;
                default -> Timing.UNVERIFIED;
            };
        }
        public List<String> notices(String field) {
            if (help.equals("villages")) return List.of("villages.saved_identity");
            return help.equals("watersheds") && field.equals("General.disableTectonicUndergroundRivers")
                    ? List.of("watersheds.tectonic_effect") : List.of();
        }
    }
    /** Authored relationship; numeric bounds and coupled validation remain with the document owner. */
    public record RangePair(String id, String minimum, String maximum, String labelKey) {}
    public static List<RangePair> ranges(String filename) {
        return switch (filename) {
            case "skyweave_compat-hoofprint.json" -> List.of(range("zoom_range", "zoomMinimum", "zoomMaximum"));
            case "skyweave_compat-generation.json" -> List.of(
                    range("center_height_range", "centerMinY", "centerMaxY"),
                    range("anchor_radius_range", "anchorMinRadius", "anchorMaxRadius"),
                    range("anchor_height_range", "anchorMinHeight", "anchorMaxHeight"),
                    range("companion_radius_range", "companionMinRadius", "companionMaxRadius"),
                    range("companion_orbit_range", "companionMinOrbit", "companionMaxOrbit"),
                    range("companion_height_range", "companionMinOffsetY", "companionMaxOffsetY"));
            case "skyweave_compat-shapes.json" -> List.of(range("smooth_fraction_range", "fringe.minimumSmoothFraction", "fringe.maximumSmoothFraction"));
            default -> List.of();
        };
    }
    private static RangePair range(String id, String minimum, String maximum) {
        return new RangePair(id, minimum, maximum, "skyweave_compat.settings." + id);
    }

    /** Availability follows inspected consumers; inactive values remain authored and validated. */
    public static design.inherent.reform.presentation.FormDependencies dependencies(String filename) {
        var rules = new java.util.ArrayList<design.inherent.reform.presentation.FormDependencies.Rule>();
        switch (filename) {
            case "skyweave_compat-oceans.json" -> {
                for (String target : List.of("admissionChance", "coastalChance", "perimeterChance", "coveOpeningDegrees",
                        "coveShoulderDegrees", "outletDepth", "sealThickness"))
                    dependency(rules, target, "enabled", "true", "ocean_enabled", "Used when ocean admission and edge treatments are enabled");
                // Weights and spire controls also configure native wet islands independently of enabled.
                dependency(rules, "spireClearance", "spireCompanions", "true", "spire_enabled", "Used when ocean spire companions are enabled");
            }
            case "skyweave_compat-shapes.json" -> {
                for (String target : List.of("strengthVariation", "outline", "fringe", "fractures", "deepDark"))
                    dependency(rules, target, "enabled", "true", "shapes_enabled", "Used when shape adaptations are enabled");
                for (var field : JsonSettings.find(filename).fields())
                    if (field.key().startsWith("fringe.") && !field.key().equals("fringe.enabled"))
                        dependency(rules, field.key(), "fringe.enabled", "true", "fringe_enabled", "Used when island fringe is enabled");
            }
            case "skyweave_compat-interiors.json" -> {
                for (String target : List.of("noiseInteriors", "radius", "warp", "aspectVariation"))
                    dependency(rules, "skylights." + target, "skylights.enabled", "true", "skylights_enabled", "Used when skylights are enabled");
            }
            case "skyweave_compat-encounters.json" -> {
                dependency(rules, "spawners.replacementPercent", "spawners.mode", "PER_EMISSION", "per_emission", "Native type mode ignores the per-emission chance");
                dependency(rules, "spawners.rules", "spawners.mode", "PER_EMISSION", "per_emission", "Native type mode uses the upstream spawner rules");
            }
            default -> {}
        }
        return new design.inherent.reform.presentation.FormDependencies(rules);
    }
    private static void dependency(java.util.List<design.inherent.reform.presentation.FormDependencies.Rule> rules,
            String target, String input, String accepted, String reason, String fallback) {
        rules.add(new design.inherent.reform.presentation.FormDependencies.Rule(target.replace('.', '_').toLowerCase(java.util.Locale.ROOT),
                ReformDocuments.path(target), ReformDocuments.path(input), java.util.Set.of(accepted),
                "skyweave_compat.settings.dependency." + reason, fallback));
    }
    public static Timing timing(String filename, String field) {
        return FILES.stream().filter(entry -> entry.filename().equals(filename))
                .findFirst().map(entry -> entry.timing(field)).orElse(Timing.GAME_RESTART);
    }
    public static boolean changesGeneration(String filename, java.util.Collection<String> fields) {
        return fields.stream().anyMatch(field -> timing(filename, field) == Timing.NEW_WORLD);
    }
    public static Group group(Feature feature) {
        return switch (feature) {
            case FISHING_SPECIES, FISHING_POPULATIONS, FISHING_TIDE_VOID, FISHING_MEASUREMENTS, FISHING_TEAM_CATCHES -> Group.FISHING;
            case MAIN_MENU_IDENTITY, KIWI_WHEEL_SENSITIVITY_SAVE -> Group.COMPAT_INTERFACE;
            case RCH_EXPANDED_CROPS, RCH_HOE_FOOTPRINTS -> Group.HARVEST;
            case CHUNK_UNLOAD_OWNER -> Group.MINECRAFT_WORLD;
            case PRISON_CREATE_PROTECTION, PRISON_SABLE_PROTECTION -> Group.MINECRAFT_WORLD;
            case FLASHBACK_SOUND_RECORDING, FLASHBACK_KEYFRAME_HISTORY, FLASHBACK_RECORDING_ACTIONS -> Group.FLASHBACK;
            case COOKERY_DISABLE_SICKLE, COOKERY_MILLSTONE, COOKERY_OPTIONAL_FURNITURE_TAGS, COOKERY_FLEXIBLE_FLOUR, COOKERY_LUNCH_BAG_COPIES, COOKERY_STEAMER_CONTENTS -> Group.COOKERY;
            case ROPE_CONNECTOR_RANGES -> Group.ROPE_CONNECTOR;
            case SKYBOUND_SHARED_USE, SKYBOUND_CANOPY_HANDOFF -> Group.SKYBOUND;
            case PARACHUTIST_RESPONSIVE_DEPLOYMENT, PARACHUTIST_RED_BULL, PARACHUTIST_EQUIPMENT, PARACHUTIST_BACKPACK, PARACHUTIST_CREATE_BASIN, PARACHUTIST_RECIPES -> Group.PARACHUTIST;
            case IPN_TEXT_INPUT -> Group.IPN;
            case INVMOVE_SNEAK_RELEASE -> Group.INVMOVE_INPUT;
            case BETTER_COMBAT_MINING_USE, COMBAT_ATTACK_PITCH -> Group.COMBAT;
            case VEIL_KEY_MODIFIERS -> Group.VEIL_INPUT;
            case REGISTRATE_LISTENERS -> Group.CREATE_STARTUP;
            case CREATE_TOOLBOX_INPUT -> Group.CREATE_INPUT;
            case AXIOM_MODIFIER_TAP, AXIOM_EDITOR_HISTORY, AXIOM_HIDE_ONBOARDING -> Group.AXIOM_INPUT;
            case FWA_CAULDRONS, FWA_JUKEBOXES, FWA_SABLE_FRAMES, SUBTLE_CAULDRON_PARTICLES -> Group.FWA;
            case SABLE_TRANSFER_RETIREMENT -> Group.PRESSURE;

            case AMENDMENTS_CAULDRON_MODELS -> Group.AMENDMENTS;
            case AMENDMENTS_DYE_HEAT -> Group.AMENDMENTS_INTERACTIONS;
            case TOUCH_CAULDRONS -> Group.TOUCH;
            case EXPOSURE_KEY_MODIFIERS -> Group.EXPOSURE_INPUT;
            case EXPOSURE_SERVER_LIFECYCLE -> Group.EXPOSURE_STORAGE;
            case COPYCATS_SERVER_LIFECYCLE -> Group.COPYCATS_STORAGE;
            case GRAPPLE_SABLE_WORLD_LIFECYCLE -> Group.SKYBOUND;

            case EFFORTLESS_KEY_MODIFIERS, EFFORTLESS_HIDE_WELCOME -> Group.EFFORTLESS_INPUT;
            case POWER_GRID_KEY_MODIFIERS -> Group.POWER_GRID_INPUT;
            case MODEL_ROTATIONS, ITEM_DEFINITIONS -> Group.MODEFITE;
            case SNOW_REAL_MAGIC_CLIMATE -> Group.SNOW_REAL_MAGIC;
            case SNOW_UNDER_TREES_CLIMATE -> Group.SNOW_UNDER_TREES;
            case PATROL_CHANCE, VARIANT_SPAWNERS, VARIANT_TRIAL_ALIASES, MURK_WATER -> Group.ENCOUNTERS;
            case DIEGESIS_EMF_SCAN -> Group.DIEGESIS;
            case CARRYON_STACK_CUSTODY, CARRYON_PLAYER_PASSENGERS, PRISON_CARRYON_TRAVELLERS -> Group.CARRY_ON;
            case WINGSUIT_SKIN_COVERAGE -> Group.PLAYER_ANIMATION;
            case BETTER_VILLAGE_CONFIG -> Group.BETTER_VILLAGE;
            case WAYFINDER, WAYFINDER_DH -> Group.NAVIGATION;
            case FTB_ITEM_FILTERS -> Group.FTB_QUESTS;
            case ISLAND_CLOUDS, ISLAND_VOID -> Group.ISLAND_SKY;
            case ISLAND_SHADER_ENVIRONMENT -> Group.IRIS;
            case DYNAMIC_WATERS -> Group.WATERSHEDS;
            case DYNAMIC_WATERS_SABLE -> Group.WATER_SHIPS;
            case BEYOND_FLUID_SAMPLING, BEYOND_FLUID_BOUNDS -> Group.BEYOND;
            case MACAW_LANTERN, MACAW_LANTERN_SABLE -> Group.MACAW;
            case MACAW_GLASS -> Group.MACAW_GLASS;
            case CONFECTIONERY_BACKFACES -> Group.CONFECTIONERY;
            case BUBBLE_GUM_BACKFACES -> Group.LINEAR_GLASS;
            case ORNATE_GRATE_BACKFACES -> Group.DNDECOR;
            case INDUSTRIAL_GRATING_BACKFACES -> Group.BITS_N_BOBS;
            case CREATE_WINDOWS, CREATE_BACKFACES, CREATE_COPYCAT_BACKFACES, COPYCATS_BACKFACES -> Group.CREATE_CLIENT;
            case FUSION_BACKFACES -> Group.FUSION;
            case RECHISELED_GLASS -> Group.RECHISELED;
            case SUBELEVATOR_LOADED_CONTROLS, PROPULSION_MIXER_HEAT, DND_DECO_CATWALKS, REFURBISHED_CONTENT_POLICY, RECHISELED_CONSTRUCTION_UNITS, CNM_KEY_MODIFIERS, EFFORTLESS_PLACEMENT_CONTEXT, EFFORTLESS_HISTORY_CUSTODY, CHALK_SYMBOL_COMMIT -> Group.CONSTRUCTION;
            case OFFGRID_CAPTURED_DROPS, OFFGRID_SODIUM_CONNECTIONS, OFFGRID_FUSION_CONNECTIONS -> Group.OFFGRID;
            case QUESTLOG_INTERFACE, QUESTLOG_NOTIFICATIONS -> Group.JOURNAL;
            case AUDIO_TIMELINE -> Group.AUDIO_CLIENT;
            case DH_NETWORK_REQUESTS, DH_GENERIC_RENDERING, DH_IRIS_FOG, DH_RENDER_RESOURCES, DH_CLIENT_COMPLETION, DH_HANDOFF, FLASHBACK_DH_LEVELS -> Group.DH_CLIENT;
            case SSRD_DH_PROJECTION, CONSTRUCT_DISTANCE, CONSTRUCT_OCCLUSION, CONSTRUCT_COVERAGE -> Group.SSRD;
            case MODEL_DATA, MATERIAL_IDS, SINGLE_BLOCK_PASSES -> Group.SABLE_CLIENT;
            case FRAMEBUFFER, VEIL_SODIUM_NORMALS -> Group.VEIL;
            case SHADER_PATCHES, HAND_EFFECTS, TEXT_DISPLAY_LIGHTING, NAMETAG_LIGHTING, TEXT_DISPLAY_SHADOW, NAMETAG_SHADOW -> Group.IRIS;
            case COLORWHEEL_SAMPLERS, COLORWHEEL_MATERIALS -> Group.COLORWHEEL;
            case GRASSRISE_SHADERS, GRASSRISE_SODIUM_BACKEND -> Group.GRASSRISE;
            case LIGHTING_LIFECYCLE, SODIUM_LIGHTING -> Group.LIGHTS;
            case LINEAR_PONDER -> Group.LINEAR_CLIENT;
            case LINKAGE_INTERACTIONS, LINKAGE_JOINT_BODIES, LINKAGE_JADE -> Group.LINKAGE;
            case LINK_GUI_INTERACTIONS, LINK_GUI_RELOCATION, LINK_GUI_SABLE -> Group.LINK_GUI;
            case REDSTONE_LOGIC -> Group.REDSTONE;
            case LINEAR_BOOTSTRAP, LINEAR_CARRIAGE, LINEAR_TRANSMISSION, LINEAR_GYRO, LINEAR_JADE, LINEAR_COPYCAT_MATERIALS -> Group.LINEAR;
            case FTB_CREATIVE_RETURN -> Group.FTB_LIBRARY;
            case SABLE_GRAVES, GRAVE_INVENTORY_SYNC -> Group.GRAVES;
            case ACCESSORIES_SODIUM_PREVIEW -> Group.ACCESSORIES_PREVIEW;
            case EASY_ANVILS_FREE_REPAIRS -> Group.EASY_ANVILS;
            case ACCESSORIES_CURIO_BREAK, ACCESSORIES_CURIOS_BINDINGS -> Group.ACCESSORIES;
            case ANALOG_AUDIO -> Group.AUDIO;
            case DELIVERY_DISTANCE, DELIVERY_CHUNKS, DELIVERY_STRUCTURE_SEARCH, DELIVERY_LANDING -> Group.DELIVERY;
            case QUESTLOG_REWARD_VALIDATION -> Group.QUESTLOG_SERVER;
            case DH_EXECUTOR_LIFECYCLE, DH_UPDATE_QUEUE, DH_PARENT_MATERIAL, DH_SHUTDOWN, DH_CACHE, DH_SQLITE_PATHS, DH_INITIALIZATION -> Group.DH;
            case BLUEMAP -> Group.BLUEMAP;
            case SURVEYOR_STRUCTURES -> Group.SURVEYOR;
            case NETHER_ACCESS -> Group.TERRAIN;
            case C2ME_SEARCH, C2ME_CLIENT_LIGHT -> Group.C2ME;
            case HOOFPRINT_ZOOM, HOOFPRINT_STORAGE -> Group.HOOFPRINT;
            case TERRAIN, ORE_PLACEMENT, CARVERS, CAVE_BIOMES, ANCIENT_CITIES, SPAWN,
                    STRUCTURE_LOCATION, STRUCTURE_COMMAND, STRUCTURE_DISTRIBUTION, GROUND_SUPPORT, ALTITUDE_HABITATS, WATER_SPAWNS, CLIMATE, SABLE_CLIMATE -> Group.TERRAIN;
            case VILLAGE_CLEARANCE, VILLAGE_PLACEMENT -> Group.VILLAGES;
            case LITHOSTITCHED_STRUCTURES -> Group.LITHOSTITCHED;
            case YUNG_STRUCTURES -> Group.YUNG;
            case YUNG_MINESHAFTS -> Group.YUNG_MINESHAFTS;
            case YUNG_WITCH_HUTS -> Group.YUNG_WITCH_HUTS;
            case PRESSURE -> Group.PRESSURE;
        };
    }
    public static List<Feature> features(Group group) {
        return Arrays.stream(Feature.values()).filter(feature -> group(feature) == group).toList();
    }
    public static List<Group> groups(Category category) {
        return Arrays.stream(Group.values()).filter(group -> group.category == category).toList();
    }
    public static final List<FileEntry> FILES = List.of(
            new FileEntry("skyweave_compat-encounters.json", "skyweave_compat:encounters", Group.ENCOUNTERS, "encounters",
                    List.of(Feature.PATROL_CHANCE,Feature.VARIANT_SPAWNERS), SectionKind.TUNING),
            new FileEntry("skyweave_compat-rendering-client.toml", "skyweave_compat:rendering_client", Group.ISLAND_SKY, "rendering_client",
                    List.of(Feature.ISLAND_CLOUDS, Feature.ISLAND_VOID, Feature.ISLAND_SHADER_ENVIRONMENT,
                            Feature.TEXT_DISPLAY_LIGHTING, Feature.NAMETAG_LIGHTING, Feature.TEXT_DISPLAY_SHADOW, Feature.NAMETAG_SHADOW), SectionKind.PREFERENCES),
            new FileEntry("skyweave_compat-wayfinder.json", "skyweave_compat:wayfinder", Group.NAVIGATION, "wayfinder", List.of(Feature.WAYFINDER), SectionKind.TUNING),
            new FileEntry("skyweave_compat-wayfinder-client.toml", "skyweave_compat:wayfinder_client", Group.NAVIGATION, "wayfinder_client", List.of(Feature.WAYFINDER), SectionKind.PREFERENCES),
            new FileEntry("skyweave_compat-hoofprint.json", "skyweave_compat:hoofprint", Group.HOOFPRINT, "hoofprint_zoom", List.of(Feature.HOOFPRINT_ZOOM), SectionKind.PREFERENCES),
            new FileEntry(FeatureSettings.FILE, "skyweave_compat:features", null, "startup", List.of(), SectionKind.FIXES),
            new FileEntry("createredstonelinkgui-client.toml", "skyweave_compat:link_gui_client", Group.GUI_CLIENT, "link_gui_client", List.of(Feature.LINK_GUI_INTERACTIONS), SectionKind.PREFERENCES),
            new FileEntry("createredstonelinkgui-common.toml", "skyweave_compat:link_gui_common", Group.LINK_GUI, "link_gui_common", List.of(Feature.LINK_GUI_RELOCATION), SectionKind.TUNING),
            new FileEntry("skyweave_compat-journal-client.toml", "skyweave_compat:journal", Group.JOURNAL, "journal", List.of(Feature.QUESTLOG_INTERFACE, Feature.QUESTLOG_NOTIFICATIONS), SectionKind.PREFERENCES),
            new FileEntry("skyweave_compat-common.toml", "skyweave_compat:sky_villages", Group.VILLAGES, "villages", List.of(Feature.VILLAGE_CLEARANCE, Feature.VILLAGE_PLACEMENT), SectionKind.TUNING),
            new FileEntry("skyweave_compat-generation.json", "skyweave_compat:generation", Group.TERRAIN, "generation", List.of(Feature.TERRAIN), SectionKind.TUNING),
            new FileEntry("skyweave_compat-shapes.json", "skyweave_compat:shapes", Group.TERRAIN, "shapes", List.of(Feature.TERRAIN), SectionKind.TUNING),
            new FileEntry("skyweave_compat-search.json", "skyweave_compat:search", Group.TERRAIN, "structure_search", List.of(Feature.TERRAIN, Feature.STRUCTURE_LOCATION), SectionKind.TUNING),
            new FileEntry("skyweave_compat-interiors.json", "skyweave_compat:interiors", Group.TERRAIN, "interiors", List.of(Feature.TERRAIN), SectionKind.TUNING),
            new FileEntry("skyweave_compat-climate.json", "skyweave_compat:climate", Group.TERRAIN, "climate", List.of(Feature.CLIMATE, Feature.CAVE_BIOMES), SectionKind.TUNING),
            new FileEntry("skyweave_compat-rivers.json", "skyweave_compat:rivers", Group.TERRAIN, "rivers", List.of(Feature.TERRAIN), SectionKind.TUNING),
            new FileEntry("dynamicwaters-common.toml", "skyweave_compat:dynamic_waters", Group.WATERSHEDS, "watersheds", List.of(Feature.DYNAMIC_WATERS), SectionKind.TUNING),
            new FileEntry("skyweave_compat-oceans.json", "skyweave_compat:oceans", Group.TERRAIN, "oceans", List.of(Feature.TERRAIN), SectionKind.TUNING),
            new FileEntry("skyweave_compat-structures.json", "skyweave_compat:structures", Group.TERRAIN, "structures", List.of(Feature.STRUCTURE_DISTRIBUTION), SectionKind.TUNING),
            new FileEntry("skyweave_compat-ancient-cities.json", "skyweave_compat:ancient_cities", Group.TERRAIN, "ancient_cities", List.of(Feature.ANCIENT_CITIES), SectionKind.TUNING),
            new FileEntry("skyweave_compat-bluemap.json", "skyweave_compat:bluemap", Group.BLUEMAP, "bluemap", List.of(Feature.BLUEMAP), SectionKind.TUNING));
    public static FileEntry file(String filename) {
        return FILES.stream().filter(file -> file.filename().equals(filename)).findFirst().orElse(null);
    }
    public static FileEntry document(String id) {
        return FILES.stream().filter(file -> file.id().equals(id)).findFirst().orElse(null);
    }
    public static SettingId field(String filename, String key) {
        var file = file(filename);
        if (file == null) throw new IllegalArgumentException("Unknown configuration owner");
        return file.field(key);
    }
    private SettingsCatalog() {}
}
