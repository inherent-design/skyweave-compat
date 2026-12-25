package design.inherent.skyweaveprison;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Block;

public final class ReturnNodeBlock extends Block {
    public static final MapCodec<ReturnNodeBlock> CODEC=simpleCodec(ReturnNodeBlock::new);
    public ReturnNodeBlock(Properties properties) { super(properties); }
    @Override protected MapCodec<? extends Block> codec() { return CODEC; }
}
