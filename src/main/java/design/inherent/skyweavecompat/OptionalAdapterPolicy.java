package design.inherent.skyweavecompat;

import java.util.Set;

/** Units whose existing opt-out is a coherent native fallback before any hooks/registering. */
final class OptionalAdapterPolicy {
    private OptionalAdapterPolicy() {}
    // No terrain, saved-world identity, recovery, loader or mandatory-platform relaxation.
    private static final Set<Feature> EARLY_INACTIVE = Set.of(
            Feature.ADDITIONAL_PLACEMENT_RESOURCES, Feature.EXPOSURE_SERVER_LIFECYCLE, Feature.GRAPPLE_SABLE_WORLD_LIFECYCLE, Feature.COPYCATS_SERVER_LIFECYCLE,
            Feature.AMENDMENTS_CAULDRON_MODELS, Feature.AMENDMENTS_DYE_HEAT, Feature.FWA_CAULDRONS, Feature.FWA_JUKEBOXES,
            Feature.SUBTLE_CAULDRON_PARTICLES, Feature.TOUCH_CAULDRONS, Feature.FWA_SABLE_FRAMES, Feature.MOVES_NATIVE_USE_ARMS,
            Feature.MOVES_UMBRELLA_POSE, Feature.MOVES_CANOPY_POSE, Feature.MOVES_GRAPPLE_POSE, Feature.MOVES_UMBRELLA_GLIDE_POSE,
            Feature.COOKERY_DOUGH_GESTURES, Feature.CREATE_PACKAGE_GESTURES, Feature.MOVES_TAVERN_SHAKER, Feature.MOVES_COOKERY_CARRY,
            Feature.MOVES_EXPOSURE_SELFIE, Feature.MOVES_TOUCH_MOTION, Feature.MOVES_OVERLAY_BONES, Feature.LANTERN_GRIP,
            Feature.BOW_MODEL_HANDOFF, Feature.MODEL_ROTATIONS, Feature.ITEM_DEFINITIONS, Feature.BETTER_COMBAT_MINING_USE,
            Feature.COMBAT_ATTACK_PITCH, Feature.MOVES_LANDING_FACE, Feature.WINGSUIT_SKIN_COVERAGE, Feature.MOVES_KEY_MODIFIERS,
            Feature.EXPOSURE_KEY_MODIFIERS, Feature.VEIL_KEY_MODIFIERS, Feature.KIWI_WHEEL_SENSITIVITY_SAVE, Feature.INVMOVE_SNEAK_RELEASE,
            Feature.MOVES_CAPE_ATTACHMENTS, Feature.HAND_EFFECTS, Feature.HELD_MATERIALS, Feature.FISHING_SPECIES,
            Feature.FISHING_POPULATIONS, Feature.FISHING_TIDE_VOID, Feature.FISHING_MEASUREMENTS, Feature.FISHING_TEAM_CATCHES,
            Feature.CARRYON_STACK_CUSTODY, Feature.CARRYON_PLAYER_PASSENGERS, Feature.DIEGESIS_EMF_SCAN, Feature.REFURBISHED_CONTENT_POLICY,
            Feature.SSRD_DH_PROJECTION, Feature.COLORWHEEL_SAMPLERS, Feature.COLORWHEEL_MATERIALS,
            Feature.LIGHTING_LIFECYCLE, Feature.SODIUM_LIGHTING, Feature.LINEAR_PONDER, Feature.FTB_CREATIVE_RETURN, Feature.LINEAR_COPYCAT_MATERIALS);

    static boolean earlyInactive(Feature feature) { return EARLY_INACTIVE.contains(feature); }
}
