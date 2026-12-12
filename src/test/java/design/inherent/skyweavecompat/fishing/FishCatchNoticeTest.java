package design.inherent.skyweavecompat.fishing;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.UUID;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FishCatchNoticeTest {
    @Test void catchNoticeRetainsAnImmutableDeliveredBodyAndLocalizedName() {
        var specimen = new FishSpecimen(UUID.randomUUID(), "tide:bluegill", "length-first-e1", "0".repeat(64),
                19.123456789, 80.123456789, .4, 3, 2, 60, true, "COMMON", true, "hof-hook");
        var name = Component.translatable("item.tide.bluegill");
        var notice = new FishCatchNotice(name, specimen, net.minecraft.resources.ResourceLocation.parse("tide:bluegill"), false);
        name.append("changed after publication");
        notice.name().copy().append("changed by consumer");
        assertEquals(Component.translatable("item.tide.bluegill"), notice.name());

    }

    @Test void oversizedDisplayPayloadsRefuseBeforeComponentDecoding() {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            buffer.writeZero(65537);
            assertThrows(DecoderException.class, () -> FishCatchNotice.CODEC.decode(buffer));
        } finally { buffer.release(); }
    }
}
