package design.inherent.skyweavecompat;

import com.mojang.serialization.Lifecycle;
import design.inherent.skyweavecompat.client.flashback.RecordingSounds;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RecordingSoundsTest {
    @Test void recorderAdapterIsIndependentOfIrisAndAbsentOnServerMissingProviderOrOptOut() {
        var providers=java.util.Map.of("flashback","0.39.10","flashback_neoforge_fixed","1.0.19");
        var selected=FeatureSelection.select(new FeatureSettings(java.util.Map.of()),providers,true);
        assertTrue(selected.enabled(Feature.FLASHBACK_SOUND_RECORDING));
        assertFalse(selected.enabled(Feature.ISLAND_SHADER_ENVIRONMENT));
        assertTrue(selected.mixins(true).contains("flashback.RecorderSoundMixin"));
        assertFalse(FeatureSelection.select(new FeatureSettings(java.util.Map.of()),providers,false).enabled(Feature.FLASHBACK_SOUND_RECORDING));
        assertFalse(FeatureSelection.select(new FeatureSettings(java.util.Map.of()),java.util.Map.of(),true).enabled(Feature.FLASHBACK_SOUND_RECORDING));
        var future=java.util.Map.of("flashback","0.39.10","flashback_neoforge_fixed","1.0.22");
        var rejected=assertThrows(IllegalStateException.class,()->FeatureSelection.select(new FeatureSettings(java.util.Map.of()),future,true));
        assertTrue(rejected.getMessage().contains("flashback.synthetic_sounds"));
        var disabled=new FeatureSettings(java.util.Map.of(Feature.FLASHBACK_SOUND_RECORDING,false,Feature.FLASHBACK_KEYFRAME_HISTORY,false));
        assertFalse(FeatureSelection.select(disabled,future,true).mixins(true).contains("flashback.RecorderSoundMixin"));
    }

    @Test void optionalBridgeSuccessorRetainsIndependentSoundAdmissionAndOldFallback() {
        for (String bridge : java.util.List.of("1.0.19", "1.0.21", "1.0.24", "1.0.26")) {
            var providers=java.util.Map.of("flashback","0.39.10","flashback_neoforge_fixed",bridge);
            var selected=FeatureSelection.select(new FeatureSettings(java.util.Map.of(Feature.FLASHBACK_KEYFRAME_HISTORY,false)),providers,true);
            assertTrue(selected.enabled(Feature.FLASHBACK_SOUND_RECORDING));
            assertTrue(selected.mixins(true).contains("flashback.RecorderSoundMixin"));
            assertFalse(FeatureSelection.select(new FeatureSettings(java.util.Map.of()),providers,false).enabled(Feature.FLASHBACK_SOUND_RECORDING));
        }
    }

    @Test void soundAdmissionUsesOnlyItsOwnExactProvidersAndExplicitOptOut() {
        var feature=Feature.FLASHBACK_SOUND_RECORDING;
        var defaults=new FeatureSettings(java.util.Map.of());
        var coreOnly=java.util.Map.of("flashback","0.39.10");
        assertTrue(FeatureSelection.select(defaults,coreOnly,true).enabled(feature));
        assertNull(FeatureSelection.prerequisite(feature));
        var wrongCore=java.util.Map.of("flashback","future");
        assertThrows(IllegalStateException.class,()->FeatureSelection.select(defaults,wrongCore,true));
        assertFalse(FeatureSelection.select(defaults,wrongCore,false).enabled(feature));
        var disabled=new FeatureSettings(java.util.Map.of(feature,false,Feature.FLASHBACK_KEYFRAME_HISTORY,false));
        assertFalse(FeatureSelection.select(disabled,wrongCore,true).enabled(feature));
        var missing=FeatureSelection.select(defaults,java.util.Map.of("flashback_neoforge_fixed","future"),true);
        assertEquals(FeatureSelection.InactiveKind.MISSING,missing.reasons().get(feature).kind());
    }

    private static MappedRegistry<SoundEvent> registry() {
        return new MappedRegistry<>(Registries.SOUND_EVENT, Lifecycle.stable());
    }
    private static RegistryAccess access(Registry<SoundEvent> registry) {
        return new RegistryAccess.ImmutableRegistryAccess(List.of(registry));
    }
    private static Holder.Reference<SoundEvent> register(MappedRegistry<SoundEvent> registry, String name, SoundEvent value) {
        return Registry.registerForHolder(registry, ResourceLocation.parse(name), value);
    }
    private static SoundEvent fixed(String name) {
        return SoundEvent.createFixedRangeEvent(ResourceLocation.parse(name), 37.5f);
    }

    @Test void actualHolderCodecReproducesForeignValueFailureAndFallbackPreservesSound() {
        var local=registry(); register(local,"test:heartbeat",fixed("test:heartbeat"));
        var foreign=registry();var original=register(foreign,"test:heartbeat",fixed("test:heartbeat"));
        var context=access(local);var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),context);
        try {
            assertThrows(RuntimeException.class,()->SoundEvent.STREAM_CODEC.encode(buffer,original));
            buffer.clear();var prepared=RecordingSounds.recordable(context,original);
            assertEquals(Holder.Kind.DIRECT,prepared.kind());
            assertSame(original.value(),prepared.value());
            SoundEvent.STREAM_CODEC.encode(buffer,prepared);
            assertEquals(0,buffer.getByte(0));
            var decoded=SoundEvent.STREAM_CODEC.decode(buffer);
            assertEquals(original.value().getLocation(),decoded.value().getLocation());
            assertEquals(original.value().getRange(1),decoded.value().getRange(1));
            assertEquals(0,buffer.readableBytes());
        } finally { buffer.release(); }
    }

    @Test void validRegistryReferenceAndAlreadyDirectValuesKeepNativeEncoding() {
        var registry=registry();var reference=register(registry,"test:registered",fixed("test:registered"));
        var context=access(registry);var direct=Holder.direct(fixed("test:inline"));
        assertSame(reference,RecordingSounds.recordable(context,reference));
        assertSame(direct,RecordingSounds.recordable(context,direct));
        var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),context);
        try {
            SoundEvent.STREAM_CODEC.encode(buffer,RecordingSounds.recordable(context,reference));
            assertNotEquals(0,buffer.getByte(0));
            assertSame(reference,SoundEvent.STREAM_CODEC.decode(buffer));
        } finally { buffer.release(); }
    }

    @Test void missingRecordingRegistryStillAllowsNativeInlineSound() {
        var registry=registry();var original=register(registry,"test:client_only",fixed("test:client_only"));
        var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
        try {
            var prepared=RecordingSounds.recordable(RegistryAccess.EMPTY,original);
            assertEquals(Holder.Kind.DIRECT,prepared.kind());
            SoundEvent.STREAM_CODEC.encode(buffer,prepared);
            assertEquals(original.value().getLocation(),SoundEvent.STREAM_CODEC.decode(buffer).value().getLocation());
        } finally { buffer.release(); }
    }

    @Test void aForeignHolderWithAnActuallyEncodableValueRetainsItsReference() {
        var local=registry();var value=fixed("test:shared_value");register(local,"test:shared_value",value);
        var reference=register(registry(),"test:shared_value",value);
        var context=access(local);assertSame(reference,RecordingSounds.recordable(context,reference));
        var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),context);
        try {
            SoundEvent.STREAM_CODEC.encode(buffer,reference);
            assertNotEquals(0,buffer.getByte(0));
            assertSame(value,SoundEvent.STREAM_CODEC.decode(buffer).value());
        } finally { buffer.release(); }
    }

    @Test void positionalPacketRoundTripRetainsCoordinatesVolumePitchRangeAndSeed() {
        var foreign=registry();var original=register(foreign,"test:heartbeat",fixed("test:heartbeat"));
        var context=access(registry());var prepared=RecordingSounds.recordable(context,original);
        var packet=new ClientboundSoundPacket(prepared,SoundSource.PLAYERS,-9045.375,377.125,-46306.75,.37f,.81f,Long.MIN_VALUE+3);
        var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),context);
        try {
            ClientboundSoundPacket.STREAM_CODEC.encode(buffer,packet);
            var decoded=ClientboundSoundPacket.STREAM_CODEC.decode(buffer);
            assertEquals(packet.getSource(),decoded.getSource());
            assertEquals(packet.getX(),decoded.getX());assertEquals(packet.getY(),decoded.getY());assertEquals(packet.getZ(),decoded.getZ());
            assertEquals(packet.getVolume(),decoded.getVolume());assertEquals(packet.getPitch(),decoded.getPitch());assertEquals(packet.getSeed(),decoded.getSeed());
            assertEquals(37.5f,decoded.getSound().value().getRange(1));
            assertEquals(0,buffer.readableBytes());
        } finally { buffer.release(); }
    }

    @Test void entityPacketRoundTripRetainsAttachmentSourceAndSoundParameters() {
        var context=access(registry());var original=register(registry(),"test:entity_sound",fixed("test:entity_sound"));
        var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),context);
        try {
            SoundEvent.STREAM_CODEC.encode(buffer,RecordingSounds.recordable(context,original));
            buffer.writeEnum(SoundSource.NEUTRAL);buffer.writeVarInt(471);buffer.writeFloat(.42f);buffer.writeFloat(1.23f);buffer.writeLong(19867);
            var packet=ClientboundSoundEntityPacket.STREAM_CODEC.decode(buffer);
            buffer.clear();ClientboundSoundEntityPacket.STREAM_CODEC.encode(buffer,packet);
            var decoded=ClientboundSoundEntityPacket.STREAM_CODEC.decode(buffer);
            assertEquals(471,decoded.getId());assertEquals(SoundSource.NEUTRAL,decoded.getSource());
            assertEquals(.42f,decoded.getVolume());assertEquals(1.23f,decoded.getPitch());assertEquals(19867,decoded.getSeed());
            assertEquals(ResourceLocation.parse("test:entity_sound"),decoded.getSound().value().getLocation());
            assertEquals(37.5f,decoded.getSound().value().getRange(1));assertEquals(0,buffer.readableBytes());
        } finally { buffer.release(); }
    }
}
