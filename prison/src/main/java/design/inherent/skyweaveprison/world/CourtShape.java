package design.inherent.skyweaveprison.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Saved C9 and C10 dimensions. Vertical positions are floor-to-floor, independent of node rise. */
public record CourtShape(int roomCount,int wings,int levels,int separation,int width,int height,
                         int crosslinks,int serviceRoutes,int secondaryCourts,int voidLayers,int linkReach,int courtHeight,
                         java.util.Optional<Dressing> dressing) {
    public CourtShape(int roomCount,int wings,int levels,int separation,int width,int height,
                      int crosslinks,int serviceRoutes,int secondaryCourts,int voidLayers,int linkReach,int courtHeight) {
        this(roomCount,wings,levels,separation,width,height,crosslinks,serviceRoutes,secondaryCourts,
                voidLayers,linkReach,courtHeight,java.util.Optional.empty());
    }
    public static final Codec<CourtShape> CODEC=RecordCodecBuilder.<CourtShape>create(i->i.group(
            Codec.intRange(10,32).fieldOf("room_count").forGetter(CourtShape::roomCount),
            Codec.intRange(1,5).fieldOf("wings").forGetter(CourtShape::wings),
            Codec.intRange(2,6).fieldOf("levels").forGetter(CourtShape::levels),
            Codec.intRange(12,36).fieldOf("separation").forGetter(CourtShape::separation),
            Codec.intRange(3,9).fieldOf("width").forGetter(CourtShape::width),
            Codec.intRange(3,13).fieldOf("height").forGetter(CourtShape::height),
            Codec.intRange(0,4).fieldOf("crosslinks").forGetter(CourtShape::crosslinks),
            Codec.intRange(0,3).fieldOf("service_routes").forGetter(CourtShape::serviceRoutes),
            Codec.intRange(0,2).fieldOf("secondary_courts").forGetter(CourtShape::secondaryCourts),
            Codec.intRange(0,4).fieldOf("void_layers").forGetter(CourtShape::voidLayers),
            Codec.intRange(336,448).fieldOf("link_reach").forGetter(CourtShape::linkReach),
            Codec.INT.fieldOf("court_height").forGetter(CourtShape::courtHeight),
            Dressing.CODEC.optionalFieldOf("dressing").forGetter(CourtShape::dressing)
    ).apply(i,CourtShape::new)).validate(s->{
        if (s.floor(s.levels-1)>150 || s.height+2>s.separation)
            return DataResult.error(()->"Stack exceeds the district or leaves insufficient headroom");
        return switch (s.courtHeight) {
            case 0,27,65,97,129,153 -> DataResult.success(s);
            default -> DataResult.error(()->"Unknown court height");
        };
    });

    int floor(int index) { return 6+index*separation; }
    RoomProgram program() { return dressing.flatMap(Dressing::program).orElse(null); }
    int door() { return 9+width; }
}
