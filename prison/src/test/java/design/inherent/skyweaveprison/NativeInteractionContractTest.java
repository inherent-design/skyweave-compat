/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import static org.junit.jupiter.api.Assertions.*;

/** Inspect the pinned patched game on both sides without initializing it. */
class NativeInteractionContractTest {
    private List<MethodInsnNode> calls(String type,String method) throws Exception {
        try (var bytes=getClass().getResourceAsStream("/net/minecraft/"+type+".class")) {
            assertNotNull(bytes,type);
            var node=new ClassNode();
            new ClassReader(bytes).accept(node,ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            var calls=new ArrayList<MethodInsnNode>();
            for (var body:node.methods) if (method.equals(body.name))
                for (var instruction:body.instructions)
                    if (instruction instanceof MethodInsnNode invoke) calls.add(invoke);
            assertFalse(calls.isEmpty(),type+"."+method);
            return calls;
        }
    }

    // The dedicated journey observer must be able to poll the pinned
    // native cache without joining a future on the server thread.
    @Test void setupPollingAndTicketOperationsDoNotWaitForChunks() throws Exception {
        var cache="server/level/ServerChunkCache";
        for (var method:List.of("addRegionTicket","removeRegionTicket"))
            assertTrue(nonblocking(cache,method).stream().anyMatch(c->c.name.equals(method)
                    && c.owner.endsWith("/DistanceManager")));
        var holder="server/level/GenerationChunkHolder";
        assertTrue(nonblocking(cache,"getChunkNow").stream().anyMatch(c->c.name.equals("getChunkIfPresent")
                && c.owner.endsWith("/ChunkHolder")));
        assertTrue(nonblocking(holder,"getChunkIfPresent").stream()
                .anyMatch(c->c.name.equals("getChunkIfPresentUnchecked")));
        assertTrue(nonblocking(holder,"getChunkIfPresentUnchecked").stream()
                .anyMatch(c->c.name.equals("getNow") && c.owner.equals("java/util/concurrent/CompletableFuture")));
    }

    @Test void entityReadinessIsAnIndependentLocalLookup() throws Exception {
        var lookup=nonblocking("server/level/ServerLevel","areEntitiesLoaded");
        assertTrue(lookup.stream().anyMatch(c->c.name.equals("areEntitiesLoaded")
                && c.owner.endsWith("/PersistentEntitySectionManager")),lookup.stream().map(c->c.name).toList().toString());
        var loaded=nonblocking("world/level/entity/PersistentEntitySectionManager","areEntitiesLoaded");
        assertTrue(loaded.stream().anyMatch(c->c.name.equals("get") && c.desc.startsWith("(J)")),
                loaded.stream().map(c->c.owner+"."+c.name+c.desc).toList().toString());
        var ticking=nonblocking("server/level/ServerLevel","isPositionEntityTicking");
        assertFalse(ticking.stream().anyMatch(c->c.name.equals("areEntitiesLoaded")));
    }

    @Test void nativeRegionTicketsSubtractTheRadiusFromFullOnBothPaths() throws Exception {
        try (var bytes=getClass().getResourceAsStream("/net/minecraft/server/level/DistanceManager.class")) {
            assertNotNull(bytes);
            var node=new ClassNode();
            new ClassReader(bytes).accept(node,ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            for (var name:List.of("addRegionTicket","removeRegionTicket")) {
                var method=node.methods.stream().filter(m->m.name.equals(name) && m.desc.endsWith("Z)V"))
                        .findFirst().orElseThrow();
                var subtract=java.util.Arrays.stream(method.instructions.toArray())
                        .filter(i->i.getOpcode()==Opcodes.ISUB).findFirst().orElseThrow();
                var radius=assertInstanceOf(org.objectweb.asm.tree.VarInsnNode.class,subtract.getPrevious());
                assertEquals(Opcodes.ILOAD,radius.getOpcode());
                assertEquals(3,radius.var,name);
                var status=assertInstanceOf(MethodInsnNode.class,radius.getPrevious());
                assertEquals("net/minecraft/server/level/ChunkLevel",status.owner);
                assertEquals("byStatus",status.name);
                assertEquals("FULL",assertInstanceOf(org.objectweb.asm.tree.FieldInsnNode.class,
                        status.getPrevious()).name);
            }
        }
    }

    @Test void wrappedExitRepliesHaveOneOwnerAndASeparateRenderClock() throws Exception {
        String chat="client/gui/components/ChatComponent";
        String line="net/minecraft/client/GuiMessage$Line";
        try (var bytes=getClass().getResourceAsStream("/net/minecraft/"+chat+".class")) {
            var node=new ClassNode();
            new ClassReader(bytes).accept(node,ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            var signatures=node.methods.stream().map(m->m.name+m.desc).toList();
            assertTrue(signatures.contains("addMessageToDisplayQueue(Lnet/minecraft/client/GuiMessage;)V"),signatures.toString());
            assertTrue(signatures.contains("render(Lnet/minecraft/client/gui/GuiGraphics;IIIZ)V"),signatures.toString());
        }
        assertEquals(1,calls(chat,"addMessageToDisplayQueue").stream()
                .filter(m->m.owner.equals(line) && m.name.equals("<init>")).count());
        var render=calls(chat,"render");
        assertEquals(1,render.stream()
                .filter(m->m.owner.equals(line) && m.name.equals("addedTime") && m.desc.equals("()I")).count());
        var draws=render.stream().filter(m->m.name.equals("drawString")).map(m->m.desc).toList();
        assertEquals(1,draws.stream().filter(d->d.equals(
                "(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;III)I")).count(),draws.toString());
    }

    @Test void nativeEntityTickingUsesASeparateRadiusTwoDependency() throws Exception {
        try (var bytes=getClass().getResourceAsStream("/net/minecraft/server/level/ChunkMap.class")) {
            assertNotNull(bytes);
            var node=new ClassNode();
            new ClassReader(bytes).accept(node,ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            for (String name:List.of("prepareTickingChunk","prepareEntityTickingChunk")) {
                var method=node.methods.stream().filter(m->m.name.equals(name)).findFirst().orElseThrow();
                var calls=new ArrayList<String>();
                var constants=new ArrayList<Integer>();
                for (var insn:method.instructions) {
                    if (insn instanceof MethodInsnNode call) calls.add(call.name);
                    if (insn.getOpcode()>=Opcodes.ICONST_0 && insn.getOpcode()<=Opcodes.ICONST_5)
                        constants.add(insn.getOpcode()-Opcodes.ICONST_0);
                }
                assertTrue(calls.contains("getChunkRangeFuture"),calls.toString());
                assertEquals(List.of(name.equals("prepareTickingChunk") ? 1 : 2),constants,name);
            }
        }
        try (var bytes=getClass().getResourceAsStream("/net/minecraft/server/level/ChunkHolder.class")) {
            assertNotNull(bytes);
            var node=new ClassNode();
            new ClassReader(bytes).accept(node,ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            for (String name:List.of("getFullChunkFuture","getTickingChunkFuture","getEntityTickingChunkFuture")) {
                var method=node.methods.stream().filter(m->m.name.equals(name)).findFirst().orElseThrow();
                var operations=new ArrayList<Integer>();
                for (var insn:method.instructions) if (insn.getOpcode()>=0) operations.add(insn.getOpcode());
                assertEquals(List.of(Opcodes.ALOAD,Opcodes.GETFIELD,Opcodes.ARETURN),operations,name);
            }
        }
    }

    @Test void playerCrossingUsesOneNativeTravelEventBeforeLeavingTheSource() throws Exception {
        var path=calls("server/level/ServerPlayer","changeDimension");
        var names=path.stream().map(c->c.name).toList();
        assertEquals(1,names.stream().filter("onTravelToDimension"::equals).count(),names.toString());
        assertTrue(names.contains("setServerLevel")
                && names.indexOf("onTravelToDimension")<names.indexOf("setServerLevel"),names.toString());
        assertFalse(names.contains("changeDimension") || names.contains("teleportTo"),names.toString());
    }

    @Test void lifecycleFaultsTargetExactNativeOverloads() throws Exception {
        for(var spec:List.of(new String[]{"server/level/ServerPlayer","changeDimension",
                "(Lnet/minecraft/world/level/portal/DimensionTransition;)Lnet/minecraft/world/entity/Entity;"},
                new String[]{"server/level/ServerChunkCache","removeRegionTicket",
                "(Lnet/minecraft/server/level/TicketType;Lnet/minecraft/world/level/ChunkPos;ILjava/lang/Object;)V"})) {
            try(var bytes=getClass().getResourceAsStream("/net/minecraft/"+spec[0]+".class")) {
                assertNotNull(bytes);var node=new ClassNode();
                new ClassReader(bytes).accept(node,ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
                assertEquals(1,node.methods.stream().filter(m->m.name.equals(spec[1]) && m.desc.equals(spec[2])).count(),
                        spec[0]+"."+spec[1]+spec[2]);
            }
        }
    }

    @Test void serverRechecksLoadedFootprintBeforePostEventOccupancy() throws Exception {
        try (var bytes=PrisonServer.class.getResourceAsStream("PrisonServer.class")) {
            assertNotNull(bytes);
            var node=new ClassNode();
            new ClassReader(bytes).accept(node,ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            var calls=new ArrayList<String>();
            var check=new ArrayList<String>();
            var boundaries=List.of("readiness","resolve","occupied","onEntityTeleportCommand",
                    "arrivalRefusal","authorizedAfterEvent","teleportTo","changeDimension",
                    "sameFootprint","traveller","open","refusal");
            var callbacks=new ArrayList<String>();
            var validators=new ArrayList<String>();
            for (var body:node.methods) {
                for (var instruction:body.instructions) {
                    if (body.name.equals("tick") && instruction instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode indy
                            && indy.desc.endsWith(")Ljava/util/function/Supplier;"))
                        for (var arg:indy.bsmArgs) if (arg instanceof org.objectweb.asm.Handle callback)
                            callbacks.add(callback.getName());
                    if(body.name.equals("tick") && instruction instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode indy
                            && indy.desc.endsWith(")Ljava/util/function/BooleanSupplier;")) {
                        // These callbacks are executed immediately by the native
                        // failure boundary, not stored or deferred to a worker.
                        var next=indy.getNext();
                        while(next!=null && next.getOpcode()<0)next=next.getNext();
                        var invoke=assertInstanceOf(MethodInsnNode.class,next);
                        assertEquals("design/inherent/skyweaveprison/PrisonNativeMove",invoke.owner);
                        assertEquals("run",invoke.name);
                        var handles=java.util.Arrays.stream(indy.bsmArgs)
                                .filter(arg->arg instanceof org.objectweb.asm.Handle).map(arg->(org.objectweb.asm.Handle)arg)
                                .filter(handle->handle.getOwner().equals(node.name)).toList();
                        assertEquals(1,handles.size());
                        var handle=handles.getFirst();
                        var methods=node.methods.stream().filter(m->m.name.equals(handle.getName())
                                && m.desc.equals(handle.getDesc())).toList();
                        assertEquals(1,methods.size());
                        for(var step:methods.getFirst().instructions)
                            if(step instanceof MethodInsnNode call && boundaries.contains(call.name))calls.add(call.name);
                    }
                    if (!(instruction instanceof MethodInsnNode call) || !boundaries.contains(call.name)) continue;
                    if (body.name.equals("tick")) calls.add(call.name);
                    else if (body.name.equals("arrivalRefusal")) check.add(call.name);
                    else if (call.name.equals("arrivalRefusal")) validators.add(body.name);
                }
            }
            assertEquals(List.of("traveller","readiness","resolve","sameFootprint","occupied","onEntityTeleportCommand",
                    "arrivalRefusal","teleportTo","open","changeDimension","refusal"),calls);
            assertEquals(List.of("traveller","sameFootprint","readiness","occupied","authorizedAfterEvent"),check);
            assertEquals(1,validators.size());
            assertTrue(callbacks.contains(validators.getFirst()));
        }
    }

    @Test void nativeTravelHookPrecedesRemovalAndClientRespawn() throws Exception {
        var path=calls("server/level/ServerPlayer","changeDimension");
        var names=path.stream().map(c->c.name).toList();
        int hook=names.indexOf("onTravelToDimension");
        assertTrue(hook>=0 && hook==names.lastIndexOf("onTravelToDimension")
                && hook<names.indexOf("removePlayerImmediately") && hook<names.indexOf("send")
                && hook<names.indexOf("setServerLevel"),names.toString());
        var call=path.get(hook);
        assertEquals(Opcodes.INVOKESTATIC,call.getOpcode());
        assertEquals("net/neoforged/neoforge/common/CommonHooks",call.owner);
        assertEquals("(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/resources/ResourceKey;)Z",call.desc);
    }

    @Test void nativeFullSchedulingDependsOnTheCallingThread() throws Exception {
        var path=calls("server/level/ServerChunkCache","getChunkFuture");
        var names=path.stream().map(c->c.name).toList();
        assertTrue(names.contains("currentThread") && names.contains("managedBlock")
                && names.contains("supplyAsync") && names.contains("thenCompose"),names.toString());
        assertTrue(names.indexOf("currentThread")<names.indexOf("managedBlock"));
        assertTrue(names.indexOf("supplyAsync")<names.indexOf("thenCompose"));
    }

    @Test void nativeGenerationDependenciesAndTaskBoundaries() throws Exception {
        var root="world/level/chunk/status/";
        nonblocking(root+"ChunkPyramid","getStepTo");
        assertTrue(nonblocking(root+"ChunkStep","getAccumulatedRadiusOf").stream()
                .anyMatch(c->c.name.equals("getRadiusOf") && c.owner.endsWith("/ChunkDependencies")));
        var path="/net/minecraft/"+root+"ChunkStatusTasks.class";
        try (var bytes=getClass().getResourceAsStream(path)) {
            assertNotNull(bytes,path);
            var type=new ClassNode();
            new ClassReader(bytes).accept(type,ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            var signature="(Lnet/minecraft/"+root+"WorldGenContext;Lnet/minecraft/"+root+"ChunkStep;"
                    +"Lnet/minecraft/util/StaticCache2D;Lnet/minecraft/world/level/chunk/ChunkAccess;)"
                    +"Ljava/util/concurrent/CompletableFuture;";
            for (String name:List.of("generateStructureStarts","generateStructureReferences","generateBiomes","generateNoise","light")) {
                var methods=type.methods.stream().filter(m->m.name.equals(name)).toList();
                assertEquals(1,methods.size(),name);
                assertEquals(signature,methods.getFirst().desc,name);
                assertTrue((methods.getFirst().access&Opcodes.ACC_STATIC)!=0,name);
            }
        }
    }

    @Test void spatialTimingTargetsOneCacheMissAndOneEmissionCall() throws Exception {
        var root="design/inherent/skyweaveprison/world/";
        try (var bytes=getClass().getResourceAsStream("/"+root+"SpatialPrisonGenerator.class")) {
            assertNotNull(bytes);
            var type=new ClassNode();
            new ClassReader(bytes).accept(type,ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            var sites=new ArrayList<String>();
            for (var body:type.methods) for (var instruction:body.instructions)
                if (instruction instanceof MethodInsnNode call && call.owner.startsWith(root)
                        && (call.name.equals("plan") || call.name.equals("emitChunk")))
                    sites.add(body.name+" "+call.owner.substring(root.length())+"."+call.name+call.desc);
            assertEquals(List.of("district CourtNetwork.plan(II)L"+root+"CourtNetwork$District;",
                    "fillFromNoise PrisonSpatialPlan.emitChunk(IIL"+root+"PrisonSpatialPlan$Sink;)V",
                    "structure SpatialPrisonGenerator.plan(II)L"+root+"PrisonSpatialPlanner$Result;"),
                    sites.stream().sorted().toList());
        }
    }

    @Test void journeyObserverReadsExistingHolderWithoutScheduling() throws Exception {
        var cache="server/level/ServerChunkCache";
        var lookup=nonblocking(cache,"getChunkNow").stream()
                .filter(c->c.name.equals("getVisibleChunkIfPresent")).findFirst().orElseThrow();
        assertEquals("net/minecraft/"+cache,lookup.owner);
        assertEquals("(J)Lnet/minecraft/server/level/ChunkHolder;",lookup.desc);
        assertTrue(nonblocking(cache,lookup.name).stream()
                .anyMatch(c->c.owner.endsWith("/ChunkMap") && c.name.equals(lookup.name)));
        var status=nonblocking("server/level/GenerationChunkHolder","getLatestStatus");
        assertFalse(status.stream().anyMatch(c->c.name.contains("schedule")));
    }

    private List<MethodInsnNode> nonblocking(String type,String method) throws Exception {
        var path=calls(type,method);
        for (var call:path)
            assertFalse(List.of("getChunk","getChunkFuture","managedBlock","join").contains(call.name)
                    || (call.owner.equals("java/util/concurrent/CompletableFuture") && call.name.equals("get")),
                    method+" invokes "+call.owner+"."+call.name);
        return path;
    }

    @Test void markSessionLookupsStayLocalAndNativeAcknowledgementEndsTransit() throws Exception {
        var players=nonblocking("server/players/PlayerList","getPlayer");
        assertTrue(players.stream().anyMatch(c->c.name.equals("get") && c.owner.equals("java/util/Map")));
        var entities=nonblocking("server/level/ServerLevel","getEntity");
        assertTrue(entities.stream().anyMatch(c->c.name.equals("get") && c.desc.startsWith("(Ljava/util/UUID;)")));
        var acknowledgements=calls("server/network/ServerGamePacketListenerImpl","handleAcceptTeleportPacket");
        assertTrue(acknowledgements.stream().anyMatch(c->c.name.equals("hasChangedDimension")
                && c.owner.equals("net/minecraft/server/level/ServerPlayer")));
    }

    @Test void requiredWaterGuardOnlyInterceptsTheBlockHelper() throws Exception {
        var name="PotionBoundaryMixin";
        try (var stream=getClass().getResourceAsStream("/skyweave_prison.mixins.json")) {
            assertNotNull(stream);
            var config=com.google.gson.JsonParser.parseString(new String(stream.readAllBytes(),
                    java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            assertTrue(config.get("required").getAsBoolean());
            assertTrue(config.getAsJsonArray("mixins").contains(new com.google.gson.JsonPrimitive(name)));
            var path="/"+config.get("package").getAsString().replace('.','/')+"/"+name+".class";
            try (var bytes=getClass().getResourceAsStream(path)) {
                assertNotNull(bytes);
                var node=new ClassNode();
                new ClassReader(bytes).accept(node,ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                var mixin=node.invisibleAnnotations.stream().filter(a->a.desc.endsWith("/Mixin;"))
                        .findFirst().orElseThrow();
                assertEquals(List.of(org.objectweb.asm.Type.getObjectType("net/minecraft/world/entity/projectile/ThrownPotion")),
                        mixin.values.get(mixin.values.indexOf("value")+1));
                int guards=0;
                for (var body:node.methods) if (body.visibleAnnotations!=null) for (var a:body.visibleAnnotations) {
                    if (!a.desc.endsWith("/Inject;")) continue;
                    guards++;
                    assertEquals(List.of("dowseFire(Lnet/minecraft/core/BlockPos;)V"),
                            a.values.get(a.values.indexOf("method")+1));
                    assertEquals(1,a.values.get(a.values.indexOf("require")+1));
                    assertEquals(true,a.values.get(a.values.indexOf("cancellable")+1));
                    var calls=new ArrayList<String>();
                    for (var step:body.instructions) if (step instanceof MethodInsnNode invoke)
                        calls.add(invoke.name);
                    assertEquals(List.of("active","level","dimension","equals","cancel"),calls);
                }
                assertEquals(1,guards);
            }
        }
    }

    @Test void waterSplashBlockWritesAndEntityEffectsHaveSeparatePaths() throws Exception {
        var potion="world/entity/projectile/ThrownPotion";
        var block=calls(potion,"onHitBlock");
        var dowse=block.stream().filter(c->c.name.equals("dowseFire")).toList();
        assertEquals(3,dowse.size(),()->block.stream().map(c->c.name).toList().toString());
        // The witness sits beside the splash centre. A version that only
        // touches the centre would make that test pass on an unguarded game.
        try (var bytes=getClass().getResourceAsStream("/net/minecraft/"+potion+".class")) {
            assertNotNull(bytes);
            var node=new ClassNode();
            new ClassReader(bytes).accept(node,ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            var body=node.methods.stream().filter(m->m.name.equals("onHitBlock")).findFirst().orElseThrow();
            assertTrue(java.util.Arrays.stream(body.instructions.toArray())
                    .anyMatch(i->i instanceof org.objectweb.asm.tree.FieldInsnNode field
                            && field.owner.equals("net/minecraft/core/Direction$Plane") && field.name.equals("HORIZONTAL")));
        }
        for (var call:dowse) {
            assertEquals("net/minecraft/"+potion,call.owner);
            assertEquals("(Lnet/minecraft/core/BlockPos;)V",call.desc);
        }
        var writes=calls(potion,"dowseFire").stream().map(c->c.name).toList();
        assertTrue(writes.containsAll(List.of("destroyBlock","extinguish","dowse","setBlockAndUpdate")),
                writes.toString());
        var impact=calls(potion,"onHit").stream().map(c->c.name).toList();
        assertTrue(impact.containsAll(List.of("applyWater","applySplash","discard")),impact.toString());
        var water=calls(potion,"applyWater").stream().map(c->c.name).toList();
        assertTrue(water.contains("extinguishFire"),water.toString());
    }

    @Test void canceledUseReturnsTheEventResultBeforeNativeActivation() throws Exception {
        var path=calls("server/level/ServerPlayerGameMode","useItemOn");
        var names=path.stream().map(c->c.name).toList();
        int event=names.indexOf("onRightClickBlock");
        assertTrue(event>=0);
        assertEquals("net/neoforged/neoforge/common/CommonHooks",path.get(event).owner);
        assertEquals(List.of("isCanceled","getCancellationResult"),names.subList(event+1,event+3));
        assertEquals(Opcodes.ARETURN,path.get(event+2).getNext().getOpcode());
        assertTrue(names.indexOf("useWithoutItem")>event+2);
    }

    @Test void replacementHookCanObserveAnAlreadyRegisteredEntityOnSuccess() throws Exception {
        var calls=calls("world/level/chunk/LevelChunk","setBlockState");
        var names=calls.stream().map(c->c.name).toList();
        int create=names.indexOf("newBlockEntity");
        assertTrue(create>=0);
        assertEquals("addAndRegisterBlockEntity",names.get(create+1));
        var step=calls.get(create+1).getNext();
        while (step!=null && step.getOpcode()!=Opcodes.ARETURN) step=step.getNext();
        assertNotNull(step);
        assertEquals(Opcodes.ALOAD,step.getPrevious().getOpcode());
    }

    @Test void everyStationPacketAndTickHasOneVirtualValidityGate() throws Exception {
        var listener="server/network/ServerGamePacketListenerImpl";
        for (var method:List.of("handleContainerClick","handleContainerButtonClick","handlePlaceRecipe",
                "handleRenameItem","tick")) {
            var checks=calls(method.equals("tick") ? "server/level/ServerPlayer" : listener,method)
                    .stream().filter(c->c.name.equals("stillValid")).toList();
            assertEquals(1,checks.size(),method);
            var check=checks.getFirst();
            assertEquals(Opcodes.INVOKEVIRTUAL,check.getOpcode());
            assertEquals("net/minecraft/world/inventory/"+(method.equals("handleRenameItem")
                    ? "AnvilMenu" : "AbstractContainerMenu"),check.owner,method);
            assertEquals("(Lnet/minecraft/world/entity/player/Player;)Z",check.desc,method);
        }
    }

    @Test void selectWorkbenchOverrideOnlyForActiveContentAndRecognizedTables() {
        assertEquals(List.of("WorkbenchMenuMixin"),PrisonMixinPlugin.workbenchMenus(true,"21.1.2"));
        assertTrue(PrisonMixinPlugin.workbenchMenus(false,"21.1.2").isEmpty());
        assertTrue(PrisonMixinPlugin.workbenchMenus(true,null).isEmpty());
        for (var other:List.of("","21.1.1","21.1.20","21.1.2-beta","21.1.3")) {
            assertFalse(WorkbenchProvider.supported(other));
            assertTrue(PrisonMixinPlugin.workbenchMenus(true,other).isEmpty());
        }
    }

    @Test void onlyThePluginCanSelectTheProviderValidityGuard() throws Exception {
        try (var stream=getClass().getResourceAsStream("/skyweave_prison.mixins.json")) {
            assertNotNull(stream);
            var json=com.google.gson.JsonParser.parseString(new String(stream.readAllBytes(),
                    java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            assertEquals(PrisonMixinPlugin.class.getName(),json.get("plugin").getAsString());
            assertTrue(json.get("required").getAsBoolean());
            var selected=PrisonMixinPlugin.workbenchMenus(true,"21.1.2").getFirst();
            for (var side:List.of("mixins","client","server")) if (json.has(side))
                for (var name:json.getAsJsonArray(side)) assertNotEquals(selected,name.getAsString());
            var path="/"+json.get("package").getAsString().replace('.','/')+"/"+selected+".class";
            try (var bytes=getClass().getResourceAsStream(path)) {
                assertNotNull(bytes);
                var node=new ClassNode();
                new ClassReader(bytes).accept(node,ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                var mixin=node.invisibleAnnotations.stream()
                        .filter(a->a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;")).findFirst().orElseThrow();
                assertEquals(List.of("fuzs.visualworkbench.world.inventory.VisualCraftingMenu"),
                        mixin.values.get(mixin.values.indexOf("targets")+1));
                int guards=0;
                for (var body:node.methods) if (body.visibleAnnotations!=null) for (var a:body.visibleAnnotations) {
                    if (!a.desc.endsWith("/Inject;") || !List.of("stillValid(Lnet/minecraft/world/entity/player/Player;)Z")
                            .equals(a.values.get(a.values.indexOf("method")+1))) continue;
                    guards++;
                    assertEquals(1,a.values.get(a.values.indexOf("require")+1));
                    assertEquals(true,a.values.get(a.values.indexOf("cancellable")+1));
                    var calls=new ArrayList<String>();
                    for (var step:body.instructions) if (step instanceof MethodInsnNode invoke)
                        calls.add(invoke.owner+"."+invoke.name);
                    assertTrue(calls.contains("design/inherent/skyweaveprison/world/StationUse.permits"));
                    assertTrue(calls.stream().anyMatch(call->call.endsWith(".setReturnValue")));
                }
                assertEquals(1,guards);
            }
        }
    }

    @Test void pinnedMenuOwnersDeclareEachDirectMutationAndValidityTarget() throws Exception {
        var player="Lnet/minecraft/world/entity/player/Player;";
        for (var type:List.of("CraftingMenu","LoomMenu","AbstractFurnaceMenu","ItemCombinerMenu","ChestMenu")) {
            concrete(type,"stillValid","("+player+")Z");
            concrete(type,"quickMoveStack","("+player+"I)Lnet/minecraft/world/item/ItemStack;");
        }
        concrete("LoomMenu","clickMenuButton","("+player+"I)Z");
        concrete("RecipeBookMenu","handlePlacement",
                "(ZLnet/minecraft/world/item/crafting/RecipeHolder;Lnet/minecraft/server/level/ServerPlayer;)V");
    }

    private void concrete(String type,String method,String descriptor) throws Exception {
        try (var bytes=getClass().getResourceAsStream("/net/minecraft/world/inventory/"+type+".class")) {
            assertNotNull(bytes,type);
            var node=new ClassNode();
            new ClassReader(bytes).accept(node,ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            assertEquals(1,node.methods.stream().filter(body->body.name.equals(method)
                    && body.desc.equals(descriptor) && (body.access & Opcodes.ACC_PUBLIC)!=0
                    && (body.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT))==0
                    && body.instructions.size()>0).count(),type+"."+method);
        }
    }

    @Test void breakVetoPrecedesPlayerDestructionAndToolCharge() throws Exception {
        var path=calls("server/level/ServerPlayerGameMode","destroyBlock");
        var names=path.stream().map(c->c.name).toList();
        int hook=names.indexOf("fireBlockBreak");
        assertTrue(hook>=0);
        assertEquals("net/neoforged/neoforge/common/CommonHooks",path.get(hook).owner);
        assertEquals("isCanceled",names.get(hook+1));
        var branch=path.get(hook+1).getNext();
        assertEquals(Opcodes.IFEQ,branch.getOpcode());
        assertEquals(Opcodes.ICONST_0,branch.getNext().getOpcode());
        assertEquals(Opcodes.IRETURN,branch.getNext().getNext().getOpcode());
        for (String step:List.of("playerWillDestroy","mineBlock","removeBlock","playerDestroy"))
            assertTrue(names.indexOf(step)>hook+1,step);
    }

    @Test void nativeSlotChangeValidatesHotbarAndOnlyChangesSelection() throws Exception {
        var path=calls("server/network/ServerGamePacketListenerImpl","handleSetCarriedItem");
        var names=path.stream().map(c->c.name).toList();
        int bounds=names.indexOf("getSelectionSize");
        assertTrue(bounds>names.indexOf("getSlot") && names.indexOf("getSlot")>=0);
        assertEquals("net/minecraft/world/entity/player/Inventory",path.get(bounds).owner);
        assertTrue(names.indexOf("stopUsingItem")>bounds);
        assertFalse(names.contains("setItem") || names.contains("setItemInHand") || names.contains("removeItem"));
        var step=path.get(bounds).getNext();
        while (step!=null && !(step instanceof org.objectweb.asm.tree.FieldInsnNode f
                && f.getOpcode()==Opcodes.PUTFIELD && f.owner.equals(path.get(bounds).owner)
                && f.name.equals("selected"))) step=step.getNext();
        assertNotNull(step);
    }

    @Test void coldLoginRestoresTheSelectedHotbarSlot() throws Exception {
        try (var bytes=getClass().getResourceAsStream("/net/minecraft/world/entity/player/Player.class")) {
            assertNotNull(bytes);
            var node=new ClassNode();
            new ClassReader(bytes).accept(node,ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            for (boolean save:List.of(true,false)) {
                var name=save ? "addAdditionalSaveData" : "readAdditionalSaveData";
                var body=node.methods.stream().filter(m->name.equals(m.name)).findFirst().orElseThrow();
                var steps=new ArrayList<String>();
                for (var step:body.instructions) {
                    if (step instanceof org.objectweb.asm.tree.LdcInsnNode key
                            && "SelectedItemSlot".equals(key.cst)) steps.add("key");
                    if (step instanceof org.objectweb.asm.tree.FieldInsnNode field
                            && field.owner.equals("net/minecraft/world/entity/player/Inventory")
                            && field.name.equals("selected")
                            && step.getOpcode()==(save ? Opcodes.GETFIELD : Opcodes.PUTFIELD)) steps.add("slot");
                    if (step instanceof MethodInsnNode call && call.owner.equals("net/minecraft/nbt/CompoundTag")
                            && call.name.equals(save ? "putInt" : "getInt")) steps.add("tag");
                }
                assertTrue(java.util.Collections.indexOfSubList(steps,save
                        ? List.of("key","slot","tag") : List.of("key","tag","slot"))>=0,name+" "+steps);
            }
        }
    }

    @Test void bothSidesReadSeparateBlockAndItemGatesBeforeTheNativeActions() throws Exception {
        for (var path:List.of(calls("server/level/ServerPlayerGameMode","useItemOn"),
                calls("client/multiplayer/MultiPlayerGameMode","performUseItemOn"))) {
            var relevant=List.of("onRightClickBlock","getUseItem","onItemUseFirst","getUseBlock",
                    "useItemOn","useWithoutItem","useOn");
            var names=path.stream().map(c->c.name).filter(relevant::contains).toList();
            int cursor=0;
            for (var step:List.of("onRightClickBlock","getUseItem","onItemUseFirst","getUseBlock",
                    "useItemOn","useWithoutItem","getUseItem","useOn")) {
                int found=names.subList(cursor,names.size()).indexOf(step);
                assertTrue(found>=0,step+" in "+names);
                cursor+=found+1;
            }
        }
    }
}
