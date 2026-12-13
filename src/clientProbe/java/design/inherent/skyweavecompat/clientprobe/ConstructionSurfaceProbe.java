package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.tazer.offgrid.world.Cells;
import dev.tazer.offgrid.world.Connections;
import dev.tazer.offgrid.world.Overlays;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

/** One bounded station for source-admitted material/connection discriminators. */
final class ConstructionSurfaceProbe {
    private static final BlockPos A = new BlockPos(5, 83, 0);
    private static final BlockPos B = A.east();
    private static final BlockPos C = B.east();
    private static boolean nativeModeApplied;
    private static boolean nativeModeReturning;
    private static boolean activeDoorRoundTrip;
    private static int nativeModeMinimumCompileId;
    private static JsonArray nativeModeActions = new JsonArray();
    private static final java.util.Map<String, String> FAMILY_BLOCKS = java.util.Map.ofEntries(
            java.util.Map.entry("create_step", "create:copycat_step"), java.util.Map.entry("create_panel", "create:copycat_panel"),
            java.util.Map.entry("connected_slab", "create_connected:copycat_slab"),
            java.util.Map.entry("connected_fence", "create_connected:copycat_fence"), java.util.Map.entry("connected_stairs", "create_connected:copycat_stairs"),
            java.util.Map.entry("copycats_slab", "copycats:copycat_slab"), java.util.Map.entry("copycats_slope", "copycats:copycat_slope"),
            java.util.Map.entry("copycats_pipe", "copycats:copycat_fluid_pipe"), java.util.Map.entry("copycats_glass_pipe", "copycats:copycat_glass_fluid_pipe"),
            java.util.Map.entry("linear", "linearbearing:slippery_copycat"), java.util.Map.entry("wing", "createpropulsion:copycat_wing"),
            java.util.Map.entry("aero_desk", "aeroworks:copycat_control_desk"), java.util.Map.entry("aero_stand", "aeroworks:copycat_control_stand"),
            java.util.Map.entry("heavy", "sim_copycats:super_heavy_copycat"));
    private static String activeFamilyBlock;
    private static String activeDoorSurround = "none";
    private static int familyReadyTicks;
    private static JsonObject activeZoneMaterials;
    private static String activeFamilyNeighbors="none";
    private static Boolean activeFamilyCt;
    private static boolean nativeLinearFallback;
    private static JsonObject fixtureLightingBefore;

    static boolean familyCase(String id) {
        if (!id.startsWith("surface_family_")) return false;
        String suffix = id.substring("surface_family_".length());
        return (suffix.endsWith("_glass") || suffix.endsWith("_stone") || suffix.endsWith("_bars") || suffix.endsWith("_framed") || suffix.endsWith("_casing"))
                && FAMILY_BLOCKS.containsKey(suffix.substring(0, suffix.lastIndexOf('_')));
    }
    static String familyBlock(String id) { String s = id.substring("surface_family_".length()); return FAMILY_BLOCKS.get(s.substring(0, s.lastIndexOf('_'))); }
    private static String familyMaterial(String id) { return id.endsWith("_casing")?"create:andesite_casing":id.endsWith("_framed")?"create:framed_glass":id.endsWith("_stone") ? "minecraft:stone" : id.endsWith("_bars") ? "minecraft:iron_bars" : "minecraft:glass"; }
    private static List<BlockPos> familyPositions(){return activeFamilyNeighbors.equals("none")?List.of(B):List.of(A,B,C);}
    private static final List<BlockPos> OWNED = BlockPos.betweenClosedStream(4, 82, -1, 8, 85, 7).map(BlockPos::immutable).toList();
    private static final net.minecraft.world.phys.AABB ITEM_AREA = new net.minecraft.world.phys.AABB(4, 81, -1, 9, 87, 8);
    private ConstructionSurfaceProbe() {}

    static JsonObject state(Minecraft mc) throws Exception {
        var server = mc.getSingleplayerServer();
        var value = server.submit(() -> state(server.overworld())).get(5, TimeUnit.SECONDS);
        var client = state(mc.level);
        value.addProperty("clientStationBlocks", client.get("stationBlocks").getAsInt());
        value.addProperty("clientStationOverlays", client.get("stationOverlays").getAsInt());
        value.addProperty("clientStationBlockEntities", client.get("stationBlockEntities").getAsInt());
        value.addProperty("clientStationItems", client.get("stationItems").getAsInt());
        return value;
    }

    private static JsonObject state(net.minecraft.world.level.Level level) {
        int blocks = 0, overlays = 0, entities = 0;
        for (var pos : OWNED) {
            if (!level.getBlockState(pos).isAir()) blocks++;
            overlays += Cells.overlays(level, pos).size();
            if (level.getBlockEntity(pos) != null) entities++;
        }
        var value = new JsonObject(); value.addProperty("stationBlocks", blocks);
        value.addProperty("stationOverlays", overlays); value.addProperty("stationBlockEntities", entities);
        value.addProperty("stationItems", level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, ITEM_AREA).size()); return value;
    }

    static void setup(Minecraft mc, String id, JsonObject plan) throws Exception {
        nativeModeApplied = false; nativeModeReturning = false; nativeModeMinimumCompileId = 0; nativeModeActions = new JsonArray();
        activeDoorRoundTrip = plan.has("doorModeRoundTrip") && plan.get("doorModeRoundTrip").getAsBoolean();
        activeDoorSurround = plan.has("doorSurround") ? plan.get("doorSurround").getAsString() : "none";
        if (!List.of("none", "glass_blocks", "glass_panes").contains(activeDoorSurround)
                || !id.startsWith("surface_door_") && !activeDoorSurround.equals("none"))
            throw new IllegalArgumentException("Unsupported door context fixture");
        activeFamilyBlock = familyCase(id) ? familyBlock(id) : null;
        nativeLinearFallback=plan.has("nativeLinearFallback")&&plan.get("nativeLinearFallback").getAsBoolean();
        if(nativeLinearFallback && (!"linearbearing:slippery_copycat".equals(activeFamilyBlock)
                || design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.LINEAR_COPYCAT_MATERIALS)))
            throw new IllegalArgumentException("Native Linear placeholder control requires the exact model and explicit disabled repair");
        activeFamilyNeighbors=plan.has("familyNeighbors")?plan.get("familyNeighbors").getAsString():"none";
        activeFamilyCt=plan.has("familyCt")?plan.get("familyCt").getAsBoolean():null;
        if(!List.of("none","matching","unlike").contains(activeFamilyNeighbors) || activeFamilyBlock==null && !activeFamilyNeighbors.equals("none"))
            throw new IllegalArgumentException("Unsupported family neighbour fixture");
        activeZoneMaterials=plan.has("zoneMaterials")?plan.getAsJsonObject("zoneMaterials").deepCopy():null;
        if(activeZoneMaterials!=null && (activeFamilyBlock==null || !activeFamilyBlock.startsWith("aeroworks:")
                || !activeZoneMaterials.keySet().equals(java.util.Set.of("FRAME","PANEL"))
                || activeZoneMaterials.entrySet().stream().anyMatch(e->!java.util.Set.of("minecraft:glass","minecraft:stone").contains(e.getValue().getAsString()))))
            throw new IllegalArgumentException("Exact native FRAME/PANEL fixture materials required");
        familyReadyTicks = 0;
        ConstructionRenderWitness.begin(id);
        var server = mc.getSingleplayerServer();
        server.submit(() -> {
            var level = server.overworld(); var player = server.getPlayerList().getPlayer(mc.player.getUUID());
            if (state(level).entrySet().stream().anyMatch(e -> e.getValue().getAsInt() != 0))
                throw new IllegalStateException("Surface station was not clean before setup");
            if (fixtureLightingBefore == null) {
                fixtureLightingBefore = new JsonObject(); fixtureLightingBefore.addProperty("dayTime", level.getDayTime());
                fixtureLightingBefore.addProperty("daylightCycle", level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DAYLIGHT));
                fixtureLightingBefore.addProperty("weatherCycle", level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_WEATHER_CYCLE));
                fixtureLightingBefore.addProperty("raining", level.isRaining());
            }
            // Explicit review-world lighting policy, applied before actions. Native game ticks keep running.
            level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false, server);
            level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_WEATHER_CYCLE).set(false, server);
            level.setDayTime(6000); level.setWeatherParameters(6000, 0, false, false);
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTimePacket(level.getGameTime(), 6000, false));
            for (int x = 4; x <= 8; x++) level.setBlockAndUpdate(new BlockPos(x, 82, 0), Blocks.SMOOTH_STONE.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(6, 82, 6), Blocks.SMOOTH_STONE.defaultBlockState());
            if (familyCase(id)) {
                var key = ResourceLocation.parse(activeFamilyBlock);
                if (!BuiltInRegistries.BLOCK.containsKey(key)) throw new IllegalStateException("Family subject absent: " + key);
                if (key.getNamespace().equals("create_connected")) migrationPolicy();
                for(var at:familyPositions()) level.setBlockAndUpdate(at, BuiltInRegistries.BLOCK.get(key).defaultBlockState());
            } else if (id.startsWith("surface_door_")) {
                var key = ResourceLocation.parse("copycats:copycat_sliding_door");
                if (!BuiltInRegistries.BLOCK.containsKey(key)) throw new IllegalStateException("Native sliding door absent");
                var door = BuiltInRegistries.BLOCK.get(key).defaultBlockState();
                if (plan.has("doorFacing")) {
                    var direction = Direction.byName(plan.get("doorFacing").getAsString());
                    if (direction == null || !direction.getAxis().isHorizontal()) throw new IllegalArgumentException("Horizontal door fixture facing required");
                    door = door.setValue(DoorBlock.FACING, direction);
                }
                if (!activeDoorSurround.equals("none")) {
                    var surround = activeDoorSurround.equals("glass_blocks") ? Blocks.GLASS.defaultBlockState()
                            : Connections.along(Blocks.GLASS_PANE.defaultBlockState(), Direction.Axis.X);
                    for (var pos : List.of(A, A.above(), C, C.above())) level.setBlockAndUpdate(pos, surround);
                }
                level.setBlockAndUpdate(B, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
                level.setBlockAndUpdate(B.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
            } else {
                var pane = Connections.along(Blocks.GLASS_PANE.defaultBlockState(), Direction.Axis.X);
                level.setBlockAndUpdate(A, pane); level.setBlockAndUpdate(C, pane);
                if (id.equals("surface_logged_panes")) {
                    level.setBlockAndUpdate(B, Blocks.POLISHED_GRANITE_SLAB.defaultBlockState());
                    var logged = Overlays.add(level, B, pane, Vec3.ZERO, null);
                    if (logged == null) throw new IllegalStateException("Native glasslogged station placement refused");
                } else {
                    level.setBlockAndUpdate(B, pane);
                    for (var pos : List.of(A, B, C)) level.setBlockAndUpdate(pos,
                            net.minecraft.world.level.block.Block.updateFromNeighbourShapes(level.getBlockState(pos), level, pos));
                }
            }
            player.setGameMode(GameType.CREATIVE); player.getAbilities().flying = true; player.onUpdateAbilities();
            player.teleportTo(level, 6.5, id.endsWith("_below") ? 82.05 : 83, 2.8, java.util.Set.of(), 180, id.endsWith("_below") ? -10 : 3);
            return true;
        }).get(5, TimeUnit.SECONDS);
        mc.options.hideGui = true;
        if (familyCase(id)) {
          for(var materialPos:familyPositions()) {
            var parts = server.submit(() -> {
                var entity = server.overworld().getBlockEntity(materialPos);
                if (entity instanceof com.copycatsplus.copycats.foundation.copycat.multistate.IMultiStateCopycatBlockEntity multi)
                    return List.copyOf(multi.getMaterialItemStorage().getAllProperties());
                return List.<String>of();
            }).get(5, TimeUnit.SECONDS);
            if (activeZoneMaterials!=null) {
                for(var e:activeZoneMaterials.entrySet()){
                    var command=position(materialPos);command.addProperty("zone",e.getKey());command.addProperty("material",e.getValue().getAsString());ClientTransparencyProbe.material(mc,command);
                }
            } else if (parts.isEmpty()) {
                var command = position(materialPos); command.addProperty("material",!materialPos.equals(B)&&activeFamilyNeighbors.equals("unlike")?"minecraft:stone":familyMaterial(id)); ClientTransparencyProbe.material(mc, command);
            } else for (var part : parts) {
                var command = position(materialPos); command.addProperty("material",!materialPos.equals(B)&&activeFamilyNeighbors.equals("unlike")?"minecraft:stone":familyMaterial(id)); command.addProperty("part", part); ClientTransparencyProbe.material(mc, command);
            }
            if(activeFamilyCt!=null){
                if(parts.isEmpty()){var command=position(materialPos);command.addProperty("value",activeFamilyCt);ClientTransparencyProbe.connectedTextures(mc,command);}
                else for(var part:parts){var command=position(materialPos);command.addProperty("part",part);command.addProperty("value",activeFamilyCt);ClientTransparencyProbe.connectedTextures(mc,command);}
            }
          }
        }
        if (id.startsWith("surface_door_")) {
            for (var pos : List.of(B, B.above())) {
                var command = position(pos);
                command.addProperty("material", doorMaterial(id));
                ClientTransparencyProbe.material(mc, command);
            }
        }
    }

    static boolean ready(Minecraft mc, String id) throws Exception {
        if (mc.player == null || mc.screen != null || mc.getOverlay() != null || mc.player.position().distanceTo(new Vec3(6.5, id.endsWith("_below") ? 82.05 : 83, 2.8)) > .15) return false;
        if (mc.level.getDayTime() != 6000 || mc.level.isRaining() || mc.level.isThundering() || mc.level.getRainLevel(1) != 0) return false;
        if (familyCase(id)) {
            if (mc.level.getBlockEntity(B) == null || !familyBlock(id).startsWith("aeroworks:")
                    && mc.level.getModelData(B) == net.neoforged.neoforge.client.model.data.ModelData.EMPTY) return false;
            var command = position(B);
            var observed = ClientTransparencyProbe.inspect(mc, command);
            boolean ready = observed.getAsJsonObject("materials").entrySet().stream().anyMatch(e -> e.getValue().getAsString().equals(familyMaterial(id)))
                    && observed.get("totalQuads").getAsInt() > 0;
            if(activeZoneMaterials!=null)ready &= observed.getAsJsonObject("materials").equals(activeZoneMaterials);
            if (!ready) { familyReadyTicks = 0; return false; }
            if (!mc.getSingleplayerServer().submit(() -> BuiltInRegistries.BLOCK.getKey(mc.getSingleplayerServer().overworld().getBlockState(B).getBlock()).toString().equals(activeFamilyBlock)).get(5, TimeUnit.SECONDS))
                throw new IllegalStateException("Family fixture changed registry identity while waiting for settled material");
            return ++familyReadyTicks >= 40;
        }
        if (id.startsWith("surface_door_")) {
            var material = id.equals("surface_door_stone") ? Blocks.STONE : Blocks.GLASS;
            for (var pos : List.of(B, B.above())) {
                if (mc.level.getBlockEntity(pos) == null) return false;
                var incoming = mc.level.getModelData(pos);
                if (incoming == net.neoforged.neoforge.client.model.data.ModelData.EMPTY) return false;
                var state = mc.level.getBlockState(pos); var model = mc.getBlockRenderer().getBlockModel(state);
                var data = model.getModelData(mc.level, pos, state, incoming);
                var materials = com.copycatsplus.copycats.foundation.copycat.model.neoforge.CopycatModelNeoForge.getMaterials(data);
                if (materials.values().stream().noneMatch(value -> value.is(material))) return false;
            }
            if (Boolean.getBoolean("neighbors.probe.constructionDoorMesh")
                    && ConstructionDoorMeshTrace.latestAfter(mc, B, doorMaterial(id).substring("minecraft:".length()), nativeModeApplied ? nativeModeMinimumCompileId : 0).size() != 2) return false;
            if (nativeModeApplied && !net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer.instance().isTerrainRenderComplete()) return false;
            return true;
        }
        return !mc.level.getBlockState(A).isAir() && !mc.level.getBlockState(B).isAir() && !mc.level.getBlockState(C).isAir()
                && (!id.equals("surface_logged_panes") || !Cells.overlays(mc.level, B).isEmpty());
    }

    private static String doorMaterial(String id) { return id.equals("surface_door_stone") ? "minecraft:stone" : "minecraft:glass"; }
    static JsonArray modeActions() { return nativeModeActions; }

    static boolean applyNativeDoorMode(Minecraft mc, String id, ConstructionChiselJourney.AccessCheck access) throws Exception {
        final boolean targetCt = activeDoorRoundTrip && nativeModeReturning;
        var targets = activeDoorRoundTrip || id.startsWith("surface_door_glass_ct_off") ? List.of(B, B.above())
                : id.equals("surface_door_glass_lower_toggle") ? List.of(B) : List.<BlockPos>of();
        if (targets.isEmpty()) return true;
        if (!nativeModeApplied) {
            access.check();
            mc.getSingleplayerServer().submit(() -> {
                try {
                    access.check(); var level = mc.getSingleplayerServer().overworld();
                    var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                    if (player == null || player.isShiftKeyDown() || !player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty())
                        throw new IllegalStateException("Door mode requires owned released input and empty hands");
                    for (var pos : targets) {
                        var before = level.getBlockState(pos); var property = before.getBlock().getStateDefinition().getProperty("ct");
                        if (!(property instanceof net.minecraft.world.level.block.state.properties.BooleanProperty ct)
                                || !BuiltInRegistries.BLOCK.getKey(before.getBlock()).toString().equals("copycats:copycat_sliding_door"))
                            throw new IllegalStateException("Native door mode target differs");
                        var row = position(pos); row.addProperty("before", before.toString()); nativeModeActions.add(row);
                        if (before.getValue(ct) != targetCt) {
                            player.setShiftKeyDown(true);
                            try {
                                var method = before.getBlock().getClass().getMethod("useWithoutItem", net.minecraft.world.level.block.state.BlockState.class,
                                        net.minecraft.world.level.Level.class, BlockPos.class, net.minecraft.world.entity.player.Player.class, net.minecraft.world.phys.BlockHitResult.class);
                                var result = (net.minecraft.world.InteractionResult) method.invoke(before.getBlock(), before, level, pos, player,
                                        new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(pos), Direction.SOUTH, pos, false));
                                row.addProperty("nativeResult", result.toString());
                                if (!result.consumesAction()) throw new IllegalStateException("Native door mode interaction refused");
                            } finally { player.setShiftKeyDown(false); }
                        } else row.addProperty("alreadyChangedByNativeNeighbourUpdate", true);
                        var after = level.getBlockState(pos); row.addProperty("after", after.toString());
                        row.addProperty("otherHalfAfter", level.getBlockState(pos.equals(B) ? B.above() : B).toString());
                        if (after.getValue(ct) != targetCt || after.getValue(DoorBlock.OPEN)) throw new IllegalStateException("Native mode did not produce the requested closed CT target");
                    }
                    return true;
                } catch (Exception failure) { throw new IllegalStateException("Native door mode callback failed", failure); }
            }).get(5, TimeUnit.SECONDS);
            nativeModeMinimumCompileId = ConstructionDoorMeshTrace.maximumCompileId();
            nativeModeApplied = true; return false;
        }
        for (var pos : targets) {
            var state = mc.level.getBlockState(pos); var property = state.getBlock().getStateDefinition().getProperty("ct");
            if (!(property instanceof net.minecraft.world.level.block.state.properties.BooleanProperty ct) || state.getValue(ct) != targetCt) return false;
        }
        if (activeDoorRoundTrip && !nativeModeReturning) {
            nativeModeReturning = true; nativeModeApplied = false; return false;
        }
        return true;
    }

    static JsonArray familyMeshes(Minecraft mc,String id) {
        return ConstructionDoorMeshTrace.latest(mc,B,nativeLinearFallback?"linearbearing:block/slippery_copycat_base":familyMaterial(id).substring(familyMaterial(id).indexOf(':')+1));
    }

    static JsonObject observe(Minecraft mc, String id) throws Exception {
        var value = new JsonObject(); value.addProperty("case", id);
        value.add("fixtureLightingBeforeFirstSetup", fixtureLightingBefore);
        value.addProperty("copycatsBackfacesActive", design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.COPYCATS_BACKFACES));
        value.addProperty("linearCopiedMaterialsActive",design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.LINEAR_COPYCAT_MATERIALS));
        if (familyCase(id)) {
            var command = position(B); command.addProperty("material", familyMaterial(id)); command.addProperty("cachePhases", true);
            var subjects = new JsonArray(); subjects.add(ClientTransparencyProbe.inspect(mc, command)); value.add("subjects", subjects);
            value.addProperty("scope", "Native placed default-state renderer/material/cache fixture; unpaid material setter, no acquisition/acceptance/physics/moving claim");
            value.addProperty("materialStableClientTicks", familyReadyTicks);
            value.addProperty("familyNeighbors",activeFamilyNeighbors);
            if(activeFamilyCt!=null)value.addProperty("selectedFamilyCt",activeFamilyCt);
            var neighborSubjects=new JsonArray();
            for(var at:familyPositions())if(!at.equals(B))neighborSubjects.add(ClientTransparencyProbe.inspect(mc,position(at)));
            value.add("neighborSubjects",neighborSubjects);
            value.addProperty("nativeStoredMaterialBeforeRetirement", mc.getSingleplayerServer().submit(() -> {
                var level = mc.getSingleplayerServer().overworld(); var be = level.getBlockEntity(B);
                if (be == null) throw new IllegalStateException("Family material storage disappeared");
                return be.saveWithFullMetadata(level.registryAccess()).toString();
            }).get(5, TimeUnit.SECONDS));
            if (familyBlock(id).startsWith("create_connected:")) value.add("nativeMigrationPolicy", migrationPolicy());
            return value;
        }
        if (id.startsWith("surface_door_")) {
            value.add("nativeModeActions", nativeModeActions);
        value.addProperty("nativeModeRoundTripComplete", activeDoorRoundTrip && nativeModeReturning && nativeModeApplied);
        value.addProperty("nativeModeMinimumCompileId", nativeModeMinimumCompileId);
            value.addProperty("nativeModeScope", "Native empty-hand block-use callback on owned sneaking server actor; no physical gesture or TCP claim");
            var states = new JsonArray();
            for (var pos : List.of(B, B.above())) {
                var state = mc.level.getBlockState(pos);
                var property = (net.minecraft.world.level.block.state.properties.BooleanProperty) state.getBlock().getStateDefinition().getProperty("ct");
                states.add(state.getValue(property));
            }
            value.add("doorCtStates", states);
            if (Boolean.getBoolean("neighbors.probe.constructionDoorMesh")) {
                value.add("actualSodiumCompileHistory", ConstructionDoorMeshTrace.snapshot());
                value.add("actualSodiumCompiledMeshes", ConstructionDoorMeshTrace.latest(mc, B, doorMaterial(id).substring("minecraft:".length())));
                value.addProperty("meshObservationScope", "Original native block buffer push and encoded bytes, latest completed matching-state compilation; not per-image fresh push or GPU upload proof");
            }
            var camera = mc.gameRenderer.getMainCamera();
            value.addProperty("actualCameraPosition", camera.getPosition().toString());
            value.addProperty("actualCameraPitch", camera.getXRot());
            value.addProperty("actualCameraYaw", camera.getYRot());
            value.addProperty("clientSneakReleased", !mc.player.isShiftKeyDown());
            value.addProperty("serverSneakReleased", mc.getSingleplayerServer().submit(() -> !mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()).isShiftKeyDown()).get(5, TimeUnit.SECONDS));
        }
        if (id.startsWith("surface_door_")) {
            value.addProperty("declaredDoorSurround", activeDoorSurround);
            var context = new JsonArray();
            for (var pos : List.of(A, A.above(), C, C.above())) {
                var entry = position(pos); entry.addProperty("nativeClientState", mc.level.getBlockState(pos).toString()); context.add(entry);
            }
            value.add("actualDoorSurround", context);
        }
        var subjects = new JsonArray(); value.add("subjects", subjects);
        for (var pos : id.startsWith("surface_door_") ? List.of(B, B.above()) : List.of(A, B, C)) {
            var command = position(pos);
            if (id.startsWith("surface_door_")) {
                command.addProperty("material", doorMaterial(id));
                command.addProperty("cachePhases", true);
            }
            subjects.add(ClientTransparencyProbe.inspect(mc, command));
        }
        if (!id.startsWith("surface_door_")) {
            var sliceType = Class.forName("net.caffeinemc.mods.sodium.client.world.LevelSlice");
            var cacheType = Class.forName("net.caffeinemc.mods.sodium.client.world.cloned.ClonedChunkSectionCache");
            var cache = cacheType.getConstructor(net.minecraft.world.level.Level.class).newInstance(mc.level);
            var context = sliceType.getMethod("prepare", net.minecraft.world.level.Level.class, net.minecraft.core.SectionPos.class, cacheType)
                    .invoke(null, mc.level, net.minecraft.core.SectionPos.of(A), cache);
            if (context == null) throw new IllegalStateException("Native Sodium section unavailable");
            var slice = sliceType.getConstructor(net.minecraft.client.multiplayer.ClientLevel.class).newInstance(mc.level);
            sliceType.getMethod("copyData", context.getClass()).invoke(slice, context);
            try {
                var getter = (net.minecraft.world.level.BlockAndTintGetter) slice;
                var asking = mc.level.getBlockState(A);
                value.addProperty("actualHost", mc.level.getBlockState(B).toString());
                value.addProperty("levelScopedNeighbor", Connections.viewing(asking, A, () -> mc.level.getBlockState(B)).toString());
                value.addProperty("sliceScopedNeighbor", Connections.viewing(asking, A, () -> getter.getBlockState(B)).toString());
                value.addProperty("scopeRestored", Connections.viewedAt(mc.level, B) == null);
                var occlusionType = Class.forName("net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockOcclusionCache");
                var occlusion = occlusionType.getConstructor().newInstance();
                var shouldDraw = occlusionType.getMethod("shouldDrawSide", net.minecraft.world.level.block.state.BlockState.class,
                        net.minecraft.world.level.BlockGetter.class, BlockPos.class, Direction.class);
                value.addProperty("sodiumNativeDrawsInnerCap", (boolean) shouldDraw.invoke(occlusion, asking, getter, A, Direction.EAST));
                value.addProperty("sodiumScopedDrawsInnerCap", Connections.viewing(asking, A, () -> {
                    try { return (boolean) shouldDraw.invoke(occlusion, asking, getter, A, Direction.EAST); }
                    catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
                }));
                value.addProperty("scopeRestoredAfterNativeCulling", Connections.viewedAt(getter, A) == null);
                var model = mc.getBlockRenderer().getBlockModel(asking);
                var witness = new JsonObject();
                var wrapped = java.lang.reflect.Proxy.newProxyInstance(net.minecraft.client.resources.model.BakedModel.class.getClassLoader(),
                        new Class<?>[]{net.minecraft.client.resources.model.BakedModel.class}, (proxy, method, args) -> {
                            if (method.getName().equals("getModelData")) {
                                witness.addProperty("viewerInsideNativeBoundary", Connections.viewedAt(getter, A) != null);
                                witness.addProperty("neighborInsideNativeBoundary", getter.getBlockState(B).toString());
                            }
                            try { return method.invoke(model, args); }
                            catch (java.lang.reflect.InvocationTargetException failure) { throw failure.getCause(); }
                        });
                var accessType = Class.forName("net.caffeinemc.mods.sodium.neoforge.model.NeoForgeModelAccess");
                var nativeAccess = accessType.getConstructor().newInstance();
                var dataType = Class.forName("net.caffeinemc.mods.sodium.client.services.SodiumModelData");
                var nativeData = accessType.getMethod("getModelData", sliceType, net.minecraft.client.resources.model.BakedModel.class,
                        net.minecraft.world.level.block.state.BlockState.class, BlockPos.class, dataType)
                        .invoke(nativeAccess, slice, wrapped, asking, A, net.neoforged.neoforge.client.model.data.ModelData.EMPTY);
                witness.addProperty("returnedNativeModelData", nativeData instanceof net.neoforged.neoforge.client.model.data.ModelData);
                witness.addProperty("scopeRestoredAfterNativeBoundary", Connections.viewedAt(getter, A) == null);
                value.add("nativeModelDataBoundary", witness);
                var cacheClass = Class.forName("com.supermartijn642.fusion.texture.types.connecting.SurroundingBlockCache");
                var constructor = cacheClass.getConstructor(net.minecraft.world.level.BlockAndTintGetter.class, BlockPos.class,
                        net.minecraft.world.level.block.state.BlockState.class);
                var cacheRead = cacheClass.getMethod("getState", int.class, int.class, int.class);
                value.addProperty("fusionLazySliceNeighbor", String.valueOf(cacheRead.invoke(constructor.newInstance(getter, A, asking), 1, 0, 0)));
                value.addProperty("fusionLazyLevelNeighbor", String.valueOf(cacheRead.invoke(constructor.newInstance(mc.level, A, asking), 1, 0, 0)));
                var injected = new IllegalStateException("construction-owned-Fusion-reader-fault");
                var fault = new JsonObject();
                var refusing = java.lang.reflect.Proxy.newProxyInstance(net.minecraft.world.level.BlockAndTintGetter.class.getClassLoader(),
                        new Class<?>[]{net.minecraft.world.level.BlockAndTintGetter.class}, (proxy, method, args) -> {
                            if (method.getName().equals("getBlockState")) {
                                fault.addProperty("viewerInsideFault", Connections.viewedAt(getter, A) != null);
                                throw injected;
                            }
                            try { return method.invoke(getter, args); }
                            catch (java.lang.reflect.InvocationTargetException failure) { throw failure.getCause(); }
                        });
                try {
                    cacheRead.invoke(constructor.newInstance(refusing, A, asking), 1, 0, 0);
                    throw new IllegalStateException("Native Fusion reader swallowed the injected failure");
                } catch (java.lang.reflect.InvocationTargetException failure) {
                    if (failure.getCause() != injected) throw failure;
                    fault.addProperty("sameException", true);
                }
                fault.addProperty("scopeRestored", Connections.viewedAt(getter, A) == null);
                value.add("fusionReaderFault", fault);
                value.addProperty("sliceHostUnchangedOutsideScope", getter.getBlockState(B).equals(mc.level.getBlockState(B)));
            } finally { sliceType.getMethod("reset").invoke(slice); }
        }
        value.addProperty("scope", "Actual placed materials/model quads and native scoped neighbor reads; screenshot requires separate ready frame. No kinetic/shader/remote acceptance.");
        return value;
    }

    static JsonObject recoverInterruptedDoor(Minecraft mc) throws Exception {
        var server = mc.getSingleplayerServer();
        var receipt = server.submit(() -> {
            var level = server.overworld(); var value = state(level);
            if (value.get("stationBlocks").getAsInt() != 8 || value.get("stationOverlays").getAsInt() != 0
                    || value.get("stationBlockEntities").getAsInt() != 2)
                throw new IllegalStateException("Interrupted station differs from the retained native19 setup");
            for (var pos : OWNED) {
                var state = level.getBlockState(pos);
                boolean base = pos.getY() == 82 && ((pos.getZ() == 0 && pos.getX() >= 4 && pos.getX() <= 8)
                        || pos.equals(new BlockPos(6, 82, 6)));
                if (base && !state.is(Blocks.SMOOTH_STONE)) throw new IllegalStateException("Unknown recovery support " + pos);
                else if (pos.equals(B) || pos.equals(B.above())) {
                    if (!BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals("copycats:copycat_sliding_door"))
                        throw new IllegalStateException("Unknown interrupted door " + pos);
                    var entity = level.getBlockEntity(pos);
                    var tag = entity.saveWithFullMetadata(level.registryAccess()).toString();
                    if (tag.length() > 16384) throw new IllegalStateException("Recovery BE witness budget exceeded");
                    value.addProperty(pos.toShortString(), tag);
                } else if (!base && !state.isAir()) throw new IllegalStateException("Unexpected station block " + pos);
            }
            return value;
        }).get(5, TimeUnit.SECONDS);
        reset(mc); return receipt;
    }

    static JsonObject recoverInternalBars56(Minecraft mc, ConstructionChiselJourney.AccessCheck access) throws Exception {
        access.check();
        var observed = mc.getSingleplayerServer().submit(() -> {
            try { access.check(); } catch (Exception e) { throw new IllegalStateException(e); }
            var level = mc.getSingleplayerServer().overworld(); var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
            if (player == null || !player.isAlive() || player.getHealth() != 20 || player.getFoodData().getFoodLevel() != 20
                    || !player.getInventory().isEmpty() || !player.containerMenu.getCarried().isEmpty()
                    || !level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, ITEM_AREA).isEmpty())
                throw new IllegalStateException("56 internal-bars fixture actor/custody changed");
            int count = 0;
            for (var pos : OWNED) {
                var state = level.getBlockState(pos); var cell = Cells.get(level, pos);
                if (level.getBlockEntity(pos) != null || cell != null && !cell.isEmpty()) throw new IllegalStateException("56 unexpected stored data");
                if (state.isAir()) continue; count++;
                boolean support = pos.getY() == 82 && pos.getZ() == 0 && pos.getX() >= 4 && pos.getX() <= 8 || pos.equals(new BlockPos(6, 82, 6));
                if (support ? !state.is(Blocks.SMOOTH_STONE) : !pos.equals(B) || !BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals("create:copycat_bars"))
                    throw new IllegalStateException("56 fixture block changed: " + pos + ":" + state);
            }
            if (count != 7) throw new IllegalStateException("56 fixture membership changed");
            return state(level);
        }).get(5, TimeUnit.SECONDS);
        activeFamilyBlock = "create:copycat_bars";
        observed.add("fixtureRetirement", reset(mc)); return observed;
    }

    private static JsonObject migrationPolicy() {
        try {
            var common = Class.forName("com.hlysine.create_connected.config.CCConfigs").getMethod("common").invoke(null);
            var value = new JsonObject();
            for (var key : List.of("migrateCopycatsOnBlockUpdate", "migrateCopycatsOnInitialize")) {
                var config = common.getClass().getField(key).get(common);
                boolean enabled = (boolean) config.getClass().getMethod("get").invoke(config); value.addProperty(key, enabled);
                if (enabled) throw new IllegalStateException("Lossless native migration is unqualified; fixture requires explicit disabled policy: " + key);
            }
            return value;
        } catch (ReflectiveOperationException failure) { throw new IllegalStateException("Connected migration configuration binding differs", failure); }
    }

    static JsonObject recoverMigratedSlab57(Minecraft mc, ConstructionChiselJourney.AccessCheck access) throws Exception {
        access.check();
        var observed = mc.getSingleplayerServer().submit(() -> {
            try { access.check(); } catch (Exception e) { throw new IllegalStateException(e); }
            var level = mc.getSingleplayerServer().overworld(); var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
            if (player == null || !player.isAlive() || player.getHealth() != 20 || !player.getInventory().isEmpty()
                    || !player.containerMenu.getCarried().isEmpty() || !level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, ITEM_AREA).isEmpty())
                throw new IllegalStateException("57 migrated-slab custody/actor changed");
            int blocks = 0;
            for (var pos : OWNED) {
                var state = level.getBlockState(pos); var cell = Cells.get(level, pos);
                if (cell != null && !cell.isEmpty()) throw new IllegalStateException("57 fixture gained Offgrid data");
                if (state.isAir()) { if (level.getBlockEntity(pos) != null) throw new IllegalStateException("57 unexpected empty-cell data"); continue; }
                blocks++;
                boolean support = pos.getY() == 82 && pos.getZ() == 0 && pos.getX() >= 4 && pos.getX() <= 8 || pos.equals(new BlockPos(6, 82, 6));
                if (support) {
                    if (!state.is(Blocks.SMOOTH_STONE) || level.getBlockEntity(pos) != null) throw new IllegalStateException("57 support changed");
                } else if (!pos.equals(B) || !BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals("copycats:copycat_slab"))
                    throw new IllegalStateException("57 migrated subject changed");
            }
            if (blocks != 7 || !(level.getBlockEntity(B) instanceof com.copycatsplus.copycats.foundation.copycat.multistate.IMultiStateCopycatBlockEntity multi)
                    || !multi.getMaterialItemStorage().getAllProperties().equals(java.util.Set.of("top", "bottom"))
                    || multi.getMaterialItemStorage().getAllConsumedItems().stream().anyMatch(s -> !s.isEmpty())
                    || multi.getMaterialItemStorage().getAllMaterials().stream().anyMatch(s -> !BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString().equals("create:copycat_base")))
                throw new IllegalStateException("57 exact saved empty migrated material state changed");
            var row = state(level); row.addProperty("nativeBeforeFixtureRetirement", level.getBlockEntity(B).saveWithFullMetadata(level.registryAccess()).toString());
            row.add("nativeMigrationPolicy", migrationPolicy()); return row;
        }).get(5, TimeUnit.SECONDS);
        activeFamilyBlock = "copycats:copycat_slab"; observed.add("fixtureRetirement", reset(mc)); return observed;
    }

    static JsonObject recoverCommonPanel187(Minecraft mc) throws Exception {
        var receipt = mc.getSingleplayerServer().submit(() -> {
            var level = mc.getSingleplayerServer().overworld(); var observed = state(level);
            if (observed.get("stationBlocks").getAsInt()!=7 || observed.get("stationBlockEntities").getAsInt()!=1
                    || observed.get("stationOverlays").getAsInt()!=0 || observed.get("stationItems").getAsInt()!=0)
                throw new IllegalStateException("Interrupted187 station membership changed");
            for (var pos : OWNED) {
                var state = level.getBlockState(pos);
                boolean support = pos.getY()==82 && pos.getZ()==0 && pos.getX()>=4 && pos.getX()<=8 || pos.equals(new BlockPos(6,82,6));
                if (pos.equals(B)) {
                    if (!BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals("create:copycat_panel")
                            || !(level.getBlockEntity(pos) instanceof com.copycatsplus.copycats.foundation.copycat.ICopycatBlockEntity entity)
                            || !entity.getConsumedItem().isEmpty()) throw new IllegalStateException("Interrupted187 panel custody changed");
                    observed.addProperty("panelBeforeRetirement",level.getBlockEntity(pos).saveWithFullMetadata(level.registryAccess()).toString());
                } else if (support ? !state.is(Blocks.SMOOTH_STONE) : !state.isAir())
                    throw new IllegalStateException("Interrupted187 fixture changed: "+pos);
            }
            return observed;
        }).get(5,TimeUnit.SECONDS);
        activeFamilyBlock="create:copycat_panel";receipt.add("retirement",reset(mc));return receipt;
    }

    static JsonObject recoverCommonPipe189(Minecraft mc) throws Exception {
        return recoverCommonMaterial(mc,"copycats:copycat_fluid_pipe");
    }

    static JsonObject recoverCommonLinear190(Minecraft mc) throws Exception {
        return recoverCommonMaterial(mc,"linearbearing:slippery_copycat");
    }

    private static JsonObject recoverCommonMaterial(Minecraft mc,String blockId) throws Exception {
        var receipt=mc.getSingleplayerServer().submit(() -> {
            var level=mc.getSingleplayerServer().overworld();var observed=state(level);
            if (observed.get("stationBlocks").getAsInt()!=7 || observed.get("stationBlockEntities").getAsInt()!=1
                    || observed.get("stationOverlays").getAsInt()!=0 || observed.get("stationItems").getAsInt()!=0)throw new IllegalStateException("Interrupted189 membership changed");
            for(var pos:OWNED){
                var state=level.getBlockState(pos);boolean support=pos.getY()==82&&pos.getZ()==0&&pos.getX()>=4&&pos.getX()<=8||pos.equals(new BlockPos(6,82,6));
                if(pos.equals(B)){
                    if(!BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals(blockId)
                            || !(level.getBlockEntity(pos) instanceof com.copycatsplus.copycats.foundation.copycat.ICopycatBlockEntity entity)
                            || !entity.getConsumedItem().is(net.minecraft.world.item.Items.GLASS) || entity.getConsumedItem().getCount()!=1
                            || !entity.getConsumedItem().getComponentsPatch().isEmpty() || !entity.getMaterial().is(Blocks.GLASS))throw new IllegalStateException("Interrupted189 pipe custody changed");
                    observed.addProperty("pipeBeforeRetirement",level.getBlockEntity(pos).saveWithFullMetadata(level.registryAccess()).toString());
                }else if(support?!state.is(Blocks.SMOOTH_STONE):!state.isAir())throw new IllegalStateException("Interrupted189 fixture changed: "+pos);
            }
            return observed;
        }).get(5,TimeUnit.SECONDS);
        activeFamilyBlock=blockId;receipt.add("retirement",reset(mc));return receipt;
    }

    static JsonObject reset(Minecraft mc) throws Exception {
        ConstructionRenderWitness.end();
        mc.options.hideGui = false;
        var server = mc.getSingleplayerServer();
        return server.submit(() -> {
            var level = server.overworld();
            var materials = new JsonArray(); int blocks = 0;
            for (var pos : OWNED) {
                var state = level.getBlockState(pos); if (state.isAir()) continue; blocks++;
                var id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
                if (!java.util.Set.of("minecraft:smooth_stone", "minecraft:glass", "minecraft:glass_pane", "minecraft:polished_granite_slab", "copycats:copycat_sliding_door").contains(id)
                        && !id.equals(activeFamilyBlock))
                    throw new IllegalStateException("Unknown block in surface fixture teardown: " + id);
                if (id.equals("minecraft:glass") && !(activeDoorSurround.equals("glass_blocks")
                        && List.of(A, A.above(), C, C.above()).contains(pos)))
                    throw new IllegalStateException("Glass outside declared door context");
                var entity = level.getBlockEntity(pos);
                if (entity == null) continue;
                if (id.equals(activeFamilyBlock)) {
                    var consumed = new java.util.ArrayList<net.minecraft.world.item.ItemStack>();
                    if (entity.getClass().getName().equals("com.mred231.aeroworks.content.controls.console.ConsoleBlockEntity")) {
                        try {
                            var skin = entity.getClass().getMethod("deskSkin").invoke(entity);
                            var zoneType = Class.forName("com.mred231.aeroworks.content.controls.console.DeskSkin$Zone");
                            for (var zone : zoneType.getEnumConstants()) consumed.add((net.minecraft.world.item.ItemStack) skin.getClass().getMethod("item", zoneType).invoke(skin, zone));
                        } catch (ReflectiveOperationException failure) { throw new IllegalStateException("Console fixture native skin accessor differs", failure); }
                    } else if (entity instanceof com.copycatsplus.copycats.foundation.copycat.multistate.IMultiStateCopycatBlockEntity multi)
                        consumed.addAll(multi.getMaterialItemStorage().getAllConsumedItems());
                    else {
                        try { consumed.add((net.minecraft.world.item.ItemStack) entity.getClass().getMethod("getConsumedItem").invoke(entity)); }
                        catch (ReflectiveOperationException failure) { throw new IllegalStateException("Family material custody accessor absent", failure); }
                    }
                    for (var stack : consumed) if (!stack.isEmpty()) {
                        if (stack.getCount() != 1 || !stack.getComponentsPatch().isEmpty()
                                || !(stack.is(net.minecraft.world.item.Items.GLASS) || stack.is(net.minecraft.world.item.Items.STONE) || stack.is(net.minecraft.world.item.Items.IRON_BARS)
                                || BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals("create:framed_glass") || BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals("create:andesite_casing"))) throw new IllegalStateException("Family fixture material changed: " + stack);
                        var row = position(pos); row.addProperty("item", stack.save(level.registryAccess()).toString()); materials.add(row);
                    }
                    continue;
                }
                if (!id.equals("copycats:copycat_sliding_door") || !(entity instanceof com.copycatsplus.copycats.foundation.copycat.ICopycatBlockEntity copycat))
                    throw new IllegalStateException("Unknown stored data in surface fixture teardown");
                var consumed = copycat.getConsumedItem();
                if (!consumed.isEmpty()) {
                    if (consumed.getCount() != 1 || !consumed.getComponentsPatch().isEmpty()
                            || !(consumed.is(net.minecraft.world.item.Items.GLASS) || consumed.is(net.minecraft.world.item.Items.STONE)))
                        throw new IllegalStateException("Unexpected surface model-input custody: " + consumed);
                    var row = position(pos); row.addProperty("item", consumed.save(level.registryAccess()).toString()); materials.add(row);
                }
            }
            // Retire only validated, unpaid model-fixture inputs; this is not a gameplay recovery.
            for (var pos : OWNED) {
                var entity = level.getBlockEntity(pos);
                if (entity != null && entity.getClass().getName().equals("com.mred231.aeroworks.content.controls.console.ConsoleBlockEntity")) {
                    try {
                        var skin = entity.getClass().getMethod("deskSkin").invoke(entity);
                        var zoneType = Class.forName("com.mred231.aeroworks.content.controls.console.DeskSkin$Zone");
                        for (var zone : zoneType.getEnumConstants()) skin.getClass().getMethod("clear", zoneType).invoke(skin, zone);
                    } catch (ReflectiveOperationException failure) { throw new IllegalStateException("Console fixture native skin retirement differs", failure); }
                } else if (entity instanceof com.copycatsplus.copycats.foundation.copycat.multistate.IMultiStateCopycatBlockEntity multi) {
                    for (var part : multi.getMaterialItemStorage().getAllProperties()) multi.setConsumedItem(part, net.minecraft.world.item.ItemStack.EMPTY);
                } else if (entity instanceof com.copycatsplus.copycats.foundation.copycat.ICopycatBlockEntity copycat)
                    copycat.setConsumedItem(net.minecraft.world.item.ItemStack.EMPTY);
                else if (entity != null && BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString().equals(activeFamilyBlock)) {
                    try { entity.getClass().getMethod("setConsumedItem", net.minecraft.world.item.ItemStack.class).invoke(entity, net.minecraft.world.item.ItemStack.EMPTY); }
                    catch (ReflectiveOperationException failure) { throw new IllegalStateException("Family fixture material retirement failed", failure); }
                }
            }
            for (var pos : OWNED) {
                for (var overlay : List.copyOf(Cells.overlays(level, pos))) Overlays.remove(level, pos, overlay, false);
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS
                        | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE | net.minecraft.world.level.block.Block.UPDATE_SUPPRESS_DROPS);
            }
            var receipt = new JsonObject(); receipt.addProperty("fixtureBlocksRetired", blocks); receipt.add("seededModelMaterialsRetired", materials);
            receipt.addProperty("gameplayRecoveryQualification", false); return receipt;
        }).get(5, TimeUnit.SECONDS);
    }

    static JsonObject effects(Minecraft mc) throws Exception {
        var value = new JsonObject(); value.add("particles", ConstructionParticles.snapshot(mc, B)); var items = new JsonArray();
        value.addProperty("dayTime", mc.level.getDayTime()); value.addProperty("gameTime", mc.level.getGameTime());
        value.addProperty("raining", mc.level.isRaining()); value.addProperty("thundering", mc.level.isThundering());
        value.addProperty("rainLevel", mc.level.getRainLevel(1));
        if (net.neoforged.fml.ModList.get().isLoaded("iris")) {
            value.addProperty("nativeShaderPipelineActive", net.irisshaders.iris.Iris.isPackInUseQuick());
            value.addProperty("actualShaderPack", net.irisshaders.iris.Iris.getCurrentPackName());
            value.addProperty("shaderPackObjectPresent", net.irisshaders.iris.Iris.getCurrentPack().isPresent());
            var pipeline = net.irisshaders.iris.Iris.getPipelineManager().getPipelineNullable();
            value.addProperty("nativePipelineClass", pipeline == null ? "none" : pipeline.getClass().getName());
            value.addProperty("dhPackIncompatibleFlag", net.irisshaders.iris.Iris.loadedIncompatiblePack());
        }
        value.addProperty("resourceRevision", design.inherent.skyweavecompat.client.ClientResourceRevision.revision());
        for (var item : mc.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, ITEM_AREA)) {
            if (items.size() >= 64) throw new IllegalStateException("Surface item observation budget exceeded");
            var row = new JsonObject(); row.addProperty("uuid", item.getUUID().toString()); row.addProperty("item", item.getItem().toString()); row.addProperty("position", item.position().toString()); items.add(row);
        }
        value.add("clientItems", items); return value;
    }

    static boolean effectsQuiet(JsonObject observed) {
        return ConstructionParticles.settled(observed.getAsJsonObject("particles")) && observed.getAsJsonArray("clientItems").isEmpty();
    }

    static boolean capture(Minecraft mc, Path destination) throws Exception {
        if (Files.exists(destination)) throw new IllegalStateException("Capture already exists");
        var renderer = Class.forName("net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer");
        if (!(boolean) renderer.getMethod("isTerrainRenderComplete").invoke(renderer.getMethod("instance").invoke(null))) return false;
        try (var image = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            var original = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(image.asByteArray()));
            int width = Math.min(960, original.getWidth()), height = original.getHeight() * width / original.getWidth();
            var result = new java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_RGB);
            var graphics = result.createGraphics();
            try { graphics.drawImage(original, 0, 0, width, height, null); } finally { graphics.dispose(); }
            Files.createDirectories(destination.getParent());
            int crop = Math.min(512, Math.min(original.getWidth(), original.getHeight()));
            var center = original.getSubimage((original.getWidth() - crop) / 2, (original.getHeight() - crop) / 2, crop, crop);
            var cropPath = destination.resolveSibling("surface-native-center.png");
            if (Files.exists(cropPath) || !javax.imageio.ImageIO.write(center, "png", cropPath.toFile()) || Files.size(cropPath) > 1024 * 1024)
                throw new IllegalStateException("Native center crop exceeded its bound");
            if (!javax.imageio.ImageIO.write(result, "jpg", destination.toFile()) || Files.size(destination) > 512 * 1024)
                throw new IllegalStateException("Bounded capture failed or exceeded512KiB");
        }
        return true;
    }

    private static JsonObject position(BlockPos pos) {
        var command = new JsonObject(); command.addProperty("x", pos.getX()); command.addProperty("y", pos.getY()); command.addProperty("z", pos.getZ()); return command;
    }
}
