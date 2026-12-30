package design.inherent.skyweavecompat;

import java.util.Set;

/** Units whose existing opt-out is a coherent native fallback before any hooks/registering. */
final class OptionalAdapterPolicy {
    private OptionalAdapterPolicy() {}
    // No terrain, saved-world identity, recovery, loader or mandatory-platform relaxation.
    private static final Set<Feature> EARLY_INACTIVE = Set.of(
            Feature.DND_DECO_CATWALKS, Feature.PROPULSION_MIXER_HEAT, Feature.SUBELEVATOR_LOADED_CONTROLS,
            Feature.REGISTRATE_LISTENERS, Feature.EXPOSURE_SERVER_LIFECYCLE, Feature.GRAPPLE_SABLE_WORLD_LIFECYCLE, Feature.COPYCATS_SERVER_LIFECYCLE,
            Feature.PRISON_CARRYON_TRAVELLERS,
            Feature.PRISON_CREATE_PROTECTION, Feature.PRISON_SABLE_PROTECTION,
            Feature.AMENDMENTS_CAULDRON_MODELS, Feature.AMENDMENTS_DYE_HEAT, Feature.FWA_CAULDRONS, Feature.FWA_JUKEBOXES,
            Feature.SUBTLE_CAULDRON_PARTICLES, Feature.TOUCH_CAULDRONS, Feature.FWA_SABLE_FRAMES, Feature.MODEL_ROTATIONS, Feature.ITEM_DEFINITIONS, Feature.BETTER_COMBAT_MINING_USE,
            Feature.COMBAT_ATTACK_PITCH, Feature.WINGSUIT_SKIN_COVERAGE, Feature.EXPOSURE_KEY_MODIFIERS, Feature.AXIOM_HIDE_ONBOARDING, Feature.EFFORTLESS_HIDE_WELCOME, Feature.EFFORTLESS_PLACEMENT_CONTEXT, Feature.AXIOM_MODIFIER_TAP, Feature.AXIOM_EDITOR_HISTORY, Feature.CREATE_TOOLBOX_INPUT, Feature.VEIL_KEY_MODIFIERS, Feature.KIWI_WHEEL_SENSITIVITY_SAVE, Feature.INVMOVE_SNEAK_RELEASE,
            Feature.HAND_EFFECTS, Feature.FISHING_SPECIES,
            Feature.FISHING_POPULATIONS, Feature.FISHING_TIDE_VOID, Feature.FISHING_MEASUREMENTS, Feature.FISHING_TEAM_CATCHES,
            Feature.CARRYON_STACK_CUSTODY, Feature.CARRYON_PLAYER_PASSENGERS, Feature.DIEGESIS_EMF_SCAN, Feature.REFURBISHED_CONTENT_POLICY,
            Feature.DH_IRIS_FOG, Feature.SSRD_DH_PROJECTION, Feature.COLORWHEEL_SAMPLERS, Feature.COLORWHEEL_MATERIALS,
            Feature.LIGHTING_LIFECYCLE, Feature.SODIUM_LIGHTING, Feature.LINEAR_PONDER, Feature.FTB_CREATIVE_RETURN, Feature.LINEAR_COPYCAT_MATERIALS);

    static boolean earlyInactive(Feature feature) { return EARLY_INACTIVE.contains(feature); }
}
