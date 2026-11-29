/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.client;

import design.inherent.skyweavecompat.parachutist.CanopySources;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

public final class CanopySourceClient {
    private CanopySourceClient() {}
    public static void register() {
        if (design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.SKYBOUND_SHARED_USE))
            design.inherent.skyweavecompat.parachutist.WingsuitActions.hookAttempt = player -> player.level().isClientSide
                    ? design.inherent.skyweavecompat.client.input.SkyboundSharedUse.ownsAttempt(player)
                    : design.inherent.skyweavecompat.interaction.SkyboundUseServer.ownsAttempt(player);
        CanopySources.clientChannel = () -> Minecraft.getInstance().getConnection() != null
                && Minecraft.getInstance().getConnection().getConnection().isConnected()
                && Minecraft.getInstance().getConnection().hasChannel(design.inherent.skyweavecompat.parachutist.CanopySourcePacket.TYPE);
        CanopySources.client = (packet, context) -> {
            var minecraft = Minecraft.getInstance();
            if (context.listener() != minecraft.getConnection() || !context.connection().isConnected()) return;
            if (!minecraft.isSameThread()) throw new IllegalStateException("Canopy source payload must run on its client owner");
            var level = minecraft.level;
            if (level != null && level.dimension().location().equals(packet.dimension())
                    && level.getEntity(packet.entityId()) instanceof Player player && player.getUUID().equals(packet.playerId()))
                ((CanopySources.Owner)player).skyweave$trackedCanopy(packet.canopy());
        };
    }
}
