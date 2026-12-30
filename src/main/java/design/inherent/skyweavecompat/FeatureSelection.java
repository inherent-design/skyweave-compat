package design.inherent.skyweavecompat;

import design.inherent.skyweavecompat.bootstrap.GrassriseBackend;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Dependency decisions use metadata only; disabled features impose no version constraints. */
public record FeatureSelection(Set<Feature> active, Map<Feature, String> inactive, Map<Feature, Reason> reasons, Map<String, String> installed) {
    public enum InactiveKind { DISABLED, WRONG_SIDE, PREREQUISITE, MISSING, EXTERNAL, INCOMPATIBLE }
    public record Reason(InactiveKind kind, List<String> details) {
        public Reason { details = List.copyOf(details); }
        String debugMessage() {
            return switch (kind) {
                case DISABLED -> "disabled in configuration";
                case WRONG_SIDE -> "not applicable on this physical side";
                case PREREQUISITE -> "requires active " + details.getFirst();
                case MISSING -> "missing " + String.join(", ", details);
                case EXTERNAL -> "provided by " + details.getFirst();
                case INCOMPATIBLE -> "unavailable: " + String.join("; ", details) + "; native behavior retained";
            };
        }
    }
    public FeatureSelection {
        active = Set.copyOf(active);
        inactive = Map.copyOf(inactive);
        reasons = Map.copyOf(reasons);
        installed = Map.copyOf(installed);
    }

    public boolean enabled(Feature feature) { return active.contains(feature); }

    private static Map<String, String> constructInstanceDependencies() {
        return Map.of("colorwheel", "1.3.3+mc1.21.1", "flywheel", "1.0.6", "iris", "1.8.14-beta.1+mc1.21.1");
    }

    /** Metadata only; this must remain usable while reporting a foreign class-loading failure. */
    public Map<String, String> dependencyDescriptions(Feature feature) {
        var contracts = new java.util.TreeMap<>(dependencies(feature, installed));
        if ((feature == Feature.FLASHBACK_SOUND_RECORDING || feature == Feature.FLASHBACK_RECORDING_ACTIONS) && installed.containsKey("flashback_neoforge_fixed"))
            contracts.put("flashback_neoforge_fixed", "1.0.19");
        if (feature == Feature.FLASHBACK_KEYFRAME_HISTORY && nativeKeyframeHistory(installed))
            contracts.put("flashback_neoforge_fixed", "1.0.19");
        if ((feature == Feature.CONSTRUCT_DISTANCE || feature == Feature.CONSTRUCT_COVERAGE)
                && installed.containsKey("colorwheel")) contracts.putAll(constructInstanceDependencies());
        if (feature == Feature.WAYFINDER && installed.containsKey("sable")) contracts.put("sable", "2.0.6");
        if (feature == Feature.EFFORTLESS_HISTORY_CUSTODY && installed.containsKey("offgrid")) contracts.put("offgrid", "1.0.7+1.21.1");
        if ((feature == Feature.IPN_TEXT_INPUT || feature == Feature.CNM_KEY_MODIFIERS) && installed.containsKey("emi")) contracts.put("emi", "1.1.24+1.21.1+neoforge");
        if (feature == Feature.GRAVE_INVENTORY_SYNC && installed.containsKey("inventoryprofilesnext")) {
            contracts.put("inventoryprofilesnext", "2.2.5");
            contracts.put("libipn", "6.6.3");
        }
        if (feature == Feature.PARACHUTIST_EQUIPMENT
                && installed.containsKey("simulated")) contracts.putAll(ropeDependencies(installed));
        if (feature == Feature.LINEAR_BOOTSTRAP && installed.containsKey("linearbearingsfix")) contracts.put("linearbearingsfix", "1.0.3");
        if (feature == Feature.YUNG_STRUCTURES)
            for (var target : design.inherent.skyweavecompat.configuration.YungReplacementBindings.TARGETS)
                if (installed.containsKey(target.mod())) contracts.put(target.mod(), target.version());
        contracts.replaceAll((id, baseline) -> dependencyContract(feature, id, baseline).describe(id, installed.get(id)));
        return java.util.Collections.unmodifiableMap(contracts);
    }

    public String describe(Feature feature) {
        return feature.key + " [" + String.join("; ", dependencyDescriptions(feature).values()) + "]";
    }

    /** The same feature-specific contract used for admission, formatted for inspection. */
    public String describeDependency(Feature feature, String id) {
        var description = dependencyDescriptions(feature).get(id);
        if (description == null) throw new IllegalArgumentException("Dependency is not declared by " + feature.key + ": " + id);
        return description;
    }

    public static FeatureSelection select(FeatureSettings settings, Map<String, String> mods, boolean client) {
        var active = EnumSet.noneOf(Feature.class);
        var reasons = new LinkedHashMap<Feature, Reason>();
        for (var feature : Feature.values()) {
            if (!settings.enabled(feature)) { reasons.put(feature, new Reason(InactiveKind.DISABLED, List.of())); continue; }
            if (clientOnly(feature) && !client || feature == Feature.BLUEMAP && client) {
                reasons.put(feature, new Reason(InactiveKind.WRONG_SIDE, List.of())); continue;
            }
            if (feature == Feature.TERRAIN && mods.containsKey("skyweave") && mods.containsKey("sky_archipelago")) {
                reasons.put(feature, new Reason(InactiveKind.EXTERNAL, List.of("Skyweave’s regional generator")));
                continue;
            }
            Feature prerequisite = prerequisite(feature, mods);
            if (feature == Feature.GRASSRISE_SHADERS && GrassriseBackend.portedPath(mods.get("sodium")))
                prerequisite = Feature.GRASSRISE_SODIUM_BACKEND;
            if (prerequisite != null && !active.contains(prerequisite)) {
                reasons.put(feature, new Reason(InactiveKind.PREREQUISITE, List.of(prerequisite.key))); continue;
            }
            if (feature == Feature.ACCESSORIES_SODIUM_PREVIEW
                    && "1.1.0-beta.54+1.21.1".equals(mods.get("accessories"))
                    && "0.8.13+mc1.21.1".equals(mods.get("sodium"))) {
                reasons.put(feature, new Reason(InactiveKind.EXTERNAL, List.of("Accessories’ native Sodium interface")));
                continue;
            }
            if (feature == Feature.VEIL_SODIUM_NORMALS
                    && "4.3.2".equals(mods.get("veil"))
                    && "0.8.13+mc1.21.1".equals(mods.get("sodium"))) {
                reasons.put(feature, new Reason(InactiveKind.EXTERNAL, List.of("Veil's native Sodium interface")));
                continue;
            }
            if (feature == Feature.GRASSRISE_SODIUM_BACKEND && GrassriseBackend.nativePath(mods)) {
                reasons.put(feature, new Reason(InactiveKind.EXTERNAL, List.of("Grassrise's native Sodium backend")));
                continue;
            }
            if (feature == Feature.FLASHBACK_KEYFRAME_HISTORY && nativeKeyframeHistory(mods)) {
                reasons.put(feature, new Reason(InactiveKind.EXTERNAL, List.of("Flashback bridge " + mods.get("flashback_neoforge_fixed") + " native history codecs")));
                continue;
            }
            var required = new LinkedHashMap<>(dependencies(feature, mods));
                if ((feature == Feature.FLASHBACK_SOUND_RECORDING || feature == Feature.FLASHBACK_RECORDING_ACTIONS) && mods.containsKey("flashback_neoforge_fixed"))
                required.put("flashback_neoforge_fixed", "1.0.19");
            if (feature == Feature.PARACHUTIST_EQUIPMENT
                    && mods.containsKey("simulated")) required.putAll(ropeDependencies(mods));
            if ((feature == Feature.CONSTRUCT_DISTANCE || feature == Feature.CONSTRUCT_COVERAGE)
                    && mods.containsKey("colorwheel")) required.putAll(constructInstanceDependencies());
            if (feature == Feature.GRAVE_INVENTORY_SYNC && client && mods.containsKey("inventoryprofilesnext")) {
                required.put("inventoryprofilesnext", "2.2.5");
                required.put("libipn", "6.6.3");
            }
            var missing = required.keySet().stream().filter(id -> !mods.containsKey(id)).sorted().toList();
            if (!missing.isEmpty()) { reasons.put(feature, new Reason(InactiveKind.MISSING, missing)); continue; }
            if (feature == Feature.CHUNK_UNLOAD_OWNER && mods.containsKey("c2me"))
                throw new IllegalStateException("Cannot enable " + feature.key + " with C2ME's chunk system. Disable "
                        + feature.key + " in " + FeatureSettings.FILE + ". This native unload adapter has not been qualified with C2ME.");
            if (feature == Feature.LINEAR_BOOTSTRAP && mods.containsKey("linearbearingsfix")) {
                if (!mods.get("linearbearingsfix").equals("1.0.3"))
                    throw DependencyVersions.unsupported(feature, "linearbearingsfix", DependencyVersions.exact("1.0.3"), mods.get("linearbearingsfix"));
                reasons.put(feature, new Reason(InactiveKind.EXTERNAL, List.of("Linear Bearings Fix 1.0.3")));
                continue;
            }
            if (feature == Feature.WAYFINDER && mods.containsKey("sable") && !DependencyVersions.contract("sable", "2.0.6").accepts(mods.get("sable")))
                throw DependencyVersions.unsupported(feature, "sable", DependencyVersions.contract("sable", "2.0.6"), mods.get("sable"));
            if (feature == Feature.EFFORTLESS_HISTORY_CUSTODY && mods.containsKey("offgrid") && !mods.get("offgrid").equals("1.0.7+1.21.1"))
                throw DependencyVersions.unsupported(feature, "offgrid", DependencyVersions.exact("1.0.7+1.21.1"), mods.get("offgrid"));
            if ((feature == Feature.IPN_TEXT_INPUT || feature == Feature.CNM_KEY_MODIFIERS) && mods.containsKey("emi") && !mods.get("emi").equals("1.1.24+1.21.1+neoforge"))
                throw DependencyVersions.unsupported(feature, "emi", DependencyVersions.exact("1.1.24+1.21.1+neoforge"), mods.get("emi"));
            var incompatible = new ArrayList<String>();
            for (var entry : new java.util.TreeMap<>(required).entrySet()) {
                String version = mods.get(entry.getKey()), expected = entry.getValue();
                var contract = dependencyContract(feature, entry.getKey(), expected);
                if (!contract.accepts(version)) {
                    if (!OptionalAdapterPolicy.earlyInactive(feature))
                        throw DependencyVersions.unsupported(feature, entry.getKey(), contract, version);
                    incompatible.add(contract.describe(entry.getKey(), version));
                }
            }
            if (!incompatible.isEmpty()) {
                reasons.put(feature, new Reason(InactiveKind.INCOMPATIBLE, incompatible));
                continue;
            }
            if (feature == Feature.VEIL_SODIUM_NORMALS
                    && ("4.6.0".equals(mods.get("veil")) || "4.6.1".equals(mods.get("veil")))) {
                reasons.put(feature, new Reason(InactiveKind.EXTERNAL, List.of(
                        "Veil " + mods.get("veil") + " native Sodium fluid normals")));
                continue;
            }
            if (feature == Feature.SSRD_DH_PROJECTION && "2.1.1-beta".equals(mods.get("ssrd"))) {
                reasons.put(feature, new Reason(InactiveKind.EXTERNAL, List.of("SSRD's native Distant Horizons projection")));
                continue;
            }
            if (feature == Feature.FRAMEBUFFER && mods.containsKey("veil_iris_fix"))
                throw new IllegalStateException("Remove Veil Iris Fix: its framebuffer correction is included in Skyweave: Compatibility Patches. "
                        + "Alternatively disable " + feature.key + " in " + FeatureSettings.FILE + ".");
            if ((feature == Feature.VILLAGE_CLEARANCE || feature == Feature.VILLAGE_PLACEMENT)
                    && mods.containsKey("sky_village_neighbors"))
                throw new IllegalStateException("Remove Sky Village Neighbors or disable village adaptations in Skyweave: Compatibility Patches in " + FeatureSettings.FILE);
            if (feature == Feature.YUNG_STRUCTURES)
                for (var target : design.inherent.skyweavecompat.configuration.YungReplacementBindings.TARGETS)
                    if (mods.containsKey(target.mod()) && !mods.get(target.mod()).equals(target.version()))
                        throw DependencyVersions.unsupported(feature, target.mod(), DependencyVersions.exact(target.version()), mods.get(target.mod()));
            active.add(feature);
        }
        var inactive = new LinkedHashMap<Feature, String>();
        reasons.forEach((feature, reason) -> inactive.put(feature, reason.debugMessage()));
        return new FeatureSelection(active, inactive, reasons, mods);
    }

    /** Only shared services may switch provider. Legacy terrain writers stay on the Arch prerequisite. */
    private static boolean regional(Feature feature, Map<String, String> mods) {
        return mods.containsKey("skyweave") && switch (feature) {
            case NETHER_ACCESS, ORE_PLACEMENT, STRUCTURE_LOCATION, STRUCTURE_COMMAND, C2ME_SEARCH, DH_CACHE, DH_SHUTDOWN,
                    PRESSURE, ISLAND_CLOUDS, ISLAND_VOID, ISLAND_SHADER_ENVIRONMENT,
                    SNOW_REAL_MAGIC_CLIMATE, SNOW_UNDER_TREES_CLIMATE, SABLE_CLIMATE, BLUEMAP,
                    DELIVERY_CHUNKS, DELIVERY_LANDING, DELIVERY_DISTANCE -> true;
            default -> false;
        };
    }

    private static Map<String, String> dependencies(Feature feature, Map<String, String> mods) {
        if (!regional(feature, mods)) return dependencies(feature);
        var required = new java.util.HashMap<>(dependencies(feature));
        required.remove("sky_archipelago");
        required.put("skyweave", "0.1.0-SNAPSHOT");
        return Map.copyOf(required);
    }

    public Feature activePrerequisite(Feature feature) {
        return prerequisite(feature, installed);
    }

    private static Feature prerequisite(Feature feature, Map<String, String> mods) {
        if ((feature == Feature.C2ME_SEARCH || feature == Feature.STRUCTURE_COMMAND) && regional(feature, mods))
            return Feature.STRUCTURE_LOCATION;
        return regional(feature, mods) ? null : prerequisite(feature);
    }

    public static Feature prerequisite(Feature feature) {
        return switch (feature) {
            case PARACHUTIST_BACKPACK, PARACHUTIST_RESPONSIVE_DEPLOYMENT -> Feature.PARACHUTIST_EQUIPMENT;
            case PARACHUTIST_RECIPES, PARACHUTIST_CREATE_BASIN -> Feature.PARACHUTIST_BACKPACK;
            case DELIVERY_STRUCTURE_SEARCH -> Feature.DELIVERY_CHUNKS;
            case WAYFINDER_DH -> Feature.WAYFINDER;
            case MURK_WATER -> Feature.TERRAIN;
            case GROUND_SUPPORT, LITHOSTITCHED_STRUCTURES, YUNG_STRUCTURES -> Feature.STRUCTURE_DISTRIBUTION;
            case YUNG_MINESHAFTS, YUNG_WITCH_HUTS -> Feature.YUNG_STRUCTURES;
            case ORE_PLACEMENT, CARVERS, CAVE_BIOMES, ANCIENT_CITIES, SPAWN, NETHER_ACCESS, C2ME_SEARCH, STRUCTURE_LOCATION, STRUCTURE_COMMAND, STRUCTURE_DISTRIBUTION,
                    ALTITUDE_HABITATS, WATER_SPAWNS, CLIMATE, DYNAMIC_WATERS, ISLAND_CLOUDS, ISLAND_VOID, ISLAND_SHADER_ENVIRONMENT, VILLAGE_PLACEMENT, PRESSURE, DELIVERY_DISTANCE,
                    DELIVERY_CHUNKS, DELIVERY_LANDING -> Feature.TERRAIN;
            case SUBTLE_CAULDRON_PARTICLES -> Feature.FWA_CAULDRONS;
            case COLORWHEEL_MATERIALS -> Feature.MATERIAL_IDS;
            case DYNAMIC_WATERS_SABLE -> Feature.DYNAMIC_WATERS;
            case SABLE_CLIMATE, SNOW_REAL_MAGIC_CLIMATE, SNOW_UNDER_TREES_CLIMATE -> Feature.CLIMATE;
            case LINEAR_PONDER, LINEAR_JADE -> Feature.LINEAR_CARRIAGE;
            case LINKAGE_JADE -> Feature.LINKAGE_INTERACTIONS;
            case LINK_GUI_SABLE -> Feature.LINK_GUI_INTERACTIONS;
            case MACAW_LANTERN_SABLE -> Feature.MACAW_LANTERN;
            default -> null;
        };
    }

    /** A qualified feature must not broaden another adapter's provider contract. */
    static DependencyVersions.Contract dependencyContract(Feature feature, String id, String baseline) {
        if (feature == Feature.DH_IRIS_FOG && id.equals("distanthorizons"))
            return DependencyVersions.exact(baseline, "3.5.0");
        // Private foreign hooks: keep each adapter on its inspected provider baseline.
        if (feature == Feature.PROPULSION_MIXER_HEAT || feature == Feature.SUBELEVATOR_LOADED_CONTROLS
                || feature == Feature.DH_IRIS_FOG) return DependencyVersions.exact(baseline);
        if (feature == Feature.CREATE_TOOLBOX_INPUT || feature == Feature.AXIOM_EDITOR_HISTORY || feature == Feature.AXIOM_MODIFIER_TAP || feature == Feature.AXIOM_HIDE_ONBOARDING || feature == Feature.EFFORTLESS_HIDE_WELCOME) return DependencyVersions.exact(baseline);
        if (feature == Feature.GRAPPLE_SABLE_WORLD_LIFECYCLE && id.equals("sable"))
            return new DependencyVersions.Contract(baseline, java.util.Set.of(baseline), "[2.0.6,2.1.0)");
        if (feature == Feature.PRISON_CARRYON_TRAVELLERS || feature == Feature.PRISON_CREATE_PROTECTION || feature == Feature.PRISON_SABLE_PROTECTION) {
            if (id.equals("carryon")) return new DependencyVersions.Contract(baseline,java.util.Set.of(baseline),"[2.2.6,2.3.0)");
            if (id.equals("create")) return new DependencyVersions.Contract(baseline,java.util.Set.of(baseline),"[6.0.10,6.1.0)");
            if (id.equals("sable")) return new DependencyVersions.Contract(baseline,java.util.Set.of(baseline),"[2.0.6,2.1.0)");
            if (id.equals("sablecompanion")) return new DependencyVersions.Contract(baseline,java.util.Set.of(baseline),"[1.6.0,1.7.0)");
            if (id.equals("skyweave_prison")) return new DependencyVersions.Contract(baseline,DependencyVersions.exact(baseline,"0.2.2-prison-dev.27","0.2.0","0.1.0-spatial-dev.20","0.1.0","0.1.0-dev.2","0.1.0-dev.3","0.1.0-dev.4","0.1.0-dev.5","0.1.0-dev.6","0.1.0-dev.7","0.1.0-dev.8","0.1.0-dev.9","0.1.0-dev.10","0.1.0-dev.11","0.1.0-dev.12","0.1.0-dev.13","0.1.0-dev.14","0.1.0-dev.15","0.1.0-dev.16","0.1.0-dev.17","0.1.0-dev.18","0.1.0-dev.19").exactVersions(),"[0.1.0,0.2.0)");
            return DependencyVersions.exact(baseline);
        }
        if(feature==Feature.LINEAR_COPYCAT_MATERIALS) return id.equals("minecraft")?DependencyVersions.exact(baseline):new DependencyVersions.Contract(baseline,java.util.Set.of(baseline),
                id.equals("linearbearing")?"[1.3.5,1.4.0)":"[6.0.10,6.1.0)");
        if (feature == Feature.ROPE_CONNECTOR_RANGES && id.equals("create_aeronautics_throwable_rope_connector") && baseline.equals("0.4.3"))
            return DependencyVersions.exact(baseline, "0.5.1");
        if (feature == Feature.WINGSUIT_SKIN_COVERAGE && id.equals("skinlayers3d") && baseline.equals("1.11.4"))
            return DependencyVersions.exact(baseline, "1.12.0");
        if (feature == Feature.KIWI_WHEEL_SENSITIVITY_SAVE) return DependencyVersions.exact(baseline);
        if (switch (feature) {
            case FISHING_SPECIES, FISHING_POPULATIONS, FISHING_TIDE_VOID, FISHING_MEASUREMENTS, FISHING_TEAM_CATCHES -> true;
            default -> false;
        }) {
            if (id.equals("handson_fishing") && baseline.equals("1.1.3"))
                return DependencyVersions.exact(baseline, "1.1.1", "1.1.4");
            return DependencyVersions.exact(baseline);
        }
        if (feature == Feature.FUSION_BACKFACES && id.equals("fusion") && baseline.equals("1.3.18"))
            return DependencyVersions.exact(baseline, "1.3.16", "1.3.17");
        if ((feature == Feature.LINKAGE_JADE || feature == Feature.LINEAR_JADE)
                && id.equals("jade") && baseline.equals("15.10.6+neoforge"))
            return DependencyVersions.exact(baseline, "15.11.0+neoforge");

        // Reviewed successor aliases retain independent feature contracts.
        if (feature == Feature.CHALK_SYMBOL_COMMIT && id.equals("chalk"))
            return DependencyVersions.exact(baseline, "2.0.4");
        if (feature == Feature.SNOW_REAL_MAGIC_CLIMATE && id.equals("snowrealmagic"))
            return DependencyVersions.exact(baseline, "12.2.8+neoforge");
        if (feature == Feature.DIEGESIS_EMF_SCAN && id.equals("diegesis"))
            return DependencyVersions.exact(baseline, "1.0.0-beta.25");
        if (id.equals("variantsandventures")) return DependencyVersions.exact(baseline, "1.0.30");
        if (feature == Feature.PARACHUTIST_BACKPACK && id.equals("travelersbackpack"))
            return DependencyVersions.exact(baseline, "10.1.42");
        if (feature == Feature.OFFGRID_FUSION_CONNECTIONS && id.equals("fusion"))
            return DependencyVersions.exact(baseline, "1.3.17");
        if (feature == Feature.CARRYON_STACK_CUSTODY && id.equals("carryon"))
            return DependencyVersions.exact(baseline);
        // Private model/context and merged callback contracts: a future shared API
        // range must not silently widen these experimental units' admission.
        if (switch (feature) {
            case AMENDMENTS_CAULDRON_MODELS, AMENDMENTS_DYE_HEAT, FWA_CAULDRONS, FWA_JUKEBOXES,
                    SUBTLE_CAULDRON_PARTICLES, TOUCH_CAULDRONS -> true;
            default -> false;
        }) {
            // Retain only the exact prior reviewed cohort, without opening a patch family.
            if (id.equals("amendments") && baseline.equals("1.21-2.3.7"))
                return DependencyVersions.exact(baseline, "1.21-2.3.1", "1.21-2.3.6");
            if (id.equals("moonlight") && baseline.equals("1.21.1-3.9.6"))
                return DependencyVersions.exact(baseline, "1.21.1-3.8.3", "1.21.1-3.9.4", "1.21.1-3.9.5");
            return DependencyVersions.exact(baseline);
        }

        if ((feature == Feature.FLASHBACK_SOUND_RECORDING || feature == Feature.FLASHBACK_RECORDING_ACTIONS) && id.equals("flashback_neoforge_fixed")
                && baseline.equals("1.0.19")) return DependencyVersions.exact(baseline, "1.0.21", "1.0.24", "1.0.26");
        if (feature == Feature.FLASHBACK_KEYFRAME_HISTORY && id.equals("flashback_neoforge_fixed")
                && baseline.equals("1.0.21")) return DependencyVersions.exact(baseline, "1.0.24");
        if (feature == Feature.FLASHBACK_KEYFRAME_HISTORY && id.equals("flashback_neoforge_fixed")
                && baseline.equals("1.0.19")) return DependencyVersions.exact(baseline, "1.0.26");
        return DependencyVersions.contract(id, baseline);
    }

    private static boolean nativeKeyframeHistory(Map<String, String> installed) {
        return "0.39.10".equals(installed.get("flashback"))
                && Set.of("1.0.19", "1.0.26").contains(installed.getOrDefault("flashback_neoforge_fixed", ""));
    }

    private static Map<String, String> ropeDependencies(Map<String, String> installed) {
        var required = new LinkedHashMap<>(Map.of("simulated", "1.3.3", "sable", "2.0.6", "create", "6.0.10", "veil", "4.3.2"));
        if(installed.containsKey("climbable_ropes"))required.put("climbable_ropes", "2.2.3");
        return required;
    }

    public static boolean clientOnly(Feature feature) {
        return switch (feature) {
            case FWA_JUKEBOXES, FWA_CAULDRONS, SUBTLE_CAULDRON_PARTICLES, TOUCH_CAULDRONS, CNM_KEY_MODIFIERS, OFFGRID_FUSION_CONNECTIONS, OFFGRID_SODIUM_CONNECTIONS, ACCESSORIES_SODIUM_PREVIEW, AXIOM_HIDE_ONBOARDING, AXIOM_MODIFIER_TAP, AXIOM_EDITOR_HISTORY, CREATE_TOOLBOX_INPUT, VEIL_KEY_MODIFIERS, VEIL_SODIUM_NORMALS, GRASSRISE_SODIUM_BACKEND, SSRD_DH_PROJECTION, BETTER_COMBAT_MINING_USE, COMBAT_ATTACK_PITCH, C2ME_CLIENT_LIGHT, FLASHBACK_DH_LEVELS, FLASHBACK_SOUND_RECORDING, FLASHBACK_KEYFRAME_HISTORY, FLASHBACK_RECORDING_ACTIONS, PARACHUTIST_RECIPES, AMENDMENTS_CAULDRON_MODELS, WAYFINDER_DH, MAIN_MENU_IDENTITY, IPN_TEXT_INPUT, INVMOVE_SNEAK_RELEASE, EFFORTLESS_KEY_MODIFIERS, POWER_GRID_KEY_MODIFIERS, CREATE_COPYCAT_BACKFACES, COPYCATS_BACKFACES, LINEAR_COPYCAT_MATERIALS, HAND_EFFECTS, MODEL_ROTATIONS, ITEM_DEFINITIONS, CONSTRUCT_COVERAGE, GRASSRISE_SHADERS, HOOFPRINT_ZOOM, ISLAND_CLOUDS, ISLAND_VOID, ISLAND_SHADER_ENVIRONMENT, CONFECTIONERY_BACKFACES, BUBBLE_GUM_BACKFACES, ORNATE_GRATE_BACKFACES, INDUSTRIAL_GRATING_BACKFACES, MACAW_GLASS, CONSTRUCT_DISTANCE, CONSTRUCT_OCCLUSION, SHADER_PATCHES, TEXT_DISPLAY_LIGHTING, NAMETAG_LIGHTING, TEXT_DISPLAY_SHADOW, NAMETAG_SHADOW, CREATE_BACKFACES, FUSION_BACKFACES, CREATE_WINDOWS, RECHISELED_GLASS, AUDIO_TIMELINE, LINEAR_PONDER, COLORWHEEL_SAMPLERS, COLORWHEEL_MATERIALS, LIGHTING_LIFECYCLE, SODIUM_LIGHTING, DH_NETWORK_REQUESTS, DH_GENERIC_RENDERING, DH_IRIS_FOG, DH_RENDER_RESOURCES, DH_CLIENT_COMPLETION, DH_HANDOFF, FRAMEBUFFER, MATERIAL_IDS, MODEL_DATA, SINGLE_BLOCK_PASSES, WINGSUIT_SKIN_COVERAGE, DIEGESIS_EMF_SCAN, FWA_SABLE_FRAMES, EXPOSURE_KEY_MODIFIERS, KIWI_WHEEL_SENSITIVITY_SAVE, HOOFPRINT_STORAGE, FTB_CREATIVE_RETURN, QUESTLOG_INTERFACE, QUESTLOG_NOTIFICATIONS -> true;
            default -> false;
        };
    }

    public static Map<String, String> dependencies(Feature feature) {
        return switch (feature) {
            case DH_IRIS_FOG -> Map.of("distanthorizons", "3.4.1", "iris", "1.8.14-beta.1+mc1.21.1");
            case DH_GENERIC_RENDERING -> Map.of("distanthorizons", "3.4.1");
            case SSRD_DH_PROJECTION -> Map.of("ssrd", "2.1.1-beta", "distanthorizons", "3.4.1");
            case GRASSRISE_SODIUM_BACKEND -> GrassriseBackend.DEPENDENCIES;
            case ACCESSORIES_SODIUM_PREVIEW -> Map.of("accessories", "1.1.0-beta.54+1.21.1", "sodium", "0.8.14-beta.3+mc1.21.1");
            case EASY_ANVILS_FREE_REPAIRS -> Map.of("easyanvils", "21.1.0");
            case VEIL_SODIUM_NORMALS -> Map.of("veil", "4.4.0", "sodium", "0.8.14-beta.3+mc1.21.1",
                    "accessories_compat_layer", "0.1.13");
            case FLASHBACK_SOUND_RECORDING -> Map.of("flashback", "0.39.10");
            case FLASHBACK_KEYFRAME_HISTORY -> Map.of("flashback", "0.39.10", "flashback_neoforge_fixed", "1.0.21");
            case FLASHBACK_RECORDING_ACTIONS -> Map.of("flashback", "0.39.10");
            case FLASHBACK_DH_LEVELS -> Map.of("flashback", "0.39.10", "distanthorizons", "3.4.1");
            case TOUCH_CAULDRONS -> Map.of("touch_n_motion", "1.0.5", "amendments", "1.21-2.3.7", "moonlight", "1.21.1-3.9.6");
            case SUBTLE_CAULDRON_PARTICLES -> Map.of("subtle_effects", "1.15.3", "fwa", "1.3.17", "amendments", "1.21-2.3.7", "moonlight", "1.21.1-3.9.6");

            case AMENDMENTS_CAULDRON_MODELS, AMENDMENTS_DYE_HEAT -> Map.of("minecraft", "1.21.1", "neoforge", "21.1.265",
                    "amendments", "1.21-2.3.7", "moonlight", "1.21.1-3.9.6");
            case FWA_CAULDRONS, FWA_JUKEBOXES -> Map.of("fwa", "1.3.17", "amendments", "1.21-2.3.7", "moonlight", "1.21.1-3.9.6");
            case FWA_SABLE_FRAMES -> Map.of("fwa", "1.3.17", "sable", "2.0.6", "sablecompanion", "1.6.0", "minecraft", "1.21.1");
            case SABLE_TRANSFER_RETIREMENT -> Map.of("sable", "2.0.6", "minecraft", "1.21.1");

            case MAIN_MENU_IDENTITY -> Map.of();
            case COOKERY_DISABLE_SICKLE, COOKERY_MILLSTONE, COOKERY_OPTIONAL_FURNITURE_TAGS, COOKERY_LUNCH_BAG_COPIES, COOKERY_STEAMER_CONTENTS -> Map.of("kaleidoscope_cookery", "1.7.0-neoforge+mc1.21.1");
            case CARRYON_STACK_CUSTODY, CARRYON_PLAYER_PASSENGERS -> Map.of("carryon", "2.2.6", "minecraft", "1.21.1");
            case PRISON_CARRYON_TRAVELLERS -> Map.of("carryon", "2.2.6", "skyweave_prison", "0.2.1", "minecraft", "1.21.1");
            case PRISON_CREATE_PROTECTION -> Map.of("create", "6.0.10", "skyweave_prison", "0.2.1", "minecraft", "1.21.1");
            case PRISON_SABLE_PROTECTION -> Map.of("sable", "2.0.6", "sablecompanion", "1.6.0", "skyweave_prison", "0.2.1", "minecraft", "1.21.1");
            case REFURBISHED_CONTENT_POLICY -> Map.of("refurbished_furniture", "1.0.22");
            case COOKERY_FLEXIBLE_FLOUR -> Map.of("kaleidoscope_cookery", "1.7.0-neoforge+mc1.21.1", "create", "6.0.10");
            case ROPE_CONNECTOR_RANGES -> Map.of("create_aeronautics_throwable_rope_connector", "0.4.3", "simulated", "1.3.3");
            case IPN_TEXT_INPUT -> Map.of("inventoryprofilesnext", "2.2.5", "libipn", "6.6.3");
            case KIWI_WHEEL_SENSITIVITY_SAVE -> Map.of("minecraft", "1.21.1", "kiwi", "15.8.7+neoforge");
            case INVMOVE_SNEAK_RELEASE -> Map.of("invmove", "0.9.3");
            case BETTER_COMBAT_MINING_USE -> Map.of("bettercombat", "2.4.0+1.21.1");
            case COMBAT_ATTACK_PITCH -> Map.of("bettercombat", "2.4.0+1.21.1", "playeranimator", "2.0.4+1.21.1");
            case VEIL_KEY_MODIFIERS -> Map.of("veil", "4.3.2");
            case REGISTRATE_LISTENERS -> Map.of("create", "6.0.10", "azimuth", "1.4.10", "minecraft", "1.21.1");
            case CREATE_TOOLBOX_INPUT -> Map.of("create", "6.0.10", "minecraft", "1.21.1");
            case AXIOM_MODIFIER_TAP, AXIOM_EDITOR_HISTORY, AXIOM_HIDE_ONBOARDING -> Map.of("axiom", "6.2.1", "minecraft", "1.21.1");
            case EFFORTLESS_HIDE_WELCOME -> Map.of("effortlessbuilding", "4.2", "minecraft", "1.21.1");
            case GRAPPLE_SABLE_WORLD_LIFECYCLE -> Map.of("grapplemodcompat_sable", "1.0+1.21.1.neoforge", "sable", "2.0.6");
            case COPYCATS_SERVER_LIFECYCLE -> Map.of("copycats", "3.0.11+mc.1.21.1-neoforge");
            case EXPOSURE_SERVER_LIFECYCLE, EXPOSURE_KEY_MODIFIERS -> Map.of("exposure", "1.9.21");
            case EFFORTLESS_KEY_MODIFIERS -> Map.of("effortlessbuilding", "4.2");
            case CNM_KEY_MODIFIERS -> Map.of("clutternomore", "3.1.5+1.21.1");
            case POWER_GRID_KEY_MODIFIERS -> Map.of("powergrid", "0.6.2");
            case SNOW_REAL_MAGIC_CLIMATE -> Map.of("snowrealmagic", "12.2.11+neoforge");
            case SNOW_UNDER_TREES_CLIMATE -> Map.of("snowundertrees", "1.7");
            case MODEL_ROTATIONS, ITEM_DEFINITIONS -> Map.of("modefite", "1.0.1+1.21.1");
            case RCH_EXPANDED_CROPS, RCH_HOE_FOOTPRINTS -> Map.of("rightclickharvest", "4.7.2+1.21.1", "jamlib", "1.3.6+1.21.1", "architectury", "13.0.12");
            case PATROL_CHANCE -> Map.of();
            case CHUNK_UNLOAD_OWNER -> Map.of("minecraft", "1.21.1", "neoforge", "21.1.265");
            case VARIANT_SPAWNERS -> Map.of("variantsandventures", "1.0.31");
            case VARIANT_TRIAL_ALIASES -> Map.of("variantsandventures","1.0.31","lithostitched","1.8.1");
            case MURK_WATER -> Map.of("variantsandventures", "1.0.31", "sky_archipelago", "1.4");
            case WINGSUIT_SKIN_COVERAGE -> Map.of("parachutist", "1.2.0", "skinlayers3d", "1.11.4", "minecraft", "1.21.1");
            case HAND_EFFECTS -> Map.of("iris", "1.8.14-beta.1+mc1.21.1", "hmioutline", "2.3.3+mc1.21.1");
            case BETTER_VILLAGE_CONFIG -> Map.of("bettervillage", "3.3.1", "libraryferret", "4.0.0");
            case WAYFINDER -> Map.of();
            case WAYFINDER_DH -> Map.of("distanthorizons", "3.4.1");
            case FTB_ITEM_FILTERS -> Map.of("ftbquests", "2101.1.41");
            case C2ME_SEARCH -> Map.of("c2me_rewrites_chunkio", "0.4.0-alpha.0.124+1.21.1");
            case C2ME_CLIENT_LIGHT -> Map.of("c2me", "0.4.0-alpha.0.124+1.21.1", "c2me_notickvd", "0.4.0-alpha.0.124+1.21.1");
            case NETHER_ACCESS -> Map.of();
            case HOOFPRINT_ZOOM, HOOFPRINT_STORAGE -> Map.of("hoofprint", "1.3.0_1.21", "surveyor", "1.2.4_1.21", "connector", "2.0.0-beta.17+1.21.1");
            case FTB_CREATIVE_RETURN -> Map.of("ftblibrary", "2101.1.41");
            case LITHOSTITCHED_STRUCTURES -> Map.of("sky_archipelago", "1.4", "lithostitched", "1.8.1");
            case YUNG_STRUCTURES -> Map.of("sky_archipelago", "1.4", "yungsapi", "1.21.1-NeoForge-5.1.9");
            case YUNG_MINESHAFTS -> Map.of("sky_archipelago", "1.4", "yungsapi", "1.21.1-NeoForge-5.1.9", "bettermineshafts", "1.21.1-NeoForge-5.1.1");
            case YUNG_WITCH_HUTS -> Map.of("sky_archipelago", "1.4", "yungsapi", "1.21.1-NeoForge-5.1.9", "betterwitchhuts", "1.21.1-NeoForge-4.1.1");
            case ISLAND_SHADER_ENVIRONMENT -> Map.of("sky_archipelago", "1.4", "iris", "1.8.14-beta.1+mc1.21.1");
            case DYNAMIC_WATERS -> Map.of("dynamicwaters", "13.1.0", "sky_archipelago", "1.4");
            case DYNAMIC_WATERS_SABLE -> Map.of("dynamicwaters", "13.1.0", "sky_archipelago", "1.4", "sable", "2.0.6");
            case BEYOND_FLUID_SAMPLING, BEYOND_FLUID_BOUNDS -> Map.of("sable", "2.0.6", "sable_beyond", "0.5.0");
            case SABLE_CLIMATE -> Map.of("sky_archipelago", "1.4", "sable", "2.0.6");
            case CONSTRUCT_DISTANCE -> Map.of("ssrd", "2.1.1-beta", "sable", "2.0.6", "iris", "1.8.14-beta.1+mc1.21.1");
            case CONSTRUCT_OCCLUSION -> Map.of("ssrd", "2.1.1-beta", "sable", "2.0.6", "iris", "1.8.14-beta.1+mc1.21.1", "distanthorizons", "3.4.1");
            case CONSTRUCT_COVERAGE -> Map.of("ssrd", "2.1.1-beta", "sable", "2.0.6", "distanthorizons", "3.4.1");
            case MACAW_LANTERN -> Map.of("mcwbridges", "3.1.2");
            case MACAW_LANTERN_SABLE -> Map.of("mcwbridges", "3.1.2", "sable", "2.0.6");
            case MACAW_GLASS -> Map.of("mcwwindows", "2.4.2");
            case CONFECTIONERY_BACKFACES -> Map.of("create_confectionery", "1.1.3.");
            case BUBBLE_GUM_BACKFACES -> Map.of("linearbearing", "1.3.5");
            case ORNATE_GRATE_BACKFACES -> Map.of("dndecor", "2.2b");
            case PROPULSION_MIXER_HEAT -> Map.of("create", "6.0.10", "createpropulsion", "2.1");
            case SUBELEVATOR_LOADED_CONTROLS -> Map.of("subelevators", "1.0.0");
            case DND_DECO_CATWALKS -> Map.of("create", "6.0.10", "createdeco", "2.1.3", "dndecor", "2.2b");
            case INDUSTRIAL_GRATING_BACKFACES -> Map.of("bits_n_bobs", "2.3.5");
            case SHADER_PATCHES -> Map.of("iris", "1.8.14-beta.1+mc1.21.1");
            case CREATE_BACKFACES -> Map.of("create", "6.0.10");
            case CREATE_COPYCAT_BACKFACES -> Map.of("create", "6.0.10");
            case COPYCATS_BACKFACES -> Map.of("create", "6.0.10", "copycats", "3.0.11+mc.1.21.1-neoforge");
            case FUSION_BACKFACES -> Map.of("fusion", "1.3.18");
            case CREATE_WINDOWS -> Map.of("create", "6.0.10");
            case RECHISELED_GLASS -> Map.of("rechiseled", "1.2.6");
            case EFFORTLESS_PLACEMENT_CONTEXT, EFFORTLESS_HISTORY_CUSTODY -> Map.of("effortlessbuilding", "4.2");
            case CHALK_SYMBOL_COMMIT -> Map.of("chalk", "2.0.6");
            case RECHISELED_CONSTRUCTION_UNITS -> Map.of("rechiseled", "1.2.6", "clutternomore", "3.1.5+1.21.1");
            case OFFGRID_CAPTURED_DROPS -> Map.of("offgrid", "1.0.7+1.21.1");
            case OFFGRID_SODIUM_CONNECTIONS -> Map.of("offgrid", "1.0.7+1.21.1", "sodium", "0.8.14+mc1.21.1");
            case OFFGRID_FUSION_CONNECTIONS -> Map.of("offgrid", "1.0.7+1.21.1", "fusion", "1.3.18");
            case QUESTLOG_INTERFACE, QUESTLOG_NOTIFICATIONS, QUESTLOG_REWARD_VALIDATION -> Map.of("questlog", "3.6.0");
            case TERRAIN, ORE_PLACEMENT, CARVERS, CAVE_BIOMES, ANCIENT_CITIES, SPAWN,
                    STRUCTURE_LOCATION, STRUCTURE_COMMAND, STRUCTURE_DISTRIBUTION, GROUND_SUPPORT, ALTITUDE_HABITATS, WATER_SPAWNS, CLIMATE, ISLAND_CLOUDS, ISLAND_VOID -> Map.of("sky_archipelago", "1.4");
            case VILLAGE_CLEARANCE, VILLAGE_PLACEMENT -> Map.of("sky_archipelago", "1.4", "skyvillages", "1.0.6", "architectury", "13.0.12");
            case PRESSURE -> Map.of("sable", "2.0.6");
            case SKYBOUND_CANOPY_HANDOFF -> Map.of("grapplemod", "1.1+1.21.1.neoforge", "parachutist", "1.2.0");
            case SKYBOUND_SHARED_USE -> Map.of("grapplemod", "1.1+1.21.1.neoforge");
            case PARACHUTIST_RESPONSIVE_DEPLOYMENT -> Map.of("parachutist", "1.2.0");
            case PARACHUTIST_EQUIPMENT -> Map.of("parachutist", "1.2.0", "curios", "9.6.1+1.21.1");
            case PARACHUTIST_BACKPACK -> Map.of("parachutist", "1.2.0", "curios", "9.6.1+1.21.1", "travelersbackpack", "10.1.43");
            case PARACHUTIST_CREATE_BASIN -> Map.of("create", "6.0.10");
            case PARACHUTIST_RECIPES -> Map.of("emi", "1.1.24+1.21.1+neoforge");
            case PARACHUTIST_RED_BULL -> Map.of("parachutist", "1.2.0");
            case DELIVERY_DISTANCE, DELIVERY_CHUNKS, DELIVERY_STRUCTURE_SEARCH -> Map.of("aeronautics_delivery_quests", "1.1.1");
            case DELIVERY_LANDING -> Map.of("aeronautics_delivery_quests", "1.1.1", "skyvillages", "1.0.6", "architectury", "13.0.12");
            case DIEGESIS_EMF_SCAN -> Map.of("diegesis", "1.0.0-beta.28", "minecraft", "1.21.1");
            case FISHING_TEAM_CATCHES -> Map.of("starcatcher", "4.4-NEOFORGE-1.21.1", "ftbteams", "2101.1.12");

            case FISHING_SPECIES -> Map.of("handson_fishing", "1.1.3", "starcatcher", "4.4-NEOFORGE-1.21.1");
            case FISHING_POPULATIONS -> Map.of("handson_fishing", "1.1.3", "starcatcher", "4.4-NEOFORGE-1.21.1", "tide", "2.1.1");
            case FISHING_TIDE_VOID -> Map.of("handson_fishing", "1.1.3", "tide", "2.1.1");
            case FISHING_MEASUREMENTS -> Map.of("handson_fishing", "1.1.3", "starcatcher", "4.4-NEOFORGE-1.21.1", "tide", "2.1.1");
            case GRAVE_INVENTORY_SYNC -> Map.of("yigd", "2.0.13");
            case SABLE_GRAVES -> Map.of("sable", "2.0.6", "yigd", "2.0.13");
            case AUDIO_TIMELINE -> Map.of("analogaudio", "0.1.6", "analoglib", "0.1.1");
            case ANALOG_AUDIO -> Map.of("analogaudio", "0.1.6", "create", "6.0.10");
            case LINKAGE_INTERACTIONS -> Map.of("aeronautics_utility_objects", "0.2.9", "create", "6.0.10", "sable", "2.0.6", "simulated", "1.3.3");
            case LINKAGE_JOINT_BODIES -> Map.of("aeronautics_utility_objects", "0.2.9", "sable", "2.0.6");
            case LINKAGE_JADE -> Map.of("aeronautics_utility_objects", "0.2.9", "jade", "15.10.6+neoforge");
            case LINK_GUI_INTERACTIONS, LINK_GUI_RELOCATION -> Map.of("createredstonelinkgui", "1.21.1-1.9.3", "create", "6.0.10");
            case LINK_GUI_SABLE -> Map.of("createredstonelinkgui", "1.21.1-1.9.3", "create", "6.0.10", "sable", "2.0.6");
            case ACCESSORIES_CURIO_BREAK, ACCESSORIES_CURIOS_BINDINGS -> Map.of("curios", "9.6.1+1.21.1", "accessories", "1.1.0-beta.54+1.21.1",
                    "accessories_compat_layer", "0.1.13");
            case REDSTONE_LOGIC -> Map.of("create_redstone_additions", "1.0.6", "create", "6.0.10");
            case LINEAR_BOOTSTRAP -> Map.of("linearbearing", "1.3.5");
            case LINEAR_CARRIAGE, LINEAR_TRANSMISSION -> Map.of("linearbearing", "1.3.5", "create", "6.0.10", "sable", "2.0.6", "simulated", "1.3.3");
            case LINEAR_GYRO -> Map.of("linearbearing", "1.3.5", "create", "6.0.10", "sable", "2.0.6");
            case LINEAR_PONDER -> Map.of("linearbearing", "1.3.5", "create", "6.0.10", "ponder", "1.0.92+mc1.21.1");
            case LINEAR_JADE -> Map.of("linearbearing", "1.3.5", "jade", "15.10.6+neoforge");
            case LINEAR_COPYCAT_MATERIALS -> Map.of("linearbearing","1.3.5","create","6.0.10","minecraft","1.21.1");
            case DH_NETWORK_REQUESTS, DH_EXECUTOR_LIFECYCLE, DH_RENDER_RESOURCES, DH_CLIENT_COMPLETION, DH_UPDATE_QUEUE, DH_PARENT_MATERIAL, DH_HANDOFF, DH_SQLITE_PATHS, DH_INITIALIZATION -> Map.of("distanthorizons", "3.4.1");
            case DH_SHUTDOWN, DH_CACHE -> Map.of("distanthorizons", "3.4.1", "sky_archipelago", "1.4");
            case BLUEMAP -> Map.of("bluemap", "5.7", "sky_archipelago", "1.4");
            case SURVEYOR_STRUCTURES -> Map.of("surveyor", "1.2.4_1.21", "sky_archipelago", "1.4");
            case FRAMEBUFFER -> Map.of("veil", "4.3.2", "iris", "1.8.14-beta.1+mc1.21.1");
            case TEXT_DISPLAY_LIGHTING, NAMETAG_LIGHTING, TEXT_DISPLAY_SHADOW, NAMETAG_SHADOW -> Map.of("iris", "1.8.14-beta.1+mc1.21.1");
            case MATERIAL_IDS, SINGLE_BLOCK_PASSES -> Map.of("sable", "2.0.6", "iris", "1.8.14-beta.1+mc1.21.1", "sodium", "0.8.13+mc1.21.1");
            case COLORWHEEL_SAMPLERS -> Map.of("colorwheel", "1.3.3+mc1.21.1", "iris", "1.8.14-beta.1+mc1.21.1", "flywheel", "1.0.6");
            case COLORWHEEL_MATERIALS -> Map.of("colorwheel", "1.3.3+mc1.21.1");
            case LIGHTING_LIFECYCLE -> Map.of("sabledynlights", "2.0.1", "lambdynlights", "4.8.12+1.21.1", "create", "6.0.10");
            case GRASSRISE_SHADERS -> Map.of("grassrise_better_lighting", "2.0.0", "iris", "1.8.14-beta.1+mc1.21.1", "sodium", "0.8.13+mc1.21.1");
            case SODIUM_LIGHTING -> Map.of("sabledynlights", "2.0.1", "lambdynlights", "4.8.12+1.21.1",
                    "sodium", "0.8.13+mc1.21.1", "create", "6.0.10");
            case MODEL_DATA -> Map.of("sable", "2.0.6");
        };
    }

    public List<String> mixins(boolean client) {
        var result = new ArrayList<String>();
        for (var feature : Feature.values()) {
            if (!enabled(feature)) continue;
            result.addAll(switch (feature) {
                case DND_DECO_CATWALKS -> enabled(Feature.REFURBISHED_CONTENT_POLICY) ? List.of()
                        : List.of("inventory.RefurbishedItemUseMixin", "inventory.RefurbishedPlacementMixin");
                case PROPULSION_MIXER_HEAT -> List.of("construction.PropulsionMixerHeatMixin");
                case SUBELEVATOR_LOADED_CONTROLS -> List.of("construction.SubElevatorControlsMixin");
                case DH_IRIS_FOG -> List.of("dh.IrisFogMixin");
                case DH_GENERIC_RENDERING -> "3.5.0".equals(installed.get("distanthorizons")) && installed.containsKey("skyweave")
                        ? List.of("dh.GenericRendererPlatformMixin", "dh.AmbientOcclusionMixin",
                                "dh.AirSourceMixin", "dh.AirUniformMixin")
                        : List.of("dh.GenericRendererPlatformMixin", "dh.AmbientOcclusionMixin");
                case SSRD_DH_PROJECTION -> List.of("dh.SsrdProjectionMixin");
                case CHUNK_UNLOAD_OWNER -> List.of("runtime.ChunkUnloadOwnerMixin");
                case RCH_HOE_FOOTPRINTS -> enabled(Feature.RCH_EXPANDED_CROPS)
                        ? List.of("inventory.RchHoeFootprintsMixin")
                        : List.of("inventory.RchHoeFootprintsMixin", "inventory.RchHarvestAccess");
                case RCH_EXPANDED_CROPS -> List.of("inventory.RchExpandedCropsMixin", "inventory.RchHarvestAccess");
                case AMENDMENTS_CAULDRON_MODELS -> List.of("client.fwa.CauldronModelLoadingMixin");

                case FWA_SABLE_FRAMES -> List.of("client.fwa.FwaSableFrameMixin");
                case SABLE_TRANSFER_RETIREMENT -> List.of("sable.SableBlockTransferScopeMixin", "sable.SableMassRetirementMixin");

                case AMENDMENTS_DYE_HEAT -> List.of("amendments.DyeCauldronHeatMixin");

                case TOUCH_CAULDRONS -> List.of("client.touch.TouchCauldronHeightAccess", "client.touch.TouchCauldronStateAccess",
                        "client.touch.TouchBlockUseStatesAccess", "client.touch.TouchCauldronMixin",
                        "client.touch.TouchCauldronHandMixin", "client.touch.TouchCauldronReachMixin");
                case SUBTLE_CAULDRON_PARTICLES -> List.of("client.fwa.SubtleCauldronParticleMixin",
                        "client.fwa.SubtleCauldronDripMixin", "client.fwa.SubtleCauldronRippleProviderMixin",
                        "client.fwa.SubtleCauldronRippleMixin", "client.fwa.CauldronFrameAccess");
                case FWA_JUKEBOXES -> List.of("client.fwa.JukeboxDataMixin", "client.fwa.JukeboxBlockChangeMixin",
                        "client.fwa.JukeboxUpdateMixin", "client.fwa.JukeboxConstructorMixin", "client.fwa.JukeboxAnimationAccess",
                        "client.fwa.JukeboxRendererMixin", "client.fwa.JukeboxChunkMixin");
                case FWA_CAULDRONS -> List.of("client.fwa.CauldronModelAccess", "client.fwa.CauldronHeightAccess",
                        "client.fwa.CauldronBlockChangeMixin", "client.fwa.CauldronPacketMixin", "client.fwa.CauldronUpdateMixin",
                        "client.fwa.CauldronChunkMixin");
                case MAIN_MENU_IDENTITY -> List.of("client.MainMenuBrandingMixin", "client.MainMenuLayoutMixin");
                case MODEL_ROTATIONS -> List.of("client.MultiAxisModelMixin");
                case ITEM_DEFINITIONS -> List.of("client.definitions.DefinitionLoadingMixin", "client.definitions.DefinitionBakeryMixin",
                        "client.definitions.DefinitionBindingMixin", "client.definitions.DefinitionRegistryMixin",
                        "client.definitions.DefinitionResolverMixin", "client.definitions.DefinitionRenderingMixin");
                case BETTER_COMBAT_MINING_USE -> List.of("client.BetterCombatMiningResetMixin", "client.BetterCombatResetProvenanceMixin", "client.BetterCombatUseGateMixin");
                case COMBAT_ATTACK_PITCH -> List.of("client.CombatAdjustmentAccess", "client.CombatPitchMixin", "client.CombatArmViewMixin");
                case WINGSUIT_SKIN_COVERAGE -> List.of("client.WingsuitOuterClothesMixin", "client.WingsuitVoxelClothesMixin");
                case COOKERY_DISABLE_SICKLE -> List.of("inventory.CookeryDisableSickleMixin");
                case CARRYON_STACK_CUSTODY -> List.of("inventory.CarryOnStackCustodyMixin");
                case CARRYON_PLAYER_PASSENGERS -> List.of("inventory.CarryOnPlayerPassengersMixin");
                case PRISON_CARRYON_TRAVELLERS -> List.of("prison.CarryOnPrisonProtectionMixin");
                case PRISON_CREATE_PROTECTION -> List.of("prison.CreatePrisonProtectionMixin");
                case PRISON_SABLE_PROTECTION -> List.of("prison.SablePrisonProtectionMixin");
                case REFURBISHED_CONTENT_POLICY -> List.of("inventory.RefurbishedItemUseMixin", "inventory.RefurbishedPlacementMixin", "inventory.RefurbishedTickMixin", "inventory.RefurbishedElectricityMixin", "inventory.RefurbishedLinkMixin");
                case COOKERY_OPTIONAL_FURNITURE_TAGS -> List.of("inventory.CookeryOptionalFurnitureTagsMixin");
                case COOKERY_MILLSTONE -> List.of("inventory.CookeryMillstoneInputMixin");
                case COOKERY_FLEXIBLE_FLOUR -> List.of("inventory.CookeryFlexibleFlourMixin");
                case COOKERY_LUNCH_BAG_COPIES -> List.of("inventory.CookeryLunchBagStackMixin", "inventory.CookeryLunchBagValueMixin");
                case COOKERY_STEAMER_CONTENTS -> List.of("inventory.CookerySteamerItemMixin", "inventory.CookerySteamerPlacementSyncMixin");
                case ROPE_CONNECTOR_RANGES -> List.of("RopeConnectorRangeMixin");
                case IPN_TEXT_INPUT -> List.of("client.input.IpnKeybindMixin", "client.input.IpnInputDispatchMixin", "client.input.IpnInventoryInputMixin", "client.input.RecipeSearchAccess", "client.input.IpnWindowMixin", "client.input.IpnContainerAccess");
                case KIWI_WHEEL_SENSITIVITY_SAVE -> List.of("client.input.KiwiOptionsSaveMixin", "client.input.KiwiWheelSensitivitySaveMixin");
                case INVMOVE_SNEAK_RELEASE -> List.of("client.input.InvMoveScreenExitMixin");
                case VEIL_KEY_MODIFIERS -> List.of("client.input.VeilEditorInputMixin");
                case EFFORTLESS_HIDE_WELCOME -> List.of("construction.EffortlessWelcomeMixin");
                case AXIOM_HIDE_ONBOARDING -> List.of("client.input.AxiomIntroductionMixin", "client.input.AxiomOpeningHintsMixin",
                        "client.input.AxiomQuickReplaceHintMixin", "client.input.AxiomTutorialsMixin");
                case REGISTRATE_LISTENERS -> List.of("startup.RegistrateListenerMixin");
                case CREATE_TOOLBOX_INPUT -> List.of("client.input.CreateKeysAccess", "client.input.CreateToolboxInputMixin");
                case AXIOM_EDITOR_HISTORY -> List.of("client.input.AxiomEditorActiveAccess", "client.input.AxiomHistoryMixin");
                case AXIOM_MODIFIER_TAP -> List.of("client.input.AxiomEditorTapMixin", "client.input.AxiomEditorConflictMixin",
                        "client.input.AxiomTapKeyboardMixin", "client.input.AxiomTapMouseMixin",
                        "client.input.AxiomTapLifetimeMixin", "client.input.AxiomTapReleaseMixin");
                case CNM_KEY_MODIFIERS -> List.of("client.input.CnmShapeInputMixin");
                case GRAPPLE_SABLE_WORLD_LIFECYCLE -> List.of("lifecycle.GrappleSableWorldsMixin");
                case COPYCATS_SERVER_LIFECYCLE -> List.of("lifecycle.CopycatsServerSupplierMixin");
                case EXPOSURE_SERVER_LIFECYCLE -> List.of("exposure.ExposureServerAccessor", "exposure.ExposureRepositoryAccessor");
                case EXPOSURE_KEY_MODIFIERS -> List.of("client.input.ExposureMappedKeysMixin", "client.input.ExposureViewfinderInputMixin");

                case POWER_GRID_KEY_MODIFIERS -> List.of("client.input.PowerGridBindingsMixin", "client.input.PowerGridRegistrationMixin",
                        "client.input.PowerGridEditorMixin", "client.input.PowerGridWireAccess", "client.input.PowerGridKeyAccess",
                        "client.input.PowerGridDispatchMixin", "client.input.PowerGridWindowMixin");
                case EFFORTLESS_KEY_MODIFIERS -> List.of("client.input.EffortlessHistoryMixin", "client.input.EffortlessKeysAccess", "client.input.EffortlessHeldMixin",
                        "client.input.EffortlessKeyboardMixin", "client.input.EffortlessMouseMixin", "client.input.EffortlessRadialMixin",
                        "client.input.EffortlessWindowMixin");
                case HAND_EFFECTS -> List.of("client.OutlineLayersAccess", "client.OutlineGlowAccess", "client.OutlineMoldAccess",
                        "client.OutlineShaderCacheAccess", "client.OutlineVanillaHandMixin", "client.OutlineIrisLifecycleMixin",
                        "client.OutlineIrisHandMixin", "client.OutlineIrisShaderMixin");
                case BETTER_VILLAGE_CONFIG -> List.of("BetterVillageConfigMixin");
                case FTB_CREATIVE_RETURN -> List.of("client.FtbCreativeReturnMixin");
                case WAYFINDER, WAYFINDER_DH -> List.of();
                case TERRAIN -> List.of("StructureSearchChunksAccess", "StructureSearchStorageMixin", "StructureRegionStorageAccess", "GeneratorProfileMixin", "IslandFieldMixin", "ColumnResolverMixin",
                        "ColumnDataMixin", "InteriorSurfaceMixin", "SurfaceRulesMixin", "SurfacePaletteAccessor", "ClusterPlacementMixin", "ClusterSamplerMixin",
                        "DescriptorFactoryMixin", "OceanShapeMixin", "FringePlanMixin", "FringeColumnMixin", "ShapeDensityMixin", "PreparedDensityMixin", "ShapeDecorationMixin", "TerrainMaterialMixin", "InteriorInterpolationMixin",
                        "GeologicalMaterialMixin", "OreVeinifierAccessor");
                case ORE_PLACEMENT -> regional(feature, installed) ? List.of() : List.of("OreHeightMixin", "OreSlotsMixin", "OreCountMixin");
                case CARVERS -> List.of("TerrainCarverPolicyMixin", "CarvingContextMixin", "CarverHeightMixin", "CarverLavaMixin", "WaterCarverMixin");
                case CAVE_BIOMES -> List.of("DeepDarkFeatureMixin", "DeepDarkPlantMixin", "DeepDarkPieceMixin", "DeepDarkSpawnMixin", "DeepDarkSpreadMixin", "CaveBiomeMixin", "ProjectedCaveBiomeMixin", "DeepDarkContextAccessor", "DeepDarkProjectorAccess", "NativeClimateSourceMixin", "StableClimateTreeMixin", "RawHostClimateMixin", "RawHostCacheMixin");
                case ANCIENT_CITIES -> List.of("AncientCityRoutingMixin", "AncientCityPlacementMixin", "AncientCityHeightMixin", "AncientCityTerrainMixin");
                case SPAWN -> List.of("SpawnFallbackMixin");
                case PATROL_CHANCE -> List.of("encounters.PatrolChanceMixin");
                case VARIANT_SPAWNERS -> List.of("encounters.VariantSpawnerMixin");
                case VARIANT_TRIAL_ALIASES -> List.of("encounters.VariantsTrialAliasesMixin");
                case MURK_WATER -> List.of("encounters.MurkDepthMixin", "encounters.MurkGoalMixin");
                case NETHER_ACCESS -> List.of("PortalIgnitionMixin", "PortalCreationMixin", "NetherPortalAccessMixin", "DimensionTravelMixin", "ClosedDimensionRespawnMixin", "ClosedDimensionTeleportMixin", "ClosedDimensionLoginMixin");
                case STRUCTURE_COMMAND -> List.of("StructureCommandMixin");
                case C2ME_SEARCH -> List.of("C2meSearchWorkerMixin", "C2meSearchStorageMixin");
                case STRUCTURE_LOCATION -> List.of("JigsawSearchAccess", "TemplatePoolSearchAccess");
                case LITHOSTITCHED_STRUCTURES -> List.of("LithostitchedStructureMixin", "VillageDelegateMixin");
                case YUNG_STRUCTURES -> List.of("YungStructureMixin", "YungBuriedSupportMixin", "YungReplacementMixin", "YungPolicyStateMixin");
                case YUNG_MINESHAFTS -> List.of("YungMineshaftStructureMixin", "YungMineshaftEntranceMixin", "YungMineshaftSupportMixin", "YungMineshaftFitMixin");
                case YUNG_WITCH_HUTS -> List.of("YungHutSupportMixin");
                case GROUND_SUPPORT -> List.of("NaturalStructureCaptureMixin", "StructureBeardifierAccess", "GroundVillageTerrainMixin", "GroundVillagePieceMixin", "GroundVillageBoulderMixin", "GroundVillageLakeMixin", "GroundVillageDiskMixin", "GroundVillageSimpleBlockMixin", "GroundVillageOreMixin", "GroundVillageTreeMixin", "MangroveRootPlacementAccess", "GroundVillageOutputMixin", "GroundVillageProjectionMixin", "GroundVillageTemplateMixin", "GroundVillageCarvingMixin", "GroundVillageCarverBlockMixin");
                case STRUCTURE_DISTRIBUTION -> List.of("StructurePolicyStateMixin", "GeneratorStructurePolicyMixin", "StructurePolicyCategoryMixin", "StructurePolicyJigsawMixin", "StructurePolicySizeMixin",
                        "StructurePolicyAttemptMixin", "StructurePolicyHostsMixin", "StructurePolicySitesMixin",
                        "StructurePolicyVillageMixin", "StructurePolicyUndergroundMixin", "StructurePolicyPortalHeightMixin",
                        "VillageGroundingResultAccess", "VillageTemplateAccess", "VillagePaletteAccess", "VillageGroundingMixin", "VillageClassifierMixin", "VillageTrimmerMixin", "VillageCommitMixin", "StructurePolicyOverlapMixin", "StructurePolicyThrottleMixin",
                        "StructurePolicyDiversityMixin", "StructurePolicySiteOverlapMixin", "StructurePolicyNoHostMixin",
                        "StructurePolicyUndergroundPlanningMixin", "StructurePolicyUndergroundClaimsMixin", "StructurePolicyAnchorCacheMixin", "StructurePolicyWaterPlanningMixin", "StructurePolicyIglooHeightMixin",
                        "StructurePolicyIglooPieceMixin", "StructurePolicyIglooSupportMixin", "StructurePolicyPhysicalClaimsMixin",
                        "StructurePolicyReservationMixin", "StructurePolicyPendingOwnerMixin", "StructurePolicyPyramidPieceMixin");
                case HOOFPRINT_ZOOM -> List.of("client.HoofprintZoomMixin");
                case HOOFPRINT_STORAGE -> List.of("client.HoofprintStorageMixin");
                case SURVEYOR_STRUCTURES -> List.of("SurveyorStructureMixin", "SurveyorLayoutMixin", "SurveyorPieceAccess");
                case ALTITUDE_HABITATS -> List.of("ecology.BatHabitatMixin", "ecology.SlimeHabitatMixin");
                case WATER_SPAWNS -> List.of("WaterAnimalMixin", "ecology.TurtleHabitatMixin", "ecology.GlowSquidHabitatMixin",
                        "ecology.DrownedHabitatMixin", "ecology.TurtleTravelHabitatMixin", "ecology.DrownedBeachHabitatMixin",
                        "ecology.DrownedSwimHabitatMixin");
                case CLIMATE -> List.of("GenerationClimateMixin", "SurfaceClimateMixin", "SurfaceTemperatureMixin", "FreezeClimateMixin", "SnowFreezeClimateMixin",
                        "LevelClimateMixin", "ServerClimateMixin", "PortalClimateMixin", "ProjectionClimateContext",
                        "ShoreProjectionClimateMixin", "RiverProjectionClimateMixin", "ShoreLocatorClimateMixin");
                case DYNAMIC_WATERS -> List.of("water.WaterTerrainMixin", "water.WaterSinksMixin", "water.WaterSchedulerMixin",
                        "water.WaterGeneratorMixin", "water.WaterFieldMixin", "water.WaterEnvelopeMixin",
                        "water.WaterBiomeMixin", "water.WaterFlowMixin", "water.WaterOceanFlowMixin", "water.WaterProjectionMixin", "water.WaterStoreMixin", "water.WaterColumnQueryMixin", "water.WaterCutOwnershipMixin", "water.WaterRepairMixin");
                case DYNAMIC_WATERS_SABLE -> List.of("water.WaterSableMixin");
                case BEYOND_FLUID_SAMPLING, BEYOND_FLUID_BOUNDS -> List.of();
                case SABLE_CLIMATE -> regional(feature, installed) ? List.of() : List.of("SableClimateMixin");
                case SNOW_REAL_MAGIC_CLIMATE -> List.of("snow.SnowExtraClimateMixin", "snow.SnowRuntimeClimateMixin");
                case SNOW_UNDER_TREES_CLIMATE -> List.of("snow.TreeSnowClimateMixin");
                case ISLAND_SHADER_ENVIRONMENT -> List.of("client.IslandShaderEnvironmentMixin", "client.ShaderClimateMixin");
                case ISLAND_CLOUDS -> List.of();
                case ISLAND_VOID -> List.of("client.IslandVoidFogMixin", "client.IslandVoidSkyMixin");
                case VILLAGE_CLEARANCE -> List.of("StructureSupportMixin");
                case VILLAGE_PLACEMENT -> List.of("VillageHeightMixin", "VillageStructureStateMixin", "GeneratorStructureStateMixin");
                case PRESSURE -> List.of("DimensionPhysicsMixin");
                case PARACHUTIST_RED_BULL, PARACHUTIST_BACKPACK, PARACHUTIST_RECIPES -> List.of();
                case PARACHUTIST_CREATE_BASIN -> List.of("parachutist.CanopyBasinRecipeMixin");
                case PARACHUTIST_RESPONSIVE_DEPLOYMENT -> List.of("parachutist.ResponsiveDeploymentMixin",
                        "1.1.0".equals(installed.get("parachutist"))
                                ? "parachutist.ResponsiveGroundLegacyMixin" : "parachutist.ResponsiveGroundMixin");
                case PARACHUTIST_EQUIPMENT -> {
                    var hooks = new ArrayList<>(List.of("parachutist.CanopySourceOwnerMixin", "parachutist.ParachuteStateMixin", "parachutist.ParachuteItemMixin",
                            "parachutist.WingsuitRigMixin",
                            "parachutist.WingsuitClimbingMixin", "parachutist.WingsuitEquipmentStateMixin", "parachutist.WingsuitItemEquipmentMixin",
                            "parachutist.WingsuitUseResultMixin", "parachutist.WingsuitActionsMixin"));
                    hooks.add("parachutist.WingsuitCurioUseMixin");
                    hooks.add("parachutist.ParachuteCurioMixin");
                    if (installed.containsKey("simulated")) hooks.addAll(List.of("parachutist.WingsuitRopeEligibilityMixin",
                            "parachutist.ParachuteRopeEligibilityMixin"));
                    if (client) hooks.addAll(List.of("client.ParachutistPouchMixin", "client.ParachutistControlsMixin", "client.ParachutistInstrumentPlayerMixin", "client.ParachutistFlightRotationMixin"));
                    yield List.copyOf(hooks);
                }
                case SKYBOUND_CANOPY_HANDOFF -> client
                        ? List.of("interaction.SkyboundCanopyMovementMixin", "client.SkyboundCanopyHandoffMixin")
                        : List.of("interaction.SkyboundCanopyMovementMixin");
                case SKYBOUND_SHARED_USE -> {
                    var hooks=new ArrayList<>(List.of("interaction.SkyboundUsePacketScopeMixin","interaction.SkyboundUseGameModeMixin","interaction.SkyboundUseEntityResultMixin"));
                    if(client){
                        hooks.addAll(List.of("client.SkyboundUseCarriedSlotAccess","client.SkyboundSharedUseMixin","client.SkyboundGlobalUseMixin"));
                    }
                    yield List.copyOf(hooks);
                }
                case DELIVERY_DISTANCE -> List.of("DeliveryDistanceMixin");
                case DELIVERY_CHUNKS -> List.of("DeliveryChunksMixin");
                case DELIVERY_STRUCTURE_SEARCH -> List.of("DeliverySearchMixin", "DeliverySearchCacheMixin", "DeliverySearchAccess", "DeliverySearchConfigAccess");
                case DELIVERY_LANDING -> List.of("DeliveryLandingMixin");
                case DIEGESIS_EMF_SCAN -> List.of("client.DiegesisEmfScanMixin");
                case FISHING_TEAM_CATCHES -> List.of("fishing.StarcatcherTeamCatchMixin");
                case FISHING_SPECIES -> List.of("fishing.StarcatcherSpeciesMixin", "fishing.HofCatchSpeciesMixin", "fishing.StarcatcherLiveBindingMixin");
                case FISHING_POPULATIONS -> List.of("fishing.CatchPoolAccess", "fishing.CatchPoolsAccess", "fishing.StarcatcherCandidatesMixin", "fishing.TideCandidatesMixin", "fishing.CommonCatchPoolMixin", "fishing.LavaCatchPoolMixin");
                case FISHING_TIDE_VOID -> List.of("fishing.TideVoidBoundaryMixin");
                case FISHING_MEASUREMENTS -> client
                        ? List.of("fishing.StarcatcherMeasurementsAccess", "fishing.HofProspectiveSpecimenMixin", "fishing.HofLandingSpecimenMixin", "fishing.StarcatcherCatchNoticeMixin", "fishing.HofMeasurementFeedbackMixin", "fishing.HofSpecimenCustodyMixin", "fishing.HofLiveSpecimenMixin", "fishing.HofPortionSpecimenMixin", "fishing.BucketSpecimenMixin", "fishing.TidePhysicalMeasurementsMixin", "fishing.StarcatcherPhysicalMeasurementsMixin", "client.HofPhysicalTooltipMixin", "client.StarcatcherPhysicalTooltipMixin", "client.StarcatcherCatchLayoutMixin", "client.TidePhysicalTooltipMixin")
                        : List.of("fishing.StarcatcherMeasurementsAccess", "fishing.HofProspectiveSpecimenMixin", "fishing.HofLandingSpecimenMixin", "fishing.StarcatcherCatchNoticeMixin", "fishing.HofMeasurementFeedbackMixin", "fishing.HofSpecimenCustodyMixin", "fishing.HofLiveSpecimenMixin", "fishing.HofPortionSpecimenMixin", "fishing.BucketSpecimenMixin", "fishing.TidePhysicalMeasurementsMixin", "fishing.StarcatcherPhysicalMeasurementsMixin");
                case GRAVE_INVENTORY_SYNC -> List.of("recovery.GraveInventoryRestoreMixin", "recovery.GraveInventoryPacketMixin");
                case SABLE_GRAVES -> List.of("recovery.GraveRecoveryMixin", "recovery.GraveBlockRecoveryMixin",
                        "recovery.GraveCompassRecoveryMixin", "recovery.CompassTrackingMixin", "recovery.GraveRespawnRecoveryMixin");
                case AUDIO_TIMELINE -> List.of("audio.RadioTimelineMixin", "audio.AudioEngineTimelineMixin", "audio.NativeTimelineMixin");
                case ANALOG_AUDIO -> List.of("AnalogAudioCreateMixin");
                case LINKAGE_INTERACTIONS -> client
                        ? List.of("linkage.LinkagePacketMixin", "linkage.LinkageBindingMixin", "linkage.LinkageJointBindingMixin", "linkage.LinkageBlockMixin", "linkage.LinkageUseMixin", "linkage.LinkageWrenchMixin", "linkage.LinkageMenuButtonMixin", "client.LinkageRodInputMixin")
                        : List.of("linkage.LinkagePacketMixin", "linkage.LinkageBindingMixin", "linkage.LinkageJointBindingMixin", "linkage.LinkageBlockMixin", "linkage.LinkageUseMixin", "linkage.LinkageWrenchMixin", "linkage.LinkageMenuButtonMixin");
                case LINKAGE_JOINT_BODIES -> List.of("linkage.HydraulicJointBodiesMixin");
                case LINKAGE_JADE -> List.of("linkage.ConversionStateAccessor");
                case LINK_GUI_INTERACTIONS -> List.of("redstone.GuiPacketMixin", "redstone.GuiOpenPacketMixin", "redstone.GuiSwapPacketMixin", "redstone.GuiMenuMixin");
                case LINK_GUI_RELOCATION -> client ? List.of("redstone.GuiRelocationMixin", "client.GuiRelocationScreenMixin") : List.of("redstone.GuiRelocationMixin");
                case LINK_GUI_SABLE -> List.of();
                case ACCESSORIES_CURIO_BREAK, VEIL_SODIUM_NORMALS, GRASSRISE_SODIUM_BACKEND -> List.of();
                case ACCESSORIES_SODIUM_PREVIEW -> List.of("accessories.AccessoriesSodiumWriterMixin");
                case EASY_ANVILS_FREE_REPAIRS -> List.of("inventory.EasyAnvilsFreeRepairsMixin");
                case ACCESSORIES_CURIOS_BINDINGS -> List.of("accessories.CuriosEarlyBindingsMixin", "accessories.AccessoriesEntityBindingsMixin");
                case REDSTONE_LOGIC -> List.of("redstone.CrossroadMixin");
                case LINEAR_BOOTSTRAP -> client ? List.of() : List.of("linear.LinearBootstrapMixin");
                case LINEAR_CARRIAGE -> List.of("linear.DockingBrakeAccessor", "linear.LinearMovingMixin", "linear.LinearCasingMixin", "linear.LinearAssemblyMixin", "linear.LinearCasingBlockMixin");
                case LINEAR_TRANSMISSION -> List.of("linear.TransmissionMixin", "linear.MagneticPortMixin");
                case LINEAR_GYRO -> List.of("linear.GyroSensorMixin");
                case DH_CLIENT_COMPLETION -> List.of("dh.ClientCompletionWaitMixin", "dh.ClientWorldCompletionMixin");
                case DH_RENDER_RESOURCES -> List.of("dh.RenderBufferWorkerMixin", "dh.RenderBufferSetupMixin", "dh.RenderBufferPoolMixin");
                case DH_NETWORK_REQUESTS -> List.of("dh.NetworkRequestLifecycleMixin");
                case DH_EXECUTOR_LIFECYCLE -> List.of("dh.ExecutorLifecycleMixin", "dh.TaskPickerLifecycleMixin");
                case DH_UPDATE_QUEUE -> List.of("dh.UpdateQueueProgressMixin");
                case DH_PARENT_MATERIAL -> List.of("dh.ParentMaterialChangeMixin");
                case DH_SQLITE_PATHS -> List.of("dh.SqlitePathMixin");
                case DH_HANDOFF -> List.of("dh.ClientWrapperHandoffMixin");
                case FLASHBACK_SOUND_RECORDING -> List.of("flashback.RecorderSoundMixin");
                case FLASHBACK_KEYFRAME_HISTORY -> List.of("flashback.KeyframeHistoryMixin");
                case FLASHBACK_RECORDING_ACTIONS -> List.of("flashback.RecordingActionMixin", "flashback.RecordingActionNameAccess", "flashback.RecordingTaskMixin", "flashback.RecordingFailureMixin", "flashback.RecordingControllerMixin", "flashback.FlashbackToastAccess", "client.RecordingToastWidthAccess", "client.RecordingPrivacyMixin");
                case FLASHBACK_DH_LEVELS -> List.of("flashback.ReplayLevelPublicationMixin", "flashback.ReplayLevelRetirementMixin");
                case DH_SHUTDOWN -> List.of("dh.ChunkUnloadBudgetMixin");
                case DH_INITIALIZATION -> client ? List.of("dh.RepoInitializationMixin", "dh.ClientLevelBindingMixin", "dh.ClientLevelFactoryMixin", "dh.ClientLevelInitializationMixin") : List.of("dh.RepoInitializationMixin");
                case DH_CACHE -> client ? List.of("dh.WorldLevelKeyMixin", "dh.LegacyCacheMixin") : List.of("dh.WorldLevelKeyMixin");
                case BLUEMAP, LINEAR_PONDER, LINEAR_JADE -> List.of();
                case FRAMEBUFFER -> List.of("client.ShaderWrapperMixin");
                case TEXT_DISPLAY_SHADOW -> List.of("client.TextDisplayShadowMixin");
                case NAMETAG_SHADOW -> List.of("client.NametagShadowMixin");
                case TEXT_DISPLAY_LIGHTING -> List.of("client.TextDisplayLightingMixin");
                case NAMETAG_LIGHTING -> List.of("client.NametagLightingMixin");
                case CONSTRUCT_DISTANCE, MACAW_GLASS, CONFECTIONERY_BACKFACES, BUBBLE_GUM_BACKFACES,
                        ORNATE_GRATE_BACKFACES, INDUSTRIAL_GRATING_BACKFACES -> List.of();
                case CONSTRUCT_OCCLUSION -> List.of("client.ConstructShaderMixin", "client.ConstructDepthLifecycleMixin", "client.ConstructSamplerBudgetAccessor");
                case CONSTRUCT_COVERAGE -> {
                    var hooks = new ArrayList<String>(List.of("dh.CoverageRenderDefinitionAccess", "dh.CoverageSourceMixin", "dh.CoverageBuilderLifecycleMixin", "dh.CoverageBufferMixin", "dh.CoverageTransformMixin",
                        "dh.CoverageSectionMixin", "client.ConstructCoverageDrawMixin", "client.ConstructCoverageLifecycleMixin"));
                    if (new org.apache.maven.artifact.versioning.DefaultArtifactVersion(installed.get("distanthorizons"))
                            .compareTo(new org.apache.maven.artifact.versioning.DefaultArtifactVersion("3.4.1")) >= 0)
                        hooks.add("dh.CoverageWindowAccess");
                    if ("3.5.0".equals(installed.get("distanthorizons"))) hooks.add("dh.CoverageParentMixin");
                    yield List.copyOf(hooks);
                }
                case MATERIAL_IDS -> List.of("client.ConstructMaterialMixin", "client.ConstructMaterialReloadMixin", "client.ConstructMaterialSectionAccess");
                case COLORWHEEL_SAMPLERS -> List.of("client.ColorwheelSamplerMixin");
                case COLORWHEEL_MATERIALS -> List.of("client.ColorwheelMaterialMixin");
                case LIGHTING_LIFECYCLE -> List.of("client.CreateLightSourcesAccessor", "client.SableLightStateAccessor", "client.LightingLifecycleMixin",
                        "client.LightEngineOwnerAccessor", "client.VirtualEmissionSideMixin",
                        "client.DynamicLightSideMixin", "client.ScopedLightQueryMixin", "client.ServerLightViewMixin");
                case GRASSRISE_SHADERS -> List.of("client.GrassriseAdapterMixin", "client.GrassriseGateMixin", "client.GrassriseGateAccess", "client.GrassriseIrisMixin");
                case SODIUM_LIGHTING -> List.of("client.SodiumLightingMixin");
                case C2ME_CLIENT_LIGHT -> List.of("client.InitialLightPacketMixin", "client.InitialLightChunkMixin", "client.InitialLightEngineMixin", "client.InitialLightLevelMixin", "client.InitialLightWorldMixin");
                case MODEL_DATA -> List.of("client.SingleBlockModelDataMixin");
                case SINGLE_BLOCK_PASSES -> List.of("client.SingleBlockPassMixin");
                case MACAW_LANTERN -> enabled(Feature.MACAW_LANTERN_SABLE)
                        ? List.of("macaw.BridgeLanternShapeMixin", "macaw.ClipModeAccessor")
                        : List.of("macaw.BridgeLanternShapeMixin", "macaw.ClipModeAccessor", "macaw.LanternRayMixin");
                case MACAW_LANTERN_SABLE -> List.of("macaw.SableLanternRayMixin");
                case SHADER_PATCHES -> List.of("client.ShaderAssemblyMixin");
                case CREATE_BACKFACES -> List.of("client.CreateGlassBackfaceMixin");
                case CREATE_COPYCAT_BACKFACES -> List.of("client.CreateCopycatBackfaceMixin");
                case LINEAR_COPYCAT_MATERIALS -> List.of("client.LinearCopycatMaterialsMixin");
                case COPYCATS_BACKFACES -> List.of("client.CopycatsBackfaceMixin", "client.CopycatsRenderSessionMixin");
                case FUSION_BACKFACES -> List.of("client.FusionGlassBackfaceMixin", "client.FusionPaneBackfaceMixin");
                case CREATE_WINDOWS -> List.of("client.CreateWindowCullingMixin");
                case RECHISELED_GLASS -> List.of("client.RechiseledGlassCullingMixin");
                case RECHISELED_CONSTRUCTION_UNITS -> List.of();
                case EFFORTLESS_PLACEMENT_CONTEXT -> List.of("construction.EffortlessPlacementContextMixin");
                case EFFORTLESS_HISTORY_CUSTODY -> List.of("construction.EffortlessHistoryAccess", "construction.EffortlessHistoryEntryAccess", "construction.EffortlessHistoryChangeAccess", "construction.EffortlessHistoryCustodyMixin");
                case CHALK_SYMBOL_COMMIT -> design.inherent.skyweavecompat.prison.PrisonReadiness.marks(this)
                        ? List.of("construction.ChalkSymbolCommitMixin", "prison.ChalkEraseMixin")
                        : List.of("construction.ChalkSymbolCommitMixin");
                case OFFGRID_CAPTURED_DROPS -> List.of("construction.OffgridCapturedDropsMixin");
                case OFFGRID_SODIUM_CONNECTIONS -> List.of("construction.OffgridSodiumModelDataMixin", "construction.OffgridSodiumConnectionViewMixin", "construction.OffgridSodiumFaceViewMixin");
                case OFFGRID_FUSION_CONNECTIONS -> List.of("construction.OffgridFusionNeighborCacheMixin");
                case FTB_ITEM_FILTERS -> List.of();
                case QUESTLOG_INTERFACE -> List.of("client.QuestDetailsMixin", "client.QuestlogBookmarkMixin");
                case QUESTLOG_NOTIFICATIONS -> List.of("client.QuestNotificationMixin", "client.QuestSyncMixin");
                case QUESTLOG_REWARD_VALIDATION -> List.of("questlog.RewardClaimMixin");
            });
        }
        // A disabled Copycats extension must still sample native source materials when
        // another active provider wraps those materials with finalized reverse faces.
        if (client && !enabled(Feature.COPYCATS_BACKFACES)
                && "6.0.10".equals(installed.get("create")) && "3.0.11+mc.1.21.1-neoforge".equals(installed.get("copycats"))
                && java.util.stream.Stream.of(Feature.CREATE_BACKFACES, Feature.FUSION_BACKFACES, Feature.MACAW_GLASS,
                        Feature.CONFECTIONERY_BACKFACES, Feature.BUBBLE_GUM_BACKFACES,
                        Feature.ORNATE_GRATE_BACKFACES, Feature.INDUSTRIAL_GRATING_BACKFACES).anyMatch(this::enabled))
            result.addAll(List.of("client.CopycatsBackfaceMixin", "client.CopycatsRenderSessionMixin"));
        boolean regionalSearch = enabled(Feature.STRUCTURE_LOCATION) && regional(Feature.STRUCTURE_LOCATION, installed);
        if (regionalSearch) result.addAll(List.of("StructureSearchStorageMixin", "StructureRegionStorageAccess"));
        if (regionalSearch || enabled(Feature.TERRAIN) || enabled(Feature.DELIVERY_STRUCTURE_SEARCH))
            result.add("StructureSearchCacheAccess");
        if (!enabled(Feature.TERRAIN) && (regionalSearch || enabled(Feature.DELIVERY_STRUCTURE_SEARCH)))
            result.add("StructureSearchChunksAccess");
        if (regionalSearch || enabled(Feature.TERRAIN) || enabled(Feature.VILLAGE_PLACEMENT)) result.add("PlacementSaltAccessor");
        if ((!regionalSearch && enabled(Feature.STRUCTURE_LOCATION)) || enabled(Feature.YUNG_STRUCTURES)) result.add("StructureLocateCheckMixin");
        if (client && (enabled(Feature.CONSTRUCT_DISTANCE) || enabled(Feature.CONSTRUCT_OCCLUSION)))
            result.addAll(List.of("client.ConstructDrawMixin", "client.ConstructBufferMixin", "client.ConstructProgramMixin"));
        if (client && enabled(Feature.CONSTRUCT_DISTANCE) && "2.1.1-beta".equals(installed.get("ssrd")))
            result.add("client.SsrdShaderFarMixin");
        if (client && installed.containsKey("colorwheel")) {
            if (enabled(Feature.CONSTRUCT_DISTANCE) || enabled(Feature.CONSTRUCT_COVERAGE))
                result.addAll(List.of("client.ConstructColorwheelDrawMixin", "client.ConstructEmbeddingMixin",
                        "client.ConstructEmbeddingOwnerMixin"));
            if (enabled(Feature.CONSTRUCT_DISTANCE)) result.add("client.ConstructColorwheelProgramMixin");
        }
        if (client && enabled(Feature.CLIMATE)) result.addAll(List.of("client.WeatherClimateMixin", "client.ChunkClimateMixin"));
        if (enabled(Feature.CLIMATE) && enabled(Feature.DYNAMIC_WATERS))
            result.addAll(List.of("water.FloeClimateMixin", "water.FloeLifetimeClimateMixin", "water.RiverLogClimateMixin",
                    "water.BoulderClimateMixin", "water.WaterPlantClimateMixin"));
        if (enabled(Feature.BEYOND_FLUID_SAMPLING) || enabled(Feature.BEYOND_FLUID_BOUNDS))
            result.add("beyond.FluidSamplingMixin");
        if (enabled(Feature.WATER_SPAWNS) && enabled(Feature.DYNAMIC_WATERS)) result.add("water.FloeWaterLevelMixin");
        if (client && (enabled(Feature.TEXT_DISPLAY_LIGHTING) || enabled(Feature.NAMETAG_LIGHTING)))
            result.addAll(List.of("client.WorldTextPipelineMixin", "client.WorldTextShaderMixin"));
        if (client && (active.stream().anyMatch(feature -> switch (feature) {
            case CREATE_BACKFACES, FUSION_BACKFACES, MACAW_GLASS, CONFECTIONERY_BACKFACES,
                    BUBBLE_GUM_BACKFACES, ORNATE_GRATE_BACKFACES, INDUSTRIAL_GRATING_BACKFACES,
                    CREATE_COPYCAT_BACKFACES, COPYCATS_BACKFACES -> true;
            default -> false;
        }))) result.add("client.TransparencyResourcesMixin");
        if(installed.containsKey("simulated") && enabled(Feature.PARACHUTIST_EQUIPMENT))
            result.addAll(List.of("parachutist.WingsuitRopeStateMixin", "parachutist.WingsuitRopePacketMixin",
                    "parachutist.WingsuitRopeCorrectionMixin"));
        return List.copyOf(result);
    }
}
