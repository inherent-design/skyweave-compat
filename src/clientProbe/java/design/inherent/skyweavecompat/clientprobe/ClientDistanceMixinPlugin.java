package design.inherent.skyweavecompat.clientprobe;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class ClientDistanceMixinPlugin implements IMixinConfigPlugin {
    private static boolean nativeUseOwner() {
        return Boolean.getBoolean("skyweave_compat.probe.nativeUseOwner")
                && configProvider("punchy_moves", "1.1") && configProvider("artifacts", "13.2.5")
                && configProvider("illagerinvasion", "21.1.6")
                && configProvider("kaleidoscope_cookery", "1.7.0-neoforge+mc1.21.1");
    }
    private static boolean swimOwner() {
        return Boolean.getBoolean("skyweave_compat.probe.swimOwner")
                && configProvider("punchy_moves", "1.1") && configProvider("amendments", "1.21-2.3.6");
    }
    private static boolean cookingAv() {
        return Boolean.getBoolean("skyweave_compat.probe.campfireCooking")
                && configProvider("subtle_effects", "1.15.3") && configProvider("amendments", "1.21-2.3.6")
                && configProvider("neoforge", "21.1.265");
    }
    public void onLoad(String name) {}
    public String getRefMapperConfig() { return null; }
    public boolean shouldApplyMixin(String target, String mixin) {
        if (mixin.endsWith(".CanopyFlareWitnessMixin")) return Boolean.getBoolean("skyweave_compat.probe.directSourceFlare") && configProvider("parachutist", "1.2.0");
        if (Boolean.getBoolean("skyweave_compat.probe.directSourceRendering")) return Set.of("ClientDistanceRenderMixin", "ClientDistanceActualMixin", "ClientDistanceLodMixin").contains(mixin.substring(mixin.lastIndexOf('.') + 1));
        if (mixin.endsWith(".ConstructionDoorFilterWitnessMixin")) return Boolean.getBoolean("neighbors.probe.constructionDoorMesh")
                && System.getenv("SKYWEAVE_PACKET_REQUEST") != null && configProvider("skyweave_compat", "0.50.0-construction-dev.15");
        if (mixin.endsWith(".ConstructionDoorMeshWitnessMixin")) return Boolean.getBoolean("neighbors.probe.constructionDoorMesh")
                && System.getenv("SKYWEAVE_PACKET_REQUEST") != null && configProvider("sodium", "0.8.14+mc1.21.1") && configProvider("veil", "4.5.2");
        if (mixin.endsWith(".ConstructionReplayPingWitnessMixin")) return Boolean.getBoolean("neighbors.probe.constructionReplayConsumer") && System.getenv("SKYWEAVE_PACKET_REQUEST") != null && configProvider("distanthorizons", "3.4.0");
        if (java.util.Set.of("DhLifecycleApiFramesMixin", "DhLifecycleGameFramesMixin", "DhLifecycleUploadWitnessMixin", "DhLifecycleGpuWitnessMixin").contains(mixin.substring(mixin.lastIndexOf('.') + 1)) && Boolean.getBoolean("neighbors.probe.constructionReplayConsumer")) return System.getenv("SKYWEAVE_PACKET_REQUEST") != null && configProvider("distanthorizons", "3.4.0");
        if (mixin.endsWith(".ConstructionSableCollisionWitnessMixin")) return Boolean.getBoolean("neighbors.probe.constructionCollision")
                && System.getenv("SKYWEAVE_PACKET_REQUEST") != null && configProvider("sable", "2.0.6");
        if (mixin.endsWith(".ConstructionStationActionWitnessMixin")) return System.getenv("SKYWEAVE_PACKET_REQUEST") != null && configProvider("diegesis", "1.0.0-beta.22");
        if (mixin.endsWith(".ConstructionFusionCacheWitnessMixin")) return System.getenv("SKYWEAVE_PACKET_REQUEST") != null
                && configProvider("fusion", "1.3.17");
        if (mixin.endsWith(".ConstructionPaneModelDataWitnessMixin")) return System.getenv("SKYWEAVE_PACKET_REQUEST") != null;
        if (mixin.endsWith(".ConstructionShapePacketWitnessMixin")) return System.getenv("SKYWEAVE_PACKET_REQUEST") != null
                && configProvider("clutternomore", "3.1.5+1.21.1");
        if(mixin.endsWith(".CanopyClientStateWitnessMixin"))return Boolean.getBoolean("skyweave_compat.probe.canopySession") && configProvider("parachutist","1.1.0");
        if (mixin.endsWith(".AccessoriesPreviewErrorWitnessMixin") || mixin.endsWith(".AccessoriesPreviewVertexWitnessMixin")) return Boolean.getBoolean("skyweave_compat.probe.accessoriesPreview") && configProvider("accessories", "1.1.0-beta.54+1.21.1");
        if (mixin.endsWith(".DhSsrdProjectionWitnessMixin")) return Boolean.getBoolean("skyweave_compat.probe.ssrdProjection") && configProvider("ssrd", "1.8.8");
        if(mixin.contains(".ContainerAv")) return Boolean.getBoolean("skyweave_compat.probe.containerAv")
                && configProvider("fwa","1.3.10") && configProvider("entity_model_features","3.3.16") && configProvider("neoforge","21.1.265");
        if(mixin.contains(".HoseHud")||mixin.endsWith(".HoseFinishWitnessMixin")&&Boolean.getBoolean("skyweave_compat.probe.hoseHudEffects"))
            return Boolean.getBoolean("skyweave_compat.probe.hoseHudEffects")&&configProvider("travelersbackpack","10.1.42")&&configProvider("neoforge","21.1.265");
        if(mixin.contains(".CombatComposition")) return Boolean.getBoolean("skyweave_compat.probe.combatComposition")
                && configProvider("bettercombat","2.4.0+1.21.1") && configProvider("playeranimator","2.0.4+1.21.1")
                && configProvider("punchy","3.2c") && configProvider("punchy_moves","1.1") && configProvider("create","6.0.10");
        if (mixin.endsWith(".ExposureKeyboardWitnessMixin") || mixin.endsWith(".ExposureMouseWitnessMixin"))
            return Boolean.getBoolean("skyweave_compat.probe.exposureInput") && configProvider("exposure", "1.9.21") && configProvider("neoforge", "21.1.265");
        if ((mixin.endsWith(".DoughPackageItemWitnessMixin") || mixin.endsWith(".DoughPackageBodyWitnessMixin") || mixin.endsWith(".DoughPackageSpawnWitnessMixin") || mixin.endsWith(".AnimationReviewItemBufferWitnessMixin")) && Boolean.getBoolean("skyweave_compat.probe.doughPackage"))
            return configProvider("punchy", "3.2c") && configProvider("punchy_moves", "1.1") && configProvider("create", "6.0.10") && configProvider("kaleidoscope_cookery", "1.7.0-neoforge+mc1.21.1") && configProvider("sodium", "0.8.14+mc1.21.1");
        if (mixin.contains(".DoughPackage")) return false;
        if (mixin.endsWith(".HoseRadialWitnessMixin") || mixin.endsWith(".HoseToolsScreenWitnessMixin") || mixin.endsWith(".HoseServerActionWitnessMixin") || mixin.endsWith(".HoseFinishWitnessMixin"))
            return Boolean.getBoolean("skyweave_compat.probe.hoseSpecialist") && configProvider("travelersbackpack", "10.1.42") && configProvider("neoforge", "21.1.265");
        if (mixin.contains(".CampfireCooking")) return cookingAv();
        if (mixin.endsWith(".CampfireTickWitnessMixin") || mixin.endsWith(".CampfireMakeWitnessMixin") || mixin.endsWith(".CampfireParticleQueueWitnessMixin"))
            return cookingAv() || Boolean.getBoolean("skyweave_compat.probe.campfireSmoke")
                    && configProvider("amendments", "1.21-2.3.6") && configProvider("neoforge", "21.1.265");
        if (mixin.endsWith(".FishingChargePoseWitnessMixin") || mixin.endsWith(".FishingChargeHandsWitnessMixin"))
            return Boolean.getBoolean("skyweave_compat.probe.fishingCharge")
                    && configProvider("handson_fishing", "1.1.3") && configProvider("neoforge", "21.1.265");
        if (mixin.endsWith(".SwimNativePoseWitnessMixin")) return swimOwner();
        if (mixin.endsWith(".NativeUseArmWitnessMixin")) return nativeUseOwner();
        if (mixin.endsWith(".ShieldBlockContainerWitnessMixin")) return Boolean.getBoolean("skyweave_compat.probe.nativeUseSpecialist")
                && configProvider("neoforge", "21.1.265");
        if (mixin.endsWith(".NativeUseItemWitnessMixin")) return nativeUseOwner()
                && Boolean.getBoolean("skyweave_compat.probe.nativeUseFirstPerson");
        if (mixin.endsWith(".AnimationReviewItemBufferWitnessMixin") && Boolean.getBoolean("skyweave_compat.probe.nativeUseFirstPerson"))
            return nativeUseOwner() && configProvider("sodium", "0.8.14+mc1.21.1");
        if (mixin.endsWith(".ShakerMovesPoseWitnessMixin") || mixin.endsWith(".ShakerBodyPoseWitnessMixin"))
            return Boolean.getBoolean("skyweave_compat.probe.shakerOwner")
                        && configProvider("kaleidoscope_tavern", "1.2.0-neoforge+mc1.21.1") && configProvider("punchy_moves", "1.1")
                    || Boolean.getBoolean("skyweave_compat.probe.carryOwner")
                        && configProvider("kaleidoscope_cookery", "1.7.0-neoforge+mc1.21.1") && configProvider("punchy_moves", "1.1")
                    || Boolean.getBoolean("skyweave_compat.probe.exposureOwner")
                        && configProvider("exposure", "1.9.21") && configProvider("punchy_moves", "1.1")
                    || nativeUseOwner() || swimOwner();
        if (mixin.endsWith(".ExposureCameraWitnessMixin") || mixin.endsWith(".ExposureUseWitnessMixin"))
            return Boolean.getBoolean("skyweave_compat.probe.exposureOwner")
                    && configProvider("exposure", "1.9.21") && configProvider("punchy_moves", "1.1");
        if (mixin.endsWith(".CookeryCarryWitnessMixin"))
            return Boolean.getBoolean("skyweave_compat.probe.carryOwner")
                    && configProvider("kaleidoscope_cookery", "1.7.0-neoforge+mc1.21.1") && configProvider("punchy_moves", "1.1");
        if (mixin.endsWith(".FishingMotionWitnessMixin") || mixin.endsWith(".FishingSwingWitnessMixin"))
            return Boolean.getBoolean("skyweave_compat.probe.fishingMotion")
                    && configProvider("handson_fishing", "1.1.3") && configProvider("neoforge", "21.1.265");
        if (mixin.endsWith(".ShakerNativePoseWitnessMixin") || mixin.endsWith(".ShakerFirstPersonWitnessMixin"))
            return Boolean.getBoolean("skyweave_compat.probe.shakerOwner")
                    && configProvider("kaleidoscope_tavern", "1.2.0-neoforge+mc1.21.1")
                    && configProvider("punchy_moves", "1.1");
        if (mixin.endsWith(".LanternSeamItemWitnessMixin") || mixin.endsWith(".AnimationReviewItemBufferWitnessMixin")
                && Boolean.getBoolean("skyweave_compat.probe.lanternSeam"))
            return Boolean.getBoolean("skyweave_compat.probe.lanternSeam")
                    && configProvider("swinginglanterns", "1.21.1-2.1.2")
                    && configProvider("sodium", "0.8.14+mc1.21.1");
        if (mixin.endsWith(".FishingTeamWitnessMixin"))
            return Boolean.getBoolean("skyweave_compat.probe.fishingStatistics")
                    && configProvider("starcatcher", "4.4-NEOFORGE-1.21.1")
                    && configProvider("ftbteams", "2101.1.12") && configProvider("neoforge", "21.1.265");
        if (mixin.endsWith(".FishingStatWitnessMixin") || mixin.endsWith(".FishingLandingWitnessMixin"))
            return Boolean.getBoolean("skyweave_compat.probe.fishingStatistics")
                    && configProvider("handson_fishing", "1.1.3") && configProvider("tide", "2.1.1")
                    && configProvider("starcatcher", "4.4-NEOFORGE-1.21.1")
                    && configProvider("neoforge", "21.1.265");
        if (mixin.endsWith(".ClientExtensionDeclarationWitnessMixin") || mixin.endsWith(".ClientExtensionRegistrationWitnessMixin")
                || mixin.endsWith(".ClientExtensionReceiverWitnessMixin"))

            return Boolean.getBoolean("skyweave_compat.probe.extensionRegistrationTrace")
                    && configProvider("create", "6.0.10") && configProvider("neoforge", "21.1.265");

        if (mixin.endsWith(".AnimationReviewJukeboxLiftWitnessMixin"))
            return Boolean.getBoolean("skyweave_compat.probe.animationReview")
                    && Boolean.getBoolean("skyweave_compat.probe.animationJukeboxMesh")
                    && configProvider("fwa", "1.3.10") && configProvider("amendments", "1.21-2.3.1")
                    && configProvider("moonlight", "1.21.1-3.8.3");

        if (mixin.endsWith(".AnimationReviewJukeboxWitnessMixin") || mixin.endsWith(".AnimationReviewJukeboxBufferWitnessMixin"))

            return Boolean.getBoolean("skyweave_compat.probe.animationReview")
                    && Boolean.getBoolean("skyweave_compat.probe.animationJukeboxMesh")
                    && configProvider("amendments", "1.21-2.3.1") && configProvider("moonlight", "1.21.1-3.8.3")
                    && configProvider("sodium", "0.8.14+mc1.21.1");

        if (Boolean.getBoolean("skyweave_compat.probe.animationReview")
                && Boolean.getBoolean("skyweave_compat.probe.animationHeldMesh")
                && List.of("AnimationReviewHeldItemWitnessMixin", "AnimationReviewItemBufferWitnessMixin", "HeldReviewItemWitnessMixin")
                        .contains(mixin.substring(mixin.lastIndexOf('.') + 1)))
            return configProvider("sodium", "0.8.14+mc1.21.1");
        if (Boolean.getBoolean("skyweave_compat.probe.animationReview")
                && Boolean.getBoolean("skyweave_compat.probe.animationHandMesh")
                && List.of("HeldReviewPlayerRenderWitnessMixin", "HeldReviewCubeWitnessMixin", "HeldReviewSodiumCuboidWitnessMixin")
                        .contains(mixin.substring(mixin.lastIndexOf('.') + 1)))
            return configProvider("sodium", "0.8.14+mc1.21.1");

        if (mixin.endsWith(".AnimationReviewStaticCauldronWitnessMixin"))
            return Boolean.getBoolean("skyweave_compat.probe.animationReview")
                    && Boolean.getBoolean("skyweave_compat.probe.staticCauldronMesh")
                    && configProvider("sodium", "0.8.14+mc1.21.1");

        if (mixin.endsWith(".AnimationReviewTouchAimWitnessMixin"))
            return Boolean.getBoolean("skyweave_compat.probe.animationReview")
                    && Boolean.getBoolean("skyweave_compat.probe.animationContactFrame")
                    && configProvider("touch_n_motion", "1.0.5");

        if (mixin.endsWith(".AnimationReviewTouchReachExperimentMixin"))
            return Boolean.getBoolean("skyweave_compat.probe.animationReview")
                    && Boolean.getBoolean("skyweave_compat.probe.nativeReachPolicyExperiment")
                    && Boolean.getBoolean("skyweave_compat.probe.animationContactFrame")
                    && configProvider("touch_n_motion", "1.0.5");

        if (mixin.endsWith(".AnimationReviewEntityBasisWitnessMixin"))
            return Boolean.getBoolean("skyweave_compat.probe.animationReview")
                    && Boolean.getBoolean("skyweave_compat.probe.animationContactFrame")
                    && Boolean.getBoolean("skyweave_compat.probe.animationHandMesh")
                    && configProvider("sodium", "0.8.14+mc1.21.1");

        if (mixin.endsWith(".AnimationReviewCauldronSurfaceWitnessMixin"))
            return Boolean.getBoolean("skyweave_compat.probe.animationReview")
                    && Boolean.getBoolean("skyweave_compat.probe.animationContactFrame") && configProvider("fwa", "1.3.10");

        if (mixin.endsWith(".AnimationReviewFwaFrameWitnessMixin"))
            return Boolean.getBoolean("skyweave_compat.probe.animationReview") && configProvider("fwa", "1.3.10");
        if (mixin.endsWith(".AnimationReviewRippleVertexWitnessMixin"))
            return Boolean.getBoolean("skyweave_compat.probe.animationReview") && configProvider("subtle_effects", "1.15.3");

        if (mixin.endsWith(".HeldReviewSodiumEncoderWitnessMixin") || mixin.endsWith(".HeldReviewSodiumCuboidWitnessMixin"))

            return Boolean.getBoolean("skyweave_compat.probe.heldReview")
                    && configProvider("sodium", "0.8.14-beta.3+mc1.21.1");

        if (mixin.substring(mixin.lastIndexOf('.') + 1).startsWith("HeldReview"))
            return Boolean.getBoolean("skyweave_compat.probe.heldReview")
                    && configProvider("amendments", "1.21-2.3.1") && configProvider("moonlight", "1.21.1-3.8.3")
                    && configProvider("punchy_moves", "1.0.9b") && configProvider("punchy", "3.2b");

        if (mixin.endsWith(".RendererEnvironmentApplyMixin") || mixin.endsWith(".RendererCachedIntegerUploadMixin"))
            return Boolean.getBoolean("skyweave_compat.probe.rendererUniforms") && Boolean.getBoolean("skyweave_compat.probe.islandUniforms")
                    && (configProvider("veil", "4.4.0") || configProvider("veil", "4.5.2")) && configProvider("iris", "1.8.14-beta.1+mc1.21.1");
        if (mixin.endsWith(".RendererFramebufferShadowMixin"))
            return Boolean.getBoolean("skyweave_compat.probe.veilFramebuffer") && Boolean.getBoolean("skyweave_compat.probe.framebufferShadow")
                    && (configProvider("veil", "4.4.0") || configProvider("veil", "4.5.2")) && configProvider("iris", "1.8.14-beta.1+mc1.21.1");
        if (mixin.endsWith(".RendererUniformLocationsMixin") || mixin.endsWith(".RendererUniformUploadMixin") || mixin.endsWith(".RendererCachedBooleanUploadMixin"))
            return Boolean.getBoolean("skyweave_compat.probe.rendererUniforms") && (configProvider("veil", "4.4.0") || configProvider("veil", "4.5.2"))
                    && configProvider("iris", "1.8.14-beta.1+mc1.21.1");
        if (mixin.substring(mixin.lastIndexOf('.') + 1).startsWith("Steamer") && mixin.endsWith("PresentationMixin")) return Boolean.getBoolean("skyweave_compat.probe.steamerPresentation") && configProvider("kaleidoscope_cookery", "1.7.0-neoforge+mc1.21.1");
        if (mixin.endsWith(".CuriosBreakClientWitnessMixin")) return Boolean.getBoolean("skyweave_compat.probe.curiosBreak") && configProvider("accessories", "1.1.0-beta.54+1.21.1");
        if (mixin.endsWith(".GrassriseMeshWitnessMixin")) return Boolean.getBoolean("skyweave_compat.probe.grassriseWorld")
                && configProvider("grassrise_better_lighting", "2.0.0") && configProvider("iris", "1.8.14-beta.1+mc1.21.1")
                && (configProvider("sodium", "0.8.14-beta.3+mc1.21.1") || configProvider("sodium", "0.8.14+mc1.21.1") || configProvider("sodium", "0.8.13+mc1.21.1"));
        if (mixin.endsWith(".SodiumFluidMeshWitnessMixin")) return Boolean.getBoolean("skyweave_compat.probe.sodiumFluidMesh")
                && (configProvider("sodium", "0.8.14-beta.3+mc1.21.1") || configProvider("sodium", "0.8.14+mc1.21.1")) && (configProvider("veil", "4.4.0") || configProvider("veil", "4.5.2"));
        if(mixin.endsWith(".CanopyLayerWitnessMixin") || mixin.endsWith(".CanopyCubeWitnessMixin") || mixin.endsWith(".CanopyTextureWitnessMixin") || mixin.endsWith(".CanopyTextureMapAccess"))return Boolean.getBoolean("skyweave_compat.probe.canopyPresentation") && configProvider("parachutist","1.1.0");
        if(mixin.endsWith(".GrappleRopeControlAccess") || mixin.endsWith(".GrappleRopeWitnessMixin"))return Boolean.getBoolean("skyweave_compat.probe.grappleRope") && configProvider("grapplemod","1.1+1.21.1.neoforge");
        if(mixin.endsWith(".GrapplePoweredMotionAccess") || mixin.endsWith(".GrappleMotorWitnessMixin") || mixin.endsWith(".GrappleRocketWitnessMixin"))return Boolean.getBoolean("skyweave_compat.probe.grapplePowered") && configProvider("grapplemod","1.1+1.21.1.neoforge");
        if(mixin.endsWith(".CreativeConfigRegistrationWitnessMixin") || mixin.endsWith(".CreativeConfigLookupWitnessMixin"))return Boolean.getBoolean("skyweave_compat.probe.creativeConfigTrace") && configProvider("creativecore","2.13.55") && configProvider("cmdcam","2.2.9");
        if(mixin.endsWith(".WingsuitArmorDrawWitnessMixin") || mixin.endsWith(".WingsuitBackpackDrawWitnessMixin"))return Boolean.getBoolean("skyweave_compat.probe.wingsuitPresentationLayers");
        if(mixin.endsWith(".PoseSkinProbeMixin") || mixin.endsWith(".PoseCapeDrawProbeMixin"))return Boolean.getBoolean("skyweave_compat.probe.playerPoses") || Boolean.getBoolean("skyweave_compat.probe.wingsuitPresentationLayers");
        if (mixin.endsWith(".WingsuitCosineCorrectionWitnessMixin")) return Boolean.getBoolean("skyweave_compat.probe.wingsuitPresentation");
        if (mixin.endsWith(".WingsuitCapeTurnWitnessMixin") || mixin.endsWith(".WingsuitModelSpaceWitnessMixin")) return Boolean.getBoolean("skyweave_compat.probe.wingsuitPresentation")
                && net.neoforged.fml.loading.LoadingModList.get().getModFileById("touch_n_motion") != null;
        if (mixin.endsWith(".WingsuitFlightAngleWitnessMixin")) return Boolean.getBoolean("skyweave_compat.probe.wingsuitPresentation");
        if (mixin.endsWith(".WingsuitMovesPoseWitnessMixin") || mixin.endsWith(".WingsuitTouchPoseWitnessMixin")
                || mixin.endsWith(".WingsuitYawExtractWitnessMixin") || mixin.endsWith(".WingsuitYawBlendWitnessMixin"))
            return Boolean.getBoolean("skyweave_compat.probe.wingsuitPresentation")
                    && net.neoforged.fml.loading.LoadingModList.get().getModFileById("punchy_moves") != null;
        if (mixin.endsWith(".WingsuitYawModelWitnessMixin")) return Boolean.getBoolean("skyweave_compat.probe.wingsuitPresentation");
        if (mixin.endsWith(".WingsuitLayerWitnessMixin")) return Boolean.getBoolean("skyweave_compat.probe.wingsuitPresentation");
        if (mixin.endsWith(".InstrumentHudWitnessMixin")) return Boolean.getBoolean("skyweave_compat.probe.instruments");
        if (mixin.endsWith(".WingsuitEarlyPacketClientTraceMixin")) return Boolean.getBoolean("skyweave_compat.probe.wingsuitEarlyPacket");
        if (mixin.endsWith(".WingsuitEquipmentClientUseWitnessMixin")) return Boolean.getBoolean("skyweave_compat.probe.wingsuitEquipment");
        if (mixin.substring(mixin.lastIndexOf('.')+1).startsWith("DhLifecycle")) return Boolean.getBoolean("skyweave_compat.probe.dhLifecycle");
        if (mixin.endsWith(".BowDurationWitnessMixin")) return Boolean.getBoolean("skyweave_compat.probe.bowHandoff")
                && net.neoforged.fml.loading.LoadingModList.get().getModFileById("modefite") != null;
        if (mixin.substring(mixin.lastIndexOf('.')+1).startsWith("LightCache")) return Boolean.getBoolean("skyweave_compat.probe.lightCache");
        if (mixin.endsWith(".MouseTweaksWitnessMixin")) return Boolean.getBoolean("skyweave_compat.probe.ipn")
                && net.neoforged.fml.loading.LoadingModList.get().getModFileById("mousetweaks") != null;
        if (mixin.endsWith(".EffortlessHistoryWitnessMixin")) return Boolean.getBoolean("skyweave_compat.probe.modifiers")
                && configProvider("effortlessbuilding", "4.2");
        if (mixin.endsWith(".MovesPerspectiveWitnessMixin")) return Boolean.getBoolean("skyweave_compat.probe.modifiers")
                && net.neoforged.fml.loading.LoadingModList.get().getModFileById("punchy_moves") != null;
        if (mixin.endsWith(".ModifierPollingFixtureMixin")) return Boolean.getBoolean("skyweave_compat.probe.modifiers");
        if (mixin.endsWith(".IpnReloadWitnessMixin") || mixin.endsWith(".IpnSortWitnessMixin")) return Boolean.getBoolean("skyweave_compat.probe.ipn");
        if (mixin.endsWith(".FoliageDrawProbeMixin")) return Boolean.getBoolean("skyweave_compat.probe.foliage");
        if (mixin.substring(mixin.lastIndexOf('.') + 1).startsWith("Combat")) return Boolean.getBoolean("skyweave_compat.probe.combat");
        if (mixin.endsWith(".HandEffectDrawMixin")) return Boolean.getBoolean("skyweave_compat.probe.handEffects.trace");
        if (mixin.endsWith(".CoverageDrawProbeMixin")) return Boolean.getBoolean("skyweave_compat.probe.coverage");
        if (mixin.endsWith(".PoseSkinProbeMixin") || mixin.endsWith(".PoseCapeProbeMixin") || mixin.endsWith(".PoseCapeDrawProbeMixin")) return Boolean.getBoolean("skyweave_compat.probe.playerPoses");
        return Boolean.getBoolean("skyweave_compat.probe.distance");
    }
    private static boolean configProvider(String id,String version){var file=net.neoforged.fml.loading.LoadingModList.get().getModFileById(id);return file!=null && file.getMods().stream().anyMatch(mod->mod.getModId().equals(id) && mod.getVersion().toString().equals(version));}
    public void acceptTargets(Set<String> mine, Set<String> other) {}
    public List<String> getMixins() { return null; }
    public void preApply(String target, ClassNode node, String name, IMixinInfo info) {}
    public void postApply(String target, ClassNode node, String name, IMixinInfo info) {}
}
