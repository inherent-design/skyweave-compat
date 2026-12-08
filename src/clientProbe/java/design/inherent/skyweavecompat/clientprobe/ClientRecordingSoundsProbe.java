package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import com.mojang.serialization.Lifecycle;
import io.netty.buffer.Unpooled;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.*;
import net.minecraft.resources.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Real recorder/mixin/worker/file/packet path in an owned fresh world; no audio-device claim. */
final class ClientRecordingSoundsProbe {
    private final Path root=FMLPaths.GAMEDIR.get();
    private final JsonObject report=new JsonObject();
    private final Map<Long,Holder<SoundEvent>> expected=new LinkedHashMap<>();
    private final boolean control=Boolean.getBoolean("skyweave_compat.probe.recordingSounds.control");
    private Class<?> flashback;
    private Object recorder;
    private int ticks,stage,sentAt;
    private boolean finished;
    private Path exported;
    private Set<Long> priorExportThreads;

    ClientRecordingSoundsProbe() {
        if (!Files.isRegularFile(root.resolve("rendering-review-fixture.json"))) throw new IllegalStateException("Expected owned recording fixture");
        report.addProperty("scope","Native synthetic positional/entity sounds through Recorder, transformed hook, async worker, saved chunk and native packet decoding; no speaker/playback or recorder-failure recovery acceptance");
        NeoForge.EVENT_BUS.addListener(this::tick);
    }
    private void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();if(finished||mc.getOverlay()!=null)return;
        try {
            if (++ticks>1600) throw new IllegalStateException("Recording witness exceeded finite tick budget");
            if(stage==0 && mc.screen instanceof TitleScreen) {
                stage=1;mc.options.pauseOnLostFocus=false;mc.options.renderDistance().set(2);mc.options.simulationDistance().set(5);
                mc.createWorldOpenFlows().createFreshLevel("recording-sounds-review",
                        new LevelSettings("Recording sounds review",GameType.CREATIVE,false,Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT),
                        new WorldOptions(42,false,false),r->r.registryOrThrow(Registries.WORLD_PRESET).get(ResourceLocation.withDefaultNamespace("flat")).createWorldDimensions(),mc.screen);
                return;
            }
            if(mc.level==null||mc.player==null||mc.getSingleplayerServer()==null)return;
            if(stage==1) {
                flashback=Class.forName("com.moulberry.flashback.Flashback");
                if(flashback.getField("RECORDER").get(null)!=null)throw new IllegalStateException("Unexpected preexisting recorder");
                flashback.getMethod("startRecordingReplay").invoke(null);recorder=flashback.getField("RECORDER").get(null);
                if(recorder==null)throw new IllegalStateException("Native recorder did not start");
                stage=2;return;
            }
            if(stage==2 && (boolean)recorder.getClass().getMethod("readyToWrite").invoke(recorder)) {
                var sounds=mc.level.registryAccess().registryOrThrow(Registries.SOUND_EVENT);
                var id=ResourceLocation.withDefaultNamespace("entity.player.hurt");
                var reference=sounds.getHolder(ResourceKey.create(Registries.SOUND_EVENT,id)).orElseThrow();
                var foreign=new MappedRegistry<SoundEvent>(Registries.SOUND_EVENT,Lifecycle.stable());
                var missing=Registry.registerForHolder(foreign,id,SoundEvent.createFixedRangeEvent(id,37.5f));
                var values=List.<Holder<SoundEvent>>of(reference,missing,Holder.direct(SoundEvent.createVariableRangeEvent(id)));
                for(int i=0;i<values.size();i++) {
                    long seed=938100+i*2;expected.put(seed,values.get(i));expected.put(seed+1,values.get(i));
                    recorder.getClass().getMethod("writeSound",Holder.class,SoundSource.class,double.class,double.class,double.class,float.class,float.class,long.class)
                            .invoke(recorder,values.get(i),SoundSource.PLAYERS,4.375,-58.125,-7.75,.37f,.81f,seed);
                    recorder.getClass().getMethod("writeEntitySound",Holder.class,SoundSource.class,Entity.class,float.class,float.class,long.class)
                            .invoke(recorder,values.get(i),SoundSource.PLAYERS,mc.player,.37f,.81f,seed+1);
                }
                report.addProperty("entityId",mc.player.getId());
                if(control) {
                    require(flashback.getField("RECORDER").get(null)==recorder,"Owned recorder before control detachment");
                    flashback.getField("RECORDER").set(null,null);
                }
                sentAt=ticks;stage=3;return;
            }
            if(stage==3 && control) {
                require(flashback.getField("RECORDER").get(null)==null,"No competing recorder in detached control");
                // Keep the expected upstream error inside this witness. This is
                // fixture isolation, not a production failure-recovery adapter.
                Throwable rejected=null;
                try {
                    recorder.getClass().getMethod("endTick",boolean.class).invoke(recorder,true);
                    recorder.getClass().getMethod("finish").invoke(recorder);
                } catch(java.lang.reflect.InvocationTargetException failure) { rejected=failure.getCause(); }
                require(rejected!=null,"Disabled adapter must reproduce the native sound-encoding failure");
                Throwable cause=rejected;while(cause.getCause()!=null)cause=cause.getCause();
                require(cause instanceof IllegalArgumentException && cause.getMessage().contains("entity.player.hurt"),"Expected unencodable original sound value");
                var trace=new java.io.StringWriter();rejected.printStackTrace(new java.io.PrintWriter(trace));
                require(trace.toString().contains("ByteBufCodecs")&&trace.toString().contains("AsyncReplaySaver"),"Failure passed through the native holder codec and saver");
                report.addProperty("expectedEncodingFailure",trace.toString());
                report.addProperty("recordingSucceeded",false);stage=4;return;
            }
            if(stage==4 && control) {
                var field=recorder.getClass().getDeclaredField("asyncReplaySaver");field.setAccessible(true);var saver=field.get(recorder);
                var stopped=saver.getClass().getDeclaredField("hasStopped");stopped.setAccessible(true);
                if(!((java.util.concurrent.atomic.AtomicBoolean)stopped.get(saver)).get())return;
                report.addProperty("nativeWorkerStopped",true);report.addProperty("fixtureResponsiveAfterFailure",true);
                report.addProperty("control","Adapter explicitly OFF; native encoding failure expected, caught only by this disposable witness");finish(null);return;
            }
            if(stage==3 && ticks>sentAt+10) {
                if(flashback.getField("RECORDER").get(null)!=recorder)throw new IllegalStateException("Recorder ownership changed");
                flashback.getField("RECORDER").set(null,null);
                recorder.getClass().getMethod("endTick",boolean.class).invoke(recorder,true);
                var folder=(Path)recorder.getClass().getMethod("finish").invoke(recorder);
                if(!folder.toAbsolutePath().normalize().startsWith(root.toAbsolutePath().normalize()))throw new IllegalStateException("Recorder output escaped owned fixture");
                verify(folder,mc.level.registryAccess());
                if (Boolean.getBoolean("skyweave_compat.probe.recordingSounds.bridgeExport")) {
                    exported = root.resolve("native-recording.zip");
                    require(!Files.exists(exported), "Export requires a new owned destination");
                    priorExportThreads = new HashSet<>();
                    for (var thread : Thread.getAllStackTraces().keySet())
                        if (thread.getName().equals("Flashback Replay Export")) priorExportThreads.add(thread.threadId());
                    Class.forName("dev.flashbackfix.compat.ReplayExportCompat")
                            .getMethod("exportAsync", Path.class, Path.class, String.class)
                            .invoke(null, folder, exported, "Owned bridge export witness");
                    stage = 5;
                } else finish(null);
            }
            if (stage == 5) {
                for (var thread : Thread.getAllStackTraces().keySet())
                    if (thread.isAlive() && thread.getName().equals("Flashback Replay Export")
                            && !priorExportThreads.contains(thread.threadId())) return;
                require(Files.isRegularFile(exported), "Native asynchronous export did not produce an archive");
                require(Files.size(exported) < 64 * 1024 * 1024, "Bounded owned native archive");
                try (var zip = new java.util.zip.ZipFile(exported.toFile())) {
                    var metadata = zip.getEntry("metadata.json");
                    require(metadata != null, "Native export lost replay metadata");
                    JsonObject document;
                    try (var input = new java.io.InputStreamReader(zip.getInputStream(metadata), java.nio.charset.StandardCharsets.UTF_8)) {
                        document = JsonParser.parseReader(input).getAsJsonObject();
                    }
                    for (String chunk : document.getAsJsonObject("chunks").keySet()) {
                        var entry = zip.getEntry(chunk);require(entry != null && entry.getSize() > 0, "Native archive lost committed chunk " + chunk);
                        var crc = new java.util.zip.CRC32();
                        try (var input = zip.getInputStream(entry)) {
                            byte[] bytes = input.readNBytes(64 * 1024 * 1024 + 1);
                            require(bytes.length <= 64 * 1024 * 1024 && bytes.length == entry.getSize(), "Native export entry truncated");
                            crc.update(bytes);require(crc.getValue() == entry.getCrc(), "Native export entry CRC mismatch");
                        }
                    }
                    report.addProperty("nativeExportEntries", zip.size());
                }
                report.addProperty("nativeExport", root.relativize(exported).toString());
                report.addProperty("nativeExportSha256", com.google.common.hash.Hashing.sha256().hashBytes(Files.readAllBytes(exported)).toString());
                report.addProperty("nativeExportThreadsObservedRetired", true);
                finish(null);
            }
        } catch(Throwable failure) { finish(failure); }
    }
    private void verify(Path folder,RegistryAccess registries) throws Exception {
        var metadata=JsonParser.parseString(Files.readString(folder.resolve("metadata.json"))).getAsJsonObject();
        var codec=GameProtocols.CLIENTBOUND_TEMPLATE.bind(RegistryFriendlyByteBuf.decorator(registries)).codec();
        var found=new HashSet<Long>();var rows=new JsonArray();
        for(String filename:metadata.getAsJsonObject("chunks").keySet()) {
            var path=folder.resolve(filename).normalize();if(!path.startsWith(folder)||Files.size(path)>64*1024*1024)throw new IllegalStateException("Invalid owned chunk");
            var bytes=new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(Files.readAllBytes(path)),registries);
            try {
                require(bytes.readInt()==-679417724,"Native recording magic");int count=bytes.readVarInt();require(count>0&&count<=512,"Bounded native action table");
                var actions=new ArrayList<String>();for(int i=0;i<count;i++)actions.add(bytes.readResourceLocation().toString());
                int snapshot=bytes.readInt();require(snapshot>=0&&snapshot<=bytes.readableBytes(),"Complete native snapshot framing");
                while(bytes.isReadable()) {
                    int action=bytes.readVarInt(),size=bytes.readInt();require(action>=0&&action<count&&size>=0&&size<=bytes.readableBytes(),"Complete native action framing");
                    var data=new RegistryFriendlyByteBuf(bytes.readSlice(size),registries);
                    if(!actions.get(action).equals("flashback:action/game_packet"))continue;
                    var packet=codec.decode(data);long seed;Holder<SoundEvent> sound;SoundSource source;float volume,pitch;
                    if(packet instanceof ClientboundSoundPacket p) {
                        seed=p.getSeed();if(!expected.containsKey(seed))continue;sound=p.getSound();source=p.getSource();volume=p.getVolume();pitch=p.getPitch();
                        require(p.getX()==4.375&&p.getY()==-58.125&&p.getZ()==-7.75,"Positional coordinates preserved");
                    } else if(packet instanceof ClientboundSoundEntityPacket p) {
                        seed=p.getSeed();if(!expected.containsKey(seed))continue;sound=p.getSound();source=p.getSource();volume=p.getVolume();pitch=p.getPitch();
                        require(p.getId()==report.get("entityId").getAsInt(),"Entity attachment preserved");
                    } else continue;
                    require(found.add(seed),"No duplicate synthetic event");require(!data.isReadable(),"Exact native packet payload");
                    var original=expected.get(seed);require(sound.value().getLocation().equals(original.value().getLocation()),"Sound identity preserved");
                    require(sound.value().getRange(1)==original.value().getRange(1),"Sound range preserved");
                    require(source==SoundSource.PLAYERS&&volume==.37f&&pitch==.81f,"Source volume and pitch preserved");
                    require(sound.kind()==(seed<938102?Holder.Kind.REFERENCE:Holder.Kind.DIRECT),"Native reference/inline representation");
                    var row=new JsonObject();row.addProperty("seed",seed);row.addProperty("kind",sound.kind().name());row.addProperty("packet",packet.getClass().getSimpleName());rows.add(row);
                }
            } finally { bytes.release(); }
        }
        require(found.equals(expected.keySet()),"All six native synthetic events decoded");report.add("sounds",rows);report.addProperty("recordingFolder",root.relativize(folder).toString());
    }
    private static void require(boolean condition,String message) { if(!condition)throw new IllegalStateException(message); }
    private void finish(Throwable failure) {
        if (Boolean.getBoolean("skyweave_compat.probe.nativeProfile")) {
            try { report.add("profile", ClientFixtureProfile.capture()); }
            catch (Throwable problem) { report.addProperty("profileError", problem.toString());if(failure==null)failure=problem; }
        }
        finished=true;report.addProperty("complete",failure==null);
        if(failure!=null){report.addProperty("failure",failure.toString());failure.printStackTrace();}
        try { ProbeStateFiles.write(root.resolve("recording-sounds-results.json"),new GsonBuilder().setPrettyPrinting().create().toJson(report)); }
        catch(Exception error){throw new IllegalStateException(error);}
        Minecraft.getInstance().stop();
    }
}
