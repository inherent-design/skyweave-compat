package design.inherent.skyweaveprison;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class ReturnNodeBlock extends Block {
    public static final MapCodec<ReturnNodeBlock> CODEC=simpleCodec(ReturnNodeBlock::new);
    public ReturnNodeBlock(Properties properties) { super(properties); }
    @Override protected MapCodec<? extends Block> codec() { return CODEC; }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player actor,BlockHitResult hit) {
        if(actor instanceof ServerPlayer player)PrisonServer.use(player,pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
