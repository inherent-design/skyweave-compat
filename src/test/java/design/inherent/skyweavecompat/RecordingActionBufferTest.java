package design.inherent.skyweavecompat;

import com.mojang.serialization.Lifecycle;
import design.inherent.skyweavecompat.client.flashback.RecordingActionBuffer;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.IdDispatchCodec;
import net.minecraft.network.protocol.game.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RecordingActionBufferTest {
    @Test void segmentedBridgeBufferRetainsCommittedPrefixAndTransactionalAbort() {
        var segments = Unpooled.compositeBuffer(1024);
        var committed = new RegistryFriendlyByteBuf(segments, RegistryAccess.EMPTY);
        committed.writeInt(471);
        byte[] payload = new byte[32768];
        for (int i = 0; i < payload.length; i++) payload[i] = (byte) (i * 13);
        try {
            try (var action = new RecordingActionBuffer(committed)) {
                action.buffer().writeBytes(payload);
                assertEquals(4, committed.writerIndex());action.commit();
            }
            assertTrue(segments.numComponents() > 1, "Exercise a genuinely segmented destination");
            assertEquals(471, committed.getInt(0));
            byte[] actual = new byte[payload.length];committed.getBytes(4, actual);
            assertArrayEquals(payload, actual);
            int before = committed.writerIndex();
            try (var failed = new RecordingActionBuffer(committed)) {
                failed.buffer().writeBytes(payload);
                // A failed native action never calls commit.
            }
            assertEquals(before, committed.writerIndex());
            committed.getBytes(4, actual);assertArrayEquals(payload, actual);
        } finally { committed.release(); }
        assertEquals(0, segments.refCnt());
    }
    @Test void qualifiedBridgeSuccessorKeepsSoundAndRecorderIndependent() {
        for(var feature:List.of(Feature.FLASHBACK_SOUND_RECORDING,Feature.FLASHBACK_RECORDING_ACTIONS)) {
            var choices=new java.util.EnumMap<Feature,Boolean>(Feature.class);
            for(var value:Feature.values())choices.put(value,false);
            choices.put(feature,true);var enabled=new FeatureSettings(choices);
            for(var bridge:List.of("1.0.19","1.0.21","1.0.24","1.0.26")) {
                var providers=Map.of("flashback","0.39.10","flashback_neoforge_fixed",bridge);
                var selected=FeatureSelection.select(enabled,providers,true);
                assertTrue(selected.enabled(feature));assertTrue(selected.describe(feature).contains("installed "+bridge));
                assertFalse(FeatureSelection.select(enabled,providers,false).enabled(feature));
            }
            assertTrue(FeatureSelection.select(enabled,Map.of("flashback","0.39.10"),true).enabled(feature));
            assertFalse(FeatureSelection.select(enabled,Map.of("flashback_neoforge_fixed","1.0.21"),true).enabled(feature));
            for(var unsupported:List.of("1.0.20","1.0.22","1.0.21-dev","future")) {
                var providers=Map.of("flashback","0.39.10","flashback_neoforge_fixed",unsupported);
                var refusal=assertThrows(IllegalStateException.class,()->FeatureSelection.select(enabled,providers,true));
                assertTrue(refusal.getMessage().contains(feature.key));
                choices.put(feature,false);
                assertTrue(FeatureSelection.select(new FeatureSettings(choices),providers,true).mixins(true).isEmpty());
                choices.put(feature,true);
            }
            assertThrows(IllegalStateException.class,()->FeatureSelection.select(enabled,Map.of("flashback","0.39.11","flashback_neoforge_fixed","1.0.21"),true));
        }
    }

    @Test void partialNativePacketEncodingNeverEntersCommittedBytes() {
        var registry=new MappedRegistry<SoundEvent>(Registries.SOUND_EVENT,Lifecycle.stable());
        var holder=Registry.registerForHolder(registry,ResourceLocation.parse("test:foreign"),
                SoundEvent.createFixedRangeEvent(ResourceLocation.parse("test:foreign"),37.5f));
        var local=new MappedRegistry<SoundEvent>(Registries.SOUND_EVENT,Lifecycle.stable());
        var access=new RegistryAccess.ImmutableRegistryAccess(List.of(local));
        var committed=new RegistryFriendlyByteBuf(Unpooled.buffer(),access);committed.writeInt(471);
        var frame=new RecordingActionBuffer(committed);var staged=frame.buffer();
        try {
            var packet=new ClientboundSoundPacket(holder,SoundSource.PLAYERS,1,2,3,.37f,.81f,42);
            var codec=IdDispatchCodec.<RegistryFriendlyByteBuf,ClientboundSoundPacket,String>builder(value->"sound")
                    .add("sound",ClientboundSoundPacket.STREAM_CODEC).build();
            assertThrows(RuntimeException.class,()->codec.encode(staged,packet));
            assertTrue(staged.writerIndex()>0,"Native packet dispatch writes before the failing holder");
            assertEquals(4,committed.writerIndex());assertEquals(471,committed.getInt(0));
            frame.close();assertEquals(0,staged.refCnt());assertEquals(1,committed.refCnt());
        } finally { frame.close();committed.release(); }
    }

    @Test void completedNativePacketAppendsOnceAndRetainsRegistryAndSoundSemantics() {
        var committed=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);committed.writeInt(471);
        var frame=new RecordingActionBuffer(committed);var staged=frame.buffer();
        try {
            assertSame(committed.registryAccess(),staged.registryAccess());
            var packet=new ClientboundSoundPacket(Holder.direct(SoundEvent.createVariableRangeEvent(ResourceLocation.parse("test:inline"))),
                    SoundSource.NEUTRAL,4.375,5.125,-7.75,.37f,.81f,938104);
            ClientboundSoundPacket.STREAM_CODEC.encode(staged,packet);
            assertEquals(4,committed.writerIndex());frame.commit();
            assertEquals(0,staged.refCnt());assertEquals(471,committed.readInt());
            var decoded=ClientboundSoundPacket.STREAM_CODEC.decode(committed);
            assertEquals(packet.getSound().value().getLocation(),decoded.getSound().value().getLocation());
            assertEquals(48,decoded.getSound().value().getRange(3));
            assertEquals(packet.getSeed(),decoded.getSeed());assertEquals(packet.getX(),decoded.getX());
            assertFalse(committed.isReadable());assertThrows(IllegalStateException.class,frame::commit);
        } finally { frame.close();committed.release(); }
    }

    @Test void failedAppendRestoresTheCompletePrefixAndReleasesStaging() {
        var committed=new RegistryFriendlyByteBuf(Unpooled.buffer(4,4),RegistryAccess.EMPTY);committed.writeInt(471);
        var frame=new RecordingActionBuffer(committed);var staged=frame.buffer();staged.writeInt(24);
        try {
            assertThrows(IndexOutOfBoundsException.class,frame::commit);
            assertEquals(4,committed.writerIndex());assertEquals(471,committed.getInt(0));assertEquals(0,staged.refCnt());
        } finally { frame.close();committed.release(); }
    }

    @Test void changedDestinationIsRefusedWithoutDiscardingItsOtherWrite() {
        var committed=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);committed.writeInt(471);
        var frame=new RecordingActionBuffer(committed);var staged=frame.buffer();staged.writeInt(24);committed.writeInt(72);
        try {
            assertThrows(IllegalStateException.class,frame::commit);
            assertEquals(8,committed.writerIndex());assertEquals(72,committed.getInt(4));assertEquals(0,staged.refCnt());
            assertThrows(IllegalStateException.class,frame::buffer);
        } finally { frame.close();committed.release(); }
    }

    @Test void recorderSuccessorRetainsIndependentOptionalSidesAndOldBridge() {
        var feature=Feature.FLASHBACK_RECORDING_ACTIONS;
        var choices=new java.util.EnumMap<Feature,Boolean>(Feature.class);
        for(var value:Feature.values())choices.put(value,false);
        choices.put(feature,true);var enabled=new FeatureSettings(choices);
        for(var bridge:List.of("1.0.19","1.0.21","1.0.24","1.0.26")) {
            var providers=Map.of("flashback","0.39.10","flashback_neoforge_fixed",bridge);
            var selected=FeatureSelection.select(enabled,providers,true);
            assertTrue(selected.enabled(feature));assertTrue(selected.describe(feature).contains("installed "+bridge));
            assertTrue(selected.mixins(true).contains("flashback.RecordingActionMixin"));
            assertFalse(FeatureSelection.select(enabled,providers,false).enabled(feature));
        }
        assertTrue(FeatureSelection.select(enabled,Map.of("flashback","0.39.10"),true).enabled(feature));
        for(var unsupported:List.of("1.0.20","1.0.22","1.0.21-dev")) {
            var providers=Map.of("flashback","0.39.10","flashback_neoforge_fixed",unsupported);
            var refusal=assertThrows(IllegalStateException.class,()->FeatureSelection.select(enabled,providers,true));
            assertTrue(refusal.getMessage().contains(feature.key));
            choices.put(feature,false);assertTrue(FeatureSelection.select(new FeatureSettings(choices),providers,true).mixins(true).isEmpty());choices.put(feature,true);
        }
    }

    @Test void prototypeHooksAreIndependentOptionalAndExplicitlyOffByDefault() {
        var providers=Map.of("flashback","0.39.10","flashback_neoforge_fixed","1.0.19");
        var enabled=new FeatureSettings(Map.of(Feature.FLASHBACK_RECORDING_ACTIONS,true));
        assertFalse(FeatureSelection.select(new FeatureSettings(Map.of()),providers,true).enabled(Feature.FLASHBACK_RECORDING_ACTIONS));
        assertFalse(FeatureSelection.select(enabled,providers,false).enabled(Feature.FLASHBACK_RECORDING_ACTIONS));
        assertFalse(FeatureSelection.select(enabled,Map.of(),true).enabled(Feature.FLASHBACK_RECORDING_ACTIONS));
        var selected=FeatureSelection.select(enabled,providers,true);
        assertTrue(selected.enabled(Feature.FLASHBACK_RECORDING_ACTIONS));
        var hooks=List.of("flashback.RecordingActionMixin","flashback.RecordingActionNameAccess","flashback.RecordingTaskMixin","flashback.RecordingFailureMixin","flashback.RecordingControllerMixin","flashback.FlashbackToastAccess","client.RecordingToastWidthAccess", "client.RecordingPrivacyMixin");
        assertTrue(selected.mixins(true).containsAll(hooks));
        for(var hook:hooks) {
            assertFalse(FeatureSelection.select(enabled,providers,false).mixins(false).contains(hook));
            assertFalse(FeatureSelection.select(enabled,Map.of(),true).mixins(true).contains(hook));
        }
        var future=Map.of("flashback","0.39.10","flashback_neoforge_fixed","1.0.22");
        assertThrows(IllegalStateException.class,()->FeatureSelection.select(enabled,future,true));
        var off=new FeatureSettings(Map.of(Feature.FLASHBACK_SOUND_RECORDING,false,Feature.FLASHBACK_RECORDING_ACTIONS,false,Feature.FLASHBACK_KEYFRAME_HISTORY,false));
        for(var hook:hooks) assertFalse(FeatureSelection.select(off,future,true).mixins(true).contains(hook));
    }
}
