/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** C10 optional layers. Required workstations, passages and loot never use these budgets. */
public record Dressing(int detailPercent,int furniturePercent,int variant,int detailBlocks,int extraFittings,int lamps,
                       java.util.Optional<RoomProgram> program) {
    public Dressing(int detail,int furniture,int variant,int blocks,int extra,int lamps) {
        this(detail,furniture,variant,blocks,extra,lamps,java.util.Optional.empty());
    }
    public static final Codec<Dressing> CODEC=RecordCodecBuilder.create(i->i.group(
            Codec.intRange(0,100).fieldOf("detail_percent").forGetter(Dressing::detailPercent),
            Codec.intRange(0,100).fieldOf("furniture_percent").forGetter(Dressing::furniturePercent),
            Codec.intRange(0,65535).fieldOf("variant").forGetter(Dressing::variant),
            Codec.intRange(0,2048).fieldOf("detail_blocks").forGetter(Dressing::detailBlocks),
            Codec.intRange(0,8).fieldOf("extra_fittings").forGetter(Dressing::extraFittings),
            Codec.intRange(0,16).fieldOf("lamps").forGetter(Dressing::lamps),
            RoomProgram.CODEC.optionalFieldOf("program").forGetter(Dressing::program)
    ).apply(i,Dressing::new));
}
