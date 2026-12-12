package design.inherent.skyweavecompat.fishing;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.UUID;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FishCollectionPacketTest {
    private static CompoundTag page() {
        var page = new CompoundTag(); page.putInt("schema", 1); page.putUUID("owner", UUID.randomUUID());
        page.putInt("offset", 0); page.putInt("total", 1);
        var records = new ListTag(); var row = new CompoundTag();
        var specimen = new FishSpecimen(UUID.randomUUID(), "tide:bluegill", "length-first-e1", "0".repeat(64),
                19.123456789, 80.123456789, .4, 3, 2, 60, false, "COMMON", false, "hof-hook");
        row.put("longest", FishSpecimens.encode(specimen)); row.put("heaviest", FishSpecimens.encode(specimen)); records.add(row);
        page.put("records", records); return page;
    }
    @Test void ownReadOnlyQueryAndExactRecordPageRoundTripWithoutDisplayRounding() {
        for (var packet : new FishCollectionPacket[]{new FishCollectionPacket(0, null), new FishCollectionPacket(0, page())}) {
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
            try {
                FishCollectionPacket.CODEC.encode(buffer, packet);
                assertEquals(packet, FishCollectionPacket.CODEC.decode(buffer));
                assertEquals(0, buffer.readableBytes());
            } finally { buffer.release(); }
        }
    }
    @Test void constructorAndAccessorCopiesPreventObserversFromEditingThePublishedPage() {
        var original = page(); var packet = new FishCollectionPacket(0, original);
        original.putInt("total", 999); packet.page().putInt("total", 1000);
        assertEquals(1, packet.page().getInt("total"));
    }
    @Test void wrongOwnerShapeOffsetsCountsAndPayloadBudgetsRefuseBeforeUse() {
        for (int offset : new int[]{-1, 1, 1024, Integer.MAX_VALUE})
            assertThrows(IllegalArgumentException.class, () -> new FishCollectionPacket(offset, null));
        var unknown = page(); unknown.putInt("schema", 2);
        assertThrows(IllegalArgumentException.class, () -> new FishCollectionPacket(0, unknown));
        var owner = page(); owner.remove("owner");
        assertThrows(IllegalArgumentException.class, () -> new FishCollectionPacket(0, owner));
        var rows = page(); var list = new ListTag(); for (int i = 0; i < 21; i++) list.add(new CompoundTag()); rows.put("records", list);
        assertThrows(IllegalArgumentException.class, () -> new FishCollectionPacket(0, rows));
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            buffer.writeZero(65537);
            assertThrows(DecoderException.class, () -> FishCollectionPacket.CODEC.decode(buffer));
        } finally { buffer.release(); }
    }
}
