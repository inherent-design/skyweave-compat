/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.diggydwarff.parachutist.ParachuteState;
import com.diggydwarff.parachutist.WingsuitRig;
import com.diggydwarff.parachutist.WingsuitState;
import com.google.gson.JsonObject;
import com.tiviacz.travelersbackpack.capability.AttachmentUtils;
import com.tiviacz.travelersbackpack.inventory.BackpackWrapper;
import design.inherent.skyweavecompat.parachutist.CanopyModule;
import design.inherent.skyweavecompat.parachutist.CanopySources;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import top.theillusivec4.curios.api.CuriosApi;

/** Direct policy kernel: fixture-authored OPEN flag is not a native toggle/transport claim. */
final class CanopySourceProbe {
    static JsonObject run(MinecraftServer server) {
        var player = FakePlayerFactory.getMinecraft(server.overworld());
        var inventory = CuriosApi.getCuriosInventory(player).orElseThrow();
        var body = inventory.getStacksHandler("body").orElseThrow().getStacks();
        var back = inventory.getStacksHandler("back").orElseThrow().getStacks();
        var rig = body.getStackInSlot(0); var rigCanopy = WingsuitRig.parachute(rig);
        check(!rigCanopy.isEmpty(), "Source fixture lacks actual attached rig");
        var backpack = item("travelersbackpack:standard");
        var moduleCanopy = item("parachutist:orange_parachute");
        var module = CanopyModule.create(moduleCanopy, item("travelersbackpack:blank_upgrade"));
        BackpackWrapper.fromStack(backpack).getUpgrades().setStackInSlot(0, module);
        back.setStackInSlot(0, backpack);
        String wearOwner = "native Curios";
        if (AttachmentUtils.getWearingBackpack(player).isEmpty()) {
            back.setStackInSlot(0, ItemStack.EMPTY);
            AttachmentUtils.getAttachment(player).orElseThrow().equipBackpack(backpack);
            wearOwner = "native attachment";
        }
        check(!AttachmentUtils.getWearingBackpack(player).isEmpty(), "Native worn-backpack query did not admit fixture");
        var first = CanopySources.choose(player);
        check(first != null && !first.backpack() && CanopySources.valid(player, first), "Rig did not win over worn module");
        var owner = (CanopySources.Owner)player;
        owner.skyweave$canopyBinding(first); player.getPersistentData().putBoolean("parachutist.open", true);
        check(ItemStack.matches(ParachuteState.equipped(player), rigCanopy), "Bound rig source differs");
        body.setStackInSlot(0, ItemStack.EMPTY);
        check(!CanopySources.valid(player, first) && ParachuteState.equipped(player).isEmpty(), "Lost rig auto-failed over to backpack");
        check(CanopySources.choose(player) != null && CanopySources.choose(player).backpack(), "Native backpack source unavailable for fresh selection");
        player.getPersistentData().putBoolean("parachutist.open", false); owner.skyweave$canopyBinding(null);
        var second = CanopySources.choose(player);
        check(second != null && second.backpack() && ItemStack.matches(second.canopy(), moduleCanopy), "Fresh deployment chose wrong module");
        owner.skyweave$canopyBinding(second); player.getPersistentData().putBoolean("parachutist.open", true);
        body.setStackInSlot(0, rig);
        check(ItemStack.matches(ParachuteState.equipped(player), moduleCanopy), "Adding rig changed already-bound backpack source");
        var nativeWrapper = AttachmentUtils.getBackpackWrapper(player, AttachmentUtils.UPGRADES_ONLY.get());
        nativeWrapper.getUpgrades().extractItem(second.slot(), 1, false);
        check(!CanopySources.valid(player, second) && ParachuteState.equipped(player).isEmpty(), "Module removal auto-failed over to rig");
        player.getPersistentData().putBoolean("parachutist.open", false); owner.skyweave$canopyBinding(null);
        check(ItemStack.matches(ParachuteState.equipped(player), rigCanopy), "Fresh source query failed after retirement");
        check(WingsuitState.equipped(player) == body.getStackInSlot(0), "Source policy altered Body authority");
        nativeWrapper.getUpgrades().setStackInSlot(second.slot(), second.module().copy());
        body.setStackInSlot(0, ItemStack.EMPTY);
        check(ParachuteState.equipped(player).isEmpty() && !CanopySources.begin(player)
                && owner.skyweave$canopyBinding() == null, "Missing client channel admitted backpack before the native wing transition");
        body.setStackInSlot(0, rig);
        player.setOnGround(false); player.fallDistance = 2;
        check(com.diggydwarff.parachutist.ParachuteConfig.DEPLOYMENT_TICKS.get() == 0, "Authored native instant-opening setting not loaded");
        ParachuteState.toggle(player);
        check(ParachuteState.deployed(player) && ParachuteState.fullyOpen(player) && owner.skyweave$canopyBinding() != null,
                "Original native toggle did not bind/open instantly");
        body.setStackInSlot(0, ItemStack.EMPTY);
        com.diggydwarff.parachutist.ParachuteEvents.tick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Pre(player));
        check(!ParachuteState.deployed(player) && owner.skyweave$canopyBinding() == null,
                "Original native retirement tick did not close the lost source");
        body.setStackInSlot(0, rig);
        var buffer = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), server.registryAccess());
        try {
            var packet = new design.inherent.skyweavecompat.parachutist.CanopySourcePacket(player.getId(), player.getUUID(), player.level().dimension().location(), rigCanopy);
            design.inherent.skyweavecompat.parachutist.CanopySourcePacket.CODEC.encode(buffer, packet);
            var decoded = design.inherent.skyweavecompat.parachutist.CanopySourcePacket.CODEC.decode(buffer);
            check(decoded.playerId().equals(player.getUUID()) && decoded.dimension().equals(player.level().dimension().location())
                    && ItemStack.matches(decoded.canopy(), rigCanopy) && !buffer.isReadable(), "Native registry codec changed source payload/envelope");
        } finally { buffer.release(); }
        var result = new JsonObject(); result.addProperty("wearOwner", wearOwner);
        result.addProperty("originalNativeToggleInstantAndLostSourceRetirementTick", true);
        result.addProperty("missingClientChannelBackpackRefusedBeforeTransition", true);
        result.addProperty("registryPacketCodecRoundtrip", true);
        result.addProperty("rigFirstBoundSourceNoStackNoFailoverFreshSelection", true);
        result.addProperty("scope", "Direct binding/OPEN policy kernels plus original native toggle and retirement tick on an owned FakePlayer, native loaded instant setting and registry packet codec; no actual H input, connected authorization/transport, elapsed physics, client rendering or tracking claim");
        return result;
    }
    private static ItemStack item(String id) { var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)); check(item != Items.AIR, "Missing source fixture item " + id); return new ItemStack(item); }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
