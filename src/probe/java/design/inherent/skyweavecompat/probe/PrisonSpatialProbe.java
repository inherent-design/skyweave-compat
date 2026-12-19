package design.inherent.skyweavecompat.probe;

import com.google.gson.*;
import com.mojang.authlib.GameProfile;
import design.inherent.skyweaveprison.*;
import design.inherent.skyweaveprison.state.PrisonData;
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
    private final boolean read=Boolean.getBoolean("neighbors.probe.prisonSpatialReopen");
    private final JsonObject report=new JsonObject();
    private final JsonArray checks=new JsonArray();
    private MinecraftServer pending;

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
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event)->{if(pending!=null){var server=pending;pending=null;run(server);}});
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
            var oracle=new PrisonSpatialPlanner(level.getSeed()^generator.profile.salt(),generator.layoutRevision);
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
            var bodies=read?expected.getList("bodies",Tag.TAG_COMPOUND):new ListTag();
            if (read) check(bodies.size()==positions.size(),"complete-saved-chunk-list");
            // Finish all noise-stage comparisons before any FULL request advances neighboring tasks.
            if (!read) for (var position : positions) {
                    var noise=Objects.requireNonNull(level.getChunkSource().getChunk(position.x,position.z,ChunkStatus.NOISE,true));
                    check(!noise.getPersistedStatus().isOrAfter(ChunkStatus.FEATURES),"original-noise-stage-"+position);
                    for (int local : new int[]{0,8,15}) {
                        int x=position.getMinBlockX()+local,z=position.getMinBlockZ()+local;
                        var column=generator.getBaseColumn(x,z,level,level.getChunkSource().randomState());
                        for (int y=0;y<256;y++) checkVoxel(column.getBlock(y)==noise.getBlockState(new BlockPos(x,y,z)),"base column",x,y,z);
                        check(generator.getBaseHeight(x,z,Heightmap.Types.WORLD_SURFACE_WG,level,level.getChunkSource().randomState())
                                ==noise.getHeight(Heightmap.Types.WORLD_SURFACE_WG,local,local)+1,"native-height-query-"+position+"-"+local);
                    }
            }
            long cells=0;
            for (var position : positions) {
                var plan=oracle.planLocal(Math.floorDiv(position.x,16),Math.floorDiv(position.z,16)).structure();
                var chunk=Objects.requireNonNull(level.getChunkSource().getChunk(position.x,position.z,ChunkStatus.FULL,true));
                var hash=MessageDigest.getInstance("SHA-256");var at=new BlockPos.MutableBlockPos();
                for (int y=0;y<256;y++) for (int z=0;z<16;z++) for (int x=0;x<16;x++) {
                    int worldX=position.getMinBlockX()+x,worldZ=position.getMinBlockZ()+z;
                    var material=plan.materialAt(Math.floorMod(worldX,256),y-generator.profile.verticalOffset(),Math.floorMod(worldZ,256));
                    var predicted=y==0?Blocks.BEDROCK.defaultBlockState():generator.state(material);
                    var actual=chunk.getBlockState(at.set(worldX,y,worldZ));
                    checkVoxel(predicted==actual,"complete spatial body",worldX,y,worldZ);
                    int value=Block.BLOCK_STATE_REGISTRY.getId(actual);
                    hash.update((byte)(value>>>24));hash.update((byte)(value>>>16));hash.update((byte)(value>>>8));hash.update((byte)value);cells++;
                }
                String digest=HexFormat.of().formatHex(hash.digest());
                if (read) {
                    boolean found=false;
                    for (var row : bodies) {var body=(CompoundTag)row;if(body.getInt("x")==position.x && body.getInt("z")==position.z){found=true;check(body.getString("digest").equals(digest),"actual-cold-body-"+position);}}
                    check(found,"saved-position-"+position);
                } else {
                    var body=new CompoundTag();body.putInt("x",position.x);body.putInt("z",position.z);body.putString("digest",digest);bodies.add(body);
                }
            }
            movement(level,generator);
            if (read) check(NOISE.isEmpty(),"complete-cold-body-and-movement-case-without-noise-generation");
            else check(NOISE.size()>=positions.size(),"original-native-noise-callbacks-observed");
            if (!read) {expected.put("bodies",bodies);NbtIo.writeCompressed(expected,server.getFile("prison-spatial-expected.nbt"));}
            report.addProperty("seed",level.getSeed());report.addProperty("profile",profile);
            report.addProperty("chunkCount",positions.size());report.addProperty("cellsCompared",cells);
            report.addProperty("nativeNoiseChunks",NOISE.size());report.addProperty("passed",true);
            report.addProperty("limitation","Dedicated FakePlayer collision and native saved chunks; no TCP input, client rendering, owner acceptance, or full modpack cohort");
        } catch (Throwable error) {report.addProperty("error",error.toString());error.printStackTrace();}
        finally {report.add("checks",checks);write();server.halt(false);}
    }

    private void nativeInputs(ServerLevel level,SpatialPrisonGenerator generator) {
        int before=NOISE.size();var ops=RegistryOps.create(JsonOps.INSTANCE,level.registryAccess());
        check(generator.plan(0,0).structure().bounds().minX()==0,"native-generator-already-bound-to-world-seed");
        var encoded=ChunkGenerator.CODEC.encodeStart(ops,generator).getOrThrow();
        var decoded=ChunkGenerator.CODEC.parse(ops,encoded).getOrThrow();
        check(decoded instanceof SpatialPrisonGenerator copy && copy.profile.equals(generator.profile)
                &&copy.layoutRevision==generator.layoutRevision,"native-registry-codec-roundtrip");
        var changed=encoded.deepCopy().getAsJsonObject();changed.addProperty("layout_revision",3);
        check(ChunkGenerator.CODEC.parse(ops,changed).isError(),"unsupported-native-layout-refused");
        for (String bad : List.of("minecraft:air","minecraft:sand","minecraft:chest","minecraft:magma_block","not_loaded:unknown")) {
            var p=generator.profile;boolean refused=false;
            try {new SpatialPrisonGenerator(generator.getBiomeSource(),new PrisonSpatialProfile(p.identity(),p.schema(),p.salt(),p.verticalOffset(),bad,p.floor(),p.detail(),p.light(),p.stairs()));}
            catch (IllegalArgumentException expected) {refused=true;}
            check(refused,"unsafe-native-wall-refused-"+bad);
        }
        var p=generator.profile;boolean stairRefused=false;
        try {new SpatialPrisonGenerator(generator.getBiomeSource(),new PrisonSpatialProfile(p.identity(),p.schema(),p.salt(),p.verticalOffset(),p.wall(),p.floor(),p.detail(),p.light(),"minecraft:stone"));}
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
    private void write() {
        try {Files.createDirectories(output);Files.writeString(output.resolve("prison-spatial-proof.json"),report.toString());}
        catch(Exception failure){throw new IllegalStateException("Could not retain spatial proof",failure);}
    }
}
