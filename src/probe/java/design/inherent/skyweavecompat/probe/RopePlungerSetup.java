/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import dev.simulated_team.simulated.content.entities.launched_plunger.LaunchedPlungerEntity;
import dev.simulated_team.simulated.mixin_interface.PlayerLaunchedPlungerExtension;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Original launcher uses and projectile collision in this disposable world, never synced-data writes. */
final class RopePlungerSetup {
    private final ServerPlayer player;
    private LaunchedPlungerEntity first, second;
    private int ticks, shotAt;
    private final boolean zipline;

    RopePlungerSetup(ServerPlayer player) {
        this(player,false);
    }

    RopePlungerSetup(ServerPlayer player,boolean zipline) {
        this.player=player;
        this.zipline=zipline;
        if(zipline) {
            for(int center : new int[]{-20,20})
                for(int x=center-3;x<=center+3;x++)for(int y=157;y<=164;y++)
                    player.serverLevel().setBlock(new BlockPos(x,y,5),Blocks.STONE.defaultBlockState(),3);
        } else for(int y : new int[]{140,180})
            for(int x=-3;x<=3;x++)for(int dy=-3;dy<=4;dy++)
                player.serverLevel().setBlock(new BlockPos(x,y+dy,5),Blocks.STONE.defaultBlockState(),3);
        var launcher=BuiltInRegistries.ITEM.get(ResourceLocation.parse("simulated:plunger_launcher"));
        check(launcher!=net.minecraft.world.item.Items.AIR,"Native launcher missing");
        player.setItemSlot(EquipmentSlot.MAINHAND,launcher.getDefaultInstance());
    }

    boolean tick() {
        check(++ticks<200,"Original plunger setup did not complete");
        if(first==null) {
            shoot(zipline?-20: .5,zipline?160:180);
            first=((PlayerLaunchedPlungerExtension)player).simulated$getLaunchedPlunger();
            check(first!=null && first.getOwner()==player && !first.isPlunged(),"Original first launcher operation did not create unplunged owned entity");
            shotAt=ticks;
        } else if(second==null && first.isPlunged() && ticks-shotAt>=20) {
            shoot(zipline?20: .5,zipline?160:140);
            second=first.getOther();
            check(second!=null && second!=first && second.getOwner()==player && second.getOther()==first && !second.isPlunged(),
                    "Original second launcher operation did not link reciprocal native entities");
        }
        return second!=null && first.isPlunged() && second.isPlunged();
    }

    private void shoot(double x,double y) {
        player.setDeltaMovement(Vec3.ZERO);
        player.connection.teleport(x,y,2.5,0,0);
        var result=player.gameMode.useItem(player,player.serverLevel(),player.getMainHandItem(),InteractionHand.MAIN_HAND);
        check(result.consumesAction(),"Original launcher game-mode Use refused");
    }

    Vec3 entry() { return entry(3); }
    Vec3 entry(double distance) {
        check(distance>0 && distance<=3,"Owned plunger fixture entry distance differs");
        var mid=first.getAttachmentPos().lerp(second.getAttachmentPos(),.5);return mid.add(0,-player.getEyeHeight(),-distance);
    }
    LaunchedPlungerEntity first() { return first; }
    LaunchedPlungerEntity second() { return second; }
    boolean valid(java.util.UUID id) {
        return first!=null && second!=null && (id.equals(first.getUUID()) || id.equals(second.getUUID()))
                && first.getOther()==second && second.getOther()==first && !first.isRemoved() && !second.isRemoved()
                && first.isPlunged() && second.isPlunged()
                && player.serverLevel().getEntity(first.getUUID())==first
                && player.serverLevel().getEntity(second.getUUID())==second;
    }
    private static void check(boolean value,String message) { if(!value)throw new AssertionError(message); }
}
