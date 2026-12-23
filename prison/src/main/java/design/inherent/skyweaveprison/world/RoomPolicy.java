package design.inherent.skyweaveprison.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Pack-selected frequencies and provider roles that affect the saved room plan. */
public record RoomPolicy(int communal, int controlled, int thirdWing, int execution, int cellInterval,
                         String stove, String desk) {
    public static final Codec<RoomPolicy> CODEC=RecordCodecBuilder.<RoomPolicy>create(i->i.group(
            Codec.intRange(1,98).fieldOf("communal_percent").forGetter(RoomPolicy::communal),
            Codec.intRange(1,98).fieldOf("controlled_percent").forGetter(RoomPolicy::controlled),
            Codec.intRange(0,100).fieldOf("third_wing_percent").forGetter(RoomPolicy::thirdWing),
            Codec.intRange(0,10).fieldOf("execution_percent").forGetter(RoomPolicy::execution),
            Codec.intRange(12,96).fieldOf("cell_cache_interval").forGetter(RoomPolicy::cellInterval),
            Codec.STRING.fieldOf("stove").forGetter(RoomPolicy::stove),
            Codec.STRING.fieldOf("desk").forGetter(RoomPolicy::desk)
    ).apply(i,RoomPolicy::new)).validate(p -> p.communal+p.controlled<100
            && p.stove.equals("kaleidoscope_cookery:stove") && p.desk.equals("refurbished_furniture:oak_desk")
            ? DataResult.success(p) : DataResult.error(()->"Unsupported Prison room policy"));
}
