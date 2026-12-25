package design.inherent.skyweavecompat.probe;

import com.google.gson.*;
import com.mojang.authlib.GameProfile;
import design.inherent.skyweaveprison.*;
import design.inherent.skyweaveprison.state.PrisonData;
import design.inherent.skyweaveprison.state.GenerationFingerprint;
import design.inherent.skyweaveprison.world.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.resources.RegistryOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.*;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Original ChunkMap generation, native collision, normal save, and a distinct cold JVM. */
public final class PrisonSpatialProbe {
    private static final Set<Long> NOISE=ConcurrentHashMap.newKeySet();
    public static void nativeNoise(long position) { NOISE.add(position); }
    private final Path output=Path.of(System.getProperty("neighbors.probe.prisonSpatial")).toAbsolutePath().normalize();
    private final boolean doors=Boolean.getBoolean("neighbors.probe.prisonSpatial.doors");
    private final boolean costs=Boolean.getBoolean("neighbors.probe.prisonSpatial.costs");
    private final boolean read=Boolean.getBoolean("neighbors.probe.prisonSpatialReopen");
    private final PrisonRoomSample rooms=Boolean.getBoolean("neighbors.probe.prisonSpatial.dressed")
            ? new PrisonRoomSample() : null;
    private final JsonObject report=new JsonObject();
    private final JsonArray checks=new JsonArray();
    private MinecraftServer pending;
    private PrisonSupplyProbe supply;
    private final PrisonDistanceProbe distance=Boolean.getBoolean("neighbors.probe.prisonSpatial.distance") ? new PrisonDistanceProbe() : null;
    private final Map<String,List<BlockPos>> connectedWalks=new LinkedHashMap<>();
    private final Set<Long> sweptWalkChunks=new HashSet<>();
    private int peakLoadedChunks;
    private int fittingEntities;
    private final Map<String,BlockPos> housingSamples=new LinkedHashMap<>();
    private final Map<BlockPos,Direction> stalls=new LinkedHashMap<>();
    private final Map<Integer,BlockPos> returnExits=new LinkedHashMap<>();
    private final Map<String,BlockPos> housingExits=new LinkedHashMap<>();

    PrisonSpatialProbe() {
        if (Files.exists(output.resolve("prison-spatial-proof.json"))) throw new IllegalStateException("Retained spatial proof exists");
        report.addProperty("writerPid",ProcessHandle.current().pid());report.addProperty("mode",read?"read":"write");
        report.addProperty("passed",false);report.addProperty("actualServerStopped",false);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,
                (net.neoforged.neoforge.event.level.LevelEvent.Load event)->{
                    if (event.getLevel() instanceof ServerLevel level && level.dimension().equals(PrisonContent.DIMENSION)
                            && level.getChunkSource().getGenerator() instanceof SpatialPrisonGenerator generator) {
                        var load=new JsonObject();load.addProperty("pid",ProcessHandle.current().pid());
                        load.addProperty("provider",PrisonServer.provider(level));
                        load.addProperty("verticalOffset",generator.profile.verticalOffset());
                        try {Files.createDirectories(output);Files.writeString(output.resolve("prison-spatial-load.json"),load.toString());}
                        catch (Exception failure) {throw new IllegalStateException("Could not retain native spatial load",failure);}
                    }
                });
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event)->pending=event.getServer());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event)->{if(pending!=null) {
            var server=pending;
            if(distance!=null) try {
                if(!distance.ready(server,report,NOISE.size())) return;
            } catch(Throwable failure) {
                pending=null;report.addProperty("passed",false);report.addProperty("error",failure.toString());
                failure.printStackTrace();write();server.halt(false);return;
            }
            pending=null;run(server);
        }});
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event)->{
            if(supply==null) return;
            try {
                if (!supply.complete()) return;
                report.addProperty("passed",true);
            } catch(Throwable error) {
                report.addProperty("error",error.toString());
                error.printStackTrace();
            }
            supply=null;
            write();
            event.getServer().halt(false);
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event)->{report.addProperty("actualServerStopped",true);write();});
    }

    private void run(MinecraftServer server) {
        try {
            var mods=net.neoforged.fml.ModList.get();
            for (String id : List.of("skyweave_compat","skyweave_prison"))
                check(mods.getModContainerById(id).orElseThrow().getModInfo().getVersion().toString()
                        .equals(System.getProperty("neighbors.probe.prisonSpatial."+id)),"exact-native-version-"+id);
            var level=Objects.requireNonNull(server.getLevel(PrisonContent.DIMENSION));
            check(level.getChunkSource().getGenerator() instanceof SpatialPrisonGenerator,"actual-new-spatial-generator");
            var generator=(SpatialPrisonGenerator)level.getChunkSource().getGenerator();
            check(PrisonServer.provider(level).equals("skyweave_prison:spatial_labyrinth"),"actual-codec-provider");
            nativeInputs(level,generator);
            var oracle=generator.layoutRevision==3 ? null :
                    new PrisonSpatialPlanner(level.getSeed()^generator.profile.salt(),generator.layoutRevision);
            report.addProperty("layoutRevision",generator.layoutRevision);
            String profile=PrisonServer.profile(level);
            var foundation=PrisonData.get(server).save(new CompoundTag(),level.registryAccess());
            var expected=read?NbtIo.readCompressed(server.getFile("prison-spatial-expected.nbt"),NbtAccounter.create(32L*1024*1024)):new CompoundTag();
            if (read) {
                check(expected.getLong("writerPid")!=ProcessHandle.current().pid(),"fresh-native-jvm");
                check(expected.getLong("seed")==level.getSeed() && expected.getString("profile").equals(profile),"saved-native-seed-and-profile");
                check(expected.getCompound("foundation").equals(foundation),"saved-node-and-world-authority");
                report.addProperty("sourceWriterPid",expected.getLong("writerPid"));
            } else {
                check(level.getSeed()==Long.parseLong(System.getProperty("neighbors.probe.prisonSpatial.seed")),"configured-native-seed");
                expected.putLong("writerPid",ProcessHandle.current().pid());expected.putLong("seed",level.getSeed());
                expected.putString("profile",profile);expected.put("foundation",foundation);
            }
            var positions=new TreeSet<ChunkPos>(Comparator.comparingInt((ChunkPos p)->p.x).thenComparingInt(p->p.z));
            if (doors && (oracle!=null || costs || generator.profile.construction().orElseThrow().version()<7))
                throw new IllegalArgumentException("Door walks need a separate construction 7 or later run");
            if (read) check(doors==expected.contains("doorWalks"),"same-door-walk-mode");
            CourtNetwork.Socket sample=null;
            if (rooms!=null) {
                check(oracle==null && !doors && Set.of(10,11,12,13,14,15,16,17).contains(generator.profile.construction().orElseThrow().version())
                        && level.getSeed()==42,"dressed-seed42");
                rooms.select(generator,positions);
                if(generator.profile.construction().orElseThrow().version()>=14) {
                    var socket=generator.district(0,2).sockets().stream()
                            .filter(s->s.main().blockX()==213 && s.main().blockZ()==726).findFirst().orElseThrow();
                    report.addProperty("abyssHeight",socket.height());
                    report.addProperty("abyssTurns",socket.turns());
                    check(level.getHeight()==512 && socket.height()==449,"expanded-seed42");
                    for(int x:new int[]{118,213,308}) positions.add(new ChunkPos(x>>4,726>>4));
                    positions.add(new ChunkPos(213>>4,693>>4));
                    positions.add(new ChunkPos(180>>4,726>>4));
                }
            } else if (oracle==null) {
                sample=courtSample(level,generator,positions);
                if (report.has("housingSurvey")) {
                    check(foundation.equals(PrisonData.get(server)
                            .save(new CompoundTag(),level.registryAccess())),"housing-directions-read-only");
                    var fields=new ArrayList<>(List.of("housingSurvey","housingWalks"));
                    if (report.has("returnSurvey")) fields.add("returnSurvey");
                    if (report.has("pairedSurvey")) fields.add("pairedSurvey");
                    if (doors) fields.add("doorWalks");
                    for (String field:fields) {
                        if (read) check(expected.getString(field).equals(report.get(field).toString()),"saved-"+field);
                        else expected.putString(field,report.get(field).toString());
                    }
                }
            } else {
                for (int districtX : new int[]{-1,0}) {
                    var planned=oracle.planLocal(districtX,0);
                    check(planned.structure().volumes().equals(generator.plan(districtX,0).structure().volumes()),"actual-seeded-structural-plan-"+districtX);
                    var anchors=planned.anchors();
                    for (var point : anchors.values()) positions.add(new ChunkPos(Math.floorDiv(districtX*256+point.x(),16),Math.floorDiv(point.z(),16)));
                    for (String[] pair : new String[][]{{"dense_lower","dense_upper"},{"hall_stair_lower","hall_stair_upper"}}) {
                        var first=anchors.get(pair[0]);var last=anchors.get(pair[1]);int rise=last.y()-first.y();
                        for (int at=0;at<=rise;at++) {
                            int x=first.x()+(last.x()-first.x())*at/rise,z=first.z()+(last.z()-first.z())*at/rise;
                            for (int offset : new int[]{-1,0,1}) {
                                positions.add(new ChunkPos(Math.floorDiv(districtX*256+x+offset,16),Math.floorDiv(z,16)));
                                positions.add(new ChunkPos(Math.floorDiv(districtX*256+x,16),Math.floorDiv(z+offset,16)));
                            }
                        }
                    }
                }
                var border=oracle.planLocal(0,0).boundaries().stream().filter(b->b.side()==PrisonSpatialPlanner.Side.WEST).findFirst().orElseThrow().edge();
                positions.add(new ChunkPos(-1,Math.floorDiv(border.center(),16)));positions.add(new ChunkPos(0,Math.floorDiv(border.center(),16)));
            }
            var bodies=read?expected.getList("bodies",Tag.TAG_COMPOUND):new ListTag();
            if (read) check(bodies.size()==positions.size(),"complete-saved-chunk-list");
            // Finish all noise-stage comparisons before any FULL request advances neighboring tasks.
            if (!read) for (var position : positions) {
                    var noise=request(level,position,ChunkStatus.NOISE);
                    check(!noise.getPersistedStatus().isOrAfter(ChunkStatus.FEATURES),"original-noise-stage-"+position);
                    for (int local : new int[]{0,8,15}) {
                        int x=position.getMinBlockX()+local,z=position.getMinBlockZ()+local;
                        var column=generator.getBaseColumn(x,z,level,level.getChunkSource().randomState());
                        for (int y=0;y<generator.getGenDepth();y++) checkVoxel(column.getBlock(y)==noise.getBlockState(new BlockPos(x,y,z)),"base column",x,y,z);
                        check(generator.getBaseHeight(x,z,Heightmap.Types.WORLD_SURFACE_WG,level,level.getChunkSource().randomState())
                                ==noise.getHeight(Heightmap.Types.WORLD_SURFACE_WG,local,local)+1,"native-height-query-"+position+"-"+local);
                    }
            }
            boolean interiors=generator.profile.construction().map(c->c.version()>=13).orElse(false);
            int rails=0,sky=0;
            var connections=new TreeMap<String,Integer>();
            long cells=0;
            for (var position : positions) {
                var plan=oracle==null ? generator.structure(position.x>>4,position.z>>4)
                        : oracle.planLocal(Math.floorDiv(position.x,16),Math.floorDiv(position.z,16)).structure();
                var chunk=request(level,position,ChunkStatus.FULL);
                int nonAir=0, entityStates=0;
                var hash=MessageDigest.getInstance("SHA-256");var at=new BlockPos.MutableBlockPos();
                for (int y=0;y<generator.getGenDepth();y++) for (int z=0;z<16;z++) for (int x=0;x<16;x++) {
                    int worldX=position.getMinBlockX()+x,worldZ=position.getMinBlockZ()+z;
                    var material=plan.materialAt(Math.floorMod(worldX,256),y-generator.profile.verticalOffset(),Math.floorMod(worldZ,256));
                    boolean bar=interiors && (material==PrisonSpatialPlan.Material.BARS || material==PrisonSpatialPlan.Material.CROSS_BARS);
                    var predicted=y==0 ? Blocks.BEDROCK.defaultBlockState() :
                            (bar || material==PrisonSpatialPlan.Material.FITTING) ? generator.stateAt(worldX,y,worldZ) : generator.state(material);
                    var actual=chunk.getBlockState(at.set(worldX,y,worldZ));
                    if(interiors && (bar || material.bedding() || material==PrisonSpatialPlan.Material.FITTING
                            || material==PrisonSpatialPlan.Material.BLANKET || material==PrisonSpatialPlan.Material.LINEN
                            || material.name().startsWith("RAIL_") || material.name().startsWith("CAGE_")
                            || material.name().startsWith("BLUE_"))) {
                        String id=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(actual.getBlock()).toString();
                        connections.merge(id,1,Integer::sum);
                        if(x>0 && x<15 && z>0 && z<15)
                            checkVoxel(actual.canSurvive(level,at),"native support "+id,worldX,y,worldZ);
                        if(material.name().startsWith("CAGE_") || material.name().startsWith("BLUE_")) {
                            var facing=actual.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING);
                            var back=at.relative(facing.getOpposite());
                            if(position.equals(new ChunkPos(back)))
                                checkVoxel(chunk.getBlockState(back).isFaceSturdy(chunk,back,facing),"lamp backing",worldX,y,worldZ);
                        }
                    }
                    if(material.name().startsWith("RAIL_")) {
                        int arm=0;
                        for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL)
                            if(actual.getValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(side))) arm++;
                        checkVoxel(arm==1 && chunk.getBlockState(at.below())==generator.state(PrisonSpatialPlan.Material.DECK),
                                "single supported railing",worldX,y,worldZ);
                        rails++;
                    }
                    if(y==495 && material==PrisonSpatialPlan.Material.SKY) sky++;
                    if(bar) {
                        for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL) {
                            var next=at.relative(side);
                            if(!position.equals(new net.minecraft.world.level.ChunkPos(next))) continue;
                            var neighbor=chunk.getBlockState(next);
                            boolean sturdy=neighbor.isFaceSturdy(chunk,next,side.getOpposite());
                            boolean attached=((net.minecraft.world.level.block.IronBarsBlock)Blocks.IRON_BARS).attachsTo(neighbor,sturdy);
                            checkVoxel(actual.getValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(side))==attached,
                                    "native bar joint",worldX,y,worldZ);
                        }
                    }
                    if(material.bedding() && actual.is(Blocks.GRAY_BED))
                        checkVoxel(level.getChunkSource().getChunkNow(position.x,position.z).getBlockEntity(at,
                                net.minecraft.world.level.chunk.LevelChunk.EntityCreationType.CHECK)
                                instanceof net.minecraft.world.level.block.entity.BedBlockEntity,"bed entity",worldX,y,worldZ);
                    if (costs) {
                        if (!actual.isAir()) nonAir++;
                        if (actual.hasBlockEntity()) entityStates++;
                    }
                    if (material==PrisonSpatialPlan.Material.FITTING) {
                        var fit=plan.fittings().get(new PrisonSpatialPlan.Point(worldX&255,y-generator.profile.verticalOffset(),worldZ&255));
                        checkFitting(level,at.immutable(),fit,actual);
                    } else if (material==PrisonSpatialPlan.Material.PANEL)
                        check(GeneratedActions.owns(level,at,actual),"native-panel-claim-"+at);
                    if (material==PrisonSpatialPlan.Material.FITTING && (predicted.is(Blocks.BARREL) && GeneratedActions.convertedBarrel(actual)
                            || predicted.is(Blocks.CHEST) && GeneratedActions.convertedChest(actual)
                            || predicted.is(Blocks.SHULKER_BOX) && GeneratedActions.convertedShulker(actual)
                            || predicted.is(Blocks.DECORATED_POT) && GeneratedActions.convertedPot(actual))) report.addProperty("lootrConversionObserved",true);
                    else checkVoxel(predicted==actual,"complete spatial body",worldX,y,worldZ);
                    int value=Block.BLOCK_STATE_REGISTRY.getId(actual);
                    hash.update((byte)(value>>>24));hash.update((byte)(value>>>16));hash.update((byte)(value>>>8));hash.update((byte)value);cells++;
                }
                if (costs) PrisonSpatialCosts.body(chunk,nonAir,entityStates);
                String digest=HexFormat.of().formatHex(hash.digest());
                if (read) {
                    boolean found=false;
                    for (var row : bodies) {var body=(CompoundTag)row;if(body.getInt("x")==position.x && body.getInt("z")==position.z){found=true;check(body.getString("digest").equals(digest),"actual-cold-body-"+position);}}
                    check(found,"saved-position-"+position);
                } else {
                    var body=new CompoundTag();body.putInt("x",position.x);body.putInt("z",position.z);body.putString("digest",digest);bodies.add(body);
                }
            }
            if (sample!=null && generator.profile.construction().orElseThrow().version()>=4)
                inspectGallery(level,sample);
            for (var entry:housingExits.entrySet())
                check(level.getBlockState(entry.getValue()).is(PrisonContent.EXIT.get()),"housing-exit-"+entry.getKey());
            for (var entry:housingSamples.entrySet()) {
                var state=level.getBlockState(entry.getValue());
                check(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals("create:small_andesite_bricks")
                        && !state.hasBlockEntity(),"housing-masonry-"+entry.getKey());
            }
            for (var entry:returnExits.entrySet()) {
                for (int y:new int[]{49,73,97}) {
                    boolean actual=level.getBlockState(entry.getValue().atY(y)).is(PrisonContent.EXIT.get());
                    check(actual==(entry.getKey()==y),"return-door-"+entry.getKey()+"-"+y);
                }
            }
            if (report.has("pairedSurvey")) inspectPair(level);
            if (!stalls.isEmpty()) {
                var profiles=inspectStalls(level);
                if (read) check(expected.getString("stallSurvey").equals(profiles.toString()),"saved-stallSurvey");
                else expected.putString("stallSurvey",profiles.toString());
            }
            if (rooms!=null) {
                report.addProperty("noiseBeforeCooking",NOISE.size());
                if (read) check(NOISE.isEmpty(),"cold-room-bodies-without-noise-generation");
                rooms.verify(level,report,read);
                report.addProperty("noiseAfterCooking",NOISE.size());
                if (read) report.addProperty("noisePositions",NOISE.stream().map(ChunkPos::new)
                        .map(ChunkPos::toString).sorted().limit(32).toList().toString());
            }
            else if (sample!=null) courtMovement(level,sample);
            else movement(level,generator);
            if (report.has("returnSurvey")) check(foundation.equals(PrisonData.get(server)
                    .save(new CompoundTag(),level.registryAccess())),"return-survey-no-discovery");
            if(rooms!=null && generator.profile.construction().orElseThrow().version()>=14) {
                report.addProperty("upperSky",sky);
                report.addProperty("decoRails",rails);
                report.add("connections",new Gson().toJsonTree(connections));
                check(rails>0 && sky>0,"native-gantry-and-night");
            }
            if (read) check(NOISE.isEmpty(),"complete-cold-body-and-movement-case-without-noise-generation");
            else check(NOISE.size()>=positions.size(),"original-native-noise-callbacks-observed");
            if (!read) {expected.put("bodies",bodies);NbtIo.writeCompressed(expected,server.getFile("prison-spatial-expected.nbt"));}
            report.addProperty("seed",level.getSeed());report.addProperty("profile",profile);
            report.addProperty("chunkCount",positions.size());report.addProperty("cellsCompared",cells);
            report.addProperty("nativeNoiseChunks",NOISE.size());
            if(Boolean.getBoolean("neighbors.probe.prisonSpatial.reserves")) {
                check(!read && rooms!=null && generator.profile.construction().orElseThrow().version()>=16,"fresh-reserves-fixture");
                supply=new PrisonSupplyProbe(level,generator,report);
            } else report.addProperty("passed",true);
            report.addProperty("limitation",rooms!=null ? "Dedicated fitting chunks and direct furnace callbacks. No TCP or renderer." : "Dedicated FakePlayer collision and native saved chunks; no TCP input, client rendering, owner acceptance, or full modpack cohort");
        } catch (Throwable error) {report.addProperty("error",error.toString());error.printStackTrace();}
        finally {report.add("checks",checks);write();if(supply==null)server.halt(false);}
    }

    private CourtNetwork.Socket courtSample(ServerLevel level,SpatialPrisonGenerator generator,Set<ChunkPos> positions)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var policy=generator.profile.construction().orElseThrow();
        var source=Objects.requireNonNull(generator.islands(),"Court fixture requires an admitted main-island source");
        var fresh=new CourtNetwork(level.getSeed()^generator.profile.salt(),policy,source);
        CourtNetwork.Socket sample=null;
        long start=System.nanoTime();
        search: for (int r=0;r<=2;r++) for (int x=-r;x<=r;x++) for (int z=-r;z<=r;z++) {
            if (Math.max(Math.abs(x),Math.abs(z))!=r) continue;
            var district=generator.district(x,z);
            if (!district.sockets().isEmpty()) {
                sample=district.sockets().getFirst();
                break search;
            }
        }
        Objects.requireNonNull(sample,"No court in the bounded fixture search");
        var main=sample.main();
        int x=main.blockX(),z=main.blockZ();
        report.addProperty("constructionVersion",policy.version());
        var version=System.getProperty("neighbors.probe.prisonSpatial.constructionVersion");
        if (version!=null) check(policy.version()==Integer.parseInt(version),"requested-construction-version");
        report.addProperty("exitX",x);report.addProperty("exitZ",z);
        check(main.equals(generator.mainAt(new BlockPos(x,sample.exitY(),z))),"projected-main-socket");
        positions.add(new ChunkPos(x>>4,z>>4));
        positions.add(new ChunkPos(-1,8));positions.add(new ChunkPos(0,8));
        for (int i=-13;i<=7;i++) for (int lane:new int[]{4-sample.radius(),0,sample.radius()-4})
            positions.add(new ChunkPos(courtPoint(sample,lane,i)));
        for (int dx=(x-88)>>8;dx<=((x+88)>>8);dx++) for (int dz=(z-88)>>8;dz<=((z+88)>>8);dz++) {
            var expected=fresh.plan(dx,dz);
            var district=generator.district(dx,dz);
            check(expected.sockets().equals(district.sockets()) && expected.crossings().equals(district.crossings())
                    && expected.structure().volumes().equals(district.structure().volumes())
                    && expected.structure().fittings().equals(district.structure().fittings()),"cold-district-"+dx+"-"+dz);
            if (generator.furnished()) {
                for (var p:district.structure().fittings().keySet()) {
                    int wx=dx*256+p.x(),wz=dz*256+p.z();
                    if (Math.abs(wx-x)<=88 && Math.abs(wz-z)<=88) positions.add(new ChunkPos(wx>>4,wz>>4));
                }
                for (var v:district.structure().volumes()) if (v.material()==PrisonSpatialPlan.Material.PANEL) {
                    int wx=dx*256+v.box().minX(),wz=dz*256+v.box().minZ();
                    if (Math.abs(wx-x)<=88 && Math.abs(wz-z)<=88) positions.add(new ChunkPos(wx>>4,wz>>4));
                }
            }
        }
        if (policy.routes().isPresent()) {
            selectTransfer(generator,x>>8,z>>8);
            if (policy.version()>=4) {
                highWalks(generator,sample);
                if (policy.version()>=5) surveyHousing(level.getServer(),generator,sample);
                if (policy.version()>=6) surveyReturns(generator,sample,positions);
                if (policy.version()>=7) surveyPair(level.getServer(),generator);
                housingSamples.values().forEach(point->positions.add(new ChunkPos(point)));
                housingExits.values().forEach(point->positions.add(new ChunkPos(point)));
                galleryMaterials(sample).values().forEach(point->positions.add(new ChunkPos(point)));
                positions.add(new ChunkPos(courtPoint(sample,-sample.radius()-15,-6)));
                for (int u=22;u<=29;u++) for (int v=2;v<=4;v++)
                    positions.add(new ChunkPos(courtPoint(sample,-sample.radius()-u,v)));
            }
            if (doors) {
                int before=NOISE.size();
                new PrisonDoorWalks(level.getServer()).select(sample,generator,report,connectedWalks,returnExits);
                check(true,"door-suggestions-hall-links");
                check(before==NOISE.size(),"door-suggestions-no-generation");
                check(true,"door-suggestions-permissions-and-reversals");
            }
            selectWalks(sample,positions);
            report.addProperty("connectedRoutes",connectedWalks.size());
        }
        if (generator.furnished()) {
            for (var name:List.of("food","service","laundry","medical","staff")) {
                var key=net.minecraft.resources.ResourceKey.create(Registries.LOOT_TABLE,PrisonContent.id("rooms/"+name));
                var table=level.getServer().reloadableRegistries().getLootTable(key);
                check(table!=net.minecraft.world.level.storage.loot.LootTable.EMPTY,"packaged-loot-table-"+name);
                var params=new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                        .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,new Vec3(x,49,z))
                        .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
                check(!table.getRandomItems(params,42L).isEmpty(),"native-loot-roll-"+name);
            }
        }
        report.addProperty("courtSampleNanos",System.nanoTime()-start);
        report.addProperty("requestedChunks",positions.size());
        check(positions.size()<=160,"bounded-court-chunks");
        return sample;
    }

    // Reconstruct both stall locations from each socket independently of
    // the fitting plan. Measure the native outline from the wall outward.
    private JsonObject inspectStalls(ServerLevel level) {
        var results=new JsonObject();
        report.add("stallSurvey",results);
        check(stalls.size()==6,"six-return-stalls");
        for (var entry:stalls.entrySet()) {
            var at=entry.getKey();
            var wall=entry.getValue();
            var state=level.getBlockState(at);
            var row=new JsonObject();
            results.add(at.toShortString(),row);
            var id=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
            row.addProperty("block",id);
            var facing=state.getValue(state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                    ? BlockStateProperties.HORIZONTAL_FACING : BlockStateProperties.FACING);
            row.addProperty("facing",facing.getName());
            var shape=state.getShape(level,at);
            var profile=new JsonArray();
            row.add("outline",profile);
            for (double step:new double[]{.375,0,-.375}) {
                var start=Vec3.atBottomCenterOf(at).add(step*wall.getStepX(),2,step*wall.getStepZ());
                var hit=shape.clip(start,start.add(0,-2,0),at);
                profile.add(hit==null ? -1 : hit.getLocation().y-at.getY());
            }
            var back=at.relative(wall);
            boolean supported=level.getBlockState(back).isFaceSturdy(level,back,wall.getOpposite())
                    && level.getBlockState(at.below()).isFaceSturdy(level,at.below(),Direction.UP);
            boolean clear=true;
            for (int i=1;i<=2;i++) {
                var feet=at.relative(wall,-i);
                clear &= level.getBlockState(feet.below()).isFaceSturdy(level,feet.below(),Direction.UP)
                        && level.getBlockState(feet).isAir() && level.getBlockState(feet.above()).isAir();
            }
            row.addProperty("support",supported);
            row.addProperty("approach",clear);
            check(id.equals("refurbished_furniture:white_toilet") && facing==wall && supported && clear
                    && profile.get(0).getAsDouble()==1.1875 && profile.get(1).getAsDouble()==.625
                    && profile.get(2).getAsDouble()==.625,"wall-tank-"+at.toShortString());
        }
        return results;
    }

    private void checkFitting(ServerLevel level,BlockPos pos,PrisonSpatialPlan.Fitting fit,
                              net.minecraft.world.level.block.state.BlockState state) throws ReflectiveOperationException {
        var chunk=Objects.requireNonNull(level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4));
        var entity=chunk.getBlockEntity(pos,LevelChunk.EntityCreationType.CHECK);
        if (state.hasBlockEntity()) {
            check(entity!=null && entity.getType().isValid(state),"native-entity-"+pos);
            fittingEntities++;
            if (rooms!=null) rooms.count(level,pos,fit,entity);
        }
        check(level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),Direction.UP),
                "native-fitting-support-"+pos);
        if (fit.fixture().cache() || fit.fixture().workstation())
            check(GeneratedActions.owns(level,pos,state),"native-action-"+pos);
        if (!fit.fixture().cache()) return;
        var key=net.minecraft.resources.ResourceKey.create(Registries.LOOT_TABLE,
                PrisonContent.id(fit.table()));
        if (GeneratedActions.convertedBarrel(state) || GeneratedActions.convertedChest(state) || GeneratedActions.convertedPot(state) || GeneratedActions.convertedShulker(state))
            check(key.equals(entity.getClass().getMethod("getInfoLootTable").invoke(entity)),"lootr-table-"+pos);
        else {
            var barrel=(net.minecraft.world.RandomizableContainer)entity;
            check(key.equals(barrel.getLootTable()) && barrel.getLootTableSeed()==fit.seed(),"native-cache-"+pos);
        }
        check(level.getServer().reloadableRegistries().getLootTable(key)!=net.minecraft.world.level.storage.loot.LootTable.EMPTY,
                "resolved-native-table-"+key.location());
    }

    private static BlockPos courtPoint(CourtNetwork.Socket socket,int x,int z) {
        z+=20+socket.radius();
        for(int i=0;i<socket.turns();i++) { int tmp=x;x=-z;z=tmp; }
        return new BlockPos(socket.main().blockX()+x,49,socket.main().blockZ()+z);
    }

    // Inspect actual clipped upper passages without assuming a specific
    // station, side, or edge roll. No synthetic destination is added.
    private void selectTransfer(SpatialPrisonGenerator generator,int rx,int rz) {
        for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++) {
            int x=(rx+dx)*256,z=(rz+dz)*256;
            for (var v:generator.structure(rx+dx,rz+dz).volumes()) {
                if (!v.id().startsWith("transfer_upper_")) continue;
                var box=v.box();
                boolean alongX=box.minX()==0;
                if (!alongX && box.minZ()!=0) continue;
                int y=generator.profile.verticalOffset()+box.minY();
                var top=new BlockPos(x+(alongX?0:box.minX()+1),y,z+(alongX?box.minZ()+1:0));
                int u=alongX?24:0,w=alongX?0:24;
                connectedWalks.put("regional-transfer",List.of(top.offset(-u,49-y,-w),top,top.offset(u,49-y,w)));
                report.addProperty("regionalTransfer",top.toShortString());
                return;
            }
        }
        report.addProperty("regionalTransfer","none in nine planned regions");
    }

    // Identify the room at each authored door in the clipped plan. Do not
    // force optional rooms or change any random draws in the generator.
    private void highWalks(SpatialPrisonGenerator generator,CourtNetwork.Socket first) {
        // Walk along both faces of the actual mess serving window.
        int r=first.radius();
        for (int z:new int[]{1,5}) {
            connectedWalks.put(z==1 ? "mess-counter" : "kitchen-counter",List.of(
                    courtPoint(first,-r-22,z).above(36),courtPoint(first,-r-29,z).above(36)));
        }
        var remaining=new LinkedHashSet<>(List.of("mess","archive","library","forge","chapel"));
        var paths=new JsonObject();
        report.add("highWalks",paths);
        var ports=List.of(new int[]{-1,36,-10},new int[]{-1,66,0},new int[]{1,36,8},
                new int[]{1,66,-36},new int[]{1,66,-11},new int[]{1,66,14});
        int rx=first.main().blockX()>>8,rz=first.main().blockZ()>>8;
        for (int ring=0;ring<=2 && !remaining.isEmpty();ring++) {
            for (int dx=-ring;dx<=ring;dx++) for (int dz=-ring;dz<=ring;dz++) {
                if (Math.max(Math.abs(dx),Math.abs(dz))!=ring || remaining.isEmpty()) continue;
                for (var socket:generator.district(rx+dx,rz+dz).sockets()) {
                    for (int[] port:ports) {
                        int side=port[0],floor=port[1],center=port[2];
                        var door=courtPoint(socket,side*(socket.radius()+12),center).above(floor);
                        var plan=generator.structure(door.getX()>>8,door.getZ()>>8);
                        var families=plan.volumes().stream().filter(v->v.id().startsWith("room/") &&
                                v.box().contains(door.getX()&255,door.getY()-generator.profile.verticalOffset(),door.getZ()&255))
                                .map(v->v.id().substring(5,v.id().lastIndexOf('_'))).toList();
                        if (families.size()!=1) throw new IllegalStateException("Room at "+door+" returned "+families);
                        var family=families.getFirst();
                        if (!remaining.remove(family)) continue;
                        int rear=switch(family) {case "mess" -> 26; case "archive" -> 18; default -> 22;};
                        int lane=switch(family) {case "mess" -> 10; case "archive" -> 5; case "chapel" -> 6; default -> 8;};
                        var points=new ArrayList<BlockPos>();
                        var rows=new int[][]{{2,0,lane},{rear,6,lane},{rear,12,-lane},{4,12,-lane},
                                {4,18,lane},{rear,18,lane}};
                        for (int i=0;i<(family.equals("chapel") ? 6 : 4);i++) {
                            var row=rows[i];
                            points.add(courtPoint(socket,side*(socket.radius()+12+row[0]),center+row[2]).above(floor+row[1]));
                        }
                        connectedWalks.put("high-"+family,points);
                        var sequence=new JsonArray();
                        points.forEach(pos->sequence.add(pos.toShortString()));
                        paths.add(family,sequence);
                    }
                }
            }
        }
        check(remaining.isEmpty(),"all-five-high-galleries");
    }

    private void surveyHousing(MinecraftServer server,SpatialPrisonGenerator generator,CourtNetwork.Socket first)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var dispatcher=server.getCommands().getDispatcher();
        var source=server.createCommandSourceStack().withSuppressedOutput();
        var before=NOISE.size();
        var survey=generator.housing(first);
        var details=new JsonObject();
        report.add("housingSurvey",details);
        details.addProperty("ring",survey.ring());
        details.addProperty("cells",survey.cells());
        details.addProperty("anchors",survey.anchors());
        report.add("housingWalks",new JsonObject());
        for (var wing:survey.wings()) {
            var socket=wing.socket();
            var owner=new JsonObject();
            details.add(wing.family(),owner);
            var exit=new BlockPos(socket.main().blockX(),socket.exitY(),socket.main().blockZ());
            owner.addProperty("exit",exit.toShortString());
            housingExits.put(wing.family(),exit);
            owner.addProperty("radius",socket.radius());
            owner.addProperty("turns",socket.turns());
            check(socket.main().equals(generator.mainAt(exit)) && generator.housingDoors(socket).contains(wing),
                    "housing-owner-"+wing.family());
            var command="skyweave prison guide courts "+(exit.getX()>>8)+" "+(exit.getZ()>>8)+" housing";
            check(PrisonCommandAssertions.denied(dispatcher,command,source.withPermission(0)),
                    "housing-directions-denied-"+wing.family());
            check(dispatcher.execute(command,source.withPermission(2))==1,"housing-directions-"+wing.family());
            housingWalks(socket,wing.side(),wing.floor(),wing.family());
            for (boolean front:new boolean[]{true,false}) {
                var name=wing.family()+(front ? "-approach" : "-return");
                var points=(front ? wing.approach() : wing.rearLoop()).stream()
                        .map(p->new BlockPos(p.x(),generator.profile.verticalOffset()+p.y(),p.z())).toList();
                var sequence=new JsonArray();
                points.forEach(pos->sequence.add(pos.toShortString()));
                connectedWalks.put("housing-"+name,points);
                report.getAsJsonObject("housingWalks").add(name,sequence);
            }
        }
        check(before==NOISE.size() && survey.cells()<=1024 && survey.ring()<=8,"bounded-housing-survey");
        check(housingSamples.size()==2,"both-housing-walks");
    }

    private void housingWalks(CourtNetwork.Socket socket,int side,int floor,String family) {
        boolean gallery=family.equals("gallery");
        int wall=socket.radius()+12;
        housingSamples.put(family,courtPoint(socket,side*(wall+(gallery?19:17)),gallery?8:-3)
                .above(floor+(gallery?3:1)));
        var paths=new LinkedHashMap<String,int[][]>();
        if (gallery) {
            paths.put("gallery",new int[][]{{0,0,0},{2,0,0},{2,0,6},{35,6,6},{35,12,-6},
                    {23,12,-6},{23,12,6},{12,12,6},{12,6,-6},{2,0,-6},{2,0,0}});
            paths.put("ground",new int[][]{{2,0,0},{18,0,0},{18,0,14}});
            paths.put("middle",new int[][]{{23,6,6},{23,6,-6},{24,6,-6},{24,6,-14}});
            paths.put("upper",new int[][]{{23,12,6},{18,12,6},{18,12,14}});
        } else {
            paths.put("radial",new int[][]{{0,0,0},{2,0,0},{2,0,6},{20,6,6},
                    {20,6,-6},{2,0,-6},{2,0,0}});
        }
        paths.forEach((name,rows)->{
            var sequence=new JsonArray();
            var points=new ArrayList<BlockPos>();
            for (var row:rows) {
                var point=courtPoint(socket,side*(wall+row[0]),row[2]).above(floor+row[1]);
                points.add(point);
                sequence.add(point.toShortString());
            }
            connectedWalks.put("housing-"+name,points);
            report.getAsJsonObject("housingWalks").add(name,sequence);
        });
    }

    // The ground spine is independent of the exit height. Stop a block
    // short of each door so surveying collision cannot earn a discovery.
    private static BlockPos chamber(CourtNetwork.Socket socket,int x,int rise,int z) {
        return courtPoint(socket,x,z-20-socket.radius()).above(rise);
    }

    private static List<BlockPos> crossing(CourtNetwork.Socket socket) {
        int span=socket.radius()+10;
        var path=new ArrayList<BlockPos>();
        path.add(courtPoint(socket,-span,-46).above(36));
        if (socket.rise()==48) {
            path.add(courtPoint(socket,-10,-46).above(36));
            path.add(chamber(socket,-10,36,12));
            path.add(chamber(socket,10,36,12));
            path.add(courtPoint(socket,10,-46).above(36));
        }
        path.add(courtPoint(socket,span,-46).above(36));
        return path;
    }

    private void returnWalk(JsonObject row,String name,List<BlockPos> points) {
        var path=new JsonArray();
        for (var p:points) path.add(p.toShortString());
        row.add(name,path);
        connectedWalks.put(name,points);
    }

    // Signed along-axis offset, standing height and distance toward the lower gallery.
    private static BlockPos pairedPoint(CourtNetwork.Crossing c,int u,int y,int v) {
        int offset=v*c.lowerSide();
        return c.alongX() ? new BlockPos(c.x()+u,y,c.z()+offset) : new BlockPos(c.x()-offset,y,c.z()+u);
    }

    private void surveyPair(MinecraftServer server,SpatialPrisonGenerator generator)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        int before=NOISE.size(), regions=0;
        var details=new JsonObject();
        report.add("pairedSurvey",details);
        for (int r=0;r<=3;r++) for (int x=-r;x<=r;x++) for (int z=-r;z<=r;z++) {
            if (Math.max(Math.abs(x),Math.abs(z))!=r) continue;
            details.addProperty("regions",++regions);
            var crossings=generator.district(x,z).crossings();
            if (crossings.isEmpty()) continue;
            var c=crossings.getFirst();
            details.addProperty("ground",pairedPoint(c,0,49,0).toShortString());
            details.addProperty("alongX",c.alongX());
            details.addProperty("lowerSide",c.lowerSide());
            var dispatcher=server.getCommands().getDispatcher();
            var source=server.createCommandSourceStack().withSuppressedOutput();
            for (int side:new int[]{-1,1}) {
                var half=pairedPoint(c,side,49,0);
                int rx=half.getX()>>8,rz=half.getZ()>>8;
                check(generator.district(rx,rz).crossings().contains(c),"paired-owner-"+side);
                String command="skyweave prison guide courts "+rx+" "+rz;
                check(PrisonCommandAssertions.denied(dispatcher,command,source.withPermission(0))
                        && dispatcher.execute(command,source.withPermission(2))==1,"paired-directions-"+side);
            }
            var start=pairedPoint(c,-24,49,0);
            var end=pairedPoint(c,24,49,0);
            returnWalk(details,"paired-ground",List.of(start,pairedPoint(c,0,49,0),end));
            for (int v:new int[]{11,-11}) {
                returnWalk(details,v>0 ? "paired-low" : "paired-high",List.of(start,pairedPoint(c,-24,49,v),
                        pairedPoint(c,0,v>0 ? 55 : 61,v),pairedPoint(c,24,49,v),end));
            }
            for (int u=-1;u<=1;u++) {
                var name=u<0 ? "paired-link-negative" : u>0 ? "paired-link-positive" : "paired-link";
                returnWalk(details,name,List.of(pairedPoint(c,u,55,11),pairedPoint(c,u,61,0),pairedPoint(c,u,61,-11)));
            }
            check(before==NOISE.size() && regions<=49,"bounded-paired-survey");
            return;
        }
        throw new IllegalStateException("No paired crossing in 49 regions");
    }

    private void inspectPair(ServerLevel level) {
        var link=connectedWalks.get("paired-link");
        var center=link.get(1);
        for (int y=1;y<=9;y++) {
            boolean glass=y==1 || y==9;
            int matched=0;
            for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++) {
                var at=center.offset(dx,-y,dz);
                var state=level.getBlockState(at);
                if (!(glass ? state.is(Blocks.GLASS) : state.isAir()))
                    throw new IllegalStateException("Obstructed light well at "+at+" with "+state);
                matched++;
            }
            check(matched==9,glass ? "paired-well-glass-"+y : "paired-well-clear-"+y);
        }
        var deck=center.below().offset(6*Integer.signum(link.getLast().getX()-center.getX()),0,
                6*Integer.signum(link.getLast().getZ()-center.getZ()));
        check(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(deck).getBlock())
                .toString().equals("createdeco:industrial_iron_catwalk"),"paired-native-deck");
    }

    private void surveyReturns(SpatialPrisonGenerator generator,CourtNetwork.Socket entry,Set<ChunkPos> positions) {
        int before=NOISE.size(), regions=0;
        var details=new JsonObject();
        report.add("returnSurvey",details);
        details.addProperty("entryY",entry.exitY());
        var arrival=generator.entry(entry.main().blockX()>>8,entry.main().blockZ()>>8);
        var start=chamber(entry,0,entry.rise(),0).east(2);
        check(start.equals(new BlockPos(arrival.x(),arrival.y(),arrival.z())),"elevated-entry-position");
        positions.add(new ChunkPos(start));
        search: for (int r=0;r<=3;r++) for (int x=-r;x<=r;x++) for (int z=-r;z<=r;z++) {
            if (Math.max(Math.abs(x),Math.abs(z))!=r) continue;
            regions++;
            for (var socket:generator.district(x,z).sockets()) {
                int y=socket.exitY();
                if (returnExits.containsKey(y)) continue;
                var exit=chamber(socket,0,socket.rise(),0);
                returnExits.put(y,exit);
                if (generator.profile.construction().orElseThrow().version()>=8) {
                    var wall=Direction.NORTH;
                    for (int turn=0;turn<socket.turns();turn++) wall=wall.getClockWise();
                    for (int depth:new int[]{15,19}) {
                        var at=courtPoint(socket,socket.radius()+depth,-31).above(6);
                        stalls.put(at,wall);
                        for (int i=-2;i<=1;i++) positions.add(new ChunkPos(at.relative(wall,i)));
                    }
                }
                positions.add(new ChunkPos(exit));
                var row=new JsonObject();
                details.add(Integer.toString(y),row);
                row.addProperty("exit",exit.toShortString());
                row.addProperty("turns",socket.turns());
                row.addProperty("radius",socket.radius());
                for (int height:new int[]{49,73,97}) {
                    var found=generator.mainAt(exit.atY(height));
                    check(height==y ? socket.main().equals(found) : found==null,"return-owner-"+y+"-"+height);
                }
                var points=new ArrayList<BlockPos>();
                points.add(chamber(socket,0,0,4));
                if (socket.rise()==0) points.add(chamber(socket,0,0,1));
                else {
                    points.add(chamber(socket,0,0,0));
                    for (int rise=0;rise<socket.rise();rise+=24) {
                        points.add(chamber(socket,4,rise,0));
                        points.add(chamber(socket,4,rise+12,-16));
                        points.add(chamber(socket,-4,rise+12,-16));
                        points.add(chamber(socket,-4,rise+24,0));
                    }
                    points.add(chamber(socket,-1,socket.rise(),0));
                }
                returnWalk(row,"return-"+y,points);
                if (socket.rise()==48) returnWalk(row,"tower-crossing",crossing(socket));
                if (returnExits.size()==3) break search;
            }
        }
        details.addProperty("regions",regions);
        check(before==NOISE.size() && regions<=49,"bounded-return-survey");
        check(returnExits.size()==3,"all-return-levels");
    }

    // Local points are measured from the court wall, with a standing floor
    // offset from Y48. Every traversed chunk joins the writer/reader proof.
    private void selectWalks(CourtNetwork.Socket socket,Set<ChunkPos> positions) {
        for (var row:new int[][]{{-1,36,-10,0},{1,36,-15,-9},{-1,66,-33,-28}}) {
            int side=row[0],y=row[1],door=row[2],deck=row[3];
            var points=new ArrayList<BlockPos>();
            for (int[] local:new int[][]{
                    {10,y,-46},{10,y,-49},{48,y+6,-49},{48,y+6,deck},{14,y,deck},
                    {14,y,door},{10,y,door},{10,y,-46}}) {
                points.add(courtPoint(socket,side*(socket.radius()+local[0]),local[2]).above(local[1]));
            }
            connectedWalks.put("gallery-"+side+"-"+y,points);
        }
        var booth=new ArrayList<BlockPos>();
        for (int[] local:new int[][]{{14,6,-43},{14,6,-31},{36,6,-31},{36,6,-43},{16,12,-43}})
            booth.add(courtPoint(socket,-socket.radius()-local[0],local[2]).above(local[1]));
        connectedWalks.put("checkpoint",booth);
        connectedWalks.put("cross-wing",crossing(socket));
        for (var points:connectedWalks.values()) for (int i=1;i<points.size();i++) {
            var from=points.get(i-1);var to=points.get(i);
            int dx=to.getX()-from.getX(),dz=to.getZ()-from.getZ();
            requireAxis(dx,dz);
            for (int n=0;n<=Math.abs(dx+dz);n++)
                positions.add(new ChunkPos(from.offset(n*Integer.signum(dx),0,n*Integer.signum(dz))));
        }
    }

    private static void requireAxis(int dx,int dz) {
        if ((dx==0)==(dz==0)) throw new IllegalStateException("Expected a single-axis movement");
    }

    private void walkBothWays(ServerLevel level,net.minecraft.server.level.ServerPlayer player,
                              String name,List<BlockPos> points) {
        player.setPos(Vec3.atBottomCenterOf(points.getFirst()));
        player.setOnGround(true);
        player.setDeltaMovement(Vec3.ZERO);
        check(level.noCollision(player),"clear-origin-"+name);
        for (int sign:new int[]{1,-1}) {
            var path=sign>0 ? points : points.reversed();
            for (int i=1;i<path.size();i++) {
                var from=path.get(i-1);var to=path.get(i);
                int dx=to.getX()-from.getX(),dz=to.getZ()-from.getZ();
                double gravity=to.getY()<from.getY() ? -.5 : -.08;
                var step=new Vec3(.25*Integer.signum(dx),gravity,.25*Integer.signum(dz));
                for (int n=0;n<4*Math.abs(dx+dz);n++) {
                    player.move(MoverType.SELF,step);
                    sweptWalkChunks.add(player.chunkPosition().toLong());
                    peakLoadedChunks=Math.max(peakLoadedChunks,level.getChunkSource().getLoadedChunksCount());
                }
                for (int n=0;n<16;n++) player.move(MoverType.SELF,new Vec3(0,-.5,0));
                if (!level.noCollision(player) || player.position().distanceToSqr(Vec3.atBottomCenterOf(to))>=.00001) {
                    var stopped=new JsonObject();
                    report.add("failedWalk",stopped);
                    stopped.addProperty("route",name);
                    stopped.addProperty("direction",sign);
                    stopped.addProperty("from",from.toShortString());
                    stopped.addProperty("to",to.toShortString());
                    stopped.addProperty("actual",player.position().toString());
                    var blocks=new JsonObject();
                    stopped.add("blocks",blocks);
                    for (int ahead=-1;ahead<=1;ahead++) for (int y=-1;y<=2;y++) {
                        var pos=player.blockPosition().offset(ahead*Integer.signum(dx),y,ahead*Integer.signum(dz));
                        if (level.hasChunkAt(pos)) blocks.addProperty(pos.toShortString(),level.getBlockState(pos).toString());
                    }
                    throw new IllegalStateException(name+" leg "+from+" to "+to+" stopped at "+player.position());
                }
            }
            check(true,"native-connected-walk-"+name+"-"+sign);
        }
    }

    private static Map<String,BlockPos> galleryMaterials(CourtNetwork.Socket socket) {
        int r=socket.radius();
        return Map.of("create:industrial_iron_block",courtPoint(socket,-r-18,-9).above(52),
                "create:cut_andesite_bricks",courtPoint(socket,-r-38,-2).above(41),
                "createdeco:industrial_iron_catwalk",courtPoint(socket,-r-25,-17).above(47));
    }

    private void inspectGallery(ServerLevel level,CourtNetwork.Socket socket) {
        int r=socket.radius();
        for (int x=22;x<=29;x++) for (int z=2;z<=4;z++) {
            var sill=courtPoint(socket,-r-x,z).above(36);
            check(level.getBlockState(sill).is(Blocks.SMOOTH_QUARTZ) && level.isEmptyBlock(sill.above())
                    && level.isEmptyBlock(sill.above(2)) && !level.isEmptyBlock(sill.above(3)),
                    "serving-window-"+x+"-"+z);
        }
        var seat=level.getBlockState(courtPoint(socket,-r-15,-6).above(36));
        check(seat.is(Blocks.OAK_SLAB) && seat.getValue(net.minecraft.world.level.block.SlabBlock.TYPE)
                        ==net.minecraft.world.level.block.state.properties.SlabType.BOTTOM,"native-mess-bench");
        for (var sample:galleryMaterials(socket).entrySet()) {
            var state=level.getBlockState(sample.getValue());
            check(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals(sample.getKey())
                    && !state.hasBlockEntity(),"gallery-material-"+sample.getKey());
        }
    }

    private void courtMovement(ServerLevel level,CourtNetwork.Socket socket) {
        var player=FakePlayerFactory.get(level,new GameProfile(UUID.fromString("65808ad6-d454-4a5b-9d21-01cb756b7038"),"PrisonSpatialReview"));
        player.setGameMode(GameType.SURVIVAL);
        check(!player.noPhysics,"court-collision-enabled");
        connectedWalks.forEach((name,points)->walkBothWays(level,player,name,points));
        for (int side:new int[]{-1,1}) {
            int lane=side*(socket.radius()-4);
            var start=courtPoint(socket,lane,-12);
            var end=courtPoint(socket,lane,5).above(12);
            double dx=(end.getX()-start.getX())/17.0,dz=(end.getZ()-start.getZ())/17.0;
            player.setPos(Vec3.atBottomCenterOf(start));player.setOnGround(true);player.setDeltaMovement(Vec3.ZERO);
            check(level.noCollision(player),"court-stair-start-"+side);
            for (int sign:new int[]{1,-1}) {
                for (int i=0;i<68;i++) player.move(MoverType.SELF,new Vec3(sign*.25*dx,sign>0?-.08:-.5,sign*.25*dz));
                for (int i=0;i<24;i++) player.move(MoverType.SELF,new Vec3(0,-.5,0));
                check(player.position().distanceToSqr(Vec3.atBottomCenterOf(sign>0?end:start))<.00001,
                        "native-court-rise-12-"+side+"-"+sign);
            }
        }
    }

    private void nativeInputs(ServerLevel level,SpatialPrisonGenerator generator) {
        int before=NOISE.size();var ops=RegistryOps.create(JsonOps.INSTANCE,level.registryAccess());
        check(generator.structure(0,0).bounds().minX()==0,"native-generator-already-bound-to-world-seed");
        var encoded=ChunkGenerator.CODEC.encodeStart(ops,generator).getOrThrow();
        if (generator.profile.construction().map(CourtPolicy::version).orElse(0)==8) {
            // Compare the two codec identities without binding the earlier
            // generator, accessing another save or touching the live marker.
            var world=level.getServer().overworld();
            var islands=Objects.requireNonNull(generator.islands());
            var provider="court-network/1/"+PrisonServer.profile(world)+"/"+PrisonHooks.islandSettings.apply(world)
                    +"/"+islands.spacing()+"/"+islands.halo();
            var copy=encoded.deepCopy().getAsJsonObject();
            copy.getAsJsonObject("profile").getAsJsonObject("construction").addProperty("version",7);
            var old=GenerationFingerprint.of(level.getSeed(),copy,provider);
            var current=GenerationFingerprint.of(level.getSeed(),encoded,provider);
            report.addProperty("construction7Profile",old);
            check(!old.equals(current) && current.equals(PrisonServer.profile(level))
                    && ChunkGenerator.CODEC.parse(ops,copy).isSuccess(),"distinct-wall-tank-profile");
        }
        var decoded=ChunkGenerator.CODEC.parse(ops,encoded).getOrThrow();
        check(decoded instanceof SpatialPrisonGenerator copy && copy.profile.equals(generator.profile)
                &&copy.layoutRevision==generator.layoutRevision,"native-registry-codec-roundtrip");
        var changed=encoded.deepCopy().getAsJsonObject();changed.addProperty("layout_revision",4);
        check(ChunkGenerator.CODEC.parse(ops,changed).isError(),"unsupported-native-layout-refused");
        for (String bad : List.of("minecraft:air","minecraft:sand","minecraft:chest","minecraft:magma_block","not_loaded:unknown")) {
            var p=generator.profile;boolean refused=false;
            try {new SpatialPrisonGenerator(generator.getBiomeSource(),new PrisonSpatialProfile(p.identity(),p.schema(),p.salt(),p.verticalOffset(),bad,p.floor(),p.detail(),p.light(),p.stairs(),p.construction()),generator.layoutRevision);}
            catch (IllegalArgumentException expected) {refused=true;}
            check(refused,"unsafe-native-wall-refused-"+bad);
        }
        var p=generator.profile;boolean stairRefused=false;
        try {new SpatialPrisonGenerator(generator.getBiomeSource(),new PrisonSpatialProfile(p.identity(),p.schema(),p.salt(),p.verticalOffset(),p.wall(),p.floor(),p.detail(),p.light(),"minecraft:stone",p.construction()),generator.layoutRevision);}
        catch (IllegalArgumentException expected) {stairRefused=true;}
        check(stairRefused,"non-stair-native-stair-palette-refused");
        var copy=(SpatialPrisonGenerator)decoded;
        copy.createState(level.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET),level.getChunkSource().randomState(),level.getSeed());
        boolean rebound=false;
        try {copy.createState(level.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET),level.getChunkSource().randomState(),level.getSeed()+1);}
        catch (IllegalStateException expected) {rebound=true;}
        check(rebound,"native-generator-seed-rebind-refused");
        check(NOISE.size()==before,"native-input-controls-did-not-generate-chunks");
    }

    private void movement(ServerLevel level,SpatialPrisonGenerator generator) {
        var player=FakePlayerFactory.get(level,new GameProfile(UUID.fromString("65808ad6-d454-4a5b-9d21-01cb756b7038"),"PrisonSpatialReview"));
        player.setGameMode(GameType.SURVIVAL);check(!player.noPhysics,"native-collision-enabled");
        var anchors=generator.plan(0,0).anchors();var routes=new JsonArray();
        var border=generator.plan(0,0).boundaries().stream().filter(b->b.side()==PrisonSpatialPlanner.Side.WEST).findFirst().orElseThrow().edge();
        double floor=border.floorY()+generator.profile.verticalOffset()+1;
        player.setPos(-3.5,floor,border.center()+.5);player.setOnGround(true);player.setDeltaMovement(Vec3.ZERO);
        check(level.noCollision(player),"native-border-start-clearance");
        for (int step=0;step<28;step++) player.move(MoverType.SELF,new Vec3(.25,-.08,0));
        check(Math.abs(player.getX()-3.5)<.001 && Math.abs(player.getY()-floor)<.001,"native-open-border-crossing");
        player.setPos(-3.5,floor,border.center()+.5);player.setOnGround(true);player.setDeltaMovement(Vec3.ZERO);
        player.move(MoverType.SELF,new Vec3(0,0,5));
        check(player.getZ()<border.center()+2,"native-adjacent-tunnel-wall-blocks-movement");
        for (String[] pair : new String[][]{{"dense_lower","dense_upper"},{"hall_stair_lower","hall_stair_upper"}}) {
            var start=anchors.get(pair[0]);var end=anchors.get(pair[1]);int rise=end.y()-start.y();
            double dx=(end.x()-start.x())/(double)rise,dz=(end.z()-start.z())/(double)rise;
            double foot=start.y()+generator.profile.verticalOffset()+1;
            player.setPos(start.x()+.5,foot,start.z()+.5);player.setOnGround(true);player.setDeltaMovement(Vec3.ZERO);
            check(level.noCollision(player),"native-start-clearance-"+pair[0]);
            double maximum=foot;
            for (int direction : new int[]{1,-1}) {
                for (int step=0;step<rise*4;step++) {
                    player.move(MoverType.SELF,new Vec3(dx*.25*direction,direction>0?-.08:-.5,dz*.25*direction));
                    maximum=Math.max(maximum,player.getY());
                }
                for (int settle=0;settle<24;settle++) player.move(MoverType.SELF,new Vec3(0,-.5,0));
                double distance=direction>0?rise:0,targetY=direction>0?foot+rise:foot;
                check(Math.abs(player.getX()-(start.x()+.5+dx*distance))<.001
                        && Math.abs(player.getZ()-(start.z()+.5+dz*distance))<.001
                        && Math.abs(player.getY()-targetY)<.001,"original-native-step-route-"+pair[0]+"-"+direction);
            }
            check(Math.abs(maximum-(foot+rise))<.001,"actual-native-rise-"+pair[0]);
            var row=new JsonObject();row.addProperty("from",pair[0]);row.addProperty("rise",rise);row.addProperty("maximumY",maximum);routes.add(row);
        }
        report.add("nativeVerticalRoutes",routes);
    }
    private static void checkVoxel(boolean value,String message,int x,int y,int z) {
        if (!value) throw new IllegalStateException(message+" differs at "+x+","+y+","+z);
    }
    private void check(boolean value,String message) {if(!value)throw new IllegalStateException(message);checks.add(message);}
    private ChunkAccess request(ServerLevel level,ChunkPos position,ChunkStatus status) {
        var chunk=Objects.requireNonNull(costs ? PrisonSpatialCosts.request(level,position,status)
                : level.getChunkSource().getChunk(position.x,position.z,status,true));
        peakLoadedChunks=Math.max(peakLoadedChunks,level.getChunkSource().getLoadedChunksCount());
        return chunk;
    }

    private void write() {
        if (costs) report.add("costs",PrisonSpatialCosts.snapshot());
        report.addProperty("sweptWalkChunkUnion",sweptWalkChunks.size());
        report.addProperty("sampledPeakLoadedChunks",peakLoadedChunks);
        report.addProperty("nativeFittingEntities",fittingEntities);
        try {Files.createDirectories(output);Files.writeString(output.resolve("prison-spatial-proof.json"),report.toString());}
        catch(Exception failure){throw new IllegalStateException("Could not retain spatial proof",failure);}
    }
}
