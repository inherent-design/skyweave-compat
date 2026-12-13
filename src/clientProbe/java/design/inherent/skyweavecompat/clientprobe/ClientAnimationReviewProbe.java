/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Marked disposable comparison scene, not an animation repair or gameplay qualification. */
public final class ClientAnimationReviewProbe {
    private record Subject(String name, String block, int x, int z, String action, CameraType view,
                           int initialWaterLevel, InteractionHand hand, int potionUses) {
        Subject {
            if (potionUses < 1 || potionUses > 4) throw new IllegalArgumentException("Potion use count must be 1..4");
        }
        Subject(String name, String block, int x, int z, String action, CameraType view,
                int initialWaterLevel, InteractionHand hand) {
            this(name, block, x, z, action, view, initialWaterLevel, hand, 3);
        }
        Subject(String name, String block, int x, int z, String action) {
            this(name, block, x, z, action, CameraType.FIRST_PERSON, 0, InteractionHand.MAIN_HAND);
        }
        Subject(String name, String block, int x, int z, String action, CameraType view) {
            this(name, block, x, z, action, view, 0, InteractionHand.MAIN_HAND);
        }
    }
    private static final List<Subject> SUBJECTS = List.of(
            new Subject("eye-insertion", "minecraft:end_portal_frame", 0, 0, "eye"),
            new Subject("oak-door", "minecraft:oak_door", 5, 0, "use"),
            new Subject("copycat-door", "copycats:copycat_door", 10, 0, "none"),
            new Subject("copycat-sliding-door", "copycats:copycat_sliding_door", 15, 0, "none"),
            new Subject("tavern-barrel", "kaleidoscope_tavern:barrel", 20, 0, "none"),
            new Subject("bar-cabinet", "kaleidoscope_tavern:bar_cabinet", 25, 0, "none"),
            new Subject("cellar-cabinet", "kaleidoscope_tavern:cellar_cabinet", 30, 0, "none"),
            new Subject("cookery-table", "kaleidoscope_cookery:table_oak", 0, 9, "none"),
            new Subject("cookery-chair", "kaleidoscope_cookery:chair_oak", 5, 9, "none"),
            new Subject("chopping-board", "kaleidoscope_cookery:chopping_board", 10, 9, "none"),
            new Subject("stockpot", "kaleidoscope_cookery:stockpot", 15, 9, "none"),
            new Subject("red-lantern", "kaleidoscope_cookery:red_lantern", 20, 9, "none"),
            new Subject("jukebox", "minecraft:jukebox", 25, 9, "disc"),
            new Subject("potion-cauldron", "minecraft:cauldron", 30, 9, "potion"),
            new Subject("portal-activation", "minecraft:end_portal_frame", 0, 18, "eye"));
    private static final List<Subject> CONTACT_SUBJECTS = List.of(
            new Subject("water-first", "minecraft:cauldron", 0, 0, "water"),
            new Subject("potion-first", "minecraft:cauldron", 5, 0, "potion"),
            new Subject("jukebox-first", "minecraft:jukebox", 10, 0, "disc"),
            new Subject("water-third", "minecraft:cauldron", 0, 9, "water", CameraType.THIRD_PERSON_BACK),
            new Subject("potion-third", "minecraft:cauldron", 5, 9, "potion", CameraType.THIRD_PERSON_BACK),
            new Subject("jukebox-third", "minecraft:jukebox", 10, 9, "disc", CameraType.THIRD_PERSON_BACK));
    private static ClientAnimationReviewProbe active;
    private long frameOrdinal, fwaPreparedFrame = -1;
    private JsonObject fwaCallerBasis;
    private JsonObject currentFwaSectionFrustum;
    private final java.util.Set<net.minecraft.client.renderer.block.model.BakedQuad> contactSurfaceQuads =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private long contactSurfaceFrame = -1;
    private BlockPos contactSurfacePosition;
    private int jukeboxRendererCallsThisFrame;
    private final JsonArray rippleVertices = new JsonArray();
    private String renderObservationFailure;
    private final Minecraft mc = Minecraft.getInstance();
    private StationHandoffReview stationHandoffReview;
    private BubbleColumnReview bubbleColumnReview;
    private CommonContentReview commonContentReview;
    private net.minecraft.nbt.ListTag packetInventoryBefore;
    private int packetSelectedBefore;
    private int stationHandoffIndex = -1;
    private final Path root = mc.gameDirectory.toPath();
    private final JsonObject marker;
    private final boolean packetMode;
    private final JsonObject hostRequest;
    private final JsonArray packetCases = new JsonArray();
    private JsonObject currentPacketCase;
    private LanternPhysicsReview lanternPhysicsReview;
    private PotionDepletionReview potionDepletionReview;
    private ShakerOwnerReview shakerOwnerReview;
    private CookeryCarryReview cookeryCarryReview;
    private ExposureCameraReview exposureCameraReview;
    private ExposurePhotoReview exposurePhotoReview;
    private ExposureInputReview exposureInputReview;
    private NativeUseOwnerReview nativeUseOwnerReview;
    private ShieldSpecialistReview shieldSpecialistReview;
    private FishingChargeReview fishingChargeReview;
    private CampfireSmokeReview campfireSmokeReview;
    private CampfireCookingReview campfireCookingReview;
    private HoseSpecialistReview hoseSpecialistReview;
    private DoughPackageReview doughPackageReview;
    private CombatCompositionReview combatCompositionReview;
    private ContainerAvReview containerAvReview;
    private HoseHudReview hoseHudReview;
    private boolean recipeKernelsObserved;
    private SurfaceFloatReview surfaceFloatReview;
    private FishingHandoffReview fishingHandoffReview;
    private final Path outputRoot;
    private final JsonArray resets = new JsonArray();
    private final JsonArray resetObservations = new JsonArray();
    private final JsonArray inventorySetups = new JsonArray();
    private final JsonArray stationRecoveries = new JsonArray();
    private final JsonArray nativeMagmaHeatStages = new JsonArray();
    private int magmaHeatPrimedOrdinal = -1, magmaHeatReadyTicks;
    private final JsonArray nativeArmMeshes = new JsonArray();
    private final JsonArray nativeArmAimCalls = new JsonArray();
    private final JsonArray nativeReachPolicyQueries = new JsonArray();
    private final java.util.Set<String> nativeReachPolicySamples = new java.util.HashSet<>();
    private final JsonArray nativeTouchStretchStages = new JsonArray();
    private TouchStretchControl touchStretchControl;
    private final JsonArray positionSetups = new JsonArray();
    private final JsonArray heldItemMeshes = new JsonArray();
    private final JsonArray jukeboxItemMeshes = new JsonArray();
    private final JsonArray jukeboxLiftCalls = new JsonArray();
    private final JsonArray jukeboxEjections = new JsonArray();
    private JsonObject ejectionRow;
    private Object ejectionOldAnimation;
    private ItemStack ejectionStack;
    private java.util.UUID ejectedDisc;
    private int ejectionPhase, ejectionWaitTicks;
    private final JsonArray chunkStages = new JsonArray();
    private JsonObject chunkStage;
    private Object chunkOldAnimation;
    private net.minecraft.client.multiplayer.ClientLevel chunkBeforeLevel;
    private net.minecraft.world.level.block.state.BlockState chunkBeforeState;
    private int chunkPhase, chunkWaitTicks;
    private final JsonArray optionStages = new JsonArray();
    private JsonObject optionStage;
    private int optionPhase, optionWaitTicks;
    private final JsonArray levelStages = new JsonArray();
    private JsonObject levelStage;
    private Object levelOldAnimation;
    private net.minecraft.client.multiplayer.ClientLevel levelOldLevel;
    private net.minecraft.client.server.IntegratedServer levelOldServer;
    private java.util.UUID levelActor;
    private net.minecraft.nbt.ListTag levelBeforeInventory;
    private net.minecraft.world.level.block.state.BlockState levelBeforeState;
    private int levelPhase, levelWaitTicks;
    private boolean levelTeardownBusy, levelOpenReturned;
    private final java.util.Set<String> jukeboxSamples = new java.util.HashSet<>();
    private final java.util.Set<String> heldSamples = new java.util.HashSet<>();
    private final java.util.Set<String> meshSamples = new java.util.HashSet<>();
    private String meshObservationFailure;
    private int pendingResumeAge = -1, rearmAge = -1, rearmTicks;
    private boolean cleanReady, resetStarted, resetAfterCase;
    private int resetTicks, quietTicks, captureCount;
    private long captureBytes;
    private int maxCaptureBytes, maxCaptures;
    private static final String PACKET_WORLD = "animation-packet-flat";
    private final boolean contactReview;
    private final List<Subject> scene;
    private final JsonObject report = new JsonObject();
    private final JsonArray images = new JsonArray();
    private final JsonArray actions = new JsonArray();
    private final JsonArray subjects = new JsonArray();
    private final JsonArray outcomes = new JsonArray();
    private final JsonArray authorityObservations = new JsonArray();
    private int outcomeAuthorityOrdinal = -1;
    private final JsonArray aimSteps = new JsonArray();
    private final JsonArray aimReadiness = new JsonArray();
    private final java.util.Set<Integer> activeReloadCases = new java.util.HashSet<>();
    private Object pendingReloadAnimation;
    private Vec3 lastAimCamera;
    private long lastAimFrame = -1;
    private float lastAimYaw, lastAimPitch;
    private int quietAimFrames, preActionAimReacquisitions;
    private final JsonArray angleChanges = new JsonArray();
    private final JsonArray resourceStages = new JsonArray();
    private final java.util.Set<String> reloadedSubjects = new java.util.HashSet<>();
    private JsonObject pendingResourceStage;
    private CompletableFuture<Void> pending;
    private boolean opened, setup, done, positioned, acted, aimed;
    private boolean freeAim;
    private Class<?> movesCamera;
    private int ticks, readyTicks, floor, index, age, aimTicks, stableAimTicks;
    private float yaw, pitch;
    private double heldMouseX, heldMouseY;
    private Vec3 heldPosition;

    ClientAnimationReviewProbe() {
        try {
            Path file = root.resolve("animation-review.json");
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > 16384)
                throw new IllegalStateException("Missing bounded disposable animation-review marker");
            marker = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            for (String key : java.util.List.of("expectedNativeUseArmsPreserved", "expectedUmbrellaPosePreserved", "nativeUseOffhandMatrix"))
                if (marker.has(key) && (!marker.get(key).isJsonPrimitive() || !marker.get(key).getAsJsonPrimitive().isBoolean()))
                    throw new IllegalStateException("Native-use expected pose policy must be an explicit boolean: " + key);
            if (marker.has("nativeUseOwnerReview") && (!marker.get("nativeUseOwnerReview").isJsonPrimitive()
                    || !marker.get("nativeUseOwnerReview").getAsJsonPrimitive().isBoolean()))
                throw new IllegalStateException("Native-use owner review must be an explicit boolean");
            if (marker.has("exposureCameraReview") && (!marker.get("exposureCameraReview").isJsonPrimitive()
                    || !marker.get("exposureCameraReview").getAsJsonPrimitive().isBoolean()))
                throw new IllegalStateException("Exposure camera review must be an explicit boolean");
            if (marker.has("expectedExposurePosePreserved") && (!marker.get("expectedExposurePosePreserved").isJsonPrimitive()
                    || !marker.get("expectedExposurePosePreserved").getAsJsonPrimitive().isBoolean()))
                throw new IllegalStateException("Expected Exposure pose policy must be an explicit boolean");
            if (marker.has("exposureRecover128") && (!marker.get("exposureRecover128").isJsonPrimitive()
                    || !marker.get("exposureRecover128").getAsJsonPrimitive().isBoolean()))
                throw new IllegalStateException("Exposure interrupted recovery must be an explicit boolean");
            if (marker.has("exposureRecoverySource") && (!marker.get("exposureRecoverySource").isJsonPrimitive()
                    || !marker.get("exposureRecoverySource").getAsJsonPrimitive().isString()
                    || !java.util.Set.of("0120", "0121", "0122", "0123").contains(marker.get("exposureRecoverySource").getAsString())))
                throw new IllegalStateException("Exposure recovery source must name a recorded preactivation setup");
            if (marker.has("shakerOwnerReview") && (!marker.get("shakerOwnerReview").isJsonPrimitive()
                    || !marker.get("shakerOwnerReview").getAsJsonPrimitive().isBoolean()))
                throw new IllegalStateException("Shaker owner review must be an explicit boolean");
            if (marker.has("cookeryCarryReview") && (!marker.get("cookeryCarryReview").isJsonPrimitive()
                    || !marker.get("cookeryCarryReview").getAsJsonPrimitive().isBoolean()))
                throw new IllegalStateException("Cookery carry review must be an explicit boolean");
            if (marker.has("expectedCookeryPosePreserved") && (!marker.get("expectedCookeryPosePreserved").isJsonPrimitive()
                    || !marker.get("expectedCookeryPosePreserved").getAsJsonPrimitive().isBoolean()))
                throw new IllegalStateException("Expected Cookery pose policy must be an explicit boolean");
            if (marker.has("cookeryCarryOffhand") && (!marker.get("cookeryCarryOffhand").isJsonPrimitive()
                    || !marker.get("cookeryCarryOffhand").getAsJsonPrimitive().isBoolean()))
                throw new IllegalStateException("Cookery carry offhand group must be an explicit boolean");
            if (marker.has("cookeryRecover125") && (!marker.get("cookeryRecover125").isJsonPrimitive()
                    || !marker.get("cookeryRecover125").getAsJsonPrimitive().isBoolean()))
                throw new IllegalStateException("Interrupted Cookery recovery must be an explicit boolean");
            if (marker.has("shakerRecover116") && (!marker.get("shakerRecover116").isJsonPrimitive()
                    || !marker.get("shakerRecover116").getAsJsonPrimitive().isBoolean()))
                throw new IllegalStateException("Interrupted shaker recovery must be an explicit boolean");
            if (marker.has("expectedShakerPosePreserved") && (!marker.get("expectedShakerPosePreserved").isJsonPrimitive()
                    || !marker.get("expectedShakerPosePreserved").getAsJsonPrimitive().isBoolean()))
                throw new IllegalStateException("Expected shaker pose policy must be an explicit boolean");
            if (marker.has("shakerExtendedHands") && (!marker.get("shakerExtendedHands").isJsonPrimitive()
                    || !marker.get("shakerExtendedHands").getAsJsonPrimitive().isBoolean()))
                throw new IllegalStateException("Extended shaker hand review must be an explicit boolean");
            if (marker.has("potionSourceIntake") && (!marker.get("potionSourceIntake").isJsonPrimitive()
                    || !marker.get("potionSourceIntake").getAsJsonPrimitive().isBoolean()))
                throw new IllegalStateException("Potion source intake must be an explicit boolean");
            if (marker.has("potionDepletionReview") && (!marker.get("potionDepletionReview").isJsonPrimitive()
                    || !marker.get("potionDepletionReview").getAsJsonPrimitive().isBoolean()))
                throw new IllegalStateException("Potion depletion review must be an explicit boolean");
            if (marker.has("cauldronRecipeKernels") && (!marker.get("cauldronRecipeKernels").isJsonPrimitive()
                    || !marker.get("cauldronRecipeKernels").getAsJsonPrimitive().isBoolean()))
                throw new IllegalStateException("Cauldron recipe kernel observation must be an explicit boolean");
            if (marker.has("surfaceFloatReview") && (!marker.get("surfaceFloatReview").isJsonPrimitive()
                    || !marker.get("surfaceFloatReview").getAsJsonPrimitive().isBoolean()))
                throw new IllegalStateException("Surface float review must be an explicit boolean");
            if (marker.has("fishingHandoffReview") && (!marker.get("fishingHandoffReview").isJsonPrimitive()
                    || !marker.get("fishingHandoffReview").getAsJsonPrimitive().isBoolean()))
                throw new IllegalStateException("Fishing handoff review must be an explicit boolean");
            if (marker.has("fishingMotionWitness") && (!marker.get("fishingMotionWitness").isJsonPrimitive()
                    || !marker.get("fishingMotionWitness").getAsJsonPrimitive().isBoolean()))
                throw new IllegalStateException("Fishing motion witness must be an explicit boolean");
            if (!"skyweave-animation-review".equals(marker.get("owner").getAsString())
                    || !List.of("A", "B", "C").contains(marker.get("epoch").getAsString()))
                throw new IllegalStateException("Wrong animation-review owner or epoch");
            if (marker.has("scene") && !List.of("inventory", "contacts").contains(marker.get("scene").getAsString()))
                throw new IllegalStateException("Unknown review scene");
            hostRequest = AnimationPacketIO.read(root, System.getenv("SKYWEAVE_PACKET_REQUEST"));
            if (hostRequest != null) {
                var config = new JsonObject(); config.addProperty("schema", 1);
                config.addProperty("outputDirectory", root.toAbsolutePath().normalize().relativize(Path.of(hostRequest.get("sessionDirectory").getAsString()).toAbsolutePath().normalize()).toString());
                var ids = new JsonArray();
                for (var row : hostRequest.getAsJsonObject("plan").getAsJsonArray("cases")) {
                    var item = row.getAsJsonObject(); ids.add(item.get("id").getAsString());
                    if (item.has("recoverNamedJukebox81") && (ids.size() != 1
                            || !item.get("id").getAsString().equals("jukebox-third")
                            || !item.get("recoverNamedJukebox81").getAsString().equals("5bf82ecc-ea45-46a6-b157-152a2beb1803")))
                        throw new IllegalStateException("Named jukebox recovery requires the exact interrupted81 first-case contract");
                    for (String recovery : List.of("recoverOccupiedJukebox", "recoverPreparedJukebox", "recoverEjectedJukebox"))
                        if (item.has(recovery) && (ids.size() != 1
                                || !item.get(recovery).isJsonPrimitive() || !item.get(recovery).getAsJsonPrimitive().isBoolean()
                                || !item.get(recovery).getAsBoolean() || !item.get("id").getAsString().startsWith("jukebox-")
                                || java.util.stream.Stream.of("recoverOccupiedJukebox", "recoverPreparedJukebox", "recoverEjectedJukebox").filter(item::has).count() > 1))
                            throw new IllegalStateException("Name one exact first-case jukebox recovery mode");
                    if (item.has("fixtureFault") && !List.of("empty_hand", "dirty_station", "observer_error").contains(item.get("fixtureFault").getAsString()))
                        throw new IllegalStateException("Unknown packet fixture fault");
                    if (item.has("approachDistance")) {
                        var distance = item.get("approachDistance");
                        if (!distance.isJsonPrimitive() || !distance.getAsJsonPrimitive().isNumber()
                                || !Double.isFinite(distance.getAsDouble()) || distance.getAsDouble() < 0.35 || distance.getAsDouble() > 1.0)
                            throw new IllegalStateException("Packet approachDistance must be a finite 0.35..1.0 block offset");
                    }
                    var required = new java.util.HashSet<>(java.util.Set.of("nativeAction", "clientServerState"));
                    String id = item.get("id").getAsString();
                    if (item.has("nativeMagmaHeat")) {
                        if (!item.get("nativeMagmaHeat").isJsonPrimitive() || !item.get("nativeMagmaHeat").getAsJsonPrimitive().isBoolean()
                                || !item.get("nativeMagmaHeat").getAsBoolean()
                                || !List.of("water-first", "water-third", "water-fill-off_hand-first_person", "water-fill-off_hand-third_person_back").contains(id)
                                || item.has("gameMode") || item.has("reloadDuringEffect") || item.has("reloadChunkDuringEffect")
                                || item.has("reopenWorldDuringEffect") || item.has("disableNativeOptionDuringEffect")
                                || item.entrySet().stream().anyMatch(e -> e.getKey().startsWith("resume") || e.getKey().startsWith("recover"))
                                || !net.neoforged.fml.ModList.get().getModContainerById("amendments")
                                    .map(mod -> List.of("1.21-2.3.1", "1.21-2.3.6").contains(mod.getModInfo().getVersion().toString())).orElse(false))
                            throw new IllegalStateException("Native magma heat requires an exact Amendments empty-water fill case without another lifecycle/recovery operation");
                        required.add("nativeMagmaBoiling");
                    }
                    if (item.has("nativeMaterialHeat")) {
                        if (!item.get("nativeMaterialHeat").isJsonPrimitive() || !item.get("nativeMaterialHeat").getAsJsonPrimitive().isBoolean()
                                || !item.get("nativeMaterialHeat").getAsBoolean() || item.has("nativeMagmaHeat")
                                || !java.util.stream.Stream.of("material-milk_fill-", "material-dye_water-", "material-lava_fill-", "material-snow_fill-")
                                    .anyMatch(id::startsWith)
                                || item.has("gameMode") && !id.startsWith("material-dye_water-")
                                || item.has("reloadDuringEffect") || item.has("reloadChunkDuringEffect")
                                || item.has("reopenWorldDuringEffect") || item.has("disableNativeOptionDuringEffect")
                                || item.entrySet().stream().anyMatch(e -> e.getKey().startsWith("resume") || e.getKey().startsWith("recover"))
                                || !net.neoforged.fml.ModList.get().getModContainerById("amendments")
                                    .map(mod -> List.of("1.21-2.3.1", "1.21-2.3.6").contains(mod.getModInfo().getVersion().toString())).orElse(false))
                            throw new IllegalStateException("Native material heat requires an exact Amendments milk, dye, lava, or snow fill without another lifecycle/recovery operation");
                        required.add("nativeHeatMaterialOutcome");
                    }
                    if (item.has("nativeColdDye")) {
                        if (!item.get("nativeColdDye").isJsonPrimitive() || !item.get("nativeColdDye").getAsJsonPrimitive().isBoolean()
                                || !item.get("nativeColdDye").getAsBoolean() || !id.startsWith("material-dye_water-")
                                || item.has("nativeMaterialHeat") || item.has("nativeMagmaHeat")
                                || item.has("reloadDuringEffect") || item.has("reloadChunkDuringEffect")
                                || item.has("reopenWorldDuringEffect") || item.has("disableNativeOptionDuringEffect")
                                || item.entrySet().stream().anyMatch(e -> e.getKey().startsWith("resume") || e.getKey().startsWith("recover"))
                                || !net.neoforged.fml.ModList.get().getModContainerById("amendments")
                                    .map(mod -> List.of("1.21-2.3.1", "1.21-2.3.6").contains(mod.getModInfo().getVersion().toString())).orElse(false))
                            throw new IllegalStateException("Native cold dye requires an exact Amendments dye case without a heat or lifecycle/recovery operation");
                        required.add("nativeColdDyeOutcome");
                    }
                    if (item.has("resumeHeatedLava62") && (hostRequest.getAsJsonObject("plan").getAsJsonArray("cases").get(0) != item
                            || !id.equals("water-third") || !item.get("resumeHeatedLava62").isJsonPrimitive()
                            || !item.get("resumeHeatedLava62").getAsJsonPrimitive().isString()
                            || !item.get("resumeHeatedLava62").getAsString().equals("380df991-f603-344c-a090-369bad2a924a")
                            || !marker.has("sharedCauldronStation") || !marker.get("sharedCauldronStation").getAsBoolean()))
                        throw new IllegalStateException("Heated lava fixture62 resume requires its exact actor and first shared water-third case");
                    boolean staticContact = item.has("contactSurface") && item.get("contactSurface").isJsonPrimitive()
                            && item.get("contactSurface").getAsJsonPrimitive().isString()
                            && item.get("contactSurface").getAsString().equals("static");
                    if (item.has("contactSurface") && (!staticContact || !id.startsWith("material-dye_water-")
                            || !marker.has("staticCauldronMeshEvidence") || !marker.get("staticCauldronMeshEvidence").getAsBoolean()
                            || !marker.has("contactFrameEvidence") || !marker.get("contactFrameEvidence").getAsBoolean()))
                        throw new IllegalStateException("Static contact requires a named dye case and the actual native mesh observer");
                    if (item.has("observeSettledContact")) {
                        if (!item.get("observeSettledContact").isJsonPrimitive()
                                || !item.get("observeSettledContact").getAsJsonPrimitive().isBoolean()
                                || !item.get("observeSettledContact").getAsBoolean() || !staticContact
                                || !id.endsWith("third_person_back")
                                || !net.neoforged.fml.ModList.get().getModContainerById("punchy_moves")
                                    .map(mod -> mod.getModInfo().getVersion().toString().equals("1.1")).orElse(false))
                            throw new IllegalStateException("Settled contact requires a static third-view dye case and exact Moves 1.1");
                        required.add("settledNativeContactFrame");
                    }
                    if (item.has("probeNativeCauldronReach") && (!item.get("probeNativeCauldronReach").isJsonPrimitive()
                            || !item.get("probeNativeCauldronReach").getAsJsonPrimitive().isBoolean()
                            || !item.get("probeNativeCauldronReach").getAsBoolean() || !staticContact
                            || !item.has("observeSettledContact") || !marker.has("nativeReachPolicyExperiment")
                            || !marker.get("nativeReachPolicyExperiment").getAsBoolean()))
                        throw new IllegalStateException("Native reach experiment requires an explicit settled dye case and experiment marker");
                    if (item.has("nativeTouchStretch") && (!item.get("nativeTouchStretch").isJsonPrimitive()
                            || !item.get("nativeTouchStretch").getAsJsonPrimitive().isBoolean()
                            || !marker.has("nativeTouchOptionControl") || !marker.get("nativeTouchOptionControl").getAsBoolean()
                            || !marker.has("nativeReachEvidence") || !marker.get("nativeReachEvidence").getAsBoolean()
                            || !List.of("water-third", "material-dye_water-main_hand-third_person_back",
                                    "material-dye_water-off_hand-third_person_back").contains(id)))
                        throw new IllegalStateException("Native stretch control requires a marked water/dye case with native reach observations");
                    if (marker.has("contactFrameEvidence") && marker.get("contactFrameEvidence").getAsBoolean())
                        required.add(staticContact ? "staticContactFrameJoin" : "contactFrameJoin");
                    if (item.has("reloadDuringEffect")) {
                        if (!item.get("reloadDuringEffect").isJsonPrimitive()
                                || !item.get("reloadDuringEffect").getAsJsonPrimitive().isBoolean()
                                || !item.get("reloadDuringEffect").getAsBoolean()
                                || !List.of("water-first", "water-third", "jukebox-first", "jukebox-third").contains(id))
                            throw new IllegalStateException("Active reload requires a supported ordinary water or jukebox case");
                        required.add("activeResourceReload");
                    }
                    if (item.has("disableNativeOptionDuringEffect")) {
                        var option = item.get("disableNativeOptionDuringEffect");
                        if (!option.isJsonPrimitive() || !option.getAsJsonPrimitive().isString()
                                || !List.of("MOD_TOGGLE", "CAULDRON_STATE", "JUKEBOX_STATE").contains(option.getAsString())
                                || !(option.getAsString().equals("CAULDRON_STATE") ? id.equals("water-first")
                                    : option.getAsString().equals("JUKEBOX_STATE") ? id.equals("jukebox-first")
                                    : List.of("water-first", "jukebox-first").contains(id))
                                || item.has("gameMode") || item.has("reopenWorldDuringEffect") || item.has("reloadChunkDuringEffect")
                                || item.has("reloadDuringEffect") || item.has("ejectDuringEffect"))
                            throw new IllegalStateException("Native option withdrawal requires a matching ordinary first-view case without another lifecycle operation");
                        required.add("nativeOptionWithdrawal"); required.add("nativeOptionRestored");
                    }
                    if (item.has("resumeStaticDyeMain") && (ids.size() != 1 || !id.equals("water-third")
                            || !item.get("resumeStaticDyeMain").isJsonPrimitive()
                            || !item.get("resumeStaticDyeMain").getAsJsonPrimitive().isBoolean()
                            || !item.get("resumeStaticDyeMain").getAsBoolean()
                            || !marker.has("sharedCauldronStation") || !marker.get("sharedCauldronStation").getAsBoolean()))
                        throw new IllegalStateException("Known static dye main-hand fixture resume requires the first shared-station water case");
                    for (String resume : List.of("resumeSharedWater54", "resumeBoundaryWater56"))
                        if (item.has(resume) && (ids.size() != 1 || !id.equals("water-third")
                                || !item.get(resume).isJsonPrimitive() || !item.get(resume).getAsJsonPrimitive().isString()
                                || !item.get(resume).getAsString().equals("380df991-f603-344c-a090-369bad2a924a")
                                || !marker.has("sharedCauldronStation") || !marker.get("sharedCauldronStation").getAsBoolean()
                                || item.has("reloadChunkDuringEffect")
                                || item.has("resumeSharedWater54") && item.has("resumeBoundaryWater56")))
                            throw new IllegalStateException("Known water fixture resume requires one exact first-case station/actor mode");
                    if (item.has("recoverContactLava36") && (ids.size() != 1 || !id.equals("water-third")
                            || !item.get("recoverContactLava36").isJsonPrimitive()
                            || !item.get("recoverContactLava36").getAsJsonPrimitive().isBoolean()
                            || !item.get("recoverContactLava36").getAsBoolean()))
                        throw new IllegalStateException("Prior contact lava recovery requires the exact first water-third case");
                    if (item.has("recoverContactDye35") && (ids.size() != 1 || !id.equals("water-third")
                            || !item.get("recoverContactDye35").isJsonPrimitive()
                            || !item.get("recoverContactDye35").getAsJsonPrimitive().isBoolean()
                            || !item.get("recoverContactDye35").getAsBoolean()))
                        throw new IllegalStateException("Prior contact dye recovery requires the exact first water-third case");
                    if (item.has("recoverPreActionSurvivalWater") && (ids.size() != 1 || !id.equals("water-first")
                            || !item.get("recoverPreActionSurvivalWater").isJsonPrimitive()
                            || !item.get("recoverPreActionSurvivalWater").getAsJsonPrimitive().isBoolean()
                            || !item.get("recoverPreActionSurvivalWater").getAsBoolean()))
                        throw new IllegalStateException("Pre-action Survival water recovery requires the exact first-case fixture mode");
                    if (item.has("gameMode")) {
                        if (!item.get("gameMode").isJsonPrimitive() || !item.get("gameMode").getAsJsonPrimitive().isString()
                                || !item.get("gameMode").getAsString().equals("survival")
                                || !(List.of("water-first", "water-third", "jukebox-first", "jukebox-third").contains(id)
                                    || id.startsWith("material-dye_water-"))
                                || item.has("reopenWorldDuringEffect") || item.has("reloadChunkDuringEffect")
                                || item.has("reloadDuringEffect") || item.has("ejectDuringEffect"))
                            throw new IllegalStateException("Survival custody requires an ordinary water, jukebox, or dye case without another lifecycle operation");
                        required.add("survivalCustody");
                    }
                    if (item.has("namedDisc") && (!item.get("namedDisc").isJsonPrimitive()
                            || !item.get("namedDisc").getAsJsonPrimitive().isBoolean() || !item.get("namedDisc").getAsBoolean()
                            || !List.of("jukebox-first", "jukebox-third").contains(id)))
                        throw new IllegalStateException("Named-disc fixture requires an ordinary jukebox case");
                    if (item.has("reopenWorldDuringEffect")) {
                        if (!item.get("reopenWorldDuringEffect").isJsonPrimitive()
                                || !item.get("reopenWorldDuringEffect").getAsJsonPrimitive().isBoolean()
                                || !item.get("reopenWorldDuringEffect").getAsBoolean()
                                || !List.of("water-first", "jukebox-first").contains(id)
                                || item.has("reloadDuringEffect") || item.has("ejectDuringEffect") || item.has("reloadChunkDuringEffect"))
                            throw new IllegalStateException("Saved rejoin requires an ordinary first-view water/jukebox without another lifecycle operation");
                        required.add("nativeLevelWithdrawal"); required.add("nativeSavedRejoin");
                    }
                    if (item.has("reloadChunkDuringEffect")) {
                        if (!item.get("reloadChunkDuringEffect").isJsonPrimitive()
                                || !item.get("reloadChunkDuringEffect").getAsJsonPrimitive().isBoolean()
                                || !item.get("reloadChunkDuringEffect").getAsBoolean()
                                || !(List.of("water-first", "jukebox-first").contains(id)
                                    || id.equals("water-third") && marker.has("sharedCauldronStation")
                                        && marker.get("sharedCauldronStation").getAsBoolean())
                                || item.has("reloadDuringEffect") || item.has("ejectDuringEffect"))
                            throw new IllegalStateException("Chunk lifetime requires ordinary first-view water/jukebox or shared boundary water-third without another lifecycle operation");
                        required.add("chunkWithdrawal"); required.add("nativeChunkRestore");
                        if (id.equals("water-third")) {
                            if (!marker.has("nativeTouchEvidence") || !marker.get("nativeTouchEvidence").getAsBoolean()
                                    || !marker.has("nativeReachEvidence") || !marker.get("nativeReachEvidence").getAsBoolean())
                                throw new IllegalStateException("Third-view chunk case requires native Touch/reach consumer observations");
                            required.add("nativeTouchChunkWithdrawal");
                        }
                    }
                    if (item.has("ejectDuringEffect")) {
                        if (!item.get("ejectDuringEffect").isJsonPrimitive()
                                || !item.get("ejectDuringEffect").getAsJsonPrimitive().isBoolean()
                                || !item.get("ejectDuringEffect").getAsBoolean()
                                || !List.of("jukebox-first", "jukebox-third").contains(id)
                                || item.has("reloadDuringEffect"))
                            throw new IllegalStateException("Active ejection requires an ordinary jukebox case without simultaneous reload");
                        required.add("activeSourceWithdrawal"); required.add("ejectedDiscCustody");
                    }
                    if (id.startsWith("material-milk_fill-") || id.startsWith("material-dye_water-")) required.add("clientServerFluid");
                    if (!item.getAsJsonArray("checks").asList().stream().map(v -> v.getAsString()).collect(java.util.stream.Collectors.toSet()).equals(required))
                        throw new IllegalStateException("Animation packet check contract differs for " + id + ": " + required);
                }
                config.add("caseIds", ids); marker.add("packetSession", config);
                var plan = hostRequest.getAsJsonObject("plan");
                if (plan.has("captureLimits")) {
                    var limits = plan.getAsJsonObject("captureLimits");
                    for (var key : List.of("maxCaptures", "maxCaptureBytes"))
                        if (limits.has(key)) config.add(key, limits.get(key));
                }
            }
            if (hostRequest == null && marker.has("packetSession")) throw new IllegalStateException("Packet mode requires the admitted host request");
            packetMode = hostRequest != null;
            if (marker.has("expectedSelectedPacks")) {
                var packs = marker.get("expectedSelectedPacks");
                if (!packetMode || !packs.isJsonArray() || packs.getAsJsonArray().isEmpty()
                        || packs.getAsJsonArray().size() > 128)
                    throw new IllegalStateException("Expected resource selection requires a bounded admitted packet list");
                var unique = new java.util.HashSet<String>();
                for (var pack : packs.getAsJsonArray())
                    if (!pack.isJsonPrimitive() || !pack.getAsJsonPrimitive().isString()
                            || pack.getAsString().isEmpty() || pack.getAsString().length() > 512
                            || !unique.add(pack.getAsString()))
                        throw new IllegalStateException("Expected resource selection needs unique nonempty pack IDs");
            }
            if (marker.has("cauldronHandMeshEvidence") && marker.get("cauldronHandMeshEvidence").getAsBoolean()
                    && (!packetMode || !Boolean.getBoolean("skyweave_compat.probe.animationHandMesh")))
                throw new IllegalStateException("Native cauldron arm mesh observation requires an admitted packet and animationHandMesh property");
            if (marker.has("nativeTouchEvidence") && marker.get("nativeTouchEvidence").getAsBoolean()) {
                if (!marker.has("cauldronHandMeshEvidence") || !marker.get("cauldronHandMeshEvidence").getAsBoolean()
                        || !net.neoforged.fml.ModList.get().getModContainerById("touch_n_motion").orElseThrow()
                                .getModInfo().getVersion().toString().equals("1.0.5"))
                    throw new IllegalStateException("Native Touch observation requires arm evidence and exact Touch 1.0.5");
            }
            if (marker.has("heldItemMeshEvidence") && marker.get("heldItemMeshEvidence").getAsBoolean()
                    && (!marker.has("cauldronHandMeshEvidence") || !marker.get("cauldronHandMeshEvidence").getAsBoolean()
                    || !Boolean.getBoolean("skyweave_compat.probe.animationHeldMesh")
                    || Boolean.getBoolean("skyweave_compat.probe.heldReview")))
                throw new IllegalStateException("Packet held-item evidence requires its independent property and arm evidence, without the legacy held-review controller");
            if (marker.has("jukeboxMeshEvidence") && marker.get("jukeboxMeshEvidence").getAsBoolean()
                    && (!packetMode || !Boolean.getBoolean("skyweave_compat.probe.animationJukeboxMesh")))
                throw new IllegalStateException("Jukebox item evidence requires its independent native writer property");
            outputRoot = packetMode ? packetOutput(marker.getAsJsonObject("packetSession")) : root;
            contactReview = marker.has("scene") && "contacts".equals(marker.get("scene").getAsString());
            if (marker.has("contactFrameEvidence") && marker.get("contactFrameEvidence").getAsBoolean()
                    && (!packetMode || !Boolean.getBoolean("skyweave_compat.probe.animationContactFrame")
                    || !marker.has("nativeTouchEvidence") || !marker.get("nativeTouchEvidence").getAsBoolean()
                    || !marker.has("cauldronRenderEvidence") || !marker.get("cauldronRenderEvidence").getAsBoolean()))
                throw new IllegalStateException("Contact frame observation requires the admitted native Touch/arm/FWA packet observers");
            var selectedScene = contactReview ? CONTACT_SUBJECTS : SUBJECTS;
            if (marker.has("cauldronTintEvidence") && marker.get("cauldronTintEvidence").getAsBoolean()) {
                if (!contactReview) throw new IllegalStateException("Tint observation requires the native contact scene");
                if (!packetMode) selectedScene = selectedScene.stream().filter(subject -> subject.action.equals("water") && subject.view == CameraType.FIRST_PERSON).toList();
            }
            if (marker.has("tableOcclusionEvidence") && marker.get("tableOcclusionEvidence").getAsBoolean()) {
                if (!contactReview || !marker.has("cauldronTintEvidence") || !marker.get("cauldronTintEvidence").getAsBoolean())
                    throw new IllegalStateException("Combined culling observation requires the focused tint scene");
                selectedScene = List.of(CONTACT_SUBJECTS.getFirst(),
                        new Subject("table-occlusion", "kaleidoscope_cookery:table_oak", 5, 0, "none"));
            }
            if (marker.has("cauldronWaterBatch") && marker.get("cauldronWaterBatch").getAsBoolean()) {
                if (!contactReview || !marker.has("cauldronTintEvidence") || !marker.get("cauldronTintEvidence").getAsBoolean())
                    throw new IllegalStateException("Water batch requires the focused native contact scene");
                var batch = new java.util.ArrayList<Subject>();
                batch.add(CONTACT_SUBJECTS.getFirst());
                for (int level = 1; level <= 3; level++) for (var hand : InteractionHand.values())
                    for (var view : List.of(CameraType.FIRST_PERSON, CameraType.THIRD_PERSON_BACK)) {
                        int slot = batch.size();
                        batch.add(new Subject("water-level-" + level + "-" + hand.name().toLowerCase(java.util.Locale.ROOT)
                                + "-" + view.name().toLowerCase(java.util.Locale.ROOT), "minecraft:water_cauldron",
                                slot % 3 * 5, slot / 3 * 9, "water", view, level, hand));
                    }
                batch.add(new Subject("model-override", "minecraft:cauldron", 5, 36, "water"));
                batch.add(new Subject("model-restored", "minecraft:cauldron", 10, 36, "water"));
                if (packetMode) batch.add(CONTACT_SUBJECTS.get(3));
                if (packetMode) for (var view : List.of(CameraType.FIRST_PERSON, CameraType.THIRD_PERSON_BACK))
                    batch.add(new Subject("water-fill-off_hand-" + view.name().toLowerCase(java.util.Locale.ROOT),
                            "minecraft:cauldron", 0, 9, "water", view, 0, InteractionHand.OFF_HAND));
                selectedScene = List.copyOf(batch);
            }
            if (marker.has("cauldronPotionBatch") && marker.get("cauldronPotionBatch").getAsBoolean()) {
                if (!contactReview || marker.has("cauldronWaterBatch") && marker.get("cauldronWaterBatch").getAsBoolean())
                    throw new IllegalStateException("Potion batch requires the contact scene without the water batch");
                var batch = new java.util.ArrayList<Subject>(CONTACT_SUBJECTS);
                for (var view : List.of(CameraType.FIRST_PERSON, CameraType.THIRD_PERSON_BACK))
                    batch.add(new Subject("potion-natural-2-off_hand-" + view.name().toLowerCase(java.util.Locale.ROOT),
                            "minecraft:cauldron", (batch.size() % 3) * 5, (batch.size() / 3) * 9,
                            "potion", view, 0, InteractionHand.OFF_HAND, 2));
                for (int level = 1; level <= 4; level++) for (var hand : InteractionHand.values())
                    for (var view : List.of(CameraType.FIRST_PERSON, CameraType.THIRD_PERSON_BACK)) {
                        int slot = batch.size();
                        batch.add(new Subject("potion-level-" + level + "-" + hand.name().toLowerCase(java.util.Locale.ROOT)
                                + "-" + view.name().toLowerCase(java.util.Locale.ROOT), "minecraft:cauldron",
                                slot % 3 * 5, slot / 3 * 9, "potion", view, 0, hand, level));
                    }
                selectedScene = List.copyOf(batch);
            }
            if (marker.has("cauldronMaterialBatch") && marker.get("cauldronMaterialBatch").getAsBoolean()) {
                if (!contactReview || marker.has("cauldronWaterBatch") && marker.get("cauldronWaterBatch").getAsBoolean()
                        || marker.has("cauldronPotionBatch") && marker.get("cauldronPotionBatch").getAsBoolean())
                    throw new IllegalStateException("Material batch requires the contact scene without another batch roster");
                var batch = new java.util.ArrayList<Subject>();
                batch.add(CONTACT_SUBJECTS.getFirst());
                for (String action : List.of("lava_fill", "lava_drain", "snow_fill", "snow_drain", "milk_fill", "dye_water"))
                    for (var hand : InteractionHand.values())
                        for (var view : List.of(CameraType.FIRST_PERSON, CameraType.THIRD_PERSON_BACK)) {
                            int slot = batch.size();
                            String block = switch (action) {
                                case "lava_drain" -> "minecraft:lava_cauldron";
                                case "snow_drain" -> "minecraft:powder_snow_cauldron";
                                case "dye_water" -> "minecraft:water_cauldron";
                                default -> "minecraft:cauldron";
                            };
                            batch.add(new Subject("material-" + action + "-" + hand.name().toLowerCase(java.util.Locale.ROOT)
                                    + "-" + view.name().toLowerCase(java.util.Locale.ROOT), block,
                                    slot % 3 * 5, slot / 3 * 9, action, view,
                                    action.equals("snow_drain") || action.equals("dye_water") ? 3 : 0, hand));
                        }
                batch.add(CONTACT_SUBJECTS.getFirst());
                // Packet controls and typed recovery use these IDs independently of contact observations.
                if (packetMode || marker.has("contactFrameEvidence") && marker.get("contactFrameEvidence").getAsBoolean()) {
                    batch.add(CONTACT_SUBJECTS.get(3)); batch.add(CONTACT_SUBJECTS.get(4));
                }
                selectedScene = List.copyOf(batch);
            }
            if (packetMode) {
                if (!contactReview) throw new IllegalStateException("Packet sessions require native contact cases");
                var ids = marker.getAsJsonObject("packetSession").getAsJsonArray("caseIds");
                if (ids == null || ids.isEmpty() || ids.size() > 64) throw new IllegalStateException("Packet requires 1..64 explicit cases");
                var available = selectedScene;
                var sequence = new java.util.ArrayList<Subject>();
                for (var id : ids) {
                    var subject = available.stream().filter(candidate -> candidate.name.equals(id.getAsString())).findFirst()
                            .orElseThrow(() -> new IllegalStateException("Unknown packet case: " + id));
                    if (!List.of("water", "potion", "disc", "lava_fill", "lava_drain", "snow_fill", "snow_drain", "milk_fill", "dye_water").contains(subject.action))
                        throw new IllegalStateException("Case has no qualified packet reset adapter yet: " + subject.name);
                    if (marker.has("sharedCauldronStation")) {
                        var plannedCase = hostRequest.getAsJsonObject("plan").getAsJsonArray("cases").get(sequence.size()).getAsJsonObject();
                        var shared = marker.get("sharedCauldronStation");
                        if (!shared.isJsonPrimitive() || !shared.getAsJsonPrimitive().isBoolean())
                            throw new IllegalStateException("Shared cauldron station must be an explicit boolean");
                        if (shared.getAsBoolean()) {
                            if (!staticMeshEvidence() || !List.of("water", "potion", "milk_fill", "lava_fill", "snow_fill", "dye_water").contains(subject.action)
                                    || plannedCase.has("gameMode") && !subject.action.equals("dye_water")
                                    || plannedCase.entrySet().stream().anyMatch(e -> e.getKey().startsWith("recover")))
                                throw new IllegalStateException("Shared station requires native mesh evidence and no recovery; only dye supports an explicit Survival custody case");
                            subject = new Subject(subject.name, subject.block, 0,
                                    plannedCase.has("reloadChunkDuringEffect") || plannedCase.has("resumeBoundaryWater56") ? 0 : 9, subject.action, subject.view,
                                    subject.initialWaterLevel, subject.hand, subject.potionUses);
                        }
                    }
                    sequence.add(subject);
                }
                selectedScene = List.copyOf(sequence);
                if (marker.has("contactFrameEvidence") && marker.get("contactFrameEvidence").getAsBoolean()
                        && selectedScene.stream().anyMatch(subject -> subject.view != CameraType.THIRD_PERSON_BACK))
                    throw new IllegalStateException("Contact frame observations require third-person cases; first-person hands have a separate native consumer");
                if (marker.has("sharedCauldronStation") && marker.get("sharedCauldronStation").getAsBoolean())
                    report.addProperty("fixtureStationPolicy", "Selected cauldron material cases reuse owned x0,z9; chunk lifetime uses boundary x0,z0 with actor outside that chunk. Keep native retirement and strict clean barriers; original setup39 and54 failures remain observations.");
                report.add("resets", resets);
                report.add("resetObservations", resetObservations);
                report.addProperty("packetResetScope", "Owned station block/BE, inventory/use/swing, native FWA retirement, zero vanilla-engine particles within 3 blocks of station center, zero native Veil particles, and zero nearby item entities. Global vanilla particles are observed, not cleared or required absent outside that region. No full provider sound/pose/cache lifecycle or Survival custody acceptance.");
            }
            scene = selectedScene;
            report.addProperty("scene", contactReview ? "contacts" : "inventory");
            if (contactReview) report.addProperty("captureBoundary", "Potion subjects use 1..4 native potions, ending at age 30: one at 30; two at 20/30; three at 10/20/30; four at 6/14/22/30. Capture 26 precedes the final use. Ordinary water and jukebox subjects act once at 30; an explicitly selected active-ejection case issues a second native Use after its observed insertion render and active-source check. HUD and hands are visible. Camera modes are native first-person and third-person back; no physical contact or timing acceptance.");
            if (contactReview) report.addProperty("displayControls", "Owned comparison only: native chat display is hidden and native toast queue is cleared each tick. Quest/events remain native; these images do not qualify notifications or UI behavior.");
            if (contactReview) report.addProperty("aimControl", "Before action ages, bounded aim steps use the actual rendered camera and the original Moves turnFreeCamera input API, or native player.turn when it delegates. Never replace hitResult or modify provider transforms/clocks. Input angles, actual camera and target hits are retained separately; this is not OS mouse delivery.");
            report.add("marker", marker.deepCopy());
            report.add("images", images); report.add("actions", actions); report.add("subjects", subjects);
            report.add("outcomes", outcomes); report.add("authorityObservations", authorityObservations);
            report.add("fixtureInventorySetups", inventorySetups);
            report.add("stationRecoveries", stationRecoveries);
            report.add("nativeMagmaHeatStages", nativeMagmaHeatStages);
            report.add("nativeArmMeshes", nativeArmMeshes);
            report.add("nativeArmAimCalls", nativeArmAimCalls);
            report.add("nativeReachPolicyQueries", nativeReachPolicyQueries);
            report.add("nativeTouchStretchStages", nativeTouchStretchStages);
            report.add("positionSetups", positionSetups);
            report.add("heldItemMeshes", heldItemMeshes);
            report.add("jukeboxItemMeshes", jukeboxItemMeshes);
            report.add("jukeboxLiftCalls", jukeboxLiftCalls);
            report.add("jukeboxEjections", jukeboxEjections);
            report.add("chunkStages", chunkStages);
            report.add("levelStages", levelStages);
            report.add("nativeOptionStages", optionStages);
            report.add("aimSteps", aimSteps);
            report.add("aimReadiness", aimReadiness);
            report.add("angleChanges", angleChanges);
            report.add("resourceStages", resourceStages);
            if (marker.has("cauldronWaterBatch") && marker.get("cauldronWaterBatch").getAsBoolean())
                report.addProperty("waterBatchBoundary", "Arranged water levels 1/2/3; original glass-bottle Use in both logical hands and native first/third-person views. Creative state changes are checked on client and integrated server, not Survival debit. Unknown-model selection and restoration use native repository/reload APIs between cases; no active-effect reload or physical pack-menu claim.");
            report.addProperty("scope", "Native rendered preference previews. Furniture rows without actions are static baselines, not interaction or animation acceptance. Native startUseItem with the actual camera ray is not OS mouse delivery; creative setup does not qualify item consumption. No full lifecycle, fitting, cost, shader, remote or replay claim.");
            active = this;
            NeoForge.EVENT_BUS.addListener(this::beginFrame);
            NeoForge.EVENT_BUS.addListener(this::tick);
            NeoForge.EVENT_BUS.addListener(this::frame);
        } catch (Exception error) {
            // A private observer setup failure must not strand a client on the
            // loader error screen until the host timeout. Preserve the original
            // failure and account for every unstarted case before requesting quit.
            try {
                var request = AnimationPacketIO.read(root, System.getenv("SKYWEAVE_PACKET_REQUEST"));
                if (request != null) {
                    var rows = AnimationPacketIO.startupFailureCases(request, error);
                    AnimationPacketIO.write(root, Path.of(request.get("sessionDirectory").getAsString()), request, rows, error);
                }
            } catch (Exception receiptError) { error.addSuppressed(receiptError); }
            finally {
                // An invalid request gets no unsafe output path, but the selected
                // private packet process must still request retirement.
                if (System.getenv("SKYWEAVE_PACKET_REQUEST") != null) {
                    try { mc.execute(mc::stop); }
                    catch (Exception quitError) { error.addSuppressed(quitError); }
                }
            }
            throw new IllegalStateException(error);
        }
    }

    private void beginFrame(RenderFrameEvent.Pre event) {
        frameOrdinal++; rippleVertices.asList().clear(); jukeboxRendererCallsThisFrame = 0;
    }

    static int meshFrame(net.minecraft.world.entity.LivingEntity actor) {
        var s = active;
        if (s == null || s.done || !s.packetMode || !s.positioned || !s.aimed || s.pending != null
                || s.mc.player != actor || s.index >= s.scene.size() || s.frameOrdinal > Integer.MAX_VALUE
                || s.scene.get(s.index).view != CameraType.THIRD_PERSON_BACK
                || !s.marker.has("cauldronHandMeshEvidence") || !s.marker.get("cauldronHandMeshEvidence").getAsBoolean()
                || !s.contactSampleAge() || s.meshSamples.contains(s.index + ":" + s.age)) return -1;
        return (int) s.frameOrdinal;
    }

    /** Fixture-only policy experiment: delegate all motion, bounds, and clocks to the native owner. */
    public static boolean nativeCauldronReachPolicy(Object context, Object target, boolean original, String query) {
        var s = active;
        if (s == null || s.done || !s.packetMode || !s.positioned || !s.aimed || s.index >= s.scene.size()
                || !s.marker.has("nativeReachPolicyExperiment") || !s.marker.get("nativeReachPolicyExperiment").getAsBoolean()
                || !target.getClass().getName().equals("strm.touchnmotion.blockuse.vanilla.Cauldron")) return original;
        try {
            if (context.getClass().getMethod("player").invoke(context) != s.mc.player) return original;
            boolean rayMatches = s.mc.hitResult instanceof BlockHitResult hit
                    && hit.getBlockPos().equals(s.target(s.scene.get(s.index)));
            boolean selected = !s.resetStarted && rayMatches && s.hostCase().has("probeNativeCauldronReach");
            boolean effective = original || selected;
            if (s.contactSampleAge() && s.nativeReachPolicySamples.add(s.index + ":" + s.age + ":" + s.frameOrdinal + ":" + query)) {
                if (s.nativeReachPolicyQueries.size() >= 256) throw new IllegalStateException("Native reach policy observation bound exceeded");
                var row = new JsonObject(); row.addProperty("caseOrdinal", s.index); row.addProperty("age", s.age);
                row.addProperty("frameOrdinal", s.frameOrdinal); row.addProperty("query", query);
                row.addProperty("ownedActorIdentity", System.identityHashCode(s.mc.player));
                row.addProperty("originalPolicy", original); row.addProperty("effectivePolicy", effective);
                row.addProperty("nativeRayMatchesStation", rayMatches);
                row.addProperty("fixtureExperimentSelected", selected); s.nativeReachPolicyQueries.add(row);
            }
            return effective;
        } catch (Exception error) {
            if (s.meshObservationFailure == null) s.meshObservationFailure = error.toString();
            return original;
        }
    }

    /** Original native IK receiver and fields; sampled only for the owned actor/capture frame. */
    public static JsonObject beginNativeArmAim(java.util.UUID actorId, net.minecraft.client.model.geom.ModelPart part,
            org.joml.Vector3fc grip, float weight, boolean zeroRoll) {
        var s = active;
        if (s == null || s.mc.player == null || !s.mc.player.getUUID().equals(actorId)
                || meshFrame(s.mc.player) < 0 || !s.marker.has("contactFrameEvidence")
                || !s.marker.get("contactFrameEvidence").getAsBoolean()) return null;
        try {
            if (s.nativeArmAimCalls.size() >= 512) throw new IllegalStateException("Native arm aim sample bound exceeded");
            var row = new JsonObject(); row.addProperty("caseOrdinal", s.index);
            row.addProperty("age", s.age); row.addProperty("frameOrdinal", s.frameOrdinal);
            row.addProperty("actorIdentity", System.identityHashCode(s.mc.player));
            row.add("before", HeldMeshTrace.partPose(part));
            row.add("nativeGrip", vector(new Vec3(grip.x(), grip.y(), grip.z())));
            row.addProperty("weight", weight); row.addProperty("zeroRoll", zeroRoll);
            row.addProperty("originalReturned", false); s.nativeArmAimCalls.add(row);
            return row;
        } catch (Exception error) { if (s.meshObservationFailure == null) s.meshObservationFailure = error.toString(); return null; }
    }
    public static void endNativeArmAim(JsonObject row, net.minecraft.client.model.geom.ModelPart part, boolean returned) {
        if (row != null) {
            row.add("after", HeldMeshTrace.partPose(part)); row.addProperty("originalReturned", returned);
        }
    }

    static void nativePlayerMesh(net.minecraft.world.entity.LivingEntity actor, Object model,
            int ordinal, JsonArray meshes, boolean returned, JsonObject callerBasis) {
        var s = active;
        if (s == null || meshFrame(actor) != ordinal) return;
        try {
            if (s.nativeArmMeshes.size() >= 256) throw new IllegalStateException("Native arm mesh sample bound exceeded");
            s.meshSamples.add(s.index + ":" + s.age);
            var row = new JsonObject(); row.addProperty("caseOrdinal", s.index);
            row.addProperty("subject", s.scene.get(s.index).name); row.addProperty("age", s.age);
            row.addProperty("frameOrdinal", ordinal); row.addProperty("clientGameTime", s.mc.level.getGameTime());
            row.addProperty("actorIdentity", System.identityHashCode(actor)); row.addProperty("modelIdentity", System.identityHashCode(model));
            row.addProperty("modelClass", model.getClass().getName()); row.addProperty("rendererReturned", returned);
            row.addProperty("camera", s.mc.gameRenderer.getMainCamera().getPosition().toString());
            row.addProperty("actorPosition", actor.position().toString());
            row.addProperty("physicalMainArm", s.mc.player.getMainArm().name());
            row.addProperty("nativeSwingingArm", s.mc.player.swingingArm == null ? null : s.mc.player.swingingArm.name());
            row.addProperty("nativeSwingingArmPresent", s.mc.player.swingingArm != null);
            row.addProperty("nativeSwinging", s.mc.player.swinging);
            row.addProperty("nativeOnGround", s.mc.player.onGround());
            row.addProperty("nativeFlying", s.mc.player.getAbilities().flying);
            row.addProperty("nativeFallFlying", s.mc.player.isFallFlying());
            row.addProperty("nativeSwimming", s.mc.player.isSwimming());
            row.addProperty("configuredActionHand", s.scene.get(s.index).hand.name());
            row.addProperty("target", s.target(s.scene.get(s.index)).toShortString());
            row.addProperty("targetState", s.mc.level.getBlockState(s.target(s.scene.get(s.index))).toString());
            if (s.marker.has("contactFrameEvidence") && s.marker.get("contactFrameEvidence").getAsBoolean()) {
                if (callerBasis == null || callerBasis.get("frameOrdinal").getAsInt() != ordinal
                        || callerBasis.get("actorIdentity").getAsInt() != System.identityHashCode(actor))
                    throw new IllegalStateException("Actual native dispatcher basis is unavailable or belongs to another actor/frame");
                row.add("nativeDispatcherBasis", callerBasis); // Outer original-return witness completes this shared bounded row.
            }
            row.add("completedArmCubeConsumers", meshes.deepCopy()); s.nativeArmMeshes.add(row);
            if (s.marker.has("nativeTouchEvidence") && s.marker.get("nativeTouchEvidence").getAsBoolean()) {
                try { row.add("nativeTouch", s.nativeTouchSnapshot()); }
                catch (Exception error) { row.addProperty("nativeTouchObservationError", error.toString()); throw error; }
            }
            if (!returned || meshes.isEmpty() || meshIntegrityFailure(meshes))
                throw new IllegalStateException("Native arm mesh consumer missing, partial, nonfinite, or unsupported");
        } catch (Exception error) { if (s.meshObservationFailure == null) s.meshObservationFailure = error.toString(); }
    }

    static JsonObject attachmentHeader(net.minecraft.world.entity.LivingEntity actor, ItemStack stack,
            net.minecraft.world.entity.HumanoidArm arm) {
        var s = active;
        if (s == null || meshFrame(actor) < 0 || stack.isEmpty() || !s.marker.has("heldItemMeshEvidence")
                || !s.marker.get("heldItemMeshEvidence").getAsBoolean()
                || !s.heldSamples.add(s.index + ":" + s.age + ":" + arm.name())) return null;
        var hand = arm == s.mc.player.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        var inventory = s.mc.player.getItemInHand(hand); var row = new JsonObject();
        row.addProperty("animationPacket", true); row.addProperty("caseOrdinal", s.index);
        row.addProperty("subject", s.scene.get(s.index).name); row.addProperty("age", s.age);
        row.addProperty("frameOrdinal", s.frameOrdinal); row.addProperty("actorIdentity", System.identityHashCode(actor));
        row.addProperty("nativeItemScope", "ItemInHandLayer.renderArmWithItem");
        row.addProperty("physicalArm", arm.name()); row.addProperty("logicalHand", hand.name());
        row.addProperty("deliveredItem", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        row.addProperty("inventoryItem", BuiltInRegistries.ITEM.getKey(inventory.getItem()).toString());
        row.addProperty("deliveredStackMatchesInventory", ItemStack.matches(stack, inventory));
        return row;
    }

    static void attachmentCompleted(JsonObject row) {
        var s = active;
        if (s == null || s.done || !row.has("animationPacket") || !row.get("animationPacket").getAsBoolean()) return;
        var destination = row.has("jukeboxPacket") ? s.jukeboxItemMeshes : s.heldItemMeshes;
        if (destination.size() >= 512) {
            if (s.meshObservationFailure == null) s.meshObservationFailure = "Packet held-item sample bound exceeded";
            return;
        }
        destination.add(row);
    }

    public static JsonObject jukeboxHeader(net.minecraft.world.level.block.entity.JukeboxBlockEntity tile) {
        var s = active;
        if (s == null || s.done || !s.packetMode || !s.positioned || !s.aimed || s.pending != null
                || s.index >= s.scene.size() || !s.scene.get(s.index).action.equals("disc")
                || !s.marker.has("jukeboxMeshEvidence") || !s.marker.get("jukeboxMeshEvidence").getAsBoolean()
                || tile.getLevel() != s.mc.level || !tile.getBlockPos().equals(s.target(s.scene.get(s.index)))
                || s.mc.level.getBlockEntity(tile.getBlockPos()) != tile || !List.of(26, 32, 36, 42).contains(s.age) && !s.awaitingActiveRender()) return null;
        if (s.awaitingActiveRender() && (!tile.getBlockState().getValue(BlockStateProperties.HAS_RECORD)
                || tile.getTheItem().isEmpty())) return null;
        // Count every native invocation before the existing compact mesh-sample filter.
        s.jukeboxRendererCallsThisFrame++;
        if (!s.jukeboxSamples.add(s.index + ":" + s.age)) return null;
        var row = new JsonObject(); row.addProperty("animationPacket", true); row.addProperty("jukeboxPacket", true);
        row.addProperty("caseOrdinal", s.index); row.addProperty("subject", s.scene.get(s.index).name);
        row.addProperty("age", s.age); row.addProperty("frameOrdinal", s.frameOrdinal);
        row.addProperty("tileIdentity", System.identityHashCode(tile)); row.addProperty("tileClass", tile.getClass().getName());
        row.addProperty("position", tile.getBlockPos().toShortString()); row.addProperty("state", tile.getBlockState().toString());
        row.addProperty("deliveredStack", tile.getTheItem().toString());
        row.addProperty("deliveredItem", BuiltInRegistries.ITEM.getKey(tile.getTheItem().getItem()).toString());
        row.addProperty("occupied", tile.getBlockState().getValue(BlockStateProperties.HAS_RECORD));
        boolean decodedRequired = s.marker.getAsJsonObject("expectedAdapters").get("fwa.amendments_jukeboxes").getAsBoolean();
        row.addProperty("adapterDecodedStackRequired", decodedRequired);
        var decoded = tile instanceof design.inherent.skyweavecompat.client.fwa.JukeboxContents contents
                ? contents.skyweave$recordSource() : null;
        row.addProperty("decodedSourceAvailable", decoded != null);
        row.addProperty("decodedStackPresent", decoded != null && !decoded.isEmpty());
        row.addProperty("decodedStackMatchesNative", decoded != null && ItemStack.isSameItemSameComponents(decoded, tile.getTheItem()));
        row.addProperty("nativeRenderer", "net.mehvahdjukaar.amendments.client.renderers.JukeboxTileRenderer");
        row.addProperty("fwaPreparedThisFrame", s.fwaPreparedFrame == s.frameOrdinal);
        return row;
    }

    /** Observe the original adapter call's native clock argument and returned lift, without calling it again. */
    public static void nativeJukeboxLift(Object animation, double now, double lift) {
        var s = active;
        if (s == null || s.done || !s.packetMode || !s.positioned || !s.aimed || s.pending != null
                || s.index >= s.scene.size() || !s.scene.get(s.index).action.equals("disc")
                || !(s.marker.has("jukeboxSingleProducerEvidence") && s.marker.get("jukeboxSingleProducerEvidence").getAsBoolean()
                     || s.hostRequest != null && s.hostCase().has("reloadDuringEffect"))
                || !List.of(26, 32, 36, 42).contains(s.age)) return;
        try {
            var type = animation.getClass();
            if (!s.target(s.scene.get(s.index)).equals(type.getMethod("getPos").invoke(animation))) return;
            if (s.jukeboxLiftCalls.size() >= 256 || !Double.isFinite(now) || !Double.isFinite(lift))
                throw new IllegalStateException("Invalid or excessive native jukebox lift observations");
            double progress = ((Number) type.getMethod("getProgress", double.class).invoke(animation, now)).doubleValue();
            double duration = ((Number) type.getMethod("getAnimDuration").invoke(animation)).doubleValue();
            if (!Double.isFinite(progress) || !Double.isFinite(duration)) throw new IllegalStateException("Nonfinite native jukebox timing");
            var row = new JsonObject(); row.addProperty("caseOrdinal", s.index); row.addProperty("age", s.age);
            row.addProperty("frameOrdinal", s.frameOrdinal); row.addProperty("animationIdentity", System.identityHashCode(animation));
            row.addProperty("nativeNowArgument", now); row.addProperty("originalReturnedLift", lift);
            row.addProperty("nativeProgressAtArgument", progress); row.addProperty("nativeDuration", duration);
            row.addProperty("nativeFinishedAtArgument", (Boolean) type.getMethod("isFinished", double.class).invoke(animation, now));
            row.addProperty("nativeForRemoval", (Boolean) type.getMethod("isForRemoval").invoke(animation));
            s.jukeboxLiftCalls.add(row);
        } catch (Exception error) { if (s.meshObservationFailure == null) s.meshObservationFailure = error.toString(); }
    }

    /** Exact native getters use a read-only map lookup and their own 200 ms freshness clock. */
    private JsonObject nativeTouchSnapshot() throws Exception {
        var mod = net.neoforged.fml.ModList.get().getModContainerById("touch_n_motion").orElseThrow();
        if (!mod.getModInfo().getVersion().toString().equals("1.0.5"))
            throw new IllegalStateException("Unsupported native Touch observation provider");
        var runtime = Class.forName("strm.touchnmotion.interaction.InteractionRuntime");
        var states = readField(runtime, null, "STATES");
        var fresh = states.getClass().getMethod("fresh", java.util.UUID.class);
        var id = mc.player.getUUID(); var state = fresh.invoke(states, id); var row = new JsonObject();
        row.addProperty("freshStatePresent", state != null);
        if (state == null) {
            var blockStore = readField(Class.forName("strm.touchnmotion.blockuse.BlockUse"), null, "STATES");
            row.addProperty("blockUseFreshStatePresent", blockStore.getClass().getMethod("fresh", java.util.UUID.class).invoke(blockStore, id) != null);
            return row;
        }
        if (!state.getClass().getName().equals("strm.touchnmotion.interaction.InteractionRuntime$PlayerState"))
            throw new IllegalStateException("Unexpected native Touch state class");
        row.addProperty("nativePaused", (Boolean) readField(state.getClass(), state, "paused"));
        row.addProperty("nativeCapturedFrame", (Number) readField(state.getClass(), state, "capturedFrame"));
        if (marker.has("contactFrameEvidence") && marker.get("contactFrameEvidence").getAsBoolean()) {
            var moves = net.neoforged.fml.ModList.get().getModContainerById("punchy_moves");
            row.addProperty("nativeMovesPresent", moves.isPresent());
            if (moves.isPresent()) {
                String version = moves.get().getModInfo().getVersion().toString();
                if (!version.equals("1.1")) throw new IllegalStateException("Unsupported native Moves arm-protection observer");
                int mask = ((Number) Class.forName("punchymoves.client.PlayerAnimationEngine")
                        .getMethod("touchMotionProtectedArms", AbstractClientPlayer.class).invoke(null, mc.player)).intValue();
                if ((mask & ~3) != 0) throw new IllegalStateException("Unknown native Moves protected-arm mask");
                row.addProperty("nativeMovesProtectedArmMask", mask);
                row.addProperty("nativeMovesProtectionBoundary", "Original native getter: bit 1 left, bit 2 right; protected action arms can be restored after native Touch application");
            }
        }
        var frame = runtime.getMethod("frame", java.util.UUID.class).invoke(null, id);
        row.addProperty("freshFramePresent", frame != null);
        if (frame != null) row.addProperty("nativeFrameIdentity", System.identityHashCode(frame));
        var bodyOwner = (String) readField(state.getClass(), state, "bodyOwner");
        row.addProperty("bodyOwnerPresent", bodyOwner != null); row.addProperty("bodyOwner", bodyOwner);
        var decisions = (java.util.Map<?, ?>) readField(state.getClass(), state, "decided");
        if (decisions.size() > 64) throw new IllegalStateException("Native Touch provider observation bound exceeded");
        var nativeDecisions = new JsonObject(); var decisionPresence = new JsonObject();
        for (var entry : decisions.entrySet()) {
            if (!(entry.getKey() instanceof String key) || entry.getValue() != null && !(entry.getValue() instanceof String))
                throw new IllegalStateException("Unsupported native Touch decision map");
            nativeDecisions.addProperty(key, (String) entry.getValue()); decisionPresence.addProperty(key, entry.getValue() != null);
        }
        row.add("nativeDecisions", nativeDecisions); row.add("nativeDecisionPresence", decisionPresence);
        var blockStates = new JsonArray();
        var blockStore = readField(Class.forName("strm.touchnmotion.blockuse.BlockUse"), null, "STATES");
        var block = blockStore.getClass().getMethod("fresh", java.util.UUID.class).invoke(blockStore, id);
        row.addProperty("blockUseFreshStatePresent", block != null);
        if (block != null) {
            if (!block.getClass().getName().equals("strm.touchnmotion.blockuse.BlockUse$State"))
                throw new IllegalStateException("Unexpected native BlockUse state class");
            var b = new JsonObject(); b.addProperty("provider", "BlockUse");
            var pos = (BlockPos) readField(block.getClass(), block, "pos");
            var target = readField(block.getClass(), block, "target");
            b.addProperty("positionPresent", pos != null); if (pos != null) b.addProperty("nativePosition", pos.toShortString());
            b.addProperty("positionMatchesStation", target(scene.get(index)).equals(pos));
            b.addProperty("targetPresent", target != null); if (target != null) b.addProperty("targetClass", target.getClass().getName());
            Object gesture = readField(block.getClass(), block, "gesture");
            b.addProperty("gesturePresent", gesture != null);
            if (marker.has("nativeReachEvidence") && marker.get("nativeReachEvidence").getAsBoolean()) {
                b.addProperty("nativeGroundReach", (Boolean) readField(block.getClass(), block, "groundReach"));
                b.addProperty("nativeStretch", (Number) readField(block.getClass(), block, "stretch"));
                var low = readField(block.getClass(), block, "lowReach");
                b.addProperty("nativeLowReachActive", (Boolean) low.getClass().getMethod("active").invoke(low));
                var shift = (org.joml.Vector3f) readField(low.getClass(), low, "shift");
                b.add("nativeLowReachShift", vector(new Vec3(shift.x, shift.y, shift.z)));
                var turn = (org.joml.Quaternionf) readField(low.getClass(), low, "turn");
                var q = new JsonArray(); q.add(turn.x); q.add(turn.y); q.add(turn.z); q.add(turn.w);
                b.add("nativeLowReachTurn", q);
            }
            if (marker.has("contactFrameEvidence") && marker.get("contactFrameEvidence").getAsBoolean()) {
                if (gesture != null) {
                    var spot = gesture.getClass().getMethod("spot").invoke(gesture);
                    b.addProperty("nativeGestureMotion", gesture.getClass().getMethod("motion").invoke(gesture).toString());
                    var point = (Vec3) spot.getClass().getMethod("point").invoke(spot);
                    var out = (Vec3) spot.getClass().getMethod("out").invoke(spot);
                    b.add("nativeGesturePoint", vector(point)); b.add("nativeGestureOut", vector(out));
                }
                var grip = (org.joml.Vector3f) readField(block.getClass(), block, "grip");
                if (!Float.isFinite(grip.x) || !Float.isFinite(grip.y) || !Float.isFinite(grip.z))
                    throw new IllegalStateException("Nonfinite native grip observation");
                var values = new JsonArray(); values.add(grip.x); values.add(grip.y); values.add(grip.z); b.add("nativeGripUninterpreted", values);
                // Body.model uses IKFrame.relativeToJoint; use that same frame's native inverse,
                // on a copy, instead of treating model pixels as world coordinates.
                if (frame != null) {
                    if (!frame.getClass().getName().equals("strm.emfcompat.core.ik.IKFrame"))
                        throw new IllegalStateException("Unexpected native Touch contact frame");
                    var matrix = (org.joml.Matrix4f) frame.getClass().getMethod("modelToWorld").invoke(frame);
                    var before = new org.joml.Matrix4f(matrix);
                    var camera = (Vec3) frame.getClass().getMethod("camera").invoke(frame);
                    var worldGrip = (Vec3) frame.getClass().getMethod("jointWorld", org.joml.Vector3f.class)
                            .invoke(frame, new org.joml.Vector3f(grip));
                    if (!Double.isFinite(worldGrip.x) || !Double.isFinite(worldGrip.y) || !Double.isFinite(worldGrip.z)
                            || !matrix.equals(before))
                        throw new IllegalStateException("Native contact frame conversion is nonfinite or mutated its matrix");
                    var coordinates = new JsonObject();
                    coordinates.addProperty("nativeFrameIdentity", System.identityHashCode(frame));
                    coordinates.add("camera", vector(camera));
                    var transform = new JsonArray();
                    for (float value : before.get(new float[16])) {
                        if (!Float.isFinite(value)) throw new IllegalStateException("Nonfinite native contact frame matrix");
                        transform.add(value);
                    }
                    coordinates.add("modelToWorld", transform);
                    coordinates.add("nativeJointWorldGrip", vector(worldGrip));
                    coordinates.addProperty("nativeMatrixUnchanged", true);
                    coordinates.addProperty("sameFreshRuntimeFrame", runtime.getMethod("frame", java.util.UUID.class).invoke(null, id) == frame);
                    coordinates.addProperty("boundary", "Read-only IKFrame.jointWorld on copied grip; native joint target, not an anatomical fingertip or final fit verdict");
                    b.add("nativeGripCoordinates", coordinates);
                }
            }
            b.addProperty("nativeShown", (Boolean) readField(block.getClass(), block, "shown"));
            b.addProperty("nativeRight", (Boolean) readField(block.getClass(), block, "right")); blockStates.add(b);
        }
        row.add("nativeBlockUseStates", blockStates);
        var arms = new JsonArray(); var effector = Class.forName("strm.touchnmotion.interaction.Effector");
        for (var name : List.of("RIGHT_ARM", "LEFT_ARM")) {
            var value = effector.getField(name).get(null); var a = new JsonObject(); a.addProperty("effector", name);
            var owner = (String) runtime.getMethod("owner", java.util.UUID.class, effector).invoke(null, id, value);
            float weight = ((Number) runtime.getMethod("weight", java.util.UUID.class, effector).invoke(null, id, value)).floatValue();
            if (!Float.isFinite(weight)) throw new IllegalStateException("Nonfinite native arm owner weight");
            a.addProperty("ownerPresent", owner != null); a.addProperty("owner", owner); a.addProperty("weight", weight);
            if (marker.has("contactFrameEvidence") && marker.get("contactFrameEvidence").getAsBoolean()) {
                var slots = (java.util.Map<?, ?>) readField(state.getClass(), state, "slots");
                var slot = slots.get(value); a.addProperty("nativeSlotPresent", slot != null);
                if (slot != null) {
                    double handoff = ((Number) readField(slot.getClass(), slot, "poseHandoff")).doubleValue();
                    if (!Double.isFinite(handoff)) throw new IllegalStateException("Nonfinite native Touch handoff clock");
                    a.addProperty("nativePoseHandoff", handoff);
                    a.addProperty("nativeReleasing", (Boolean) readField(slot.getClass(), slot, "releasing"));
                }
            }
            var aim = (float[]) runtime.getMethod("aim", java.util.UUID.class, effector).invoke(null, id, value);
            a.addProperty("aimPresent", aim != null);
            if (aim != null) {
                if (aim.length != 3) throw new IllegalStateException("Unsupported native arm aim layout");
                var values = new JsonArray(); for (float v : aim) {
                    if (!Float.isFinite(v)) throw new IllegalStateException("Nonfinite native arm aim"); values.add(v);
                }
                a.add("nativeAim", values);
            }
            arms.add(a);
        }
        row.add("nativeArmOwners", arms); row.addProperty("freshIdentityStillMatches", fresh.invoke(states, id) == state);
        return row;
    }

    private static boolean meshIntegrityFailure(com.google.gson.JsonElement value) {
        if (value.isJsonObject()) {
            var object = value.getAsJsonObject();
            if (object.has("observerError")) return true;
            if (object.has("originalCubeCompileReturned") && !object.get("originalCubeCompileReturned").getAsBoolean()) return true;
            if (object.has("originalCuboidRenderReturned") && !object.get("originalCuboidRenderReturned").getAsBoolean()) return true;
            if (object.has("cuboidConsumers") && object.getAsJsonArray("cuboidConsumers").isEmpty()) return true;
            if (object.has("originalCuboidRenderReturned") && (!object.has("actualEncodedPositions")
                    || object.getAsJsonArray("actualEncodedPositions").isEmpty())) return true;
            return object.entrySet().stream().anyMatch(entry -> meshIntegrityFailure(entry.getValue()));
        }
        if (value.isJsonArray()) for (var item : value.getAsJsonArray()) if (meshIntegrityFailure(item)) return true;
        return value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                && List.of("NaN", "Infinity", "-Infinity").contains(value.getAsString());
    }

    private static JsonArray vector(Vec3 point) {
        if (!Double.isFinite(point.x) || !Double.isFinite(point.y) || !Double.isFinite(point.z))
            throw new IllegalStateException("Nonfinite native contact/camera point");
        var row = new JsonArray(); row.add(point.x); row.add(point.y); row.add(point.z); return row;
    }
    public static void nativeFwaPrepared(Object context) {
        var s = active;
        if (s == null || s.done) return;
        s.fwaPreparedFrame = s.frameOrdinal;
        if (!s.marker.has("contactFrameEvidence") || !s.marker.get("contactFrameEvidence").getAsBoolean()) return;
        try {
            boolean shadow = (Boolean) context.getClass().getMethod("isShadow").invoke(context);
            if (shadow) return;
            s.contactSurfaceQuads.clear(); s.contactSurfaceFrame = -1; s.contactSurfacePosition = null;
            var pose = (com.mojang.blaze3d.vertex.PoseStack) context.getClass().getMethod("getPoseStack").invoke(context);
            var camera = (Vec3) context.getClass().getMethod("getCameraPos").invoke(context);
            var row = new JsonObject(); row.addProperty("frameOrdinal", s.frameOrdinal); row.addProperty("shadow", false);
            var matrix = new JsonArray(); for (float value : pose.last().pose().get(new float[16])) {
                if (!Float.isFinite(value)) throw new IllegalStateException("Nonfinite native FWA caller matrix"); matrix.add(value);
            }
            row.add("callerPose", matrix); row.add("camera", vector(camera)); s.fwaCallerBasis = row;
            if (s.staticMeshEvidence() && s.setup && s.index < s.scene.size()) {
                var pos = s.target(s.scene.get(s.index));
                int x = pos.getX() >> 4 << 4, y = pos.getY() >> 4 << 4, z = pos.getZ() >> 4 << 4;
                var frustum = (net.minecraft.client.renderer.culling.Frustum) context.getClass().getMethod("getFrustum").invoke(context);
                var diagnostic = new JsonObject(); diagnostic.addProperty("caseOrdinal", s.index);
                diagnostic.addProperty("frameOrdinal", s.frameOrdinal); diagnostic.addProperty("target", pos.toShortString());
                diagnostic.addProperty("sectionBox", new net.minecraft.world.phys.AABB(x, y, z, x + 16, y + 16, z + 16).toString());
                diagnostic.addProperty("frustumPresent", frustum != null);
                diagnostic.addProperty("sectionAdmittedByNativeFrustum", frustum == null || frustum.isVisible(new net.minecraft.world.phys.AABB(x, y, z, x + 16, y + 16, z + 16)));
                s.currentFwaSectionFrustum = diagnostic;
            }
        } catch (Exception error) { if (s.renderObservationFailure == null) s.renderObservationFailure = error.toString(); }
    }

    /** Capture semantic identity at the actual draw, before the native owner may retire later in this frame. */
    public static void nativeManagedCauldronRender(Object value, Object context) {
        var s = active;
        if (s == null || s.done || !s.packetMode || !s.positioned || !s.aimed || s.pending != null || s.index >= s.scene.size()
                || !s.marker.has("contactFrameEvidence") || !s.marker.get("contactFrameEvidence").getAsBoolean()
                || !(value instanceof design.inherent.skyweavecompat.client.fwa.CauldronAnimation owned)
                || !s.target(s.scene.get(s.index)).equals(owned.getPos())) return;
        try {
            if ((Boolean) context.getClass().getMethod("isShadow").invoke(context)) return;
            var snapshot = (design.inherent.skyweavecompat.client.fwa.CauldronSnapshot) readField(owned.getClass(), owned, "frame");
            if (s.contactSurfaceFrame != s.frameOrdinal) s.contactSurfaceQuads.clear();
            for (var layer : snapshot.layers()) for (var quad : layer.surface()) s.contactSurfaceQuads.add(quad.nativeQuad());
            if (s.contactSurfaceQuads.size() > 256) throw new IllegalStateException("Managed surface identity observation bound exceeded");
            s.contactSurfaceFrame = s.frameOrdinal; s.contactSurfacePosition = owned.getPos();
        } catch (Exception error) { if (s.renderObservationFailure == null) s.renderObservationFailure = error.toString(); }
    }

    /** Original FlatPlaneParticle vertex chain has returned; never render a second particle. */
    public static void nativeRippleVertex(Object particle, org.joml.Vector3f emitted, float u, float v) {
        var self = active;
        if (self == null || self.done || !self.marker.has("cauldronRenderEvidence")
                || !self.marker.get("cauldronRenderEvidence").getAsBoolean()
                || self.index >= self.scene.size() || !self.scene.get(self.index).action.equals("water")
                || !particle.getClass().getName().equals("einstein.subtle_effects.particle.RippleParticle")) return;
        try {
            if (self.rippleVertices.size() >= 4096) throw new IllegalStateException("Ripple vertex observation bound exceeded");
            var row = new JsonObject(); row.addProperty("frameOrdinal", self.frameOrdinal);
            row.addProperty("particleIdentity", System.identityHashCode(particle));
            var source = particle instanceof design.inherent.skyweavecompat.client.fwa.CauldronRipples.Access access
                    ? access.skyweave$rippleSource() : null;
            row.addProperty("cauldronBound", source != null);
            if (source != null) {
                row.addProperty("sourcePos", source.pos().toShortString());
                row.addProperty("sourceLevelIdentity", System.identityHashCode(source.level()));
                row.addProperty("sourceResourceRevision", source.frame().resourceRevision());
                row.addProperty("sourceState", source.frame().state().toString());
                row.addProperty("sourceRetiredReason", source.retiredReason());
            }
            row.addProperty("cameraRelativeVertex", new Vec3(emitted.x(), emitted.y(), emitted.z()).toString());
            row.addProperty("u", u); row.addProperty("v", v);
            var type = net.minecraft.client.particle.Particle.class;
            for (var key : List.of("rCol", "gCol", "bCol", "alpha", "age")) row.addProperty(key, (Number) readField(type, particle, key));
            var sprite = (net.minecraft.client.renderer.texture.TextureAtlasSprite) readField(
                    net.minecraft.client.particle.TextureSheetParticle.class, particle, "sprite");
            row.addProperty("sprite", sprite.contents().name().toString());
            self.rippleVertices.add(row);
        } catch (Exception error) { if (self.renderObservationFailure == null) self.renderObservationFailure = error.toString(); }
    }

    private void authorized() throws Exception {
        Path file = root.resolve("animation-review-lease.json");
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > 8192)
            throw new IllegalStateException("Missing review automation lease");
        var lease = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        if (!marker.get("runId").getAsString().equals(lease.get("runId").getAsString())
                || lease.get("expiresEpochMillis").getAsLong() < System.currentTimeMillis())
            throw new IllegalStateException("Review automation lease expired or changed");
    }

    private BlockPos position(Subject subject) { return new BlockPos(subject.x, floor + 1, subject.z); }
    private BlockPos target(Subject subject) { return subject.name.equals("portal-activation") ? position(subject).offset(0, 0, -2) : position(subject); }

    private void tick(ClientTickEvent.Post event) {
        if (done || levelTeardownBusy) return;
        try {
            authorized();
            if (staticMeshEvidence() && StaticCauldronMeshTrace.failure() != null)
                throw new IllegalStateException("Static native mesh observation failed: " + StaticCauldronMeshTrace.failure());
            if (++ticks > (packetMode ? 12000 : 3600)) throw new IllegalStateException("Comparison tick bound exceeded");
            if (driveLevelReopen()) return;
            if (!opened && mc.screen instanceof TitleScreen && mc.getOverlay() == null) {
                opened = true;
                String name = packetMode ? PACKET_WORLD : "animation-review-flat";
                if (packetMode) admitPacketWorld();
                if (packetMode && Files.isDirectory(root.resolve("saves").resolve(name))) {
                    report.addProperty("worldReopened", true);
                    mc.tell(() -> mc.createWorldOpenFlows().openWorld(name, () -> mc.setScreen(new TitleScreen())));
                } else {
                    report.addProperty("worldReopened", false);
                    mc.tell(() -> mc.createWorldOpenFlows().createFreshLevel(name,
                            new LevelSettings("Animation comparison", GameType.CREATIVE, false, Difficulty.PEACEFUL,
                                    true, new GameRules(), WorldDataConfiguration.DEFAULT), new WorldOptions(1527L, false, false),
                            access -> access.registryOrThrow(Registries.WORLD_PRESET)
                                    .get(ResourceLocation.withDefaultNamespace("flat")).createWorldDimensions(), mc.screen));
                }
                return;
            }
            boolean ownStationScreen = containerAvReview != null && containerAvReview.ownsScreen()
                    || stationHandoffReview != null && stationHandoffReview.ownsScreen()
                    || exposureInputReview != null && exposureInputReview.ownsScreen()
                    || hoseSpecialistReview != null && hoseSpecialistReview.ownsScreen();
            if (exposureInputReview != null && exposureInputReview.running() && mc.screen != null && !ownStationScreen)
                throw new IllegalStateException("Unexpected native screen during input fixture: " + mc.screen.getClass().getName());
            if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null
                    || mc.screen != null && !ownStationScreen || mc.getOverlay() != null || ++readyTicks < 60) return;
            if (!setup) {
                setup = true; floor = mc.player.blockPosition().getY() - 1;
                if (packetMode) {
                    var ownership = JsonParser.parseString(Files.readString(root.resolve("animation-packet-world.json"))).getAsJsonObject();
                    if (ownership.has("floor")) floor = ownership.get("floor").getAsInt();
                    else { ownership.addProperty("floor", floor); Files.writeString(root.resolve("animation-packet-world.json"), ownership.toString()); }
                }
                report.add("profile", ClientFixtureProfile.capture());
                if (marker.has("expectedSelectedPacks")) {
                    boolean matches = marker.get("expectedSelectedPacks")
                            .equals(report.getAsJsonObject("profile").get("selectedPacks"));
                    report.addProperty("resourceSelectionMatchesExpected", matches);
                    if (!matches) throw new IllegalStateException("Resource-pack selection differs from the admitted packet; restore its recorded selection before retrying");
                }
                inspectSettings();
                if (marker.has("worldAvSourceCensus") && marker.get("worldAvSourceCensus").getAsBoolean())
                    report.add("worldAvSourceCensus", WorldAvSourceCensus.capture(mc));
                if (marker.has("adoptionCohort")) {
                    var actual = AdoptionCohortReadiness.capture(mc);
                    report.add("adoptionCohort", actual);
                    for (var entry : marker.getAsJsonObject("adoptionCohort").entrySet())
                        if (!entry.getValue().equals(actual.get(entry.getKey())))
                            throw new IllegalStateException("Native cohort setting differs: " + entry.getKey());
                }
                if (marker.has("potionSourceIntake") && marker.get("potionSourceIntake").getAsBoolean()) {
                    var intake = PotionSourceIntake.capture(mc); report.add("potionSourceIntake", intake);
                    if (intake.get("status").getAsString().equals("unavailable"))
                        throw new IllegalStateException("Requested potion source observer unavailable before case setup: " + intake.get("error").getAsString());
                }
                if (marker.has("cauldronModelContract") && marker.get("cauldronModelContract").getAsBoolean())
                    report.add("cauldronModelInventoryBeforeActions", cauldronModelInventory(mc.player.blockPosition()));
                mc.options.hideGui = !contactReview; mc.options.setCameraType(CameraType.FIRST_PERSON);
                if (contactReview) mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN);
                mc.options.bobView().set(false); mc.options.fov().set(70);
                pending = onServer(this::place);
                return;
            }
            if (contactReview) mc.getToasts().clear();
            if (pending != null) {
                if (!pending.isDone()) return;
                pending.join(); pending = null; age = pendingResumeAge < 0 ? 0 : pendingResumeAge;
                pendingResumeAge = -1;
                if (pendingResourceStage != null) {
                    pendingResourceStage.addProperty("afterResourceRevision", design.inherent.skyweavecompat.client.ClientResourceRevision.revision());
                    var selected = new JsonArray(); mc.getResourcePackRepository().getSelectedIds().forEach(selected::add);
                    pendingResourceStage.add("afterSelectedPacks", selected);
                    if (pendingReloadAnimation != null) {
                        var pos = target(scene.get(index));
                        double now = nativeFwaNow();
                        var old = animationState(pendingReloadAnimation, now);
                        pendingResourceStage.addProperty("afterNativeNow", now);
                        pendingResourceStage.add("oldAnimationAfterReload", old);
                        var current = nativeFwaAnimation(pos);
                        pendingResourceStage.add("currentAnimationAfterReload", animationState(current, now));
                        pendingResourceStage.addProperty("sameObjectStillCurrent", current == pendingReloadAnimation);
                        pendingResourceStage.addProperty("afterBlockState", mc.level.getBlockState(pos).toString());
                        boolean passed = pendingResourceStage.get("afterResourceRevision").getAsLong()
                                > pendingResourceStage.get("beforeResourceRevision").getAsLong()
                                && pendingResourceStage.get("beforeSelectedPacks").equals(selected)
                                && pendingResourceStage.get("beforeBlockState").getAsString().equals(mc.level.getBlockState(pos).toString())
                                && (!pendingReloadAnimation.getClass().getSimpleName().equals("CauldronAnimation")
                                    || !old.get("valid").getAsBoolean());
                        pendingResourceStage.addProperty("passed", passed); pendingReloadAnimation = null;
                        if (!passed) throw new IllegalStateException("Resource reload changed state or retained a valid old cauldron resource snapshot");
                    }
                    pendingResourceStage.addProperty("completed", true); pendingResourceStage = null;
                }
            }
            if (index >= scene.size()) { finish(null); return; }
            if (index == 0 && marker.has("commonContentReview") && marker.get("commonContentReview").getAsBoolean()) {
                if (commonContentReview == null) {
                    commonContentReview = new CommonContentReview(mc, floor, this::authorized, outputRoot);
                    report.add("commonContent", commonContentReview.report);
                }
                if (!commonContentReview.tick()) return;
            }
            if (index == 0 && marker.has("bubbleColumnReview") && marker.get("bubbleColumnReview").getAsBoolean()) {
                if (bubbleColumnReview == null) {
                    bubbleColumnReview = new BubbleColumnReview(mc, floor, this::authorized, outputRoot, marker.get("bubbleDataSha256").getAsString());
                    report.add("bubbleColumns", bubbleColumnReview.report);
                }
                if (!bubbleColumnReview.tick()) return;
            }
            if ((index == 0 || index == 2 && !marker.has("stationPersistence")) && marker.has("stationHandoffReview") && marker.get("stationHandoffReview").getAsBoolean()) {
                if (stationHandoffIndex != index) {
                    stationHandoffIndex = index;
                    stationHandoffReview = new StationHandoffReview(mc, floor, this::authorized, outputRoot, index,
                            marker.has("stationPersistence") ? marker.get("stationPersistence").getAsString() : "normal",
                            marker.has("stationPersistenceSource") ? marker.getAsJsonObject("stationPersistenceSource") : null);
                    if (!report.has("stationHandoffs")) report.add("stationHandoffs", new JsonArray());
                    report.getAsJsonArray("stationHandoffs").add(stationHandoffReview.report);
                }
                if (!stationHandoffReview.tick()) return;
            }
            if (index == 0 && marker.has("fishingHandoffReview") && marker.get("fishingHandoffReview").getAsBoolean()) {
                if (fishingHandoffReview == null) {
                    fishingHandoffReview = new FishingHandoffReview(mc, floor, this::authorized, outputRoot,
                            marker.has("fishing93Recovery") ? marker.getAsJsonObject("fishing93Recovery") : null,
                            marker.has("fishingPriorityReward") && marker.get("fishingPriorityReward").getAsBoolean(),
                            marker.has("fishingMotionWitness") && marker.get("fishingMotionWitness").getAsBoolean());
                    report.add("fishingHandoff", fishingHandoffReview.report);
                }
                if (!fishingHandoffReview.tick()) return;
            }
            if (index == 0 && marker.has("exposureInputReview") && marker.get("exposureInputReview").getAsBoolean()) {
                if(exposureInputReview==null){exposureInputReview=new ExposureInputReview(mc,floor,this::authorized,root,outputRoot,marker.get("runId").getAsString(),marker.get("expectedExposureInput").getAsBoolean(),marker.has("exposureInput145Recovery")?marker.getAsJsonObject("exposureInput145Recovery"):null,marker.has("exposureInputStartCase")?marker.get("exposureInputStartCase").getAsInt():0,marker.has("exposureSkipKeyboardRemap")&&marker.get("exposureSkipKeyboardRemap").getAsBoolean(),marker.has("exposureExpectedPackBindings")?marker.getAsJsonObject("exposureExpectedPackBindings"):null);report.add("exposureInput",exposureInputReview.report);}
                if(!exposureInputReview.tick())return;
            }
            if (index == 0 && marker.has("exposurePhotoReview") && marker.get("exposurePhotoReview").getAsBoolean()) {
                if(exposurePhotoReview==null) {exposurePhotoReview=new ExposurePhotoReview(mc,floor,this::authorized);report.add("exposurePhotos",exposurePhotoReview.report);}
                if(!exposurePhotoReview.tick())return;
            }
            if (index == 0 && marker.has("surfaceFloatReview") && marker.get("surfaceFloatReview").getAsBoolean()) {
                if (surfaceFloatReview == null) {
                    surfaceFloatReview = new SurfaceFloatReview(mc, floor, this::authorized, outputRoot);
                    report.add("surfaceFloat", surfaceFloatReview.report);
                }
                if (!surfaceFloatReview.tick()) return;
            }
            if (index == 0 && !recipeKernelsObserved && marker.has("cauldronRecipeKernels") && marker.get("cauldronRecipeKernels").getAsBoolean()) {
                recipeKernelsObserved = true;
                var kernels = new JsonObject(); report.add("cauldronRecipeKernels", kernels);
                pending = onServer(() -> CauldronRecipeKernelReview.capture(
                        mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()), kernels));
                return;
            }
            if(index==0&&marker.has("hoseHudReview")&&marker.get("hoseHudReview").getAsBoolean()){
                if(hoseHudReview==null){hoseHudReview=new HoseHudReview(mc,floor,this::authorized,outputRoot,marker.has("hoseHudRecovery179")?marker.getAsJsonObject("hoseHudRecovery179"):null);report.add("hoseHud",hoseHudReview.report);}
                if(!hoseHudReview.tick())return;
            }
            if(index==0&&marker.has("containerAvReview")&&marker.get("containerAvReview").getAsBoolean()){
                if(containerAvReview==null){var state=new JsonObject();report.add("containerAv",state);containerAvReview=new ContainerAvReview(mc,floor,this::authorized,outputRoot,state);}
                if(!containerAvReview.tick())return;
            }
            if(index==0&&marker.has("combatCompositionReview")&&marker.get("combatCompositionReview").getAsBoolean()){
                if(combatCompositionReview==null){combatCompositionReview=new CombatCompositionReview(mc,floor,this::authorized,outputRoot,marker.has("combatRecovery184")?marker.getAsJsonObject("combatRecovery184"):null);report.add("combatComposition",combatCompositionReview.report);}
                if(!combatCompositionReview.tick())return;
            }
            if(index==0&&marker.has("doughPackageReview")&&marker.get("doughPackageReview").getAsBoolean()){
                if(doughPackageReview==null){doughPackageReview=new DoughPackageReview(mc,floor,this::authorized,outputRoot,marker.get("specialistPreviewPack").getAsString(),marker.get("specialistPreviewPackSHA256").getAsString());report.add("doughPackage",doughPackageReview.report);}
                if(!doughPackageReview.tick())return;
            }
            if (index == 0 && marker.has("hoseSpecialistReview") && marker.get("hoseSpecialistReview").getAsBoolean()) {
                if(hoseSpecialistReview==null){hoseSpecialistReview=new HoseSpecialistReview(mc,floor,this::authorized,outputRoot,Path.of(marker.get("hoseNativeKeyDriver").getAsString()),marker.get("hoseNativeKeyDriverSHA256").getAsString(),marker.has("hoseRecovery165")?marker.getAsJsonObject("hoseRecovery165"):null);report.add("hoseSpecialist",hoseSpecialistReview.report);}
                if(!hoseSpecialistReview.tick())return;
            }
            if (index == 0 && marker.has("campfireCookingReview") && marker.get("campfireCookingReview").getAsBoolean()) {
                if(campfireCookingReview==null){campfireCookingReview=new CampfireCookingReview(mc,floor,this::authorized,outputRoot);report.add("campfireCooking",campfireCookingReview.report);}
                if(!campfireCookingReview.tick())return;
            }
            if (index == 0 && marker.has("campfireSmokeReview") && marker.get("campfireSmokeReview").getAsBoolean()) {
                if (campfireSmokeReview == null) { campfireSmokeReview = new CampfireSmokeReview(mc, floor, this::authorized, outputRoot); report.add("campfireSmoke", campfireSmokeReview.report); }
                if (!campfireSmokeReview.tick()) return;
            }
            if (index == 0 && marker.has("fishingChargeReview") && marker.get("fishingChargeReview").getAsBoolean()) {
                if (fishingChargeReview == null) { fishingChargeReview = new FishingChargeReview(mc, floor, this::authorized, outputRoot); report.add("fishingCharge", fishingChargeReview.report); }
                if (!fishingChargeReview.tick()) return;
            }
            if (index == 0 && marker.has("nativeUseSpecialistReview") && marker.get("nativeUseSpecialistReview").getAsBoolean()) {
                if(shieldSpecialistReview==null){shieldSpecialistReview=new ShieldSpecialistReview(mc,floor,this::authorized,outputRoot,marker.has("nativeSpecialist159Recovery")?marker.getAsJsonObject("nativeSpecialist159Recovery"):null);report.add("shieldSpecialist",shieldSpecialistReview.report);}
                if(!shieldSpecialistReview.tick())return;
            }
            if (index == 0 && marker.has("nativeUseOwnerReview") && marker.get("nativeUseOwnerReview").getAsBoolean()) {
                if (nativeUseOwnerReview == null) { nativeUseOwnerReview = new NativeUseOwnerReview(mc, floor, this::authorized, outputRoot,
                        marker.has("expectedNativeUseArmsPreserved") ? marker.get("expectedNativeUseArmsPreserved").getAsBoolean() : null,
                        marker.has("expectedUmbrellaPosePreserved") ? marker.get("expectedUmbrellaPosePreserved").getAsBoolean() : null,
                        marker.has("nativeUseOffhandMatrix") && marker.get("nativeUseOffhandMatrix").getAsBoolean(),
                        marker.has("nativeUse141Recovery") ? marker.getAsJsonObject("nativeUse141Recovery") : null,
                        marker.has("nativeUse156Recovery") ? marker.getAsJsonObject("nativeUse156Recovery") : null); report.add("nativeUseOwners", nativeUseOwnerReview.report); }
                if (!nativeUseOwnerReview.tick()) return;
            }
            if (index == 0 && marker.has("exposureCameraReview") && marker.get("exposureCameraReview").getAsBoolean()) {
                if (exposureCameraReview == null) {
                    exposureCameraReview = new ExposureCameraReview(mc, floor, this::authorized, outputRoot,
                            marker.has("exposureRecoverySource") ? marker.get("exposureRecoverySource").getAsString()
                                    : marker.has("exposureRecover128") && marker.get("exposureRecover128").getAsBoolean() ? "0120" : null,
                            marker.has("expectedExposurePosePreserved") ? marker.get("expectedExposurePosePreserved").getAsBoolean() : null);
                    report.add("exposureCamera", exposureCameraReview.report);
                }
                if (!exposureCameraReview.tick()) return;
            }
            if (index == 0 && marker.has("cookeryCarryReview") && marker.get("cookeryCarryReview").getAsBoolean()) {
                if (cookeryCarryReview == null) {
                    cookeryCarryReview = new CookeryCarryReview(mc, floor, this::authorized, outputRoot,
                            marker.has("expectedCookeryPosePreserved") ? marker.get("expectedCookeryPosePreserved").getAsBoolean() : null,
                            marker.has("cookeryCarryOffhand") && marker.get("cookeryCarryOffhand").getAsBoolean(),
                            marker.has("cookeryRecover125") && marker.get("cookeryRecover125").getAsBoolean());
                    report.add("cookeryCarry", cookeryCarryReview.report);
                }
                if (!cookeryCarryReview.tick()) return;
            }
            if (index == 0 && marker.has("shakerOwnerReview") && marker.get("shakerOwnerReview").getAsBoolean()) {
                if (shakerOwnerReview == null) {
                    shakerOwnerReview = new ShakerOwnerReview(mc, floor, this::authorized, outputRoot,
                            marker.has("shakerRecover116") && marker.get("shakerRecover116").getAsBoolean(),
                            marker.has("expectedShakerPosePreserved") ? marker.get("expectedShakerPosePreserved").getAsBoolean() : null,
                            marker.has("shakerExtendedHands") && marker.get("shakerExtendedHands").getAsBoolean());
                    report.add("shakerOwner", shakerOwnerReview.report);
                }
                if (!shakerOwnerReview.tick()) return;
            }
            if (index == 0 && marker.has("potionDepletionReview") && marker.get("potionDepletionReview").getAsBoolean()) {
                if (potionDepletionReview == null) {
                    potionDepletionReview = new PotionDepletionReview(mc, floor, this::authorized, outputRoot, marker.has("potionDepletionHoldTicks") ? marker.get("potionDepletionHoldTicks").getAsInt() : 0, marker.has("potionDepletionHand") ? InteractionHand.valueOf(marker.get("potionDepletionHand").getAsString()) : InteractionHand.MAIN_HAND);
                    report.add("potionDepletion", potionDepletionReview.report);
                }
                if (!potionDepletionReview.tick()) return;
            }
            boolean lanternReader = marker.has("lanternReview") && marker.getAsJsonObject("lanternReview").get("mode").getAsString().equals("read");
            if (index == (lanternReader ? 0 : 1) && marker.has("lanternPhysics") && marker.get("lanternPhysics").getAsBoolean()) {
                if (lanternPhysicsReview == null) {
                    lanternPhysicsReview = new LanternPhysicsReview(mc, floor, this::authorized, outputRoot,
                            marker.has("resumeLantern82") && marker.get("resumeLantern82").getAsBoolean(),
                            marker.has("lanternReview") ? marker.getAsJsonObject("lanternReview") : null);
                    report.add("lanternPhysics", lanternPhysicsReview.report);
                }
                if (!lanternPhysicsReview.tick()) return;
            }
            var subject = scene.get(index);
            if (packetMode && !cleanReady) { resetPacketCase(subject); return; }
            if (!positioned && (subject.name.equals("model-override") || subject.name.equals("model-restored"))
                    && reloadedSubjects.add(subject.name)) {
                String guard = "file/skyweave-cauldron-guard.zip";
                var repository = mc.getResourcePackRepository(); repository.reload();
                if (!repository.getAvailableIds().contains(guard)) throw new IllegalStateException("Missing owned model-guard pack");
                var selected = new java.util.ArrayList<>(repository.getSelectedIds());
                var eventRow = new JsonObject(); eventRow.addProperty("subject", subject.name);
                eventRow.addProperty("beforeResourceRevision", design.inherent.skyweavecompat.client.ClientResourceRevision.revision());
                var before = new JsonArray(); selected.forEach(before::add); eventRow.add("beforeSelectedPacks", before);
                selected.remove(guard);
                if (subject.name.equals("model-override")) selected.add(guard);
                repository.setSelected(selected);
                eventRow.addProperty("route", "native PackRepository.setSelected then Minecraft.reloadResourcePacks; fixture-only in-memory selection");
                eventRow.addProperty("completed", false); resourceStages.add(eventRow); pendingResourceStage = eventRow;
                pending = mc.reloadResourcePacks(); return;
            }
            if (!positioned) {
                positioned = true; acted = false; aimed = false; aimTicks = 0; stableAimTicks = 0; freeAim = false;
                lastAimCamera = null; lastAimFrame = -1; quietAimFrames = preActionAimReacquisitions = 0;
                optionPhase = optionWaitTicks = 0; optionStage = null;
                ejectionPhase = ejectionWaitTicks = 0; ejectionRow = null;
                ejectionOldAnimation = null; ejectionStack = null; ejectedDisc = null;
                chunkPhase = chunkWaitTicks = 0; chunkStage = null; chunkOldAnimation = null; chunkBeforeLevel = null; chunkBeforeState = null;
                levelPhase = levelWaitTicks = 0; levelStage = null; levelOldAnimation = null;
                levelOldLevel = null; levelOldServer = null; levelActor = null; levelBeforeInventory = null; levelBeforeState = null; levelOpenReturned = false;
                rearmAge = -1; rearmTicks = 0; var pos = target(subject);
                mc.options.setCameraType(subject.view);
                double approach = packetMode && hostCase().has("approachDistance") ? hostCase().get("approachDistance").getAsDouble() : 1.0;
                double z = pos.getZ() - (contactReview ? approach : 3.5);
                Vec3 eye = new Vec3(pos.getX() + 0.5, floor + 2.62, z);
                Vec3 target = Vec3.atCenterOf(pos); Vec3 delta = target.subtract(eye);
                yaw = (float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90);
                pitch = (float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z)));
                pending = onServer(() -> {
                    var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                    if (player == null) throw new IllegalStateException("Missing owned integrated player");
                    player.setYRot(yaw); player.setXRot(pitch); player.teleportTo(eye.x, floor + 1, z);
                    if (packetMode && hostCase().has("approachDistance")) {
                        boolean clear = player.serverLevel().noCollision(player);
                        var sample = new JsonObject(); sample.addProperty("caseOrdinal", index);
                        sample.addProperty("approachDistance", approach); sample.addProperty("nativeBox", player.getBoundingBox().toString());
                        sample.addProperty("nativeCollisionFree", clear); positionSetups.add(sample);
                        if (!clear) throw new IllegalStateException("Declared fixture approach intersects native collision");
                    }
                    var stack = fixtureFault("empty_hand") ? ItemStack.EMPTY : held(subject);
                    player.setItemInHand(InteractionHand.MAIN_HAND, subject.hand == InteractionHand.MAIN_HAND ? stack : ItemStack.EMPTY);
                    player.setItemInHand(InteractionHand.OFF_HAND, subject.hand == InteractionHand.OFF_HAND ? stack : ItemStack.EMPTY);
                    player.inventoryMenu.broadcastChanges();
                    if (packetMode && hostCase().has("gameMode")) {
                        if (player.gameMode.getGameModeForPlayer() != packetGameMode() || player.getInventory().selected != 0)
                            throw new IllegalStateException("Survival fixture setup mode/slot differs");
                        var setup = new JsonObject(); setup.addProperty("caseOrdinal", index);
                        setup.addProperty("route", "Owned one-item seed before original native Use, no post-action refund");
                        setup.addProperty("serverGameMode", player.gameMode.getGameModeForPlayer().getName());
                        setup.addProperty("serverInventory", player.getInventory().save(new net.minecraft.nbt.ListTag()).toString());
                        if (subject.action.equals("dye_water")) {
                            boolean exact = true;
                            int heldSlot = subject.hand == InteractionHand.MAIN_HAND ? 0 : 40;
                            for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++)
                                exact &= ItemStack.matches(player.getInventory().getItem(slot), slot == heldSlot ? stack : ItemStack.EMPTY);
                            setup.addProperty("declaredDyeInputSlot", heldSlot);
                            setup.addProperty("declaredDyeInputCount", stack.getCount());
                            setup.addProperty("exactDeclaredInputInventory", exact);
                            if (!exact || !fixtureFault("empty_hand") && (!stack.is(Items.RED_DYE) || stack.getCount() != 1))
                                throw new IllegalStateException("Survival dye input differs from the declared one-item seed");
                        }
                        inventorySetups.add(setup);
                    }
                });
                mc.player.setYRot(yaw); mc.player.setXRot(pitch); mc.getToasts().clear();
                return;
            }
            if (contactReview && !aimed) {
                aimTicks++;
                boolean stableRay = marker.has("stableNativeRay") && marker.get("stableNativeRay").getAsBoolean();
                if (stableRay && lastAimFrame != frameOrdinal) {
                    var camera = mc.gameRenderer.getMainCamera(); var point = camera.getPosition();
                    double positionDelta = lastAimCamera == null ? Double.MAX_VALUE : point.distanceTo(lastAimCamera);
                    float yawDelta = Math.abs(net.minecraft.util.Mth.wrapDegrees(camera.getYRot() - lastAimYaw));
                    float pitchDelta = Math.abs(camera.getXRot() - lastAimPitch);
                    if (!Double.isFinite(positionDelta) || !Float.isFinite(yawDelta) || !Float.isFinite(pitchDelta))
                        throw new IllegalStateException("Nonfinite native camera readiness measurement");
                    quietAimFrames = lastAimCamera != null && positionDelta <= .02 && yawDelta <= .2 && pitchDelta <= .2
                            ? quietAimFrames + 1 : 0;
                    if (aimReadiness.size() >= 2048) throw new IllegalStateException("Native camera readiness observation bound exceeded");
                    var sample = new JsonObject(); sample.addProperty("caseOrdinal", index); sample.addProperty("aimTick", aimTicks);
                    sample.addProperty("frameOrdinal", frameOrdinal); sample.addProperty("camera", point.toString());
                    sample.addProperty("previousFramePresent", lastAimCamera != null);
                    if (lastAimCamera != null) {
                        sample.addProperty("positionDelta", positionDelta); sample.addProperty("yawDelta", yawDelta);
                        sample.addProperty("pitchDelta", pitchDelta);
                    }
                    sample.addProperty("quietFrames", quietAimFrames); sample.addProperty("nativeHit", nativeHit(subject));
                    aimReadiness.add(sample); lastAimCamera = point; lastAimFrame = frameOrdinal;
                    lastAimYaw = camera.getYRot(); lastAimPitch = camera.getXRot();
                }
                if (stableRay && aimTicks % 3 == 0) stableAimTicks = nativeHit(subject) ? stableAimTicks + 3 : 0;
                if (aimTicks <= (stableRay ? 120 : 24) && aimTicks % 3 == 0 && (!stableRay || stableAimTicks == 0)) {
                    var camera = mc.gameRenderer.getMainCamera().getPosition();
                    var delta = Vec3.atCenterOf(target(subject)).subtract(camera);
                    float desiredYaw = (float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90);
                    float desiredPitch = (float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z)));
                    if (!Float.isFinite(desiredYaw) || !Float.isFinite(desiredPitch)) throw new IllegalStateException("Nonfinite native-camera aim");
                    double dx = net.minecraft.util.Mth.wrapDegrees(desiredYaw - mc.gameRenderer.getMainCamera().getYRot()) / 0.15;
                    double dy = (desiredPitch - mc.gameRenderer.getMainCamera().getXRot()) / 0.15;
                    var row = new JsonObject(); row.addProperty("subject", subject.name); row.addProperty("step", aimTicks);
                    row.addProperty("nativeCamera", camera.toString()); row.addProperty("target", target(subject).toShortString());
                    row.addProperty("desiredYaw", desiredYaw); row.addProperty("desiredPitch", desiredPitch); row.add("previousHit", hitDetails());
                    freeAim = turnNativeCamera(dx, dy);
                    if (!freeAim) mc.player.turn(dx, dy);
                    yaw = inputYaw(); pitch = inputPitch();
                    row.addProperty("route", freeAim ? "native Moves turnFreeCamera" : "native player.turn");
                    row.addProperty("inputYaw", yaw); row.addProperty("inputPitch", pitch); aimSteps.add(row);
                }
                if (aimTicks >= 30 && (!stableRay || stableAimTicks >= 6 && quietAimFrames >= 3)) {
                    requireHit(subject); aimed = true;
                    yaw = inputYaw(); pitch = inputPitch();
                    heldMouseX = mc.mouseHandler.xpos(); heldMouseY = mc.mouseHandler.ypos(); heldPosition = mc.player.position();
                }
                if (stableRay && aimTicks > 120) throw new IllegalStateException("Native review camera and ray did not settle: " + subject.name + " / " + hitDetails());
                return;
            }
            if (contactReview && age >= 20 && age < 30 && !nativeHit(subject)) {
                if (++preActionAimReacquisitions > 2)
                    throw new IllegalStateException("Native pre-action ray did not remain stable after bounded reacquisition");
                var sample = new JsonObject(); sample.addProperty("caseOrdinal", index); sample.addProperty("age", age);
                sample.addProperty("route", "Re-enter existing original native camera aim before Use; do not replace hitResult, pose or clock");
                sample.addProperty("reacquisition", preActionAimReacquisitions); sample.add("driftedHit", hitDetails());
                aimSteps.add(sample); aimed = false; aimTicks = stableAimTicks = quietAimFrames = 0;
                lastAimCamera = null; lastAimFrame = -1; return;
            }
            if (requestActiveNativeOption(subject) || requestActiveReload(subject) || requestActiveEjection(subject) || requestActiveChunkReload(subject) || requestActiveLevelReopen(subject)) return;
            // Native creative container return can fill the empty main-hand inventory slot.
            // Only this explicit fixture option removes that recorded bottle between pours;
            // the natural two-use control retains ordinary main-hand priority unchanged.
            if (packetMode && subject.action.equals("potion") && subject.hand == InteractionHand.OFF_HAND
                    && !subject.name.startsWith("potion-natural-")
                    && marker.has("rearmPotionOffhand") && marker.get("rearmPotionOffhand").getAsBoolean()
                    && potionUseAge(subject.potionUses, age + 1) && !mc.player.getMainHandItem().isEmpty()) {
                if (!mc.player.getMainHandItem().is(Items.GLASS_BOTTLE) || mc.player.getMainHandItem().getCount() != 1
                        || !mc.player.getOffhandItem().is(Items.POTION))
                    throw new IllegalStateException("Unexpected inventory before explicit offhand potion fixture setup");
                if (++rearmTicks > 40) throw new IllegalStateException("Offhand potion inventory setup did not synchronize");
                if (rearmAge != age + 1) {
                    rearmAge = age + 1; pendingResumeAge = age;
                    var expected = mc.player.getOffhandItem().copy();
                    var row = new JsonObject(); row.addProperty("subject", subject.name); row.addProperty("nextUseAge", rearmAge);
                    row.addProperty("mainBefore", mc.player.getMainHandItem().toString());
                    row.addProperty("offhandBefore", expected.toString()); row.addProperty("serverCompleted", false);
                    inventorySetups.add(row);
                    pending = onServer(() -> {
                        var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                        if (player == null || !player.isCreative() || !player.getMainHandItem().is(Items.GLASS_BOTTLE)
                                || player.getMainHandItem().getCount() != 1 || !ItemStack.matches(player.getOffhandItem(), expected))
                            throw new IllegalStateException("Server inventory differs before explicit potion fixture setup");
                        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                        player.inventoryMenu.broadcastChanges(); row.addProperty("serverCompleted", true);
                    });
                }
                return;
            }
            if (rearmAge == age + 1 && !inventorySetups.isEmpty())
                inventorySetups.get(inventorySetups.size() - 1).getAsJsonObject().addProperty("clientMainEmptyBeforeUse", mc.player.getMainHandItem().isEmpty());
            if (magmaHeatCase() && age == 29) {
                if (magmaHeatPrimedOrdinal != index) {
                    magmaHeatPrimedOrdinal = index; magmaHeatReadyTicks = 0; pendingResumeAge = age;
                    pending = onServer(() -> {
                        var world = mc.getSingleplayerServer().overworld(); var pos = target(subject);
                        var support = world.getBlockState(pos.below());
                        var expectedCold = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(subject.block)).defaultBlockState();
                        if (subject.initialWaterLevel > 0) expectedCold = expectedCold.setValue(BlockStateProperties.LEVEL_CAULDRON, subject.initialWaterLevel);
                        if (!support.is(Blocks.STONE) || world.getBlockEntity(pos.below()) != null
                                || world.getBlockState(pos) != expectedCold || world.getBlockEntity(pos) != null
                                || !Blocks.MAGMA_BLOCK.defaultBlockState().is(nativeCauldronHeatTag()))
                            throw new IllegalStateException("Cold magma fixture changed before the declared native action; no heat placed");
                        var stage = new JsonObject(); stage.addProperty("caseOrdinal", index);
                        stage.addProperty("phase", "beforeUse"); stage.addProperty("supportBefore", support.toString());
                        stage.addProperty("magmaInNativeHeatTag", true); nativeMagmaHeatStages.add(stage);
                        world.setBlock(pos.below(), Blocks.MAGMA_BLOCK.defaultBlockState(), 3);
                        stage.addProperty("supportAfter", world.getBlockState(pos.below()).toString());
                        stage.addProperty("nativeStateAfterHeatBeforeUse", world.getBlockState(pos).toString());
                        stage.addProperty("route", "Native heat-source block before original Use; native onPlace/neighbor calculation owns boiling. Baseline stayed cold because native Subtle magma smoke is enabled.");
                    });
                    return;
                }
                if (!mc.level.getBlockState(target(subject).below()).is(Blocks.MAGMA_BLOCK)) {
                    if (++magmaHeatReadyTicks > 40) throw new IllegalStateException("Native client magma support did not arrive before Use");
                    return;
                }
            }
            age++;
            if ((age == 30 || contactReview && subject.action.equals("potion") && potionUseAge(subject.potionUses, age))
                    && !subject.action.equals("none")) {
                acted = true;
                var hit = requireHit(subject);
                var method = Minecraft.class.getDeclaredMethod("startUseItem"); method.setAccessible(true);
                if (currentPacketCase != null) currentPacketCase.addProperty("actionStarted", true);
                method.invoke(mc);
                var row = new JsonObject(); row.addProperty("subject", subject.name);
                row.addProperty("age", age); row.addProperty("view", subject.view.name());
                row.addProperty("route", "native startUseItem with actual camera hitResult");
                row.addProperty("face", hit.getDirection().toString()); row.addProperty("hit", hit.getLocation().toString());
                row.addProperty("hitType", hit.getType().name());
                row.addProperty("clientGameTime", mc.level.getGameTime()); actions.add(row);
            }
            if (age >= 52) {
                if (outcomeAuthorityOrdinal != index) {
                    outcomeAuthorityOrdinal = index; pendingResumeAge = age;
                    var sample = new JsonObject(); sample.addProperty("caseOrdinal", index);
                    sample.addProperty("boundary", "Read-only authority before post-action mesh/oracle checks; no action acceptance inferred");
                    sample.addProperty("clientState", mc.level.getBlockState(target(subject)).toString());
                    sample.addProperty("clientInventory", mc.player.getInventory().save(new net.minecraft.nbt.ListTag()).toString());
                    authorityObservations.add(sample);
                    pending = onServer(() -> {
                        var actor = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                        if (actor == null) throw new IllegalStateException("Missing authority observation actor");
                        var level = actor.serverLevel();
                        sample.addProperty("serverState", level.getBlockState(target(subject)).toString());
                        sample.addProperty("serverInventory", actor.getInventory().save(new net.minecraft.nbt.ListTag()).toString());
                        sample.addProperty("serverSelected", actor.getInventory().selected);
                        sample.addProperty("serverGameMode", actor.gameMode.getGameModeForPlayer().getName());
                        if (subject.action.equals("disc")) {
                            if (!(level.getBlockEntity(target(subject)) instanceof net.minecraft.world.level.block.entity.JukeboxBlockEntity jukebox))
                                throw new IllegalStateException("Missing native jukebox authority tile");
                            sample.addProperty("serverNativeRecord", jukebox.getTheItem().isEmpty() ? "empty"
                                    : jukebox.getTheItem().save(level.registryAccess()).toString());
                        } else sample.add("serverNativeFluid", nativeSoftFluid(level, target(subject)));
                        sample.addProperty("serverCompleted", true);
                    });
                    return;
                }
                if (fixtureFault("observer_error")) throw new IllegalStateException("Deliberate packet observer error before outcome measurements");
                if (observesSettledContact() && !hasSettledContactFrame()) {
                    if (age > 210) throw new IllegalStateException("Native Moves/Touch contact ownership did not settle within 180 post-action ticks; preserve original action frames and native state");
                    return;
                }
                verifyNativeArmMesh(subject);
                verifyContactFrame(subject);
                verifyNativeHeldItems(subject);
                verifyNativeJukebox(subject);
                try { validateAction(subject); }
                catch (IllegalStateException failure) {
                    if (!packetMode || outcomes.isEmpty() || outcomes.get(outcomes.size() - 1).getAsJsonObject().get("accepted").getAsBoolean()) throw failure;
                    report.addProperty(fixtureFault("empty_hand") ? "fixtureNegative" : "productFailure", true);
                }
                if (packetMode || marker.has("cauldronWaterBatch") && marker.get("cauldronWaterBatch").getAsBoolean()) {
                    var expectedState = mc.level.getBlockState(target(subject));
                    var expectedHeatSupport = magmaHeatCase() || coldDyeCase() ? mc.level.getBlockState(target(subject).below()) : null;
                    var outcome = outcomes.get(outcomes.size() - 1).getAsJsonObject();
                    pending = onServer(() -> {
                        var actual = mc.getSingleplayerServer().overworld().getBlockState(target(subject));
                        outcome.addProperty("serverFinalState", actual.toString());
                        outcome.addProperty("clientServerStateMatch", actual == expectedState);
                        boolean fluidEqual = true;
                        JsonObject serverFluid = null;
                        if (outcome.has("nativeFluid")) {
                            serverFluid = nativeSoftFluid(mc.getSingleplayerServer().overworld(), target(subject));
                            outcome.add("serverNativeFluid", serverFluid);
                            fluidEqual = outcome.get("nativeFluid").equals(serverFluid);
                            outcome.addProperty("clientServerFluidMatch", fluidEqual);
                        }
                        if (currentPacketCase != null) {
                            var checks = new JsonObject(); checks.addProperty("nativeAction", outcome.get("accepted").getAsBoolean());
                            checks.addProperty("clientServerState", actual == expectedState); currentPacketCase.add("checks", checks);
                            if (magmaHeatCase()) {
                                boolean material = hostCase().has("nativeMaterialHeat");
                                var clientBoiling = nativeBoilingProperty(expectedState); var serverBoiling = nativeBoilingProperty(actual);
                                boolean heatMatches = (material ? materialHeatOutcome(subject, expectedState, outcome.getAsJsonObject("nativeFluid"))
                                        && materialHeatOutcome(subject, actual, serverFluid)
                                        : nativeBoilingWater(expectedState) && nativeBoilingWater(actual))
                                        && expectedHeatSupport.is(Blocks.MAGMA_BLOCK)
                                        && mc.getSingleplayerServer().overworld().getBlockState(target(subject).below()) == expectedHeatSupport;
                                String check = material ? "nativeHeatMaterialOutcome" : "nativeMagmaBoiling";
                                outcome.addProperty(check, heatMatches);
                                outcome.add("clientBoilingProperty", clientBoiling == null ? com.google.gson.JsonNull.INSTANCE : new com.google.gson.JsonPrimitive(clientBoiling));
                                outcome.add("serverBoilingProperty", serverBoiling == null ? com.google.gson.JsonNull.INSTANCE : new com.google.gson.JsonPrimitive(serverBoiling));
                                outcome.addProperty("expectedBoiling", !material || outcome.has("nativeFluid")
                                        && nativeBoilingPolicy(outcome.getAsJsonObject("nativeFluid")));
                                outcome.addProperty("clientHeatSupport", expectedHeatSupport.toString());
                                outcome.addProperty("serverHeatSupport", mc.getSingleplayerServer().overworld().getBlockState(target(subject).below()).toString());
                                checks.addProperty(check, heatMatches);
                                if (!heatMatches) report.addProperty("productFailure", true);
                            }
                            if (coldDyeCase()) {
                                boolean coldMatches = expectedHeatSupport.is(Blocks.STONE)
                                        && !expectedHeatSupport.is(nativeCauldronHeatTag())
                                        && mc.getSingleplayerServer().overworld().getBlockState(target(subject).below()) == expectedHeatSupport
                                        && !nativeBoilingPolicy(outcome.getAsJsonObject("nativeFluid")) && !nativeBoilingPolicy(serverFluid)
                                        && Boolean.FALSE.equals(nativeBoilingProperty(expectedState)) && Boolean.FALSE.equals(nativeBoilingProperty(actual));
                                outcome.addProperty("nativeColdDyeOutcome", coldMatches);
                                checks.addProperty("nativeColdDyeOutcome", coldMatches);
                                if (!coldMatches) report.addProperty("productFailure", true);
                            }
                            if (marker.has("contactFrameEvidence") && marker.get("contactFrameEvidence").getAsBoolean())
                                checks.addProperty(staticContactCase() ? "staticContactFrameJoin" : "contactFrameJoin", true); // Verified before this outcome task.
                            if (observesSettledContact()) checks.addProperty("settledNativeContactFrame", true);
                            if (hostCase().has("reloadDuringEffect")) checks.addProperty("activeResourceReload",
                                    resourceStages.asList().stream().map(com.google.gson.JsonElement::getAsJsonObject)
                                            .anyMatch(stage -> stage.has("caseOrdinal") && stage.get("caseOrdinal").getAsInt() == index
                                                    && stage.has("completed") && stage.get("completed").getAsBoolean()
                                                    && stage.has("passed") && stage.get("passed").getAsBoolean()));
                            if (hostCase().has("disableNativeOptionDuringEffect")) {
                                checks.addProperty("nativeOptionWithdrawal", optionStage != null && optionStage.has("withdrawalPassed")
                                        && optionStage.get("withdrawalPassed").getAsBoolean());
                                checks.addProperty("nativeOptionRestored", optionStage != null && optionStage.has("restored")
                                        && optionStage.get("restored").getAsBoolean());
                            }
                            if (hostCase().has("gameMode")) {
                                var actor = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                                if (actor == null) throw new IllegalStateException("Missing Survival custody actor");
                                var inventory = actor.getInventory().save(new net.minecraft.nbt.ListTag());
                                outcome.addProperty("serverAfterInventory", inventory.toString());
                                outcome.addProperty("serverGameMode", actor.gameMode.getGameModeForPlayer().getName());
                                outcome.addProperty("serverSelected", actor.getInventory().selected);
                                var expected = subject.action.equals("water") ? new ItemStack(Items.BUCKET) : ItemStack.EMPTY;
                                boolean custody = actor.gameMode.getGameModeForPlayer() == GameType.SURVIVAL
                                        && actor.getInventory().selected == 0 && mc.gameMode.getPlayerMode() == GameType.SURVIVAL
                                        && mc.player.getInventory().selected == 0;
                                for (int slot = 0; slot < actor.getInventory().getContainerSize(); slot++)
                                    custody &= ItemStack.matches(actor.getInventory().getItem(slot), slot == 0 ? expected : ItemStack.EMPTY);
                                if (subject.action.equals("dye_water")) {
                                    // The last dye has no remainder. Verify the actual synced client
                                    // inventory too; never restore an item before measuring it.
                                    for (int slot = 0; slot < mc.player.getInventory().getContainerSize(); slot++)
                                        custody &= mc.player.getInventory().getItem(slot).isEmpty();
                                    outcome.addProperty("clientAfterInventory", mc.player.getInventory().save(new net.minecraft.nbt.ListTag()).toString());
                                }
                                if (subject.action.equals("disc")) custody &= mc.getSingleplayerServer().overworld().getBlockEntity(target(subject))
                                        instanceof net.minecraft.world.level.block.entity.JukeboxBlockEntity tile
                                        && ItemStack.matches(tile.getTheItem(), held(subject));
                                outcome.addProperty("survivalCustody", custody); checks.addProperty("survivalCustody", custody);
                                if (!custody) report.addProperty("productFailure", true);
                            }
                            if (hostCase().has("reopenWorldDuringEffect")) {
                                checks.addProperty("nativeLevelWithdrawal", levelStage != null && levelStage.has("withdrawn")
                                        && levelStage.get("withdrawn").getAsBoolean());
                                checks.addProperty("nativeSavedRejoin", levelStage != null && levelStage.has("restored")
                                        && levelStage.get("restored").getAsBoolean());
                            }
                            if (hostCase().has("reloadChunkDuringEffect")) {
                                checks.addProperty("chunkWithdrawal", chunkStage != null && chunkStage.has("withdrawn")
                                        && chunkStage.get("withdrawn").getAsBoolean());
                                checks.addProperty("nativeChunkRestore", chunkStage != null && chunkStage.has("restored")
                                        && chunkStage.get("restored").getAsBoolean());
                                if (subject.view == CameraType.THIRD_PERSON_BACK)
                                    checks.addProperty("nativeTouchChunkWithdrawal", chunkStage != null
                                            && chunkStage.has("nativeTouchWithdrawalPassed")
                                            && chunkStage.get("nativeTouchWithdrawalPassed").getAsBoolean());
                            }
                            if (hostCase().has("ejectDuringEffect")) {
                                checks.addProperty("activeSourceWithdrawal", ejectionRow != null
                                        && ejectionRow.has("completed") && ejectionRow.get("completed").getAsBoolean()
                                        && !ejectionRow.getAsJsonObject("oldAfterWithdrawal").get("valid").getAsBoolean());
                                checks.addProperty("ejectedDiscCustody", ejectionRow != null
                                        && ejectionRow.has("spawnedDiscMatches") && ejectionRow.get("spawnedDiscMatches").getAsBoolean());
                            }
                            if (outcome.has("nativeFluid")) checks.addProperty("clientServerFluid", fluidEqual);
                            if (actual != expectedState || !fluidEqual) report.addProperty("productFailure", true);
                        }
                        if (!packetMode && actual != expectedState) throw new IllegalStateException("Native server/client state mismatch: " + subject.name);
                    });
                }
                if (packetMode) { resetAfterCase = true; cleanReady = false; }
                else index++;
                positioned = false; age = 0;
            }
        } catch (Throwable error) { finish(error); }
    }

    private BlockHitResult requireHit(Subject subject) {
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK
                || !hit.getBlockPos().equals(target(subject)))
            throw new IllegalStateException("Native camera ray missed review subject: " + subject.name + " / " + hitDetails());
        return hit;
    }

    private static double nativeFwaNow() throws ReflectiveOperationException {
        double now = ((Number) Class.forName("fr.madu59.fwa.FancyWorldAnimationsClient").getMethod("getPartialTick").invoke(null)).doubleValue();
        if (!Double.isFinite(now)) throw new IllegalStateException("Nonfinite native FWA clock observation");
        return now;
    }

    private static JsonObject animationState(Object animation, double now) throws ReflectiveOperationException {
        var row = new JsonObject(); row.addProperty("present", animation != null);
        if (animation == null) return row;
        var type = animation.getClass(); row.addProperty("class", type.getName());
        row.addProperty("identity", System.identityHashCode(animation));
        double progress = ((Number) type.getMethod("getProgress", double.class).invoke(animation, now)).doubleValue();
        if (!Double.isFinite(progress)) throw new IllegalStateException("Nonfinite observed native effect progress");
        row.addProperty("progress", progress);
        row.addProperty("finished", (Boolean) type.getMethod("isFinished", double.class).invoke(animation, now));
        row.addProperty("forRemoval", (Boolean) type.getMethod("isForRemoval").invoke(animation));
        try { row.addProperty("valid", (Boolean) type.getMethod("valid").invoke(animation)); }
        catch (NoSuchMethodException nativeFallback) { row.addProperty("validAvailable", false); }
        return row;
    }

    private boolean requestActiveReload(Subject subject) throws Exception {
        if (!packetMode || !hostCase().has("reloadDuringEffect") || !acted || activeReloadCases.contains(index)) return false;
        var rendered = images.asList().stream().map(com.google.gson.JsonElement::getAsJsonObject)
                .filter(image -> image.get("caseOrdinal").getAsInt() == index && image.get("actionIssued").getAsBoolean()
                        && image.has("fwaPreparedThisFrame") && image.get("fwaPreparedThisFrame").getAsBoolean()).toList();
        var animation = nativeFwaAnimation(target(subject));
        double now = nativeFwaNow();
        var before = animationState(animation, now);
        boolean activeNow = before.get("present").getAsBoolean() && before.has("valid") && before.get("valid").getAsBoolean()
                && !before.get("forRemoval").getAsBoolean() && !before.get("finished").getAsBoolean()
                && before.get("progress").getAsDouble() > 0 && before.get("progress").getAsDouble() < 1;
        if (rendered.isEmpty() || !activeNow) {
            if (age >= 50) throw new IllegalStateException("No rendered active native effect available for requested reload: " + subject.name);
            return false;
        }
        var row = new JsonObject(); row.addProperty("caseOrdinal", index); row.addProperty("subject", subject.name);
        row.addProperty("route", "Original Minecraft.reloadResourcePacks after an observed native render and active native object; no clock or resource selection change");
        row.addProperty("beforeNativeNow", now); row.add("beforeAnimation", before);
        row.addProperty("afterObservedFrameOrdinal", rendered.getLast().get("frameOrdinal").getAsLong());
        row.addProperty("beforeResourceRevision", design.inherent.skyweavecompat.client.ClientResourceRevision.revision());
        row.addProperty("beforeBlockState", mc.level.getBlockState(target(subject)).toString());
        var selected = new JsonArray(); mc.getResourcePackRepository().getSelectedIds().forEach(selected::add);
        row.add("beforeSelectedPacks", selected); row.addProperty("completed", false);
        resourceStages.add(row); pendingResourceStage = row; pendingReloadAnimation = animation;
        activeReloadCases.add(index); pendingResumeAge = age;
        pending = mc.reloadResourcePacks();
        return true;
    }

    /** Hold only the observer age until the selected lifecycle operation has an actual native render. */
    private boolean awaitingActiveRender() {
        return packetMode && hostRequest != null && index < scene.size() && age == 31
                && (ejectionPhase == 0 && hostCase().has("ejectDuringEffect")
                    || chunkPhase == 0 && hostCase().has("reloadChunkDuringEffect")
                    || levelPhase == 0 && hostCase().has("reopenWorldDuringEffect")
                    || optionPhase == 0 && hostCase().has("disableNativeOptionDuringEffect"));
    }

    private static Object nativeOption(String name) throws ReflectiveOperationException {
        return Class.forName("fr.madu59.fwa.config.SettingsManager").getField(name).get(null);
    }

    private static JsonObject nativeOptions() throws ReflectiveOperationException {
        var row = new JsonObject();
        for (String name : List.of("MOD_TOGGLE", "CAULDRON_STATE", "JUKEBOX_STATE")) {
            var option = nativeOption(name); var state = new JsonObject();
            state.addProperty("raw", (Boolean) option.getClass().getMethod("getTrueValue").invoke(option));
            state.addProperty("effective", (Boolean) option.getClass().getMethod("getValue").invoke(option));
            row.add(name, state);
        }
        return row;
    }

    /** Explicit API queries: not a scheduled particle callback or GPU bounds/visibility measurement. */
    private JsonObject disabledOptionFallback(Subject subject) throws Exception {
        var row = new JsonObject(); boolean passed;
        if (subject.action.equals("water")) {
            var state = mc.level.getBlockState(target(subject));
            double nativeHeight = ((design.inherent.skyweavecompat.mixin.client.fwa.CauldronHeightAccess) state.getBlock()).skyweave$contentHeight(state);
            double returned = design.inherent.skyweavecompat.client.fwa.CauldronAnimation.particleHeight(mc.level, target(subject), nativeHeight);
            row.addProperty("nativeHeight", nativeHeight); row.addProperty("returnedParticleHeight", returned);
            passed = Double.isFinite(nativeHeight) && nativeHeight > 0 && returned == nativeHeight;
        } else {
            var tile = (net.minecraft.world.level.block.entity.JukeboxBlockEntity) mc.level.getBlockEntity(target(subject));
            var caller = new net.minecraft.world.phys.AABB(target(subject)).inflate(.125);
            double lift = design.inherent.skyweavecompat.client.fwa.JukeboxAnimation.liftFor(tile);
            var bounds = design.inherent.skyweavecompat.client.fwa.JukeboxAnimation.boundsFor(tile, caller);
            row.addProperty("returnedLift", lift); row.addProperty("callerBoundsIdentityRetained", bounds == caller);
            passed = lift == 0 && bounds == caller;
        }
        boolean cancelled = (Boolean) Class.forName("fr.madu59.fwa.FancyWorldAnimationsClient")
                .getMethod("shouldCancelBlockRendering", BlockPos.class).invoke(null, target(subject));
        row.addProperty("nativeOriginalBlockCancelled", cancelled); passed &= !cancelled;
        row.addProperty("passed", passed); return row;
    }

    private boolean requestActiveNativeOption(Subject subject) throws Exception {
        if (!packetMode || !hostCase().has("disableNativeOptionDuringEffect") || !acted || age < 31 || optionPhase == 2) return false;
        String name = hostCase().get("disableNativeOptionDuringEffect").getAsString();
        if (optionPhase == 0) {
            var rendered = images.asList().stream().map(com.google.gson.JsonElement::getAsJsonObject)
                    .filter(image -> image.get("caseOrdinal").getAsInt() == index && image.get("age").getAsInt() > 30
                            && image.get("actionIssued").getAsBoolean() && image.get("fwaPreparedThisFrame").getAsBoolean()).toList();
            if (rendered.isEmpty()) {
                if (++optionWaitTicks > 10) throw new IllegalStateException("No actual active native render before option withdrawal");
                return true; // Only the observer age waits; native time continues.
            }
            var before = animationState(nativeFwaAnimation(target(subject)), nativeFwaNow());
            if (!before.has("valid") || !before.get("valid").getAsBoolean() || before.get("forRemoval").getAsBoolean()
                    || before.get("finished").getAsBoolean() || before.get("progress").getAsDouble() <= 0
                    || before.get("progress").getAsDouble() >= 1)
                throw new IllegalStateException("No active native object before option withdrawal");
            var settings = nativeOptions();
            for (var entry : settings.entrySet())
                if (!entry.getValue().getAsJsonObject().get("raw").getAsBoolean()
                        || !entry.getValue().getAsJsonObject().get("effective").getAsBoolean())
                    throw new IllegalStateException("Unexpected native option prestate");
            optionStage = new JsonObject(); optionStage.addProperty("caseOrdinal", index); optionStage.addProperty("option", name);
            optionStage.addProperty("route", "Original Option.setToNextValue, including native reload callback; no config save, clock or pose writes");
            optionStage.add("beforeOptions", settings); optionStage.add("beforeAnimation", before);
            optionStages.add(optionStage);
            var option = nativeOption(name); option.getClass().getMethod("setToNextValue").invoke(option); optionPhase = 1;
            optionStage.add("disabledOptions", nativeOptions());
            optionStage.add("disabledApiQueries", disabledOptionFallback(subject));
        }
        if (age < 50) return false;
        var disabledImages = images.asList().stream().map(com.google.gson.JsonElement::getAsJsonObject)
                .filter(image -> image.get("caseOrdinal").getAsInt() == index && image.get("age").getAsInt() > 31).toList();
        boolean disabled = !nativeOptions().getAsJsonObject(name).get("raw").getAsBoolean()
                && !disabledImages.isEmpty()
                && disabledImages.stream().allMatch(image -> image.getAsJsonArray("submittedFwaQuads").isEmpty())
                && optionStage.getAsJsonObject("disabledApiQueries").get("passed").getAsBoolean();
        optionStage.addProperty("disabledImageCount", disabledImages.size()); optionStage.addProperty("withdrawalPassed", disabled);
        restoreNativeOption();
        if (!disabled) report.addProperty("productFailure", true);
        return false;
    }

    private void restoreNativeOption() throws Exception {
        if (optionPhase != 1 || optionStage == null) return;
        String name = optionStage.get("option").getAsString(); var option = nativeOption(name);
        if (!Boolean.FALSE.equals(option.getClass().getMethod("getTrueValue").invoke(option)))
            throw new IllegalStateException("Native option drift; do not cycle an unknown state");
        option.getClass().getMethod("setToNextValue").invoke(option);
        var restored = nativeOptions(); optionStage.add("restoredOptions", restored);
        boolean matches = restored.equals(optionStage.get("beforeOptions")); optionStage.addProperty("restored", matches);
        if (!matches) throw new IllegalStateException("Native option restoration differs from exact prestate");
        optionPhase = 2;
    }

    private boolean requestActiveEjection(Subject subject) throws Exception {
        if (!packetMode || !hostCase().has("ejectDuringEffect") || !acted || age < 31 || ejectionPhase == 4) return false;
        var pos = target(subject);
        if (ejectionPhase == 0) {
            var rendered = images.asList().stream().map(com.google.gson.JsonElement::getAsJsonObject)
                    .filter(image -> image.get("caseOrdinal").getAsInt() == index && image.get("age").getAsInt() > 30
                            && image.get("actionIssued").getAsBoolean() && image.get("fwaPreparedThisFrame").getAsBoolean()).toList();
            if (rendered.isEmpty()) {
                if (++ejectionWaitTicks > 10) throw new IllegalStateException("No actual insertion render within bounded ejection readiness");
                return true; // Freeze only this observer's age, never the native animation clock.
            }
            ejectionOldAnimation = nativeFwaAnimation(pos);
            var before = animationState(ejectionOldAnimation, nativeFwaNow());
            if (!before.has("valid") || !before.get("valid").getAsBoolean() || before.get("forRemoval").getAsBoolean()
                    || before.get("finished").getAsBoolean() || before.get("progress").getAsDouble() <= 0
                    || before.get("progress").getAsDouble() >= 1)
                throw new IllegalStateException("No active native insertion available for ejection");
            var tile = (net.minecraft.world.level.block.entity.JukeboxBlockEntity) mc.level.getBlockEntity(pos);
            ejectionStack = tile.getTheItem().copy();
            if (!ItemStack.matches(ejectionStack, held(subject))) throw new IllegalStateException("Unexpected disc before ejection");
            ejectionRow = new JsonObject(); ejectionRow.addProperty("caseOrdinal", index);
            ejectionRow.addProperty("subject", subject.name); ejectionRow.addProperty("completed", false);
            ejectionRow.add("beforeAnimation", before); ejectionRow.addProperty("source", ejectionStack.save(mc.level.registryAccess()).toString());
            ejectionRow.addProperty("route", "Second original Minecraft.startUseItem with actual camera hit; native JukeboxBlock ejection; UUID-scoped fixture drop custody");
            jukeboxEjections.add(ejectionRow); ejectionPhase = 1; ejectionWaitTicks = 0; pendingResumeAge = age;
            pending = onServer(() -> {
                var world = mc.getSingleplayerServer().overworld();
                var actor = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                var serverTile = world.getBlockEntity(pos);
                if (actor == null || !actor.isCreative() || discInventoryCount(actor) != 1
                        || !(serverTile instanceof net.minecraft.world.level.block.entity.JukeboxBlockEntity jukebox)
                        || !ItemStack.matches(jukebox.getTheItem(), ejectionStack)
                        || !world.getBlockState(pos).getValue(BlockStateProperties.HAS_RECORD)
                        || !world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                                new net.minecraft.world.phys.AABB(pos).inflate(4)).isEmpty())
                    throw new IllegalStateException("Active ejection server prestate/custody refused");
                ejectionRow.addProperty("serverInventoryBefore", 1); ejectionRow.addProperty("serverRecordBefore", 1);
            });
            return true;
        }
        if (ejectionPhase == 1) {
            int delay = ((Number) readField(Minecraft.class, mc, "rightClickDelay")).intValue();
            if (delay > 0) {
                if (++ejectionWaitTicks > 10) throw new IllegalStateException("Native Use cooldown did not settle before ejection");
                return true;
            }
            ejectionRow.addProperty("nativeUseCooldown", delay); ejectionWaitTicks = 0;
            var now = nativeFwaNow(); var active = animationState(ejectionOldAnimation, now);
            ejectionRow.addProperty("useNativeNow", now); ejectionRow.add("atSecondUse", active);
            if (!active.get("valid").getAsBoolean() || active.get("finished").getAsBoolean()
                    || active.get("forRemoval").getAsBoolean() || active.get("progress").getAsDouble() >= 1)
                throw new IllegalStateException("Insertion ceased to be active before actual ejection Use");
            var hit = requireHit(subject);
            var method = Minecraft.class.getDeclaredMethod("startUseItem"); method.setAccessible(true); method.invoke(mc);
            var action = new JsonObject(); action.addProperty("subject", subject.name); action.addProperty("age", age);
            action.addProperty("route", "Native second startUseItem ejection with actual camera hitResult");
            action.addProperty("face", hit.getDirection().name()); action.addProperty("hit", hit.getLocation().toString());
            action.addProperty("clientGameTime", mc.level.getGameTime()); actions.add(action);
            ejectionPhase = 2; return true;
        }
        if (ejectionPhase == 2) {
            if (++ejectionWaitTicks > 40) throw new IllegalStateException("Native ejection did not synchronize within 40 ticks");
            if (!mc.level.getBlockState(pos).is(Blocks.JUKEBOX)
                    || mc.level.getBlockState(pos).getValue(BlockStateProperties.HAS_RECORD)) return true;
            var tile = (net.minecraft.world.level.block.entity.JukeboxBlockEntity) mc.level.getBlockEntity(pos);
            if (tile == null) throw new IllegalStateException("Unoccupied jukebox has no native client tile");
            // An absent RecordItem tag does not clear vanilla's cached item field; record it, never rewrite it.
            ejectionRow.addProperty("clientNativeCachedItem", tile.getTheItem().toString());
            ejectionRow.addProperty("clientNativeCachedItemEmpty", tile.getTheItem().isEmpty());
            double now = nativeFwaNow();
            var old = animationState(ejectionOldAnimation, now);
            ejectionRow.addProperty("withdrawalNativeNow", now); ejectionRow.add("oldAfterWithdrawal", old);
            ejectionRow.add("currentAfterWithdrawal", animationState(nativeFwaAnimation(pos), now));
            ejectionRow.addProperty("decodedSourceAbsent", design.inherent.skyweavecompat.client.fwa.JukeboxTransitions.source(pos) == null);
            if (old.get("valid").getAsBoolean() || !ejectionRow.get("decodedSourceAbsent").getAsBoolean())
                throw new IllegalStateException("Withdrawn record retained a valid managed source");
            ejectionPhase = 3; pendingResumeAge = age;
            pending = onServer(() -> {
                var world = mc.getSingleplayerServer().overworld();
                var actor = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                var drops = world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        new net.minecraft.world.phys.AABB(pos).inflate(4));
                if (actor == null || discInventoryCount(actor) != 1 || drops.size() != 1
                        || !ItemStack.matches(drops.getFirst().getItem(), ejectionStack)
                        || !((net.minecraft.world.level.block.entity.JukeboxBlockEntity) world.getBlockEntity(pos)).getTheItem().isEmpty())
                    throw new IllegalStateException("Native ejection did not yield exactly one matching disc plus original creative held disc");
                var drop = drops.getFirst(); ejectedDisc = drop.getUUID();
                ejectionRow.addProperty("spawnedDiscUUID", ejectedDisc.toString());
                ejectionRow.addProperty("spawnedDiscPosition", drop.position().toString());
                ejectionRow.addProperty("spawnedDiscMatches", true); ejectionRow.addProperty("serverInventoryAfter", 1);
            });
            return true;
        }
        ejectionRow.addProperty("completed", true); ejectionPhase = 4; return false;
    }

    private int discInventoryCount(net.minecraft.world.entity.player.Player actor) {
        int count = 0;
        for (int slot = 0; slot < actor.getInventory().getContainerSize(); slot++) {
            var stack = actor.getInventory().getItem(slot);
            if (ItemStack.isSameItemSameComponents(stack, ejectionStack)) count = Math.addExact(count, stack.getCount());
            else if (!stack.isEmpty()) throw new IllegalStateException("Unexpected inventory item in ejection custody");
        }
        return count;
    }

    /** Runs on the owning server before ordinary fixture inventory reset. No radius-based drop deletion. */
    private void retireEjectedDisc(Subject subject) {
        var world = mc.getSingleplayerServer().overworld();
        var actor = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
        if (ejectedDisc == null || actor == null || ejectionPhase != 4 || !world.hasChunkAt(target(subject)))
            throw new IllegalStateException("Missing completed ejection custody at teardown");
        var entity = world.getEntity(ejectedDisc); int inventory = discInventoryCount(actor);
        ejectionRow.addProperty("teardownInventoryCount", inventory);
        ejectionRow.addProperty("trackedEntityPresent", entity != null);
        if (entity != null) {
            if (!(entity instanceof net.minecraft.world.entity.item.ItemEntity drop) || !drop.isAlive()
                    || !ItemStack.matches(drop.getItem(), ejectionStack) || inventory != 1)
                throw new IllegalStateException("Tracked disc identity/content or inventory drifted before teardown");
            ejectionRow.addProperty("teardownTrackedPosition", entity.position().toString()); entity.discard();
            if (entity.isAlive()) throw new IllegalStateException("Owned ejected disc remains live after discard");
            ejectionRow.addProperty("settlement", "Exactly tracked native disc retired; creative source disc then removed by fixture inventory reset");
        } else {
            if (inventory != 2) throw new IllegalStateException("Tracked disc absent without full two-disc inventory custody");
            ejectionRow.addProperty("settlement", "Tracked disc absent and two matching discs observed in native inventory; pickup inferred, event writer not observed");
        }
        ejectionRow.addProperty("custodySettled", true);
    }

    private boolean actualChunkLoaded(BlockPos pos) {
        return mc.level.getChunkSource().getChunk(pos.getX() >> 4, pos.getZ() >> 4,
                net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false) != null;
    }

    /** Arranged native server packets exercise cache withdrawal/decoding, not natural tracking-distance or remote acceptance. */
    private boolean requestActiveChunkReload(Subject subject) throws Exception {
        if (!packetMode || !hostCase().has("reloadChunkDuringEffect") || !acted || age < 31 || chunkPhase == 4) return false;
        var pos = target(subject); var chunk = new net.minecraft.world.level.ChunkPos(pos);
        if (chunkPhase == 0) {
            var rendered = images.asList().stream().map(com.google.gson.JsonElement::getAsJsonObject)
                    .filter(image -> image.get("caseOrdinal").getAsInt() == index && image.get("age").getAsInt() > 30
                            && image.get("actionIssued").getAsBoolean() && image.get("fwaPreparedThisFrame").getAsBoolean()
                            && (subject.action.equals("disc") ? image.get("nativeJukeboxRendererCalls").getAsInt() > 0
                                    : !image.getAsJsonArray("submittedFwaQuads").isEmpty())).toList();
            if (rendered.isEmpty()) {
                if (++chunkWaitTicks > 10) throw new IllegalStateException("No actual active target render before chunk withdrawal");
                return true;
            }
            chunkOldAnimation = nativeFwaAnimation(pos);
            double now = nativeFwaNow(); var before = animationState(chunkOldAnimation, now);
            if (!before.has("valid") || !before.get("valid").getAsBoolean() || before.get("forRemoval").getAsBoolean()
                    || before.get("finished").getAsBoolean() || before.get("progress").getAsDouble() <= 0
                    || before.get("progress").getAsDouble() >= 1 || !actualChunkLoaded(pos)
                    || new net.minecraft.world.level.ChunkPos(mc.player.blockPosition()).equals(chunk))
                throw new IllegalStateException("Native active chunk prestate or actor-outside-chunk guard refused");
            chunkBeforeLevel = mc.level; chunkBeforeState = mc.level.getBlockState(pos);
            chunkStage = new JsonObject(); chunkStage.addProperty("caseOrdinal", index); chunkStage.addProperty("subject", subject.name);
            chunkStage.addProperty("chunk", chunk.toString()); chunkStage.addProperty("beforeNativeNow", now);
            chunkStage.addProperty("route", "Integrated server sends original ForgetLevelChunk then current loaded LevelChunkWithLight; native client handlers/cache/BE decoder only");
            chunkStage.add("beforeAnimation", before); chunkStage.addProperty("beforeState", chunkBeforeState.toString());
            chunkStage.addProperty("levelIdentity", System.identityHashCode(mc.level));
            chunkStage.addProperty("beforeResourceRevision", design.inherent.skyweavecompat.client.ClientResourceRevision.revision());
            chunkStages.add(chunkStage); chunkPhase = 1; chunkWaitTicks = 0; pendingResumeAge = age;
            pending = onServer(() -> {
                var world = mc.getSingleplayerServer().overworld();
                var actor = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                if (actor == null || actor.serverLevel() != world || new net.minecraft.world.level.ChunkPos(actor.blockPosition()).equals(chunk)
                        || world.getChunkSource().getChunk(chunk.x, chunk.z, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false) == null
                        || world.getBlockState(pos) != chunkBeforeState)
                    throw new IllegalStateException("Server chunk forget prestate refused; no native packet sent");
                if (subject.action.equals("disc") && (!(world.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.JukeboxBlockEntity tile)
                        || !ItemStack.matches(tile.getTheItem(), held(subject))))
                    throw new IllegalStateException("Server disc source changed before chunk forget");
                actor.connection.send(new net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket(chunk));
                chunkStage.addProperty("forgetPacketSent", true);
            });
            return true;
        }
        if (chunkPhase == 1) {
            if (++chunkWaitTicks > 40) throw new IllegalStateException(chunkStage.has("nativeTouchWhileChunkAbsent")
                    ? "Target chunk is absent but native Touch consumer withdrawal was not established within 40 ticks"
                    : "Native client chunk never became absent after forget packet");
            if (actualChunkLoaded(pos)) return true;
            var now = nativeFwaNow(); var old = animationState(chunkOldAnimation, now);
            chunkStage.addProperty("absentNativeNow", now); chunkStage.add("oldWhileChunkAbsent", old);
            if (marker.has("nativeTouchEvidence") && marker.get("nativeTouchEvidence").getAsBoolean()) {
                var touch = nativeTouchSnapshot();
                chunkStage.add("nativeTouchLastWhileAbsent", touch);
                if (!chunkStage.has("nativeTouchWhileChunkAbsent")) chunkStage.add("nativeTouchWhileChunkAbsent", touch);
                if (subject.view == CameraType.THIRD_PERSON_BACK) {
                    boolean expired = !touch.get("freshStatePresent").getAsBoolean()
                            && !touch.get("blockUseFreshStatePresent").getAsBoolean();
                    if (expired) {
                        // Both original 200 ms freshness APIs report no current consumer.
                        // No new arm capture can be demanded from a renderer that is absent.
                        chunkStage.addProperty("nativeTouchWithdrawalRoute", "NO_FRESH_RUNTIME_OR_BLOCKUSE_CONTEXT");
                        chunkStage.addProperty("nativeTouchWithdrawalPassed", true);
                    } else {
                        // The first absence sample can still describe the preceding render. Wait for
                        // the original native arm-capture boundary to advance before judging reach.
                        if (!touch.get("freshStatePresent").getAsBoolean() || touch.get("nativePaused").getAsBoolean()
                                || !touch.get("freshFramePresent").getAsBoolean()
                                || !touch.has("nativeCapturedFrame") || !Float.isFinite(touch.get("nativeCapturedFrame").getAsFloat()))
                            return true;
                        if (!chunkStage.has("nativeTouchCaptureBaseline")) {
                            chunkStage.add("nativeTouchCaptureBaseline", touch); return true;
                        }
                        var initial = chunkStage.getAsJsonObject("nativeTouchCaptureBaseline");
                        if (touch.get("nativeCapturedFrame").getAsFloat() == initial.get("nativeCapturedFrame").getAsFloat())
                            return true;
                        chunkStage.add("nativeTouchAfterFreshCaptureWhileAbsent", touch);
                        for (var entry : touch.getAsJsonArray("nativeBlockUseStates")) {
                            var state = entry.getAsJsonObject();
                            if (state.has("nativeGroundReach") && state.get("nativeGroundReach").getAsBoolean())
                                throw new IllegalStateException("Fresh native capture still requests ground reach while the target chunk is absent");
                        }
                        // Native LowReach may fade from its prior pose; never clear or zero it.
                        chunkStage.addProperty("nativeTouchWithdrawalRoute", "FRESH_NATIVE_CAPTURE_WITHOUT_GROUND_REACH");
                        chunkStage.addProperty("nativeTouchWithdrawalPassed", true);
                    }
                }
            }
            var current = nativeFwaAnimation(pos); chunkStage.add("currentWhileChunkAbsent", animationState(current, now));
            if (old.get("valid").getAsBoolean() || old.get("progress").getAsDouble() >= 1
                    || current != null || !actualChunkLoaded(mc.player.blockPosition()))
                throw new IllegalStateException("Absent target chunk retained managed presentation or also withdrew actor's chunk");
            chunkStage.addProperty("withdrawn", true); chunkPhase = 2; chunkWaitTicks = 0; pendingResumeAge = age;
            pending = onServer(() -> {
                var world = mc.getSingleplayerServer().overworld();
                var actor = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                var loaded = world.getChunkSource().getChunk(chunk.x, chunk.z, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false);
                if (actor == null || actor.serverLevel() != world || !(loaded instanceof net.minecraft.world.level.chunk.LevelChunk actual)
                        || world.getBlockState(pos) != chunkBeforeState)
                    throw new IllegalStateException("Original server chunk unavailable or changed; refuse synthetic restoration");
                var tile = world.getBlockEntity(pos);
                if (subject.action.equals("disc")) {
                    if (!(tile instanceof net.minecraft.world.level.block.entity.JukeboxBlockEntity jukebox)
                            || !ItemStack.matches(jukebox.getTheItem(), held(subject)))
                        throw new IllegalStateException("Authoritative disc changed before native chunk payload creation");
                    chunkStage.addProperty("serverUpdateTag", tile.getUpdateTag(world.registryAccess()).toString());
                }
                actor.connection.send(new net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket(actual, world.getLightEngine(), null, null));
                chunkStage.addProperty("restorePacketSent", true);
            });
            return true;
        }
        if (++chunkWaitTicks > 80) throw new IllegalStateException("Native chunk payload/source did not restore within 80 ticks: " + chunkStage);
        if (!actualChunkLoaded(pos) || mc.level.getBlockState(pos) != chunkBeforeState) return true;
        var current = nativeFwaAnimation(pos);
        if (subject.action.equals("disc")) {
            var source = design.inherent.skyweavecompat.client.fwa.JukeboxTransitions.source(pos);
            if (source == null || !ItemStack.matches(source.stack(), held(subject)) || current == null) return true;
            var decoded = animationState(current, nativeFwaNow());
            if (!decoded.has("valid")) throw new IllegalStateException("Decoded native jukebox has an unsupported presentation owner: " + decoded);
            if (!decoded.get("valid").getAsBoolean()) return true;
            chunkStage.addProperty("decodedNativeDisc", source.stack().save(mc.level.registryAccess()).toString());
        }
        if (current == chunkOldAnimation || mc.level != chunkBeforeLevel
                || design.inherent.skyweavecompat.client.ClientResourceRevision.revision() != chunkStage.get("beforeResourceRevision").getAsLong()
                || !actualChunkLoaded(mc.player.blockPosition()))
            throw new IllegalStateException("Chunk restoration reused old active object or changed level/resource/actor context");
        double now = nativeFwaNow(); chunkStage.addProperty("restoredNativeNow", now);
        chunkStage.add("oldAfterRestore", animationState(chunkOldAnimation, now));
        chunkStage.add("currentAfterRestore", animationState(current, now));
        chunkStage.addProperty("restoredState", mc.level.getBlockState(pos).toString());
        chunkStage.addProperty("oldStillCurrent", false); chunkStage.addProperty("restored", true);
        chunkPhase = 4; return false;
    }

    private boolean requestActiveLevelReopen(Subject subject) throws Exception {
        if (!packetMode || !hostCase().has("reopenWorldDuringEffect") || !acted || age < 31 || levelPhase == 7) return false;
        if (levelPhase == 6) {
            if (!levelStage.has("serverSavedStateMatches") || !levelStage.get("serverSavedStateMatches").getAsBoolean())
                throw new IllegalStateException("Saved-world server validation did not complete");
            levelStage.addProperty("reaimedWithActualNativeRay", nativeHit(subject));
            requireHit(subject); levelStage.addProperty("restored", true); levelPhase = 7; return false;
        }
        if (levelPhase == 1) {
            levelPhase = 2; levelWaitTicks = 0; mc.pauseGame(false); return true;
        }
        if (levelPhase != 0) return true;
        var rendered = images.asList().stream().map(com.google.gson.JsonElement::getAsJsonObject)
                .filter(image -> image.get("caseOrdinal").getAsInt() == index && image.get("age").getAsInt() > 30
                        && image.get("actionIssued").getAsBoolean() && image.get("fwaPreparedThisFrame").getAsBoolean()
                        && (subject.action.equals("disc") ? image.get("nativeJukeboxRendererCalls").getAsInt() > 0
                                : !image.getAsJsonArray("submittedFwaQuads").isEmpty())).toList();
        if (rendered.isEmpty()) {
            if (++levelWaitTicks > 10) throw new IllegalStateException("No actual active render before saved-world lifecycle");
            return true;
        }
        levelOldAnimation = nativeFwaAnimation(target(subject));
        double now = nativeFwaNow(); var before = animationState(levelOldAnimation, now);
        if (!before.has("valid") || !before.get("valid").getAsBoolean() || before.get("forRemoval").getAsBoolean()
                || before.get("finished").getAsBoolean() || before.get("progress").getAsDouble() <= 0 || before.get("progress").getAsDouble() >= 1)
            throw new IllegalStateException("No native active managed presentation before saved rejoin");
        levelOldLevel = mc.level; levelOldServer = mc.getSingleplayerServer(); levelActor = mc.player.getUUID();
        levelBeforeState = mc.level.getBlockState(target(subject));
        levelStage = new JsonObject(); levelStage.addProperty("caseOrdinal", index); levelStage.addProperty("subject", subject.name);
        levelStage.addProperty("route", "Native PauseScreen disconnect button (ClientLevel.disconnect before Minecraft.disconnect), then native openWorld on the same owned saved world; no source/pose/clock clearing");
        levelStage.addProperty("beforeNativeNow", now); levelStage.add("beforeAnimation", before);
        levelStage.addProperty("oldLevelIdentity", System.identityHashCode(levelOldLevel));
        levelStage.addProperty("oldServerIdentity", System.identityHashCode(levelOldServer));
        levelStage.addProperty("actorUUID", levelActor.toString()); levelStage.addProperty("beforeState", levelBeforeState.toString());
        levelStage.addProperty("beforeResourceRevision", design.inherent.skyweavecompat.client.ClientResourceRevision.revision());
        var packs = new JsonArray(); mc.getResourcePackRepository().getSelectedIds().forEach(packs::add); levelStage.add("beforeSelectedPacks", packs);
        levelStage.add("beforeSettings", report.getAsJsonObject("effectiveSettings").deepCopy()); levelStages.add(levelStage);
        levelPhase = 1; levelWaitTicks = 0; pendingResumeAge = age;
        pending = onServer(() -> {
            var actor = levelOldServer.getPlayerList().getPlayer(levelActor); var world = levelOldServer.overworld();
            if (actor == null || !actor.isCreative() || actor.serverLevel() != world || world.getBlockState(target(subject)) != levelBeforeState
                    || !ItemStack.matches(actor.getItemInHand(subject.hand), held(subject)))
                throw new IllegalStateException("Authoritative pre-save actor/station/held state differs");
            if (subject.action.equals("disc") && (!(world.getBlockEntity(target(subject)) instanceof net.minecraft.world.level.block.entity.JukeboxBlockEntity tile)
                    || !ItemStack.matches(tile.getTheItem(), held(subject))))
                throw new IllegalStateException("Native record differs before saving");
            levelBeforeInventory = actor.getInventory().save(new net.minecraft.nbt.ListTag()).copy();
            levelStage.addProperty("serverBeforeInventory", levelBeforeInventory.toString());
            levelStage.addProperty("serverBeforeSelectedSlot", actor.getInventory().selected);
        });
        return true;
    }

    /** The native disconnect handler runs nested ticks while waiting for server shutdown; never reenter this driver there. */
    private boolean driveLevelReopen() throws Exception {
        if (levelPhase < 2 || levelPhase >= 6) return false;
        var subject = scene.get(index); var pos = target(subject);
        if (levelPhase == 2) {
            if (++levelWaitTicks > 60) throw new IllegalStateException("Native PauseScreen disconnect entry did not become ready");
            if (!(mc.screen instanceof net.minecraft.client.gui.screens.PauseScreen) || mc.getOverlay() != null) return true;
            var button = readField(net.minecraft.client.gui.screens.PauseScreen.class, mc.screen, "disconnectButton");
            if (!(button instanceof net.minecraft.client.gui.components.Button disconnect) || !disconnect.active || !disconnect.visible) return true;
            var now = nativeFwaNow(); var active = animationState(levelOldAnimation, now);
            levelStage.addProperty("disconnectNativeNow", now); levelStage.add("atDisconnect", active);
            if (!active.get("valid").getAsBoolean() || active.get("finished").getAsBoolean() || active.get("progress").getAsDouble() >= 1)
                throw new IllegalStateException("Native presentation ceased being active before disconnect");
            levelStage.addProperty("disconnectScreenClass", mc.screen.getClass().getName());
            levelStage.addProperty("disconnectButtonMessage", disconnect.getMessage().getString());
            levelPhase = 3; levelTeardownBusy = true;
            try { disconnect.onPress(); } finally { levelTeardownBusy = false; }
            levelStage.addProperty("nativeDisconnectReturned", true); levelPhase = 4; levelWaitTicks = 0; return true;
        }
        if (levelPhase == 4) {
            if (++levelWaitTicks > 60) throw new IllegalStateException("Native disconnect did not reach the empty Title context");
            if (!(mc.screen instanceof TitleScreen) || mc.getOverlay() != null) return true;
            boolean oldValid = (Boolean) levelOldAnimation.getClass().getMethod("valid").invoke(levelOldAnimation);
            levelStage.addProperty("oldValidAtTitle", oldValid);
            levelStage.addProperty("oldServerShutdown", levelOldServer.isShutdown());
            levelStage.addProperty("currentAnimationPresentAtTitle", nativeFwaAnimation(pos) != null);
            for (var type : List.of("CauldronTransitions", "JukeboxTransitions")) {
                var clazz = Class.forName("design.inherent.skyweavecompat.client.fwa." + type);
                var pendingMap = (java.util.Map<?, ?>) readField(clazz, null, "PENDING");
                boolean ownerAbsent = readField(clazz, null, "owner") == null;
                levelStage.addProperty(type + "PendingAtTitle", pendingMap.size());
                levelStage.addProperty(type + "OwnerAbsentAtTitle", ownerAbsent);
                if (!pendingMap.isEmpty() || !ownerAbsent) throw new IllegalStateException("Owned presentation pending/context survived native level unload: " + type);
            }
            if (mc.level != null || mc.player != null || mc.getSingleplayerServer() != null || !levelOldServer.isShutdown()
                    || oldValid || nativeFwaAnimation(pos) != null)
                throw new IllegalStateException("Native disconnect retained a live level/managed presentation");
            levelStage.addProperty("withdrawn", true); admitPacketWorld(); levelPhase = 5; levelWaitTicks = 0;
            mc.createWorldOpenFlows().openWorld(PACKET_WORLD, () -> { levelOpenReturned = true; mc.setScreen(new TitleScreen()); });
            return true;
        }
        if (++levelWaitTicks > 1200 || levelOpenReturned) throw new IllegalStateException("Native saved-world opening failed or exceeded its readiness bound: " + levelStage);
        if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null || mc.screen != null || mc.getOverlay() != null) return true;
        if (mc.level == levelOldLevel || mc.getSingleplayerServer() == levelOldServer || !mc.player.getUUID().equals(levelActor))
            throw new IllegalStateException("Rejoin did not create distinct native level/server with the owned actor");
        if (!actualChunkLoaded(pos) || mc.level.getBlockState(pos) != levelBeforeState) return true;
        var current = nativeFwaAnimation(pos);
        if (subject.action.equals("disc")) {
            var source = design.inherent.skyweavecompat.client.fwa.JukeboxTransitions.source(pos);
            if (source == null || !ItemStack.matches(source.stack(), held(subject)) || current == null) return true;
            var decoded = animationState(current, nativeFwaNow());
            if (!decoded.has("valid")) throw new IllegalStateException("Saved native jukebox has an unsupported presentation owner: " + decoded);
            if (!decoded.get("valid").getAsBoolean()) return true;
            levelStage.addProperty("decodedSavedDisc", source.stack().save(mc.level.registryAccess()).toString());
        }
        boolean oldValid = (Boolean) levelOldAnimation.getClass().getMethod("valid").invoke(levelOldAnimation);
        if (current == levelOldAnimation || oldValid || mc.options.getCameraType() != subject.view)
            throw new IllegalStateException("Saved rejoin reused old valid presentation or changed camera mode");
        var packs = new JsonArray(); mc.getResourcePackRepository().getSelectedIds().forEach(packs::add);
        levelStage.add("afterSelectedPacks", packs); inspectSettings(); levelStage.add("afterSettings", report.getAsJsonObject("effectiveSettings").deepCopy());
        if (!packs.equals(levelStage.getAsJsonArray("beforeSelectedPacks"))
                || !levelStage.get("beforeSettings").equals(levelStage.get("afterSettings")))
            throw new IllegalStateException("Saved rejoin changed selected resources or effective adapters");
        levelStage.addProperty("newLevelIdentity", System.identityHashCode(mc.level));
        levelStage.addProperty("newServerIdentity", System.identityHashCode(mc.getSingleplayerServer()));
        levelStage.addProperty("afterResourceRevision", design.inherent.skyweavecompat.client.ClientResourceRevision.revision());
        double now = nativeFwaNow(); levelStage.addProperty("rejoinedNativeNow", now);
        levelStage.add("oldAfterRejoin", animationState(levelOldAnimation, now)); levelStage.add("currentAfterRejoin", animationState(current, now));
        levelStage.addProperty("rejoinedState", mc.level.getBlockState(pos).toString());
        levelPhase = 6; pendingResumeAge = age;
        pending = onServer(() -> {
            var server = mc.getSingleplayerServer(); var actor = server.getPlayerList().getPlayer(levelActor); var world = server.overworld();
            if (actor == null || !actor.isCreative() || actor.serverLevel() != world || world.getBlockState(pos) != levelBeforeState
                    || !ItemStack.matches(actor.getItemInHand(subject.hand), held(subject))
                    || actor.getInventory().selected != levelStage.get("serverBeforeSelectedSlot").getAsInt())
                throw new IllegalStateException("Saved authoritative actor/station/held state changed on native rejoin");
            var inventory = actor.getInventory().save(new net.minecraft.nbt.ListTag());
            levelStage.addProperty("serverAfterInventory", inventory.toString());
            if (!inventory.equals(levelBeforeInventory))
                throw new IllegalStateException("Native saved inventory differs on rejoin");
            if (subject.action.equals("disc") && (!(world.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.JukeboxBlockEntity tile)
                    || !ItemStack.matches(tile.getTheItem(), held(subject))))
                throw new IllegalStateException("Native saved authoritative record differs");
            levelStage.addProperty("serverSavedStateMatches", true);
        });
        aimed = false; aimTicks = stableAimTicks = quietAimFrames = 0; lastAimFrame = -1; lastAimCamera = null; freeAim = false;
        return true;
    }

    private boolean nativeHit(Subject subject) {
        return mc.hitResult instanceof BlockHitResult hit && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
                && hit.getBlockPos().equals(target(subject));
    }

    private JsonObject hitDetails() {
        var row = new JsonObject();
        if (mc.hitResult == null) { row.addProperty("type", "null"); return row; }
        row.addProperty("type", mc.hitResult.getType().name()); row.addProperty("point", mc.hitResult.getLocation().toString());
        if (mc.hitResult instanceof BlockHitResult hit) { row.addProperty("block", hit.getBlockPos().toShortString()); row.addProperty("face", hit.getDirection().name()); }
        return row;
    }

    private Class<?> movesCamera() throws ReflectiveOperationException {
        if (movesCamera == null) {
            var mod = net.neoforged.fml.ModList.get().getModContainerById("punchy_moves").orElseThrow();
            String version = mod.getModInfo().getVersion().toString();
            if (!List.of("1.0.9b", "1.1").contains(version)) throw new IllegalStateException("Unsupported review camera provider: " + version);
            movesCamera = Class.forName("punchymoves.client.camera.ShoulderCameraController");
            if (movesCamera.getMethod("turnFreeCamera", double.class, double.class).getReturnType() != boolean.class
                    || movesCamera.getMethod("freeCameraYaw").getReturnType() != float.class
                    || movesCamera.getMethod("freeCameraPitch").getReturnType() != float.class)
                throw new IllegalStateException("Review camera API differs from its admitted contract");
            report.addProperty("nativeCameraProvider", version);
        }
        return movesCamera;
    }

    private boolean turnNativeCamera(double dx, double dy) throws ReflectiveOperationException {
        return (boolean) movesCamera().getMethod("turnFreeCamera", double.class, double.class).invoke(null, dx, dy);
    }

    private float inputYaw() throws ReflectiveOperationException {
        return freeAim ? (float) movesCamera().getMethod("freeCameraYaw").invoke(null) : mc.player.getYRot();
    }

    private float inputPitch() throws ReflectiveOperationException {
        return freeAim ? (float) movesCamera().getMethod("freeCameraPitch").invoke(null) : mc.player.getXRot();
    }

    private CompletableFuture<Void> onServer(ThrowingRunnable action) {
        return CompletableFuture.runAsync(() -> {
            try { authorized(); action.run(); } catch (Exception error) { throw new IllegalStateException(error); }
        }, mc.getSingleplayerServer());
    }

    private void place() {
        if (packetMode && marker.has("preservePacketInventory") && marker.get("preservePacketInventory").getAsBoolean()) {
            var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
            if (player == null || player.containerMenu != player.inventoryMenu || !player.containerMenu.getCarried().isEmpty() || player.isUsingItem())
                throw new IllegalStateException("Cannot borrow packet actor custody with active menu/cursor/use");
            var inventory = player.getInventory().save(new net.minecraft.nbt.ListTag());
            var snapshot = new net.minecraft.nbt.CompoundTag(); snapshot.put("Inventory", inventory.copy());
            snapshot.putInt("SelectedItemSlot", player.getInventory().selected); snapshot.putUUID("Actor", player.getUUID());
            try { Files.writeString(outputRoot.resolve("packet-inventory-before.snbt"), snapshot.toString(), java.nio.file.StandardOpenOption.CREATE_NEW); }
            catch (java.io.IOException error) { throw new IllegalStateException("Cannot preserve packet custody; no inventory change", error); }
            packetInventoryBefore = inventory.copy(); packetSelectedBefore = player.getInventory().selected;
            report.addProperty("packetInventoryBefore", snapshot.toString());
            player.getInventory().clearContent(); player.getInventory().selected = 0; player.inventoryMenu.broadcastChanges();
        }
        var world = mc.getSingleplayerServer().overworld();
        world.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, mc.getSingleplayerServer());
        world.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, mc.getSingleplayerServer());
        world.setDayTime(6000); world.setWeatherParameters(6000, 0, false, false);
        int maxX = Math.max(35, scene.stream().mapToInt(Subject::x).max().orElse(0) + 5);
        int maxZ = Math.max(25, scene.stream().mapToInt(Subject::z).max().orElse(0) + 5);
        boolean retainHeatedSupport = packetMode && hostRequest.getAsJsonObject("plan").getAsJsonArray("cases").get(0)
                .getAsJsonObject().has("resumeHeatedLava62");
        for (int x = -5; x <= maxX; x++) for (int z = -8; z <= maxZ; z++)
            if (!retainHeatedSupport || x != 0 || z != 9)
                world.setBlock(new BlockPos(x, floor, z), Blocks.STONE.defaultBlockState(), 3);
        for (var subject : scene) {
            if (subject.name.equals("portal-activation")) continue;
            // The guarded per-case reset owns packet station preparation. Preplacing
            // stations would mutate prior state before recovery admission and emit
            // unrelated ambient effects during other cases.
            if (packetMode) continue;
            var block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(subject.block)).orElseThrow();
            var state = block.defaultBlockState(); var pos = position(subject);
            if (subject.initialWaterLevel > 0) state = state.setValue(BlockStateProperties.LEVEL_CAULDRON, subject.initialWaterLevel);
            if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
            world.setBlock(pos, state, 3);
            if (block instanceof DoorBlock) world.setBlock(pos.above(), state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), 3);
            recordSubject(world, subject, pos);
        }
        var portal = scene.stream().filter(subject -> subject.name.equals("portal-activation")).findFirst();
        if (portal.isEmpty()) return;
        var center = position(portal.orElseThrow());
        for (int i = -1; i <= 1; i++) {
            portalFrame(world, center.offset(i, 0, -2), Direction.SOUTH, i != 0);
            portalFrame(world, center.offset(i, 0, 2), Direction.NORTH, true);
            portalFrame(world, center.offset(-2, 0, i), Direction.EAST, true);
            portalFrame(world, center.offset(2, 0, i), Direction.WEST, true);
        }
        // The final action targets the north-middle ring frame, not a decorative center frame.
        world.setBlock(center, Blocks.AIR.defaultBlockState(), 3);
        recordSubject(world, portal.orElseThrow(), center.offset(0, 0, -2));
    }

    private void recordSubject(net.minecraft.server.level.ServerLevel world, Subject subject, BlockPos pos) {
        var state = world.getBlockState(pos); var row = new JsonObject();
        row.addProperty("subject", subject.name); row.addProperty("id", BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        row.addProperty("blockClass", state.getBlock().getClass().getName()); row.addProperty("initialState", state.toString());
        var tile = world.getBlockEntity(pos); row.addProperty("blockEntityClass", tile == null ? "none" : tile.getClass().getName());
        row.addProperty("action", subject.action); subjects.add(row);
        row.addProperty("view", subject.view.name());
        row.addProperty("initialWaterLevel", subject.initialWaterLevel);
        row.addProperty("configuredActionHand", subject.hand.name());
        if (subject.action.equals("potion")) row.addProperty("expectedPotionLevel", subject.name.startsWith("potion-natural-2-") ? 0 : contactReview ? subject.potionUses : 1);
    }

    private static void portalFrame(net.minecraft.server.level.ServerLevel world, BlockPos pos, Direction facing, boolean eye) {
        world.setBlock(pos, Blocks.END_PORTAL_FRAME.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing)
                .setValue(BlockStateProperties.EYE, eye), 3);
    }

    private ItemStack held(Subject subject) {
        var result = switch (subject.action) {
            case "eye" -> new ItemStack(Items.ENDER_EYE);
            case "disc" -> new ItemStack(Items.MUSIC_DISC_11);
            case "water" -> new ItemStack(subject.initialWaterLevel > 0 ? Items.GLASS_BOTTLE : Items.WATER_BUCKET);
            case "lava_fill" -> new ItemStack(Items.LAVA_BUCKET);
            case "snow_fill" -> new ItemStack(Items.POWDER_SNOW_BUCKET);
            case "lava_drain", "snow_drain" -> new ItemStack(Items.BUCKET);
            case "milk_fill" -> new ItemStack(Items.MILK_BUCKET);
            case "dye_water" -> new ItemStack(Items.RED_DYE);
            case "potion" -> {
                var stack = new ItemStack(Items.POTION); stack.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.HEALING)); yield stack;
            }
            default -> ItemStack.EMPTY;
        };
        if (packetMode && hostRequest != null && subject.action.equals("disc") && hostCase().has("namedDisc"))
            result.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("P1 named disc"));
        return result;
    }

    private GameType packetGameMode() {
        return packetMode && hostRequest != null && hostCase().has("gameMode") ? GameType.SURVIVAL : GameType.CREATIVE;
    }

    private void verifyNativeArmMesh(Subject subject) {
        if (marker.has("cauldronHandMeshEvidence") && marker.get("cauldronHandMeshEvidence").getAsBoolean()
                && subject.view == CameraType.THIRD_PERSON_BACK) {
            if (meshObservationFailure != null) throw new IllegalStateException(meshObservationFailure);
            if (nativeArmMeshes.asList().stream().noneMatch(row -> row.getAsJsonObject().get("caseOrdinal").getAsInt() == index))
                throw new IllegalStateException("Missing actual third-person arm mesh consumer");
        }
    }

    private static void requireContactBasis(JsonObject basis) {
        var values = basis.getAsJsonArray("callerPose");
        if (values == null || values.size() != 16) throw new IllegalStateException("Missing native caller matrix");
        float[] matrix = new float[16];
        for (int i = 0; i < 16; i++) {
            if (!values.get(i).isJsonPrimitive() || !values.get(i).getAsJsonPrimitive().isNumber()
                    || !Float.isFinite(matrix[i] = values.get(i).getAsFloat()))
                throw new IllegalStateException("Unsupported native caller matrix value");
        }
        float determinant = new org.joml.Matrix4f().set(matrix).determinant();
        if (!Float.isFinite(determinant) || Math.abs(determinant) < 1e-8f
                || Math.abs(matrix[3]) > 1e-6f || Math.abs(matrix[7]) > 1e-6f
                || Math.abs(matrix[11]) > 1e-6f || Math.abs(matrix[15] - 1) > 1e-6f)
            throw new IllegalStateException("Native caller is not an invertible affine world basis");
    }

    private boolean staticMeshEvidence() { return marker.has("staticCauldronMeshEvidence") && marker.get("staticCauldronMeshEvidence").getAsBoolean(); }
    private boolean staticContactCase() { return packetMode && hostCase().has("contactSurface") && hostCase().get("contactSurface").getAsString().equals("static"); }

    private void verifyContactFrame(Subject subject) {
        if (!marker.has("contactFrameEvidence") || !marker.get("contactFrameEvidence").getAsBoolean()) return;
        if (subject.view != CameraType.THIRD_PERSON_BACK) throw new IllegalStateException("Contact frame packet requires an actual third-person arm consumer");
        if (staticContactCase()) { verifyStaticContactFrame(subject); return; }
        boolean joined = false;
        for (var value : nativeArmMeshes) {
            var mesh = value.getAsJsonObject();
            if (mesh.get("caseOrdinal").getAsInt() != index || mesh.get("age").getAsInt() <= 30) continue;
            var basis = mesh.getAsJsonObject("nativeDispatcherBasis");
            if (basis == null || !basis.get("originalDispatcherReturned").getAsBoolean() || !basis.get("actorCameraArgumentsMatch").getAsBoolean())
                throw new IllegalStateException("Native dispatcher world/camera basis did not qualify");
            requireContactBasis(basis);
            for (var image : images) {
                var row = image.getAsJsonObject();
                if (row.get("caseOrdinal").getAsInt() == index && row.get("frameOrdinal").getAsLong() == mesh.get("frameOrdinal").getAsLong()
                        && row.has("nativeFwaCallerBasis") && !row.getAsJsonArray("submittedFwaQuads").isEmpty()) {
                    var fwaBasis = row.getAsJsonObject("nativeFwaCallerBasis"); requireContactBasis(fwaBasis);
                    if (fwaBasis.get("shadow").getAsBoolean() || fwaBasis.get("frameOrdinal").getAsLong() != mesh.get("frameOrdinal").getAsLong())
                        throw new IllegalStateException("FWA caller belongs to another render pass/frame");
                    joined |= row.getAsJsonArray("submittedFwaQuads").asList().stream()
                            .map(com.google.gson.JsonElement::getAsJsonObject)
                            .anyMatch(quad -> quad.has("managedSurfaceQuad") && quad.get("managedSurfaceQuad").getAsBoolean()
                                    && quad.get("nativeFace").getAsString().equals("UP"));
                }
            }
        }
        if (!joined) throw new IllegalStateException("No actual same-frame native arm/root/FWA caller/managed-surface-quad observation; contact geometry is unavailable");
    }

    private boolean observesSettledContact() {
        return packetMode && hostRequest != null && index < scene.size() && hostCase().has("observeSettledContact");
    }

    private boolean contactSampleAge() {
        return List.of(26, 32, 36, 42).contains(age)
                || observesSettledContact() && List.of(56, 76, 116, 196).contains(age);
    }

    /** A measured native ownership boundary, not a hand-to-surface distance or fitting verdict. */
    private boolean hasSettledContactFrame() {
        for (var item : nativeArmMeshes) {
            var arm = item.getAsJsonObject();
            if (arm.get("caseOrdinal").getAsInt() != index || arm.get("age").getAsInt() < 56) continue;
            var touch = arm.getAsJsonObject("nativeTouch");
            var subject = scene.get(index);
            boolean right = (mc.player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT) == (subject.hand == InteractionHand.MAIN_HAND);
            if (!touch.get("freshIdentityStillMatches").getAsBoolean() || touch.get("nativePaused").getAsBoolean()
                    || !touch.has("nativeMovesProtectedArmMask")
                    || (touch.get("nativeMovesProtectedArmMask").getAsInt() & (right ? 2 : 1)) != 0) continue;
            boolean hover = touch.getAsJsonArray("nativeBlockUseStates").asList().stream().map(com.google.gson.JsonElement::getAsJsonObject)
                    .anyMatch(b -> b.get("positionMatchesStation").getAsBoolean() && b.get("nativeShown").getAsBoolean()
                            && !b.get("gesturePresent").getAsBoolean() && b.get("nativeRight").getAsBoolean() == right
                            && b.has("nativeGripCoordinates") && b.getAsJsonObject("nativeGripCoordinates").get("sameFreshRuntimeFrame").getAsBoolean());
            boolean owner = touch.getAsJsonArray("nativeArmOwners").asList().stream().map(com.google.gson.JsonElement::getAsJsonObject)
                    .anyMatch(a -> a.get("effector").getAsString().equals(right ? "RIGHT_ARM" : "LEFT_ARM")
                            && a.get("ownerPresent").getAsBoolean() && a.get("owner").getAsString().equals("BlockUse")
                            && a.get("weight").getAsFloat() > 0.99f && a.get("nativeSlotPresent").getAsBoolean()
                            && !a.get("nativeReleasing").getAsBoolean() && a.get("nativePoseHandoff").getAsDouble() <= 0);
            boolean image = images.asList().stream().map(com.google.gson.JsonElement::getAsJsonObject)
                    .anyMatch(i -> i.get("caseOrdinal").getAsInt() == index && i.get("frameOrdinal").getAsLong() == arm.get("frameOrdinal").getAsLong());
            if (hover && owner && image && arm.get("rendererReturned").getAsBoolean()) return true;
        }
        return false;
    }

    private void verifyStaticContactFrame(Subject subject) {
        var compiles = StaticCauldronMeshTrace.snapshot(); boolean joined = false;
        for (var value : nativeArmMeshes) {
            var mesh = value.getAsJsonObject();
            if (mesh.get("caseOrdinal").getAsInt() != index || mesh.get("age").getAsInt() <= 30) continue;
            var basis = mesh.getAsJsonObject("nativeDispatcherBasis"); requireContactBasis(basis);
            if (!basis.get("originalDispatcherReturned").getAsBoolean() || !basis.get("actorCameraArgumentsMatch").getAsBoolean())
                throw new IllegalStateException("Static contact native actor/camera basis did not qualify");
            var touch = mesh.getAsJsonObject("nativeTouch");
            boolean expectedRight = (mc.player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT) == (subject.hand == InteractionHand.MAIN_HAND);
            boolean nativeHover = touch.getAsJsonArray("nativeBlockUseStates").asList().stream().map(com.google.gson.JsonElement::getAsJsonObject)
                    .anyMatch(x -> x.get("positionMatchesStation").getAsBoolean() && x.get("nativeShown").getAsBoolean()
                            && !x.get("gesturePresent").getAsBoolean() && x.get("nativeRight").getAsBoolean() == expectedRight);
            if (!nativeHover) continue;
            for (var image : images) {
                var row = image.getAsJsonObject();
                if (row.get("caseOrdinal").getAsInt() != index || row.get("frameOrdinal").getAsLong() != mesh.get("frameOrdinal").getAsLong()) continue;
                if (!row.getAsJsonArray("submittedFwaQuads").isEmpty())
                    throw new IllegalStateException("Same-height dye unexpectedly submitted a managed height animation");
                var cpu = row.getAsJsonObject("cauldronTintEvidence");
                if (!cpu.get("snapshotStatus").getAsString().equals("READY")) continue;
                for (var q : cpu.getAsJsonArray("originalModelQuads")) {
                    var quad = q.getAsJsonObject();
                    if (!quad.get("face").getAsString().equals("UP") || !quad.has("semanticSurface") || !quad.get("semanticSurface").getAsBoolean()) continue;
                    for (var pass : compiles) {
                        var compile = pass.getAsJsonObject();
                        if (compile.get("caseOrdinal").getAsInt() != index || !compile.get("state").getAsString().equals(row.get("state").getAsString())
                                || !compile.get("originalRenderModelReturned").getAsBoolean()
                                || !row.getAsJsonArray("staticNativeMeshCompileIds").contains(compile.get("compileId"))) continue;
                        for (var submission : compile.getAsJsonArray("submissions")) {
                            var actual = submission.getAsJsonObject();
                            if (actual.get("originalPushReturned").getAsBoolean() && actual.has("decodedWorldPositions")
                                    && actual.get("sprite").getAsString().equals(quad.get("sprite").getAsString())
                                    && matchingStaticVertices(quad.getAsJsonArray("localVertices"), actual.getAsJsonArray("decodedWorldPositions"), target(subject))) joined = true;
                        }
                    }
                }
            }
        }
        if (!joined) throw new IllegalStateException("No joined native static surface buffer/CPU model/actor frame/expected native dye hover; static contact observation unavailable");
    }

    private static boolean matchingStaticVertices(JsonArray local, JsonArray world, BlockPos pos) {
        if (local.size() != 4 || world.size() != 4) return false;
        int[] offset = {pos.getX(), pos.getY(), pos.getZ()};
        boolean[] used = new boolean[4];
        for (var item : local) {
            boolean found = false;
            for (int candidate = 0; candidate < 4; candidate++) {
                if (used[candidate]) continue;
                boolean equal = true;
                for (int axis = 0; axis < 3; axis++) equal &= Math.abs(item.getAsJsonArray().get(axis).getAsDouble() + offset[axis]
                        - world.get(candidate).getAsJsonArray().get(axis).getAsDouble()) <= 32.0 / 1048576 + 2e-6;
                if (equal) { used[candidate] = true; found = true; break; }
            }
            if (!found) return false;
        }
        return true;
    }

    private void verifyNativeHeldItems(Subject subject) {
        if (!marker.has("heldItemMeshEvidence") || !marker.get("heldItemMeshEvidence").getAsBoolean()
                || subject.view != CameraType.THIRD_PERSON_BACK || fixtureFault("empty_hand")) return;
        var rows = heldItemMeshes.asList().stream().map(com.google.gson.JsonElement::getAsJsonObject)
                .filter(row -> row.get("caseOrdinal").getAsInt() == index).toList();
        if (rows.isEmpty()) throw new IllegalStateException("Missing actual held-item layer consumer");
        for (var row : rows) {
            if (!row.get("nativeItemLayerReturned").getAsBoolean() || !row.get("handOperationObserved").getAsBoolean()
                    || !row.getAsJsonObject("actualArmMesh").get("actorModelFrameMatches").getAsBoolean()
                    || row.getAsJsonObject("actualArmMesh").getAsJsonArray("completedArmCubeConsumersBeforeItem").isEmpty()
                    || meshIntegrityFailure(row.get("actualArmMesh"))
                    || row.has("nativeEncodedSubmissionsTruncated") || !row.has("nativeEncodedSubmissions")
                    || row.getAsJsonArray("nativeEncodedSubmissions").isEmpty()
                    || meshIntegrityFailure(row.get("nativeEncodedSubmissions")))
                throw new IllegalStateException("Held-item native consumer missing, partial, nonfinite, or unsupported");
            for (var value : row.getAsJsonArray("nativeEncodedSubmissions"))
                if (!value.getAsJsonObject().get("originalNativePushReturned").getAsBoolean())
                    throw new IllegalStateException("Native held-item buffer push did not return");
        }
    }

    private void verifyNativeJukebox(Subject subject) {
        if (!subject.action.equals("disc") || !marker.has("jukeboxMeshEvidence") || !marker.get("jukeboxMeshEvidence").getAsBoolean()) return;
        var rows = jukeboxItemMeshes.asList().stream().map(com.google.gson.JsonElement::getAsJsonObject)
                .filter(row -> row.get("caseOrdinal").getAsInt() == index).toList();
        if (rows.stream().noneMatch(row -> row.get("age").getAsInt() > 30))
            throw new IllegalStateException("Missing actual occupied jukebox renderer consumer");
        for (var row : rows) {
            if (!row.get("nativeBlockRendererReturned").getAsBoolean()) throw new IllegalStateException("Jukebox renderer did not return");
            if (!row.get("occupied").getAsBoolean()) continue;
            if (marker.has("jukeboxSingleProducerEvidence") && marker.get("jukeboxSingleProducerEvidence").getAsBoolean()) {
                var joined = images.asList().stream().map(com.google.gson.JsonElement::getAsJsonObject)
                        .filter(image -> image.get("caseOrdinal").getAsInt() == index
                                && image.get("frameOrdinal").getAsLong() == row.get("frameOrdinal").getAsLong()).toList();
                if (joined.size() != 1 || joined.getFirst().get("nativeJukeboxRendererCalls").getAsInt() != 1
                        || !joined.getFirst().get("fwaPreparedThisFrame").getAsBoolean()
                        || !joined.getFirst().getAsJsonArray("submittedFwaQuads").isEmpty())
                    throw new IllegalStateException("Jukebox sampled frame does not prove one native renderer and zero target FWA quad submissions");
                long calls = jukeboxLiftCalls.asList().stream().map(com.google.gson.JsonElement::getAsJsonObject)
                        .filter(call -> call.get("caseOrdinal").getAsInt() == index
                                && call.get("frameOrdinal").getAsLong() == row.get("frameOrdinal").getAsLong()).count();
                if (calls != 1) throw new IllegalStateException("Jukebox sampled frame lacks its unique original lift call");
            }
            if (row.get("adapterDecodedStackRequired").getAsBoolean()
                    && (!row.get("decodedStackPresent").getAsBoolean() || !row.get("decodedStackMatchesNative").getAsBoolean())
                    || row.has("nativeDirectVerticesTruncated") || !row.has("nativeDirectVertexWrites")
                    || row.getAsJsonArray("nativeDirectVertexWrites").size() != 4 || meshIntegrityFailure(row.get("nativeDirectVertexWrites")))
                throw new IllegalStateException("Jukebox disc native consumer missing, partial, nonfinite, or unsupported");
            for (var value : row.getAsJsonArray("nativeDirectVertexWrites")) {
                var vertex = value.getAsJsonObject();
                if (!vertex.get("originalAddVertexReturnedSelf").getAsBoolean()
                        || !vertex.get("actualArgumentPosition").equals(vertex.get("actualEncodedPosition")))
                    throw new IllegalStateException("Jukebox original vertex write differs from delivered position");
            }
        }
    }

    private void validateAction(Subject subject) throws ReflectiveOperationException {
        var state = mc.level.getBlockState(target(subject));
        boolean accepted = switch (subject.action) {
            case "eye" -> state.hasProperty(BlockStateProperties.EYE) && state.getValue(BlockStateProperties.EYE);
            case "use" -> state.hasProperty(BlockStateProperties.OPEN) && state.getValue(BlockStateProperties.OPEN);
            case "disc" -> state.hasProperty(BlockStateProperties.HAS_RECORD)
                    && state.getValue(BlockStateProperties.HAS_RECORD) == !(packetMode && hostCase().has("ejectDuringEffect"));
            case "potion" -> subject.name.startsWith("potion-natural-2-") ? state.is(Blocks.CAULDRON)
                    : !state.is(Blocks.CAULDRON) && (!contactReview || nativePotionLevel(state) == subject.potionUses);
            case "water" -> subject.initialWaterLevel == 1 ? state.is(Blocks.CAULDRON)
                    : state.is(Blocks.WATER_CAULDRON) && state.getValue(BlockStateProperties.LEVEL_CAULDRON)
                            == (subject.initialWaterLevel == 0 ? 3 : subject.initialWaterLevel - 1);
            case "lava_fill" -> state.is(Blocks.LAVA_CAULDRON);
            case "snow_fill" -> state.is(Blocks.POWDER_SNOW_CAULDRON)
                    && state.getValue(BlockStateProperties.LEVEL_CAULDRON) == 3;
            case "lava_drain", "snow_drain" -> state.is(Blocks.CAULDRON);
            case "milk_fill" -> nativePotionLevel(state) == 4;
            case "dye_water" -> BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(ResourceLocation.parse("amendments:dye_cauldron"))
                    && state.getValue(BlockStateProperties.LEVEL_CAULDRON) == 3;
            default -> true;
        };
        if (subject.name.equals("portal-activation")) accepted &= mc.level.getBlockState(position(subject)).is(Blocks.END_PORTAL);
        var row = new JsonObject(); row.addProperty("subject", subject.name); row.addProperty("finalState", state.toString());
        row.addProperty("accepted", accepted); outcomes.add(row);
        if (subject.action.equals("milk_fill") || subject.action.equals("dye_water")) {
            var fluid = nativeSoftFluid(mc.level, target(subject)); row.add("nativeFluid", fluid);
            boolean fluidMatches = fluid.has("fluid") && fluid.has("count")
                    && fluid.get("fluid").getAsString().equals(subject.action.equals("milk_fill") ? "moonlight:milk" : "amendments:dye")
                    && fluid.get("count").getAsInt() == (subject.action.equals("milk_fill") ? 4 : 3);
            row.addProperty("nativeFluidMatches", fluidMatches); accepted &= fluidMatches; row.addProperty("accepted", accepted);
        }
        if (!accepted) throw new IllegalStateException("Native action did not reach its expected state: " + subject.name);
    }

    /** Read initialized native state without creating a lazy tank or changing its contents. */
    private JsonObject nativeSoftFluid(net.minecraft.world.level.Level level, BlockPos pos) throws ReflectiveOperationException {
        var row = new JsonObject(); var tile = level.getBlockEntity(pos);
        row.addProperty("tilePresent", tile != null);
        if (tile == null) return row;
        if (!tile.getClass().getName().equals("net.mehvahdjukaar.amendments.common.tile.LiquidCauldronBlockTile"))
            throw new IllegalStateException("Unsupported material observation tile");
        var tank = readField(tile.getClass(), tile, "fluidTank"); row.addProperty("initializedTankPresent", tank != null);
        if (tank == null) return row;
        var fluid = tank.getClass().getMethod("getFluid").invoke(tank);
        var key = (net.minecraft.resources.ResourceKey<?>) fluid.getClass().getMethod("fluidKey").invoke(fluid);
        row.addProperty("fluid", key.location().toString());
        row.addProperty("count", (Number) fluid.getClass().getMethod("getCount").invoke(fluid));
        if (magmaHeatCase() || coldDyeCase()) {
            // Consult the same initialized stack and native predicate. Do not create
            // a tank, retag a fluid, notify neighbors, or change the boiling state.
            var cantBoil = Class.forName("net.mehvahdjukaar.amendments.reg.ModTags").getField("CANT_BOIL").get(null);
            row.addProperty("nativeCantBoil", (Boolean) fluid.getClass().getMethod("is", net.minecraft.tags.TagKey.class).invoke(fluid, cantBoil));
            var support = level.getBlockState(pos.below());
            var policy = Class.forName("net.mehvahdjukaar.amendments.common.block.CommonCauldronCode").getMethod("shouldBoil",
                    BlockState.class, Class.forName("net.mehvahdjukaar.moonlight.api.fluids.SoftFluidStack"),
                    net.minecraft.world.level.LevelAccessor.class, BlockPos.class);
            row.addProperty("nativeShouldBoil", (Boolean) policy.invoke(null, support, fluid, level, pos.below()));
            row.addProperty("nativeHeatSupport", support.toString());
        }
        return row;
    }

    private static int nativePotionLevel(net.minecraft.world.level.block.state.BlockState state) throws ReflectiveOperationException {
        if (!BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(ResourceLocation.parse("amendments:liquid_cauldron"))) return -1;
        var property = (net.minecraft.world.level.block.state.properties.IntegerProperty) Class.forName(
                "net.mehvahdjukaar.amendments.common.block.LiquidCauldronBlock").getField("LEVEL").get(null);
        if (!java.util.Set.copyOf(property.getPossibleValues()).equals(java.util.Set.of(1, 2, 3, 4)) || !state.hasProperty(property))
            throw new IllegalStateException("Unexpected native enhanced-cauldron level contract");
        return state.getValue(property);
    }

    private static boolean potionUseAge(int uses, int age) {
        int spacing = uses == 4 ? 8 : 10;
        return age >= 30 - (uses - 1) * spacing && age <= 30 && (30 - age) % spacing == 0;
    }

    private void inspectSettings() throws Exception {
        var settings = new JsonObject();
        boolean fwaPresent = net.neoforged.fml.ModList.get().isLoaded("fwa");
        boolean expectedFwaPresent = !marker.has("expectedFwaPresent") || marker.get("expectedFwaPresent").getAsBoolean();
        if (fwaPresent != expectedFwaPresent) throw new IllegalStateException("Unexpected FWA provider presence");
        settings.addProperty("fwaPresent", fwaPresent);
        boolean enabled = false;
        if (fwaPresent) {
            Class<?> fwa = Class.forName("fr.madu59.fwa.config.SettingsManager");
            Object toggle = fwa.getField("MOD_TOGGLE").get(null);
            enabled = (boolean) toggle.getClass().getMethod("getValue").invoke(toggle);
        }
        if (enabled != marker.get("expectedFwa").getAsBoolean()) throw new IllegalStateException("Native FWA toggle differs from epoch");
        settings.addProperty("fwaEnabled", enabled);
        boolean subtlePresent = net.neoforged.fml.ModList.get().isLoaded("subtle_effects");
        settings.addProperty("subtlePresent", subtlePresent); report.add("effectiveSettings", settings);
        if (subtlePresent != marker.get("expectedSubtlePresent").getAsBoolean())
            throw new IllegalStateException("Unexpected Subtle provider presence");
        if (subtlePresent) {
          if (packetMode) {
              Object general = Class.forName("einstein.subtle_effects.init.ModConfigs").getField("GENERAL").get(null);
              Object easter = general.getClass().getField("enableEasterEggs").get(general);
              if (!(easter instanceof Boolean)) easter = easter.getClass().getMethod("get").invoke(easter);
              settings.addProperty("subtleDevelopmentEasterEggs", Boolean.TRUE.equals(easter));
              if (!Boolean.FALSE.equals(easter)) throw new IllegalStateException("Packet refuses Subtle development Easter-egg geometry");
          }
          Object subtle = Class.forName("einstein.subtle_effects.init.ModConfigs").getField("BLOCKS").get(null);
          for (String field : List.of("enderEyePlacedRings", "enderEyePlacedParticlesDisplayType", "endPortalFrameParticlesDisplayType", "endPortalParticles", "replaceEndPortalSmoke")) {
            Object value = subtle.getClass().getField(field).get(subtle);
            if (!(value instanceof Boolean)) value = value.getClass().getMethod("get").invoke(value);
            settings.addProperty(field, value.toString());
          }
          boolean fx = marker.get("expectedSubtle").getAsBoolean();
          if (!Boolean.toString(fx).equals(settings.get("enderEyePlacedRings").getAsString())
                || !(fx ? "BOTH" : "VANILLA").equals(settings.get("enderEyePlacedParticlesDisplayType").getAsString()))
            throw new IllegalStateException("Native Subtle placement settings differ from epoch: " + settings);
        }
        var configuredAdapters = new JsonObject(); var defaultedAdapters = new JsonObject();
        for (var feature : List.of(Feature.CARRYON_STACK_CUSTODY, Feature.CARRYON_PLAYER_PASSENGERS, Feature.AMENDMENTS_CAULDRON_MODELS, Feature.AMENDMENTS_DYE_HEAT, Feature.FWA_CAULDRONS, Feature.FWA_JUKEBOXES,
                Feature.TOUCH_CAULDRONS, Feature.SUBTLE_CAULDRON_PARTICLES, Feature.HOOFPRINT_STORAGE, Feature.FISHING_TEAM_CATCHES, Feature.MOVES_TAVERN_SHAKER, Feature.MOVES_COOKERY_CARRY, Feature.MOVES_EXPOSURE_SELFIE, Feature.MOVES_NATIVE_USE_ARMS, Feature.MOVES_UMBRELLA_POSE, Feature.EXPOSURE_KEY_MODIFIERS, Feature.CREATE_PACKAGE_GESTURES)) {
            settings.addProperty(feature.key, OptionalIntegrations.enabled(feature));
            configuredAdapters.addProperty(feature.key, OptionalIntegrations.configured(feature));
            defaultedAdapters.addProperty(feature.key, OptionalIntegrations.defaulted(feature));
        }
        settings.add("configuredAdapters", configuredAdapters); settings.add("defaultedAdapters", defaultedAdapters);
        if (marker.has("expectedDefaultedAdapters"))
            for (var entry : marker.getAsJsonObject("expectedDefaultedAdapters").entrySet())
                if (!defaultedAdapters.has(entry.getKey()) || !entry.getValue().equals(defaultedAdapters.get(entry.getKey())))
                    throw new IllegalStateException("Native adaptation default admission differs from packet: " + entry.getKey());
        if (marker.has("expectedConfiguredAdapters"))
            for (var entry : marker.getAsJsonObject("expectedConfiguredAdapters").entrySet())
                if (!configuredAdapters.has(entry.getKey()) || !entry.getValue().isJsonPrimitive()
                        || !entry.getValue().getAsJsonPrimitive().isBoolean()
                        || configuredAdapters.get(entry.getKey()).getAsBoolean() != entry.getValue().getAsBoolean())
                    throw new IllegalStateException("Native startup adaptation request differs from packet: " + entry.getKey());
        var expected = marker.getAsJsonObject("expectedAdapters");
        for (var entry : expected.entrySet())
            if (!settings.has(entry.getKey()) || settings.get(entry.getKey()).getAsBoolean() != entry.getValue().getAsBoolean())
                throw new IllegalStateException("Native adaptation selection differs from epoch: " + entry.getKey());
        report.add("effectiveSettings", settings);
    }

    private void frame(RenderFrameEvent.Post event) {
        if (done || !positioned || contactReview && !aimed || pending != null || index >= scene.size() || mc.level == null || mc.player == null
                || mc.screen != null || mc.getOverlay() != null
                || !contactSampleAge() && !awaitingActiveRender()) return;
        if (awaitingActiveRender() && (fwaPreparedFrame != frameOrdinal
                || scene.get(index).action.equals("disc") && jukeboxRendererCallsThisFrame == 0)) return;
        try {
            authorized();
            float actualYaw = contactReview ? inputYaw() : mc.player.getYRot();
            float actualPitch = contactReview ? inputPitch() : mc.player.getXRot();
            if (!Float.isFinite(actualYaw) || !Float.isFinite(actualPitch)) throw new IllegalStateException("Nonfinite native input angles");
            boolean angleChanged = Math.abs(actualYaw - yaw) > 0.2 || Math.abs(actualPitch - pitch) > 0.2;
            if (!contactReview && angleChanged) throw new IllegalStateException("Review angles changed; preserve this run without matched-view acceptance");
            if (contactReview) {
                if (Math.abs(mc.mouseHandler.xpos() - heldMouseX) > 0.1 || Math.abs(mc.mouseHandler.ypos() - heldMouseY) > 0.1
                        || mc.player.position().distanceTo(heldPosition) > 0.02
                        || mc.options.keyUp.isDown() || mc.options.keyDown.isDown() || mc.options.keyLeft.isDown()
                        || mc.options.keyRight.isDown() || mc.options.keyJump.isDown() || mc.options.keyShift.isDown()
                        || mc.options.keyAttack.isDown() || mc.options.keyUse.isDown())
                    throw new IllegalStateException("Review mouse, movement, or action input changed after aim; preserve unmatched run");
                if (angleChanged) {
                    var change = new JsonObject(); change.addProperty("subject", scene.get(index).name); change.addProperty("age", age);
                    change.addProperty("expectedYaw", yaw); change.addProperty("expectedPitch", pitch);
                    change.addProperty("actualYaw", actualYaw); change.addProperty("actualPitch", actualPitch);
                    change.addProperty("freeAim", freeAim); change.addProperty("mouseX", heldMouseX); change.addProperty("mouseY", heldMouseY);
                    angleChanges.add(change);
                }
            }
            if (mc.options.getCameraType() != scene.get(index).view)
                throw new IllegalStateException("Native camera mode changed during review");
            var camera = mc.gameRenderer.getMainCamera().getPosition();
            if (!Double.isFinite(camera.x) || !Double.isFinite(camera.y) || !Double.isFinite(camera.z))
                throw new IllegalStateException("Nonfinite native review camera");
            var subject = scene.get(index);
            var pos = target(subject);
            Path directory = packetMode ? outputRoot.resolve("cases").resolve(String.format(java.util.Locale.ROOT, "%04d", index)).resolve("images")
                    : outputRoot.resolve("animation-review-images"); Files.createDirectories(directory);
            Path file = directory.resolve((packetMode ? String.format(java.util.Locale.ROOT, "%03d-", index) : "") + subject.name + "-" + age + (packetMode ? ".jpg" : ".png"));
            if (Files.exists(file)) {
                if (!packetMode || images.asList().stream().anyMatch(value -> value.getAsJsonObject().get("file").getAsString().equals(file.getFileName().toString()))) return;
                throw new IllegalStateException("Capture already exists outside current observation: " + file);
            }
            var row = new JsonObject(); row.addProperty("file", file.getFileName().toString()); row.addProperty("subject", subject.name);
            if (packetMode) row.addProperty("caseOrdinal", index);
            row.addProperty("age", age); row.addProperty("actionIssued", acted); row.addProperty("clientGameTime", mc.level.getGameTime());
            row.addProperty("frameOrdinal", frameOrdinal);
            row.addProperty("state", mc.level.getBlockState(pos).toString()); row.addProperty("camera", mc.gameRenderer.getMainCamera().getPosition().toString());
            row.addProperty("yaw", mc.player.getYRot()); row.addProperty("pitch", mc.player.getXRot());
            row.addProperty("view", mc.options.getCameraType().name()); row.addProperty("hideGui", mc.options.hideGui);
            row.addProperty("cameraRotation", mc.gameRenderer.getMainCamera().rotation().toString());
            row.addProperty("physicalMainArm", mc.player.getMainArm().name());
            row.addProperty("configuredActionHand", subject.hand.name());
            row.addProperty("mainHandItem", BuiltInRegistries.ITEM.getKey(mc.player.getMainHandItem().getItem()).toString());
            row.addProperty("offHandItem", BuiltInRegistries.ITEM.getKey(mc.player.getOffhandItem().getItem()).toString());
            row.addProperty("resourceRevision", design.inherent.skyweavecompat.client.ClientResourceRevision.revision());
            if (staticMeshEvidence()) row.add("staticNativeMeshCompileIds", StaticCauldronMeshTrace.compileIds(index, mc.level.getBlockState(pos).toString()));
            if (subject.action.equals("disc")) row.addProperty("nativeJukeboxRendererCalls", jukeboxRendererCallsThisFrame);
            row.addProperty("mouseX", mc.mouseHandler.xpos()); row.addProperty("mouseY", mc.mouseHandler.ypos());
            row.addProperty("actorPosition", mc.player.position().toString()); row.addProperty("nativeAngleChanged", angleChanged);
            row.addProperty("held", BuiltInRegistries.ITEM.getKey(mc.player.getMainHandItem().getItem()).toString());
            if (marker.has("nativeTouchEvidence") && marker.get("nativeTouchEvidence").getAsBoolean())
                row.add("nativeTouchAtImage", nativeTouchSnapshot());
            if (marker.has("cauldronHandMeshEvidence") && marker.get("cauldronHandMeshEvidence").getAsBoolean()) {
                row.addProperty("fwaPreparedThisFrame", fwaPreparedFrame == frameOrdinal);
                row.add("submittedFwaQuads", fwaPreparedFrame == frameOrdinal ? submittedFwaQuads(pos) : new JsonArray());
                if (marker.has("contactFrameEvidence") && marker.get("contactFrameEvidence").getAsBoolean()
                        && fwaCallerBasis != null && fwaCallerBasis.get("frameOrdinal").getAsLong() == frameOrdinal)
                    row.add("nativeFwaCallerBasis", fwaCallerBasis.deepCopy());
            }
            if (marker.has("cauldronTintEvidence") && marker.get("cauldronTintEvidence").getAsBoolean()) {
                if (subject.action.equals("water") || subject.action.equals("potion") || materialBatch())
                    row.add("cauldronTintEvidence", cauldronTintEvidence(pos));
                else if (subject.name.equals("table-occlusion")) row.add("tableOcclusionEvidence", tableOcclusionEvidence(pos));
            }
            if (packetMode) {
                if (++captureCount > maxCaptures) throw new IllegalStateException("Packet capture count exhausted");
                try (var image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                    int width = Math.min(640, image.getWidth());
                    int height = Math.max(1, image.getHeight() * width / image.getWidth());
                    var small = new java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_RGB);
                    for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
                        int abgr = image.getPixelRGBA(x * image.getWidth() / width, y * image.getHeight() / height);
                        small.setRGB(x, y, (abgr & 0xff00ff00) | ((abgr & 255) << 16) | ((abgr >>> 16) & 255));
                    }
                    var bytes = new java.io.ByteArrayOutputStream();
                    if (!javax.imageio.ImageIO.write(small, "jpeg", bytes)) throw new IllegalStateException("No JPEG encoder");
                    byte[] payload = bytes.toByteArray();
                    if (payload.length > maxCaptureBytes - captureBytes)
                        throw new IllegalStateException("Packet total image-byte budget exhausted: " + captureBytes + "/" + maxCaptureBytes
                                + " bytes retained; next image needs " + payload.length + ". Keep completed cases and reduce the remaining capture plan.");
                    Files.write(file, payload, java.nio.file.StandardOpenOption.CREATE_NEW);
                    captureBytes += payload.length;
                    row.addProperty("encoding", "jpeg"); row.addProperty("width", width); row.addProperty("height", height);
                    row.addProperty("sourceWidth", image.getWidth()); row.addProperty("sourceHeight", image.getHeight());
                    row.addProperty("resampling", "nearest-neighbor; discovery only, not pixel/fitting equivalence");
                    row.addProperty("bytes", payload.length);
                }
            } else try (var image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) { image.writeToFile(file); }
            images.add(row);
        } catch (Throwable error) { finish(error); }
    }

    /** Read original model/color APIs; this does not change quads, tint slots, resources, or state. */
    private JsonObject cauldronTintEvidence(BlockPos pos) throws Exception {
        var row = new JsonObject();
        var state = mc.level.getBlockState(pos);
        var model = mc.getBlockRenderer().getBlockModel(state);
        row.addProperty("modelClass", model.getClass().getName());
        var semanticSurfaces = new java.util.ArrayList<design.inherent.skyweavecompat.client.fwa.CauldronSnapshot.Quad>();
        if (OptionalIntegrations.enabled(Feature.FWA_CAULDRONS)) {
            var snapshotClass = Class.forName("design.inherent.skyweavecompat.client.fwa.CauldronSnapshot");
            var capture = snapshotClass.getMethod("capture", net.minecraft.client.multiplayer.ClientLevel.class,
                    BlockPos.class, net.minecraft.world.level.block.state.BlockState.class).invoke(null, mc.level, pos, state);
            row.addProperty("snapshotStatus", capture.getClass().getMethod("status").invoke(capture).toString());
            if (staticMeshEvidence() && row.get("snapshotStatus").getAsString().equals("READY")) {
                var snapshot = (design.inherent.skyweavecompat.client.fwa.CauldronSnapshot) capture.getClass().getMethod("snapshot").invoke(capture);
                snapshot.layers().forEach(layer -> semanticSurfaces.addAll(layer.surface()));
            }
            var collection = Class.forName("fr.madu59.fwa.FancyWorldAnimationsClient").getField("animations").get(null);
            var animation = collection.getClass().getMethod("getAt", BlockPos.class).invoke(collection, pos);
            row.addProperty("activeAnimationClass", animation == null ? "none" : animation.getClass().getName());
        }

        row.addProperty("blockClass", state.getBlock().getClass().getName());
        row.addProperty("nativeWaterColor", net.minecraft.client.renderer.BiomeColors.getAverageWaterColor(mc.level, pos));
        var colors = new JsonArray();
        for (int i = 0; i <= 2; i++) colors.add(mc.getBlockColors().getColor(state, mc.level, pos, i));
        row.add("blockColorsByTintIndex", colors);
        var tile = mc.level.getBlockEntity(pos);
        var data = model.getModelData(mc.level, pos, state, tile == null
                ? net.neoforged.neoforge.client.model.data.ModelData.EMPTY : tile.getModelData());
        var quads = new JsonArray();
        for (var layer : model.getRenderTypes(state, net.minecraft.util.RandomSource.create(state.getSeed(pos)), data)) {
            for (int face = -1; face < Direction.values().length; face++) {
                var side = face < 0 ? null : Direction.values()[face];
                for (var quad : model.getQuads(state, side, net.minecraft.util.RandomSource.create(state.getSeed(pos)), data, layer)) {
                    var q = new JsonObject();
                    q.addProperty("layer", layer.toString()); q.addProperty("querySide", side == null ? "unculled" : side.name());
                    q.addProperty("face", quad.getDirection().name()); q.addProperty("sprite", quad.getSprite().contents().name().toString());
                    q.addProperty("tinted", quad.isTinted()); q.addProperty("tintIndex", quad.getTintIndex());
                    if (staticMeshEvidence()) {
                        int[] vertices = quad.getVertices(); if (vertices.length != 32) throw new IllegalStateException("Unsupported CPU baked-quad stride");
                        var points = new JsonArray(); for (int i = 0; i < 4; i++) {
                            var point = new JsonArray(); for (int axis = 0; axis < 3; axis++) {
                                float value = Float.intBitsToFloat(vertices[i * 8 + axis]);
                                if (!Float.isFinite(value)) throw new IllegalStateException("Nonfinite CPU model vertex"); point.add(value);
                            } points.add(point);
                        } q.add("localVertices", points);
                    }
                    int resolvedColor = quad.isTinted() ? mc.getBlockColors().getColor(state, mc.level, pos, quad.getTintIndex()) : -1;
                    q.addProperty("resolvedColor", resolvedColor);
                    if (staticMeshEvidence() && row.has("snapshotStatus") && row.get("snapshotStatus").getAsString().equals("READY"))
                        q.addProperty("semanticSurface", semanticSurfaces.stream().anyMatch(part -> {
                            var nativeQuad = part.nativeQuad();
                            return nativeQuad.getSprite() == quad.getSprite() && nativeQuad.getDirection() == quad.getDirection()
                                    && nativeQuad.getTintIndex() == quad.getTintIndex() && nativeQuad.isTinted() == quad.isTinted()
                                    && nativeQuad.isShade() == quad.isShade() && part.tint() == resolvedColor
                                    && java.util.Arrays.equals(nativeQuad.getVertices(), quad.getVertices());
                        }));
                    quads.add(q);
                }
            }
        }
        row.add("originalModelQuads", quads);
        // Winning resources are bound once before any fixture action, not reopened for every image.
        if (marker.has("cauldronRenderEvidence") && marker.get("cauldronRenderEvidence").getAsBoolean()) {
            if (renderObservationFailure != null) throw new IllegalStateException(renderObservationFailure);
            row.add("nearbyLiveParticles", nearbyParticles(pos));
            row.addProperty("frameOrdinal", frameOrdinal); row.addProperty("fwaPreparedFrameOrdinal", fwaPreparedFrame);
            row.addProperty("fwaPreparedThisFrame", fwaPreparedFrame == frameOrdinal);
            // An empty animation collection can leave an earlier native batch retained. Never call it this frame's draw.
            row.add("submittedFwaQuads", fwaPreparedFrame == frameOrdinal ? submittedFwaQuads(pos) : new JsonArray());
            row.add("originalRippleVertexReturns", rippleVertices.deepCopy());
        }
        row.addProperty("boundary", "Original CPU model/color query at the actual image sample; no claim of GPU vertex color or final pixel attribution alone");
        return row;
    }

    /** Read all affected cached states and winning inputs before discovering support one action at a time. */
    private JsonObject cauldronModelInventory(BlockPos pos) throws Exception {
        var row = new JsonObject(); row.add("stateModels", cauldronStateModels(pos));
        var resources = new JsonArray();
        for (String name : List.of("blockstates/water_cauldron.json", "blockstates/lava_cauldron.json",
                "blockstates/powder_snow_cauldron.json", "models/block/cauldron/water_1.json",
                "models/block/cauldron/water_2.json", "models/block/cauldron/water_3.json",
                "models/block/cauldron/lava.json", "models/block/cauldron/powder_snow_1.json",
                "models/block/cauldron/powder_snow_2.json", "models/block/cauldron/powder_snow_3.json")) {
            var id = ResourceLocation.withDefaultNamespace(name);
            var resource = mc.getResourceManager().getResource(id)
                    .orElseThrow(() -> new IllegalStateException("Missing winning cauldron resource: " + id));
            var r = new JsonObject(); r.addProperty("id", id.toString()); r.addProperty("sourcePackId", resource.sourcePackId());
            try (var in = resource.open()) {
                byte[] bytes = in.readNBytes(64 * 1024 + 1);
                if (bytes.length > 64 * 1024) throw new IllegalStateException("Cauldron resource observation bound exceeded: " + id);
                r.addProperty("sha256", java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes)));
            }
            resources.add(r);
        }
        row.add("winningResources", resources);
        row.addProperty("boundary", "Read-only cached native models and winning resources; no state placement, future-state snapshot, draw or action acceptance");
        return row;
    }

    private JsonArray cauldronStateModels(BlockPos pos) {
        var variants = new JsonArray();
        for (var block : List.of(Blocks.WATER_CAULDRON, Blocks.LAVA_CAULDRON, Blocks.POWDER_SNOW_CAULDRON)) {
            for (var state : block.getStateDefinition().getPossibleStates()) {
                var model = mc.getBlockRenderer().getBlockModel(state);
                var v = new JsonObject(); v.addProperty("state", state.toString());
                v.addProperty("modelClass", model.getClass().getName());
                boolean semantic = OptionalIntegrations.enabled(Feature.FWA_CAULDRONS)
                        && model instanceof design.inherent.skyweavecompat.mixin.client.fwa.CauldronModelAccess;
                v.addProperty("semanticVesselBoundary", semantic);
                if (semantic) v.addProperty("semanticTranslucent", ((design.inherent.skyweavecompat.mixin.client.fwa.CauldronModelAccess) model).skyweave$translucent());
                var quads = new JsonArray();
                var data = net.neoforged.neoforge.client.model.data.ModelData.EMPTY;
                for (var layer : model.getRenderTypes(state, net.minecraft.util.RandomSource.create(state.getSeed(pos)), data)) {
                    for (int face = -1; face < Direction.values().length; face++) {
                        var side = face < 0 ? null : Direction.values()[face];
                        for (var q : model.getQuads(state, side, net.minecraft.util.RandomSource.create(state.getSeed(pos)), data, layer)) {
                            var quad = new JsonObject(); quad.addProperty("layer", layer.toString());
                            quad.addProperty("querySide", side == null ? "unculled" : side.name());
                            quad.addProperty("face", q.getDirection().name());
                            quad.addProperty("sprite", q.getSprite().contents().name().toString());
                            quad.addProperty("tintIndex", q.getTintIndex()); quads.add(quad);
                        }
                    }
                }
                v.add("nativeQuads", quads); variants.add(v);
            }
        }
        return variants;
    }

    private JsonObject tableOcclusionEvidence(BlockPos pos) throws Exception {
        var row = new JsonObject(); var state = mc.level.getBlockState(pos); var supportPos = pos.below();
        var support = mc.level.getBlockState(supportPos); var model = mc.getBlockRenderer().getBlockModel(state);
        row.addProperty("state", state.toString()); row.addProperty("supportState", support.toString());
        row.addProperty("blockClass", state.getBlock().getClass().getName()); row.addProperty("modelClass", model.getClass().getName());
        row.addProperty("canOcclude", state.canOcclude());
        row.addProperty("selectionShape", state.getShape(mc.level, pos).toString());
        row.addProperty("collisionShape", state.getCollisionShape(mc.level, pos).toString());
        row.addProperty("nativeOcclusionFullCube", net.minecraft.world.level.block.Block.isShapeFullBlock(state.getOcclusionShape(mc.level, pos)));
        var api = Class.forName("ca.fxco.moreculling.api.blockstate.StateCullingShapeCache");
        var cached = (net.minecraft.world.phys.shapes.VoxelShape) api.getMethod("moreculling$getFaceCullingShape", Direction.class)
                .invoke(state, Direction.DOWN);
        row.addProperty("moreCullingDownShape", cached.toString());
        row.addProperty("moreCullingDownFullCube", net.minecraft.world.level.block.Block.isShapeFullBlock(cached));
        var tag = net.minecraft.tags.TagKey.create(Registries.BLOCK, ResourceLocation.parse("moreculling:dont_cull"));
        row.addProperty("nativeDontCullTag", state.is(tag));
        var family = new JsonArray();
        for (var wood : List.of("oak", "spruce", "acacia", "bamboo", "birch", "cherry", "crimson", "dark_oak", "jungle", "mangrove", "warped")) {
            var id = ResourceLocation.parse("kaleidoscope_cookery:table_" + wood);
            var block = BuiltInRegistries.BLOCK.getOptional(id).orElseThrow();
            var f = new JsonObject(); f.addProperty("id", id.toString()); f.addProperty("class", block.getClass().getName());
            int tagged = 0; for (var variant : block.getStateDefinition().getPossibleStates()) if (variant.is(tag)) tagged++;
            f.addProperty("states", block.getStateDefinition().getPossibleStates().size()); f.addProperty("taggedStates", tagged);
            family.add(f);
        }
        row.add("regularTableFamily", family);
        row.addProperty("separateEightImmortalsTagged", BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(
                "kaleidoscope_cookery:eight_immortals_table")).orElseThrow().defaultBlockState().is(tag));
        row.addProperty("ordinaryStoneTagged", Blocks.STONE.defaultBlockState().is(tag));

        row.addProperty("nativeShouldRenderStoneUp", net.minecraft.world.level.block.Block.shouldRenderFace(support, mc.level, supportPos, Direction.UP, pos));
        var config = Class.forName("ca.fxco.moreculling.MoreCulling").getField("CONFIG").get(null);
        row.addProperty("useBlockStateCulling", config.getClass().getField("useBlockStateCulling").getBoolean(config));
        row.addProperty("useOnModdedBlocksByDefault", config.getClass().getField("useOnModdedBlocksByDefault").getBoolean(config));
        var winners = new JsonArray();
        for (var id : List.of("kaleidoscope_cookery:blockstates/table_oak.json", "kaleidoscope_cookery:models/block/table/oak_single.json",
                "kaleidoscope_cookery:models/block/table/single.json")) {
            var resource = mc.getResourceManager().getResource(ResourceLocation.parse(id)).orElseThrow();
            var q = new JsonObject(); q.addProperty("id", id); q.addProperty("sourcePackId", resource.sourcePackId()); winners.add(q);
        }
        row.add("winningResources", winners);
        row.addProperty("boundary", "Native current state, cached cull shape, supported tag and original shouldRenderFace query; no synthetic face result or collision change");
        return row;
    }

    private static Object readField(Class<?> owner, Object object, String name) throws ReflectiveOperationException {
        var field = owner.getDeclaredField(name); field.setAccessible(true); return field.get(object);
    }

    private JsonArray nearbyParticles(BlockPos pos) throws Exception {
        var result = new JsonArray(); int inspected = 0;
        var maps = (java.util.Map<?, ?>) readField(net.minecraft.client.particle.ParticleEngine.class, mc.particleEngine, "particles");
        for (var entry : maps.entrySet()) for (var particle : (java.util.Collection<?>) entry.getValue()) {
            if (++inspected > 5000) throw new IllegalStateException("Particle observation bound exceeded");
            var type = net.minecraft.client.particle.Particle.class;
            double x = ((Number) readField(type, particle, "x")).doubleValue();
            double y = ((Number) readField(type, particle, "y")).doubleValue();
            double z = ((Number) readField(type, particle, "z")).doubleValue();
            if (Vec3.atCenterOf(pos).distanceToSqr(new Vec3(x, y, z)) > 9) continue;
            if (result.size() >= 256) throw new IllegalStateException("Nearby particle observation bound exceeded");
            var p = new JsonObject(); p.addProperty("class", particle.getClass().getName()); p.addProperty("particleIdentity", System.identityHashCode(particle));
            p.addProperty("renderType", entry.getKey().toString()); p.addProperty("position", new Vec3(x, y, z).toString());
            for (var key : List.of("rCol", "gCol", "bCol", "alpha", "age")) p.addProperty(key, (Number) readField(type, particle, key));
            if (particle instanceof net.minecraft.client.particle.TextureSheetParticle) {
                var sprite = (net.minecraft.client.renderer.texture.TextureAtlasSprite) readField(
                        net.minecraft.client.particle.TextureSheetParticle.class, particle, "sprite");
                p.addProperty("sprite", sprite.contents().name().toString());
                p.addProperty("quadSize", (Number) readField(net.minecraft.client.particle.SingleQuadParticle.class, particle, "quadSize"));
            }
            result.add(p);
        }
        return result;
    }

    private JsonArray submittedFwaQuads(BlockPos pos) throws Exception {
        var result = new JsonArray();
        boolean contact = marker.has("contactFrameEvidence") && marker.get("contactFrameEvidence").getAsBoolean();
        boolean surfaceKnown = contact && contactSurfaceFrame == frameOrdinal && pos.equals(contactSurfacePosition);
        var renderer = Class.forName("fr.madu59.fwa.rendering.AnimationRenderer");
        var buffers = (java.util.Map<?, ?>) readField(renderer, null, "buffers");
        var batchClass = Class.forName("fr.madu59.fwa.rendering.QuadBatch");
        var dataClass = Class.forName("fr.madu59.fwa.rendering.AnimationBlockData");
        for (var entry : buffers.entrySet()) {
            var batch = entry.getValue(); int size = (int) batchClass.getMethod("size").invoke(batch);
            if (size < 0 || size > 4096) throw new IllegalStateException("Native FWA batch observation bound exceeded");
            for (int i = 0; i < size; i++) {
                var data = batchClass.getMethod("blockData", int.class).invoke(batch, i);
                if ((int) dataClass.getMethod("getPosX").invoke(data) != pos.getX()
                        || (int) dataClass.getMethod("getPosY").invoke(data) != pos.getY()
                        || (int) dataClass.getMethod("getPosZ").invoke(data) != pos.getZ()) continue;
                if (result.size() >= 256) throw new IllegalStateException("Target FWA quad observation bound exceeded");
                var quad = (net.minecraft.client.renderer.block.model.BakedQuad) batchClass.getMethod("bakedQuad", int.class).invoke(batch, i);
                var pose = (com.mojang.blaze3d.vertex.PoseStack.Pose) batchClass.getMethod("pose", int.class).invoke(batch, i);
                var row = new JsonObject(); row.addProperty("layer", entry.getKey().toString());
                row.addProperty("sprite", quad.getSprite().contents().name().toString()); row.addProperty("tintIndex", quad.getTintIndex());
                row.addProperty("submittedArgb", (int) batchClass.getMethod("color", int.class).invoke(batch, i));
                if (contact) {
                    row.addProperty("nativeQuadIdentity", System.identityHashCode(quad));
                    row.addProperty("nativeFace", quad.getDirection().name()); row.addProperty("surfaceIdentitySourceAvailable", surfaceKnown);
                    if (surfaceKnown) row.addProperty("managedSurfaceQuad", contactSurfaceQuads.contains(quad));
                }
                var matrix = new JsonArray(); for (float f : pose.pose().get(new float[16])) matrix.add(f); row.add("actualPose", matrix);
                var vertices = quad.getVertices(); if (vertices.length != 32) throw new IllegalStateException("Unsupported observed FWA quad layout");
                var points = new JsonArray();
                for (int n = 0; n < 4; n++) {
                    var xyz = new JsonArray(); for (int k = 0; k < 3; k++) {
                        float value = Float.intBitsToFloat(vertices[n * 8 + k]);
                        if (!Float.isFinite(value)) throw new IllegalStateException("Nonfinite observed FWA vertex"); xyz.add(value);
                    }
                    points.add(xyz);
                }
                row.add("localVertices", points); result.add(row);
            }
        }
        return result;
    }

    private void finish(Throwable error) {
        if (lanternPhysicsReview != null) lanternPhysicsReview.releaseInputs();
        if (potionDepletionReview != null) potionDepletionReview.releaseInputs();
        if (shakerOwnerReview != null) shakerOwnerReview.releaseInputs();
        if (cookeryCarryReview != null) cookeryCarryReview.close();
        if (exposureCameraReview != null) exposureCameraReview.close();
        if (exposurePhotoReview != null) exposurePhotoReview.close();
        if (exposureInputReview != null) exposureInputReview.close();
        if (nativeUseOwnerReview != null) nativeUseOwnerReview.close();
        if (shieldSpecialistReview != null) shieldSpecialistReview.close();
        if (fishingChargeReview != null) fishingChargeReview.close();
        if (campfireSmokeReview != null) campfireSmokeReview.close();
        if (campfireCookingReview != null) campfireCookingReview.close();
        if (hoseSpecialistReview != null) hoseSpecialistReview.close();
        if (doughPackageReview != null) doughPackageReview.close();
        if (combatCompositionReview != null) combatCompositionReview.close();
        if (containerAvReview != null) containerAvReview.close();
        if (hoseHudReview != null) hoseHudReview.close();
        if (surfaceFloatReview != null) surfaceFloatReview.closeObserver();
        if (fishingHandoffReview != null) fishingHandoffReview.closeObserver();
        if (done) return; done = true;
        if (packetInventoryBefore != null) {
            try {
                mc.getSingleplayerServer().submit(() -> {
                    var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                    if (player == null || player.containerMenu != player.inventoryMenu || !player.containerMenu.getCarried().isEmpty() || !player.getInventory().isEmpty())
                        throw new IllegalStateException("Packet custody remains; preserved original inventory is in packet-inventory-before.snbt, no restoration attempted");
                    player.getInventory().load(packetInventoryBefore.copy()); player.getInventory().selected = packetSelectedBefore;
                    player.inventoryMenu.broadcastChanges();
                    if (!player.getInventory().save(new net.minecraft.nbt.ListTag()).equals(packetInventoryBefore))
                        throw new IllegalStateException("Packet original inventory restoration differs");
                    report.addProperty("packetInventoryRestored", true);
                }).join();
            } catch (Throwable restoreError) {
                if (error == null) error = restoreError; else error.addSuppressed(restoreError);
                report.addProperty("packetInventoryRestorePending", restoreError.toString());
            }
        }
        if (touchStretchControl != null) {
            try { touchStretchControl.restore("terminal"); }
            catch (Exception restoreError) {
                if (error == null) error = restoreError; else error.addSuppressed(restoreError);
                report.addProperty("nativeTouchStretchRestorePending", restoreError.toString());
            }
        }
        if (staticMeshEvidence()) {
            StaticCauldronMeshTrace.stop(); report.add("staticCauldronMeshCompiles", StaticCauldronMeshTrace.snapshot());
            if (StaticCauldronMeshTrace.failure() != null) report.addProperty("staticMeshObservationFailure", StaticCauldronMeshTrace.failure());
        }
        report.addProperty("completed", error == null);
        if (packetMode) {
            report.addProperty("status", error == null && !report.has("productFailure") && !report.has("fixtureNegative") ? "PASS" : "FAIL");
            report.addProperty("captureBytes", captureBytes);
            report.addProperty("captureAttempts", captureCount); report.addProperty("capturesWritten", images.size());
            report.addProperty("casesCompleted", index);
            report.addProperty("qualification", "Packet lifecycle/component evidence only; broader required #6 coverage remains open");
        }
        if (error != null) report.addProperty("failure", error.toString());
        if (optionPhase == 1) {
            try { authorized(); restoreNativeOption(); }
            catch (Throwable restoreError) { report.addProperty("nativeOptionRestorePending", restoreError.toString()); }
        }
        try { Files.writeString(outputRoot.resolve("animation-review-result.json"), new GsonBuilder().setPrettyPrinting().create().toJson(report), packetMode ? new java.nio.file.OpenOption[]{java.nio.file.StandardOpenOption.CREATE_NEW, java.nio.file.StandardOpenOption.WRITE} : new java.nio.file.OpenOption[]{java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.TRUNCATE_EXISTING, java.nio.file.StandardOpenOption.WRITE}); }
        catch (Exception writeError) { throw new IllegalStateException(writeError); }
        finally {
            try { if (hostRequest != null) writePacketResult(error); }
            catch (Exception writeError) { throw new IllegalStateException("Native packet report write failed", writeError); }
            finally { mc.stop(); }
        }
    }

    private JsonObject hostCase() { return hostRequest.getAsJsonObject("plan").getAsJsonArray("cases").get(index).getAsJsonObject(); }

    private Object nativeFwaAnimation(BlockPos pos) throws ReflectiveOperationException {
        if (!net.neoforged.fml.ModList.get().isLoaded("fwa")) return null;
        var collection = Class.forName("fr.madu59.fwa.FancyWorldAnimationsClient").getField("animations").get(null);
        return collection.getClass().getMethod("getAt", BlockPos.class).invoke(collection, pos);
    }

    private static boolean fwaRetired(Object animation) throws ReflectiveOperationException {
        return animation == null || (Boolean) animation.getClass().getMethod("isForRemoval").invoke(animation);
    }

    private boolean fixtureFault(String name) {
        return packetMode && hostCase().has("fixtureFault") && name.equals(hostCase().get("fixtureFault").getAsString());
    }

    private int particleCount() throws ReflectiveOperationException {
        var queues = (java.util.Map<?, ?>) readField(net.minecraft.client.particle.ParticleEngine.class, mc.particleEngine, "particles");
        int count = 0;
        for (var queue : queues.values()) count = Math.addExact(count, ((java.util.Collection<?>) queue).size());
        return Math.addExact(count, veilParticleCount());
    }

    private int veilParticleCount() throws ReflectiveOperationException {
        if (net.neoforged.fml.ModList.get().isLoaded("veil")) {
            Object renderer = Class.forName("foundry.veil.api.client.render.VeilRenderSystem").getMethod("renderer").invoke(null);
            Object manager = renderer.getClass().getMethod("getParticleManager").invoke(renderer);
            int veilCount = ((Number) manager.getClass().getMethod("getParticleCount").invoke(manager)).intValue();
            if (veilCount < 0) throw new IllegalStateException("Invalid native Veil particle count");
            return veilCount;
        }
        return 0;
    }

    private JsonObject packetState(Subject subject) throws Exception {
        var state = new JsonObject(); var pos = target(subject);
        state.addProperty("emptyHands", mc.player.getMainHandItem().isEmpty() && mc.player.getOffhandItem().isEmpty());
        state.addProperty("clientSelected", mc.player.getInventory().selected);
        state.addProperty("clientGameMode", mc.gameMode.getPlayerMode().getName());
        state.addProperty("using", mc.player.isUsingItem()); state.addProperty("swinging", mc.player.swinging);
        state.addProperty("stationParticles", nearbyParticles(pos).size());
        state.addProperty("veilParticles", veilParticleCount());
        var animation = nativeFwaAnimation(pos);
        state.addProperty("fwaRetired", fwaRetired(animation));
        if (marker.has("nativeReachEvidence") && marker.get("nativeReachEvidence").getAsBoolean())
            state.addProperty("nativeLowReachRetired", nativeLowReachRetired());
        if (marker.has("nativeTouchOptionControl") && marker.get("nativeTouchOptionControl").getAsBoolean()) {
            if (touchStretchControl == null) throw new IllegalStateException("Native stretch control is not initialized");
            state.addProperty("nativeTouchStretch", touchStretchControl.effective());
        }
        state.addProperty("blockState", mc.level.getBlockState(pos).toString());
        if (magmaHeatCase() || coldDyeCase()) {
            var support = mc.level.getBlockState(pos.below());
            state.addProperty("heatSupport", support.toString());
            state.addProperty("nativeHeatTag", support.is(nativeCauldronHeatTag()));
        }
        state.addProperty("drops", mc.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(2)).size());
        return state;
    }

    private void writePacketResult(Throwable error) throws Exception {
        if (error != null && currentPacketCase != null) {
            boolean started = currentPacketCase.get("actionStarted").getAsBoolean();
            currentPacketCase.addProperty("status", started ? "error" : "blocked");
            currentPacketCase.addProperty("error", error.toString());
            var checks = currentPacketCase.has("checks") ? currentPacketCase.getAsJsonObject("checks") : new JsonObject();
            currentPacketCase.add("checks", checks);
            var unavailable = new JsonArray();
            for (var check : hostCase().getAsJsonArray("checks"))
                if (!checks.has(check.getAsString())) unavailable.add(check.getAsString());
            currentPacketCase.add("checksUnavailable", unavailable);
            if (started && !currentPacketCase.has("reset")) {
                try {
                    if (mc.player != null && mc.level != null) currentPacketCase.add("reset", packetState(scene.get(index)));
                    else currentPacketCase.addProperty("resetUnavailable", "No current client player or level");
                } catch (Exception observationError) {
                    currentPacketCase.addProperty("resetUnavailable", observationError.toString());
                }
            }
        }
        var planned = hostRequest.getAsJsonObject("plan").getAsJsonArray("cases");
        if (error != null && currentPacketCase == null && packetCases.size() < planned.size()) {
            int ordinal = packetCases.size(); var row = new JsonObject(); row.addProperty("ordinal", ordinal);
            row.addProperty("id", planned.get(ordinal).getAsJsonObject().get("id").getAsString());
            row.addProperty("status", "blocked"); row.addProperty("actionStarted", false);
            row.addProperty("error", error.toString());
            row.addProperty("preflightFailure", error.toString()); packetCases.add(row);
        }
        while (packetCases.size() < planned.size()) {
            int ordinal = packetCases.size(); var row = new JsonObject(); row.addProperty("ordinal", ordinal);
            row.addProperty("id", planned.get(ordinal).getAsJsonObject().get("id").getAsString());
            row.addProperty("status", "not_run"); row.addProperty("actionStarted", false); packetCases.add(row);
        }
        AnimationPacketIO.write(root, outputRoot, hostRequest, packetCases, error);
    }

    private Path packetOutput(JsonObject packet) throws Exception {
        if (packet.get("schema").getAsInt() != 1) throw new IllegalStateException("Unknown animation packet schema");
        Path relative = Path.of(packet.get("outputDirectory").getAsString());
        if (relative.isAbsolute() || relative.getNameCount() > 5 || relative.getNameCount() < 2)
            throw new IllegalStateException("Packet output must be a bounded session-relative directory");
        Path current = root;
        for (Path component : relative) {
            if (!component.toString().matches("[A-Za-z0-9_-]{1,80}")) throw new IllegalStateException("Unsafe packet output component");
            current = current.resolve(component);
            if (Files.isSymbolicLink(current) || Files.exists(current) && !Files.isDirectory(current, LinkOption.NOFOLLOW_LINKS))
                throw new IllegalStateException("Packet output has a foreign path component");
            if (!Files.exists(current)) Files.createDirectory(current);
        }
        if (Files.exists(current.resolve("animation-review-result.json"))) throw new IllegalStateException("Packet session already has a result");
        maxCaptureBytes = packet.has("maxCaptureBytes") ? packet.get("maxCaptureBytes").getAsInt() : 16 * 1024 * 1024;
        maxCaptures = packet.has("maxCaptures") ? packet.get("maxCaptures").getAsInt() : 64;
        if (maxCaptureBytes < 1024 || maxCaptureBytes > 128 * 1024 * 1024 || maxCaptures < 1 || maxCaptures > 256)
            throw new IllegalStateException("Packet capture limits out of bounds");
        return current;
    }

    private void admitPacketWorld() throws Exception {
        Path file = root.resolve("animation-packet-world.json");
        if (Files.isSymbolicLink(file) || Files.isSymbolicLink(root.resolve("saves")) || Files.isSymbolicLink(root.resolve("saves").resolve(PACKET_WORLD)))
            throw new IllegalStateException("Packet world path is a symlink");
        if (Files.exists(file)) {
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > 4096)
                throw new IllegalStateException("Invalid packet world ownership marker");
            var owner = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            if (!"skyweave-animation-review".equals(owner.get("owner").getAsString()) || !PACKET_WORLD.equals(owner.get("world").getAsString()))
                throw new IllegalStateException("Foreign packet world ownership");
        } else {
            if (Files.exists(root.resolve("saves").resolve(PACKET_WORLD))) throw new IllegalStateException("Unowned existing packet world");
            var owner = new JsonObject(); owner.addProperty("owner", "skyweave-animation-review"); owner.addProperty("world", PACKET_WORLD);
            Files.writeString(file, owner.toString(), java.nio.file.StandardOpenOption.CREATE_NEW);
        }
    }

    private void resetPacketCase(Subject subject) throws Exception {
        if (staticMeshEvidence()) StaticCauldronMeshTrace.select(index, target(subject), design.inherent.skyweavecompat.client.ClientResourceRevision.revision());
        var pos = target(subject);
        var expectedMode = resetAfterCase ? GameType.CREATIVE : packetGameMode();
        if (!resetStarted) {
            if (!resetAfterCase && marker.has("nativeTouchOptionControl") && marker.get("nativeTouchOptionControl").getAsBoolean()) {
                if (!nativeLowReachRetired()) throw new IllegalStateException("Pre-existing native body reach is active; option write refused");
                if (touchStretchControl == null) touchStretchControl = new TouchStretchControl(root, nativeTouchStretchStages);
                if (!hostCase().has("nativeTouchStretch")) throw new IllegalStateException("Name the native stretch state for every controlled case");
                touchStretchControl.request(hostCase().get("nativeTouchStretch").getAsBoolean(), "case" + index + "-setup");
            }
            resetStarted = true; resetTicks = quietTicks = 0;
            mc.options.keyUse.setDown(false); mc.options.keyAttack.setDown(false);
            mc.options.keyUp.setDown(false); mc.options.keyDown.setDown(false);
            mc.options.keyLeft.setDown(false); mc.options.keyRight.setDown(false);
            mc.options.keyJump.setDown(false); mc.options.keyShift.setDown(false);
            var resumeClientState = !resetAfterCase && hostCase().has("resumeStaticDyeMain") ? mc.level.getBlockState(pos) : null;
            boolean resumeWater = !resetAfterCase && (hostCase().has("resumeSharedWater54") || hostCase().has("resumeBoundaryWater56"));
            String resumeWaterKey = hostCase().has("resumeBoundaryWater56") ? "resumeBoundaryWater56" : "resumeSharedWater54";
            var waterClientState = resumeWater ? mc.level.getBlockState(pos) : null;
            var waterClientInventory = new java.util.ArrayList<ItemStack>();
            if (resumeWater) for (int slot = 0; slot < mc.player.getInventory().getContainerSize(); slot++)
                waterClientInventory.add(mc.player.getInventory().getItem(slot).copy());
            boolean waterClientAdmission = resumeWater && mc.player.isAlive()
                    && mc.player.getUUID().toString().equals(hostCase().get(resumeWaterKey).getAsString())
                    && mc.gameMode.getPlayerMode() == GameType.CREATIVE && mc.player.getInventory().selected == 0
                    && mc.player.containerMenu == mc.player.inventoryMenu && mc.player.containerMenu.getCarried().isEmpty();
            boolean resumeLava = !resetAfterCase && hostCase().has("resumeHeatedLava62");
            var lavaClientInventory = new java.util.ArrayList<ItemStack>();
            if (resumeLava) for (int slot = 0; slot < mc.player.getInventory().getContainerSize(); slot++)
                lavaClientInventory.add(mc.player.getInventory().getItem(slot).copy());
            var lavaClientState = resumeLava ? mc.level.getBlockState(pos) : null;
            var lavaClientSupport = resumeLava ? mc.level.getBlockState(pos.below()) : null;
            boolean lavaClientAdmission = resumeLava && mc.player.isAlive()
                    && mc.player.getUUID().toString().equals(hostCase().get("resumeHeatedLava62").getAsString())
                    && mc.gameMode.getPlayerMode() == GameType.CREATIVE && mc.player.getInventory().selected == 0
                    && mc.player.containerMenu == mc.player.inventoryMenu && mc.player.containerMenu.getCarried().isEmpty();
            var resumeClientFluid = resumeClientState == null ? null : nativeSoftFluid(mc.level, pos);
            int resumeClientColor = resumeClientFluid != null && resumeClientFluid.has("fluid")
                    && resumeClientFluid.get("fluid").getAsString().equals("amendments:dye")
                    && resumeClientFluid.get("count").getAsInt() == 3
                    ? mc.getBlockColors().getColor(resumeClientState, mc.level, pos, 1) : Integer.MIN_VALUE;
            pending = onServer(() -> {
                var server = mc.getSingleplayerServer(); var player = server.getPlayerList().getPlayer(mc.player.getUUID());
                if (player == null) throw new IllegalStateException("Missing packet actor");
                if (!resetAfterCase && hostCase().has("recoverNamedJukebox81")) {
                    var priorFile = root.resolve("packet-sessions/0074/animation-review-result.json");
                    if (!Files.isRegularFile(priorFile, LinkOption.NOFOLLOW_LINKS) || Files.size(priorFile) > 2 * 1024 * 1024)
                        throw new IllegalStateException("Missing bounded original81 witness");
                    var prior = JsonParser.parseString(Files.readString(priorFile)).getAsJsonObject();
                    var world = player.serverLevel(); var tile = world.getBlockEntity(pos);
                    var expected = new ItemStack(Items.MUSIC_DISC_11);
                    expected.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("P1 named disc"));
                    boolean exact = prior.getAsJsonObject("marker").get("runId").getAsString()
                            .equals(hostCase().get("recoverNamedJukebox81").getAsString())
                            && prior.get("failure").getAsString().endsWith("Unsupported material observation tile")
                            && pos.equals(new BlockPos(10, floor + 1, 9)) && player.isAlive() && mc.player.isAlive()
                            && player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL && mc.gameMode.getPlayerMode() == GameType.SURVIVAL
                            && player.getInventory().selected == 0 && mc.player.getInventory().selected == 0
                            && player.containerMenu == player.inventoryMenu && player.containerMenu.getCarried().isEmpty()
                            && mc.player.containerMenu == mc.player.inventoryMenu && mc.player.containerMenu.getCarried().isEmpty()
                            && world.getBlockState(pos).is(Blocks.JUKEBOX) && world.getBlockState(pos).getValue(BlockStateProperties.HAS_RECORD)
                            && mc.level.getBlockState(pos).equals(world.getBlockState(pos))
                            && tile != null && tile.getClass() == net.minecraft.world.level.block.entity.JukeboxBlockEntity.class
                            && ItemStack.matches(((net.minecraft.world.level.block.entity.JukeboxBlockEntity) tile).getTheItem(), expected)
                            && world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(4)).isEmpty();
                    for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++)
                        exact &= player.getInventory().getItem(slot).isEmpty() && mc.player.getInventory().getItem(slot).isEmpty();
                    var recovery = new JsonObject(); recovery.addProperty("route", "Exact81 unpaid named-disc fixture retirement before fresh setup; no gameplay refund");
                    recovery.addProperty("record", tile instanceof net.minecraft.world.level.block.entity.JukeboxBlockEntity j
                            ? (j.getTheItem().isEmpty() ? "empty" : j.getTheItem().save(world.registryAccess()).toString()) : "unavailable");
                    recovery.addProperty("guardPassed", exact); stationRecoveries.add(recovery);
                    if (!exact) throw new IllegalStateException("Interrupted81 named-disc fixture changed; no reset");
                }
                if (!resetAfterCase && marker.has("preventForeignFlatQuestWork")) {
                    if (!marker.get("preventForeignFlatQuestWork").isJsonPrimitive()
                            || !marker.get("preventForeignFlatQuestWork").getAsJsonPrimitive().isBoolean()
                            || !marker.get("preventForeignFlatQuestWork").getAsBoolean()
                            || !net.neoforged.fml.ModList.get().getModContainerById("aeronautics_delivery_quests")
                                .map(mod -> mod.getModInfo().getVersion().toString().equals("1.1.1")).orElse(false))
                        throw new IllegalStateException("Foreign-flat quest prevention requires its explicit marker and exact native provider");
                    var world = server.overworld();
                    var quota = (java.util.function.Supplier<?>) Class.forName("com.ladderstar.adq.ADQConfig").getField("MAX_ACTIVE_QUESTS").get(null);
                    int maximum = ((Number) quota.get()).intValue();
                    boolean generating = (Boolean) Class.forName("com.ladderstar.adq.QuestGenerator").getMethod("isGenerating").invoke(null);
                    var observation = new JsonObject(); observation.addProperty("caseOrdinal", index);
                    observation.addProperty("nativeGeneratorClass", world.getChunkSource().getGenerator().getClass().getName());
                    observation.addProperty("nativeAdqMaxActiveQuests", maximum); observation.addProperty("nativeAdqGenerating", generating);
                    observation.addProperty("taskOnlyControl", true);
                    boolean safe = world.getChunkSource().getGenerator().getClass() == net.minecraft.world.level.levelgen.FlatLevelSource.class
                            && world.getSeed() == 1527L && maximum == 0 && !generating;
                    observation.addProperty("admitted", safe);
                    if (!report.has("foreignFlatQuestControls")) report.add("foreignFlatQuestControls", new JsonArray());
                    report.getAsJsonArray("foreignFlatQuestControls").add(observation);
                    if (!safe) throw new IllegalStateException("Native flat-world quest prevention did not qualify; no next-case state reset");
                }
                if (resumeLava) {
                    var world = server.overworld(); var before = world.getBlockState(pos); var below = world.getBlockState(pos.below());
                    var recovery = new JsonObject(); recovery.addProperty("caseOrdinal", index);
                    recovery.addProperty("route", "Exact failed62 Lava-over-Magma fixture; fresh typed client/server custody before owned station reset, not gameplay recovery");
                    recovery.addProperty("actor", player.getUUID().toString()); recovery.addProperty("position", pos.toShortString());
                    recovery.addProperty("serverStateBefore", before.toString()); recovery.addProperty("supportBefore", below.toString());
                    recovery.addProperty("clientStateBefore", String.valueOf(lavaClientState));
                    recovery.addProperty("serverInventoryBefore", player.getInventory().save(new net.minecraft.nbt.ListTag()).toString());
                    stationRecoveries.add(recovery);
                    boolean exact = lavaClientAdmission && player.isAlive() && player.serverLevel() == world
                            && player.getUUID().toString().equals(hostCase().get("resumeHeatedLava62").getAsString())
                            && player.gameMode.getGameModeForPlayer() == GameType.CREATIVE && player.getInventory().selected == 0
                            && player.containerMenu == player.inventoryMenu && player.containerMenu.getCarried().isEmpty()
                            && pos.equals(new BlockPos(0, floor + 1, 9)) && before.is(Blocks.LAVA_CAULDRON) && below.is(Blocks.MAGMA_BLOCK)
                            && before == lavaClientState && below == lavaClientSupport
                            && world.getBlockEntity(pos) == null && world.getBlockEntity(pos.below()) == null
                            && world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(4)).isEmpty()
                            && lavaClientInventory.size() == player.getInventory().getContainerSize();
                    for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                        var expected = slot == 0 ? new ItemStack(Items.LAVA_BUCKET) : slot == 1 ? new ItemStack(Items.BUCKET) : ItemStack.EMPTY;
                        exact &= ItemStack.matches(player.getInventory().getItem(slot), expected)
                                && slot < lavaClientInventory.size() && ItemStack.matches(lavaClientInventory.get(slot), expected);
                    }
                    recovery.addProperty("guardPassed", exact);
                    if (!exact) throw new IllegalStateException("Stopped heated lava fixture62 differs; no heat/station/inventory reset");
                    world.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 3);
                    recovery.addProperty("supportAfter", world.getBlockState(pos.below()).toString());
                }
                if (resumeWater) {
                    var world = server.overworld(); var before = world.getBlockState(pos);
                    var recovery = new JsonObject(); recovery.addProperty("caseOrdinal", index);
                    recovery.addProperty("route", resumeWaterKey + ": exact failed water fixture; fresh client/server state and custody guard before station/inventory reset, not gameplay recovery");
                    recovery.addProperty("actor", player.getUUID().toString()); recovery.addProperty("position", pos.toShortString());
                    recovery.addProperty("serverStateBefore", before.toString());
                    recovery.addProperty("clientStateBefore", String.valueOf(waterClientState));
                    recovery.addProperty("serverInventoryBefore", player.getInventory().save(new net.minecraft.nbt.ListTag()).toString());
                    stationRecoveries.add(recovery);
                    boolean exact = waterClientAdmission && player.isAlive() && player.serverLevel() == world
                            && player.getUUID().toString().equals(hostCase().get(resumeWaterKey).getAsString())
                            && player.gameMode.getGameModeForPlayer() == GameType.CREATIVE && player.getInventory().selected == 0
                            && player.containerMenu == player.inventoryMenu && player.containerMenu.getCarried().isEmpty()
                            && pos.equals(new BlockPos(0, floor + 1, resumeWaterKey.equals("resumeBoundaryWater56") ? 0 : 9))
                            && before.toString().equals("Block{minecraft:water_cauldron}[boiling=false,level=3]")
                            && before == waterClientState && world.getBlockEntity(pos) == null
                            && world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(4)).isEmpty()
                            && waterClientInventory.size() == player.getInventory().getContainerSize();
                    for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                        var expected = slot == 0 ? new ItemStack(Items.WATER_BUCKET) : slot == 1 ? new ItemStack(Items.BUCKET) : ItemStack.EMPTY;
                        exact &= ItemStack.matches(player.getInventory().getItem(slot), expected)
                                && slot < waterClientInventory.size() && ItemStack.matches(waterClientInventory.get(slot), expected);
                    }
                    recovery.addProperty("guardPassed", exact);
                    if (!exact) throw new IllegalStateException("Known " + resumeWaterKey + " fixture differs; no station/inventory reset");
                }
                if (!resetAfterCase && hostCase().has("recoverEjectedJukebox")) {
                    var prior = player.serverLevel(); var tile = prior.getBlockEntity(pos);
                    ejectionStack = new ItemStack(Items.MUSIC_DISC_11);
                    int inventory = discInventoryCount(player);
                    var drops = prior.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                            new net.minecraft.world.phys.AABB(pos).inflate(4));
                    var recovery = new JsonObject(); recovery.addProperty("caseOrdinal", index);
                    recovery.addProperty("route", "Exact prior29 unoccupied native jukebox and full two-disc inventory setup recovery; not gameplay recovery");
                    recovery.addProperty("position", pos.toShortString()); recovery.addProperty("state", prior.getBlockState(pos).toString());
                    recovery.addProperty("matchingInventoryCount", inventory); recovery.addProperty("nearbyDrops", drops.size());
                    recovery.addProperty("nativeRecordEmpty", tile instanceof net.minecraft.world.level.block.entity.JukeboxBlockEntity j && j.getTheItem().isEmpty());
                    stationRecoveries.add(recovery);
                    if (!prior.getBlockState(pos).is(Blocks.JUKEBOX)
                            || prior.getBlockState(pos).getValue(BlockStateProperties.HAS_RECORD)
                            || tile == null || tile.getClass() != net.minecraft.world.level.block.entity.JukeboxBlockEntity.class
                            || !recovery.get("nativeRecordEmpty").getAsBoolean() || inventory != 2 || !drops.isEmpty())
                        throw new IllegalStateException("Prior29 native ejection custody recovery refused: " + recovery);
                    recovery.addProperty("passedBeforeReset", true);
                }
                if (!resetAfterCase && (hostCase().has("recoverOccupiedJukebox") || hostCase().has("recoverPreparedJukebox"))) {
                    var world = server.overworld(); var before = world.getBlockState(pos); var tile = world.getBlockEntity(pos);
                    boolean occupied = !hostCase().has("recoverPreparedJukebox");
                    if (!before.is(Blocks.JUKEBOX) || before.getValue(BlockStateProperties.HAS_RECORD) != occupied
                            || !(tile instanceof net.minecraft.world.level.block.entity.JukeboxBlockEntity jukebox)
                            || tile.getClass() != net.minecraft.world.level.block.entity.JukeboxBlockEntity.class
                            || !ItemStack.matches(jukebox.getTheItem(), new ItemStack(Items.MUSIC_DISC_11)))
                        throw new IllegalStateException("Prior owned jukebox recovery refused: expected has_record=" + occupied
                                + "/one original disc 11; observed state=" + before + ", tile="
                                + (tile == null ? "absent" : tile.getClass().getName()) + ", item="
                                + (tile instanceof net.minecraft.world.level.block.entity.JukeboxBlockEntity j ? j.getTheItem() : "unavailable"));
                    var recovery = new JsonObject(); recovery.addProperty("caseOrdinal", index);
                    recovery.addProperty("position", pos.toShortString()); recovery.addProperty("beforeState", before.toString());
                    recovery.addProperty("beforeItem", jukebox.getTheItem().toString());
                    recovery.addProperty("expectedHasRecord", occupied);
                    recovery.addProperty("nativeItemAndComponentsMatch", true); stationRecoveries.add(recovery);
                }
                if (!resetAfterCase && hostCase().has("resumeStaticDyeMain")) {
                    var world = server.overworld(); var before = world.getBlockState(pos); var fluid = nativeSoftFluid(world, pos);
                    var recovery = new JsonObject(); recovery.addProperty("caseOrdinal", index);
                    recovery.addProperty("route", "Known static DYE main-hand observation failure: actual40 authority captured before oracle; strict native-state/custody guard before owned fixture reset");
                    recovery.addProperty("serverStateBefore", before.toString()); recovery.add("serverFluidBefore", fluid);
                    recovery.addProperty("serverInventoryBefore", player.getInventory().save(new net.minecraft.nbt.ListTag()).toString());
                    recovery.addProperty("position", pos.toShortString()); recovery.addProperty("clientColorBefore", resumeClientColor);
                    recovery.add("clientFluidBefore", resumeClientFluid); stationRecoveries.add(recovery);
                    boolean exact = pos.equals(new BlockPos(0, floor + 1, 9)) && player.isAlive()
                            && player.gameMode.getGameModeForPlayer() == GameType.CREATIVE && mc.gameMode.getPlayerMode() == GameType.CREATIVE
                            && player.getInventory().selected == 0 && mc.player.getInventory().selected == 0
                            && before.toString().equals("Block{amendments:dye_cauldron}[boiling=false,level=3]")
                            && fluid.has("fluid") && fluid.get("fluid").getAsString().equals("amendments:dye") && fluid.get("count").getAsInt() == 3
                            && resumeClientState != null && resumeClientState.toString().equals(before.toString())
                            && resumeClientColor == -5231066
                            && world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(4)).isEmpty();
                    for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++)
                        exact &= ItemStack.matches(player.getInventory().getItem(slot), slot == 0 ? new ItemStack(Items.RED_DYE) : ItemStack.EMPTY);
                    recovery.addProperty("guardPassed", exact);
                    if (!exact) throw new IllegalStateException("Known static DYE main fixture differs; no inventory/station reset");
                }
                if (!resetAfterCase && hostCase().has("recoverContactLava36")) {
                    var priorPos = new BlockPos(10, floor + 1, 0); var prior = server.overworld();
                    var before = prior.getBlockState(priorPos);
                    var recovery = new JsonObject(); recovery.addProperty("caseOrdinal", index);
                    recovery.addProperty("prior", "native36 case2 lava fill before mesh observer error; authority inventory was not measured then");
                    recovery.addProperty("serverInventoryBefore", player.getInventory().save(new net.minecraft.nbt.ListTag()).toString());
                    recovery.addProperty("serverStateBefore", before.toString()); recovery.addProperty("position", priorPos.toShortString());
                    stationRecoveries.add(recovery);
                    boolean exact = player.gameMode.getGameModeForPlayer() == GameType.CREATIVE && player.isAlive()
                            && player.getInventory().selected == 0 && mc.gameMode.getPlayerMode() == GameType.CREATIVE
                            && mc.player.getInventory().selected == 0 && before.is(Blocks.LAVA_CAULDRON)
                            && prior.getBlockEntity(priorPos) == null
                            && prior.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                                    new net.minecraft.world.phys.AABB(priorPos).inflate(4)).isEmpty();
                    for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                        var expected = slot == 0 ? new ItemStack(Items.LAVA_BUCKET) : slot == 1 ? new ItemStack(Items.BUCKET) : ItemStack.EMPTY;
                        exact &= ItemStack.matches(player.getInventory().getItem(slot), expected);
                    }
                    recovery.addProperty("guardPassed", exact);
                    if (!exact) throw new IllegalStateException("Prior native36 lava fixture differs from strict declared source/custody pattern; no station/inventory reset");
                    prior.setBlock(priorPos, Blocks.CAULDRON.defaultBlockState(), 3);
                }
                if (!resetAfterCase && hostCase().has("recoverContactDye35")) {
                    var priorPos = new BlockPos(5, floor + 1, 63); var prior = server.overworld();
                    var fluid = nativeSoftFluid(prior, priorPos); var before = prior.getBlockState(priorPos);
                    var recovery = new JsonObject(); recovery.addProperty("caseOrdinal", index);
                    recovery.addProperty("prior", "native35 case2 aftersameheightdyeUse; no animatedsurface expected");
                    recovery.addProperty("serverInventoryBefore", player.getInventory().save(new net.minecraft.nbt.ListTag()).toString());
                    recovery.addProperty("serverStateBefore", before.toString()); recovery.add("serverFluidBefore", fluid);
                    stationRecoveries.add(recovery);
                    boolean exact = player.gameMode.getGameModeForPlayer() == GameType.CREATIVE && player.isAlive()
                            && player.getInventory().selected == 0 && mc.gameMode.getPlayerMode() == GameType.CREATIVE
                            && mc.player.getInventory().selected == 0 && before.toString().equals("Block{amendments:dye_cauldron}[boiling=false,level=3]")
                            && fluid.has("fluid") && fluid.get("fluid").getAsString().equals("amendments:dye")
                            && fluid.get("count").getAsInt() == 3
                            && prior.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                                    new net.minecraft.world.phys.AABB(priorPos).inflate(4)).isEmpty();
                    for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++)
                        exact &= ItemStack.matches(player.getInventory().getItem(slot), slot == 0 ? new ItemStack(Items.RED_DYE) : ItemStack.EMPTY);
                    recovery.addProperty("guardPassed", exact);
                    if (!exact) throw new IllegalStateException("Prior native35 dye fixture drifted; no station/inventory reset");
                    prior.setBlock(priorPos, Blocks.CAULDRON.defaultBlockState(), 3);
                }
                if (!resetAfterCase && hostCase().has("recoverPreActionSurvivalWater")) {
                    var priorPos = new BlockPos(0, floor + 1, 9); var prior = server.overworld();
                    boolean exact = player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL
                            && player.getInventory().selected == 0 && player.isAlive()
                            && mc.gameMode.getPlayerMode() == GameType.SURVIVAL
                            && mc.player.getInventory().selected == 0
                            && prior.getBlockState(priorPos).is(Blocks.CAULDRON) && prior.getBlockEntity(priorPos) == null
                            && prior.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                                new net.minecraft.world.phys.AABB(priorPos).inflate(4)).isEmpty();
                    for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++)
                        exact &= ItemStack.matches(player.getInventory().getItem(slot), slot == 0 ? new ItemStack(Items.WATER_BUCKET) : ItemStack.EMPTY);
                    if (!exact) throw new IllegalStateException("Prior native33 pre-action Survival fixture drifted; no reset");
                    var recovery = new JsonObject(); recovery.addProperty("caseOrdinal", index);
                    recovery.addProperty("prior", "native33 case7 blocked beforeUse; exact1waterbucket/Survival/selected0/emptycauldron/noBE/nodrops");
                    recovery.addProperty("serverInventoryBefore", player.getInventory().save(new net.minecraft.nbt.ListTag()).toString());
                    recovery.addProperty("guardPassed", true); stationRecoveries.add(recovery);
                }
                if (resetAfterCase && hostCase().has("ejectDuringEffect")) retireEjectedDisc(subject);
                JsonObject heatStage = null;
                if (magmaHeatCase()) {
                    var world = server.overworld(); var below = pos.below(); var support = world.getBlockState(below);
                    heatStage = new JsonObject(); heatStage.addProperty("caseOrdinal", index);
                    heatStage.addProperty("phase", resetAfterCase ? "teardown" : "setup");
                    heatStage.addProperty("position", below.toShortString()); heatStage.addProperty("supportBefore", support.toString());
                    heatStage.addProperty("magmaInNativeHeatTag", Blocks.MAGMA_BLOCK.defaultBlockState().is(nativeCauldronHeatTag()));
                    nativeMagmaHeatStages.add(heatStage);
                    if (!support.is(resetAfterCase ? Blocks.MAGMA_BLOCK : Blocks.STONE) || world.getBlockEntity(below) != null
                            || !heatStage.get("magmaInNativeHeatTag").getAsBoolean())
                        throw new IllegalStateException("Native magma support/tag guard refused before station/inventory reset: " + heatStage);
                }
                player.setGameMode(expectedMode);
                player.getInventory().clearContent(); player.getInventory().selected = 0; player.inventoryMenu.broadcastChanges();
                player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(0));
                var world = server.overworld();
                var bounds = new net.minecraft.world.phys.AABB(pos).inflate(2);
                if (!world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bounds).isEmpty())
                    throw new IllegalStateException("Unclassified pre-existing station drops; no cleanup performed");
                if (heatStage != null) {
                    if (resetAfterCase) world.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 3);
                    heatStage.addProperty("supportAfter", world.getBlockState(pos.below()).toString());
                    heatStage.addProperty("route", resetAfterCase
                            ? "Restore only the owned magma support to stone; native neighbor update retires boiling before quiet cleanup"
                            : "Keep cold stone through baseline; heat is introduced immediately before original Use, never by a BOILING property write");
                }
                world.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                var state = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(subject.block)).defaultBlockState();
                if (subject.initialWaterLevel > 0) state = state.setValue(BlockStateProperties.LEVEL_CAULDRON, subject.initialWaterLevel);
                if (materialBatch() && resetAfterCase) state = Blocks.CAULDRON.defaultBlockState();
                world.setBlock(pos, state, 3);
                if (!resetAfterCase) recordSubject(world, subject, pos);
                if (!resetAfterCase && fixtureFault("dirty_station")) world.setBlock(pos, Blocks.STONE.defaultBlockState(), 3);
                // The pre-replacement region was empty. Only synchronous drops from this owned block replacement are retired.
                for (var drop : world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bounds)) drop.discard();
            });
            return;
        }
        resetTicks++;
        boolean clean = mc.player.getMainHandItem().isEmpty() && mc.player.getOffhandItem().isEmpty()
                && mc.player.getInventory().selected == 0 && mc.gameMode.getPlayerMode() == expectedMode
                && !mc.player.isUsingItem() && !mc.player.swinging && !mc.options.keyUse.isDown() && !mc.options.keyAttack.isDown()
                && mc.level.getBlockState(pos).is(materialBatch() && resetAfterCase ? Blocks.CAULDRON
                        : BuiltInRegistries.BLOCK.get(ResourceLocation.parse(subject.block)))
                && nearbyParticles(pos).isEmpty() && veilParticleCount() == 0;
        var animation = nativeFwaAnimation(pos);
        clean &= fwaRetired(animation) && nativeLowReachRetired();
        if (magmaHeatCase() || coldDyeCase()) clean &= mc.level.getBlockState(pos.below()).is(Blocks.STONE);
        if (resetTicks == 1 || resetTicks % 20 == 0 || resetTicks > 240) {
            var sample = new JsonObject(); sample.addProperty("caseIndex", index);
            sample.addProperty("phase", resetAfterCase ? "teardown" : "setup"); sample.addProperty("ticks", resetTicks);
            sample.add("state", packetState(subject)); sample.addProperty("useKey", mc.options.keyUse.isDown());
            sample.addProperty("globalParticles", particleCount());
            sample.addProperty("particleDebug", mc.particleEngine.countParticles());
            if (resetTicks == 1 || resetTicks > 240) sample.add("nearbyParticles", nearbyParticles(pos));
            sample.addProperty("attackKey", mc.options.keyAttack.isDown());
            sample.addProperty("fwaClass", animation == null ? "absent" : animation.getClass().getName());
            sample.addProperty("station", pos.toShortString()); sample.addProperty("player", mc.player.position().toString());
            sample.addProperty("camera", mc.gameRenderer.getMainCamera().getPosition().toString());
            if (animation != null) {
                double now = ((Number) Class.forName("fr.madu59.fwa.FancyWorldAnimationsClient").getMethod("getPartialTick").invoke(null)).doubleValue();
                sample.addProperty("fwaNow", now); sample.addProperty("fwaProgress", (Number) animation.getClass().getMethod("getProgress", double.class).invoke(animation, now));
                sample.addProperty("fwaFinished", (Boolean) animation.getClass().getMethod("isFinished", double.class).invoke(animation, now));
            }
            if (currentFwaSectionFrustum != null && currentFwaSectionFrustum.get("caseOrdinal").getAsInt() == index)
                sample.add("nativeFwaSectionFrustum", currentFwaSectionFrustum.deepCopy());
            sample.addProperty("clean", clean); resetObservations.add(sample);
        }
        if (clean) quietTicks++; else quietTicks = 0;
        if (resetTicks > 240) throw new IllegalStateException("Packet reset did not settle; stop downstream cases: " + subject.name
                + " / " + resetObservations.get(resetObservations.size() - 1));
        if (quietTicks < 3) return;
        var measured = packetState(subject);
        if (hostRequest != null && !resetAfterCase) {
            currentPacketCase = new JsonObject(); currentPacketCase.addProperty("ordinal", index);
            currentPacketCase.addProperty("id", subject.name); currentPacketCase.addProperty("actionStarted", false);
            currentPacketCase.add("baseline", measured); packetCases.add(currentPacketCase);
            if (!measured.equals(hostCase().getAsJsonObject("baseline"))) {
                currentPacketCase.addProperty("status", "blocked");
                throw new IllegalStateException("Dirty packet baseline; native action refused");
            }
        }
        if (hostRequest != null && resetAfterCase) {
            currentPacketCase.add("reset", measured);
            boolean good = currentPacketCase.getAsJsonObject("checks").entrySet().stream().allMatch(e -> e.getValue().getAsBoolean());
            currentPacketCase.addProperty("status", good ? "pass" : "fail");
            if (!measured.equals(hostCase().getAsJsonObject("reset"))) throw new IllegalStateException("Packet reset differs; later cases blocked");
        }
        var row = new JsonObject(); row.addProperty("caseIndex", index); row.addProperty("subject", subject.name);
        row.addProperty("phase", resetAfterCase ? "teardown" : "setup"); row.addProperty("ticks", resetTicks);
        row.addProperty("nativeUseReleased", !mc.player.isUsingItem()); row.addProperty("globalParticles", particleCount());
        row.addProperty("stationParticles", nearbyParticles(pos).size()); row.addProperty("veilParticles", veilParticleCount());
        row.addProperty("fwaRetired", fwaRetired(animation)); row.addProperty("clean", true); resets.add(row);
        resetStarted = false;
        if (resetAfterCase) { index++; currentPacketCase = null; resetAfterCase = false; cleanReady = false; }
        else cleanReady = true;
    }

    /** Stale native state has no current consumer; never clear or zero the provider's state. */
    private boolean nativeLowReachRetired() throws ReflectiveOperationException {
        if (!marker.has("nativeReachEvidence") || !marker.get("nativeReachEvidence").getAsBoolean()) return true;
        var store = readField(Class.forName("strm.touchnmotion.blockuse.BlockUse"), null, "STATES");
        var state = store.getClass().getMethod("fresh", java.util.UUID.class).invoke(store, mc.player.getUUID());
        if (state == null) return true;
        var low = readField(state.getClass(), state, "lowReach");
        return !(Boolean) low.getClass().getMethod("active").invoke(low);
    }

    private boolean materialBatch() {
        return marker.has("cauldronMaterialBatch") && marker.get("cauldronMaterialBatch").getAsBoolean();
    }

    private boolean coldDyeCase() { return packetMode && hostCase().has("nativeColdDye"); }

    private boolean magmaHeatCase() { return packetMode && (hostCase().has("nativeMagmaHeat") || hostCase().has("nativeMaterialHeat")); }

    private static net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> nativeCauldronHeatTag() {
        return net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK,
                ResourceLocation.parse("amendments:cauldron_heat_source"));
    }

    private static boolean nativeBoilingWater(BlockState state) {
        if (!state.is(Blocks.WATER_CAULDRON)
                || !state.getBlock().getClass().getName().equals("net.mehvahdjukaar.amendments.common.block.BoilingWaterCauldronBlock")) return false;
        return Boolean.TRUE.equals(nativeBoilingProperty(state));
    }

    /** The native block owns whether it has a boiling property; never add or set one. */
    private static Boolean nativeBoilingProperty(BlockState state) {
        for (var entry : state.getValues().entrySet())
            if (entry.getKey().getName().equals("boiling")) {
                if (!(entry.getKey() instanceof net.minecraft.world.level.block.state.properties.BooleanProperty)
                        || !(entry.getValue() instanceof Boolean value))
                    throw new IllegalStateException("Native boiling property has an unsupported type");
                return value;
            }
        return null;
    }

    private static boolean nativeBoilingPolicy(JsonObject fluid) {
        if (fluid == null || !fluid.has("nativeShouldBoil") || !fluid.get("nativeShouldBoil").isJsonPrimitive()
                || !fluid.get("nativeShouldBoil").getAsJsonPrimitive().isBoolean())
            throw new IllegalStateException("The native fluid heat policy is unavailable; no material heat verdict");
        return fluid.get("nativeShouldBoil").getAsBoolean();
    }

    private static boolean materialHeatOutcome(Subject subject, BlockState state, JsonObject fluid) {
        var boiling = nativeBoilingProperty(state);
        return switch (subject.action) {
            case "milk_fill" -> BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(ResourceLocation.parse("amendments:liquid_cauldron"))
                    && java.util.Objects.equals(boiling, nativeBoilingPolicy(fluid));
            case "dye_water" -> BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(ResourceLocation.parse("amendments:dye_cauldron"))
                    && java.util.Objects.equals(boiling, nativeBoilingPolicy(fluid));
            case "lava_fill" -> state.is(Blocks.LAVA_CAULDRON) && boiling == null;
            case "snow_fill" -> state.is(Blocks.POWDER_SNOW_CAULDRON) && boiling == null;
            default -> throw new IllegalStateException("Unsupported native material heat outcome");
        };
    }

    @FunctionalInterface private interface ThrowingRunnable { void run() throws Exception; }
}
