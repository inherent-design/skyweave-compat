package design.inherent.skyweaveprison.world;

import com.mojang.serialization.Codec;
import java.util.Optional;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.DataResult;

/** The saved construction contract. Each fitting has a separate bounded placement role. */
public record CourtPolicy(int version, int reference, int monumental, int lampInterval,
                          String trim, String deck, String table, String basin, String sink, String toilet,
                          Optional<RoomPolicy> rooms, Optional<RoutePolicy> routes, Optional<Galleries> galleries,
                          Optional<String> cellMasonry, Optional<NodeLevels> nodeLevels, Optional<CourtShape> shape) {
    public CourtPolicy(int version,int reference,int monumental,int lampInterval,String trim,String deck,
                       String table,String basin,String sink,String toilet,Optional<RoomPolicy> rooms,
                       Optional<RoutePolicy> routes,Optional<Galleries> galleries,Optional<String> cellMasonry,
                       Optional<NodeLevels> nodeLevels) {
        this(version,reference,monumental,lampInterval,trim,deck,table,basin,sink,toilet,rooms,routes,galleries,
                cellMasonry,nodeLevels,Optional.empty());
    }
    public record NodeLevels(int middle,int upper) {
        private static final Codec<NodeLevels> CODEC=RecordCodecBuilder.<NodeLevels>create(i->i.group(
                Codec.intRange(1,98).fieldOf("middle_percent").forGetter(NodeLevels::middle),
                Codec.intRange(1,98).fieldOf("upper_percent").forGetter(NodeLevels::upper)
        ).apply(i,NodeLevels::new)).validate(n->n.middle+n.upper<100 ? DataResult.success(n)
                : DataResult.error(()->"Ground nodes need a positive weight"));
    }

    public CourtPolicy(int version,int reference,int monumental,int lampInterval,String trim,String deck,
                       String table,String basin,String sink,String toilet,Optional<RoomPolicy> rooms,
                       Optional<RoutePolicy> routes,Optional<Galleries> galleries,Optional<String> cellMasonry) {
        this(version,reference,monumental,lampInterval,trim,deck,table,basin,sink,toilet,rooms,routes,galleries,
                cellMasonry,Optional.empty());
    }

    public record Galleries(String masonry,String iron,String bench) {
        private static final Codec<Galleries> CODEC=RecordCodecBuilder.<Galleries>create(i->i.group(
                Codec.STRING.fieldOf("masonry").forGetter(Galleries::masonry),
                Codec.STRING.fieldOf("iron").forGetter(Galleries::iron),
                Codec.STRING.fieldOf("bench").forGetter(Galleries::bench)
        ).apply(i,Galleries::new)).validate(g -> g.masonry.equals("create:cut_andesite_bricks")
                && g.iron.equals("create:industrial_iron_block") && g.bench.equals("minecraft:oak_slab")
                ? DataResult.success(g) : DataResult.error(()->"Unsupported gallery materials"));
    }

    public CourtPolicy(int version,int reference,int monumental,int lampInterval,String trim,String deck,
                       String table,String basin,String sink,String toilet,Optional<RoomPolicy> rooms,
                       Optional<RoutePolicy> routes,Optional<Galleries> galleries) {
        this(version,reference,monumental,lampInterval,trim,deck,table,basin,sink,toilet,rooms,routes,galleries,Optional.empty());
    }

    public CourtPolicy(int version,int reference,int monumental,int lampInterval,String trim,String deck,
                       String table,String basin,String sink,String toilet,Optional<RoomPolicy> rooms,
                       Optional<RoutePolicy> routes) {
        this(version,reference,monumental,lampInterval,trim,deck,table,basin,sink,toilet,rooms,routes,Optional.empty());
    }

    public CourtPolicy(int version,int reference,int monumental,int lampInterval,String trim,String deck,
                       String table,String basin,String sink,String toilet,Optional<RoomPolicy> rooms) {
        this(version,reference,monumental,lampInterval,trim,deck,table,basin,sink,toilet,rooms,Optional.empty());
    }

    public CourtPolicy(int version,int reference,int monumental,int lampInterval,String trim,String deck,
                       String table,String basin,String sink,String toilet) {
        this(version,reference,monumental,lampInterval,trim,deck,table,basin,sink,toilet,Optional.empty());
    }
    public static final Codec<CourtPolicy> CODEC = RecordCodecBuilder.<CourtPolicy>create(i -> i.group(
            Codec.intRange(1,17).fieldOf("version").forGetter(CourtPolicy::version),
            Codec.intRange(1,98).fieldOf("reference_percent").forGetter(CourtPolicy::reference),
            Codec.intRange(1,98).fieldOf("monumental_percent").forGetter(CourtPolicy::monumental),
            Codec.intRange(6,12).fieldOf("lamp_interval").forGetter(CourtPolicy::lampInterval),
            Codec.STRING.fieldOf("trim").forGetter(CourtPolicy::trim),
            Codec.STRING.fieldOf("deck").forGetter(CourtPolicy::deck),
            Codec.STRING.fieldOf("table").forGetter(CourtPolicy::table),
            Codec.STRING.fieldOf("basin").forGetter(CourtPolicy::basin),
            Codec.STRING.fieldOf("sink").forGetter(CourtPolicy::sink),
            Codec.STRING.fieldOf("toilet").forGetter(CourtPolicy::toilet),
            RoomPolicy.CODEC.optionalFieldOf("rooms").forGetter(CourtPolicy::rooms),
            RoutePolicy.CODEC.optionalFieldOf("routes").forGetter(CourtPolicy::routes),
            Galleries.CODEC.optionalFieldOf("galleries").forGetter(CourtPolicy::galleries),
            Codec.STRING.optionalFieldOf("cell_masonry").forGetter(CourtPolicy::cellMasonry),
            NodeLevels.CODEC.optionalFieldOf("node_levels").forGetter(CourtPolicy::nodeLevels),
            CourtShape.CODEC.optionalFieldOf("shape").forGetter(CourtPolicy::shape)
    ).apply(i,CourtPolicy::new)).validate(CourtPolicy::validate);

    private DataResult<CourtPolicy> validate() {
        if ((version>=12)!=shape.flatMap(CourtShape::dressing).flatMap(Dressing::program).flatMap(RoomProgram::regionPitch).isPresent())
            return DataResult.error(()->"Regional pitch requires construction 12 or later");
        if ((version>=11)!=shape.flatMap(CourtShape::dressing).flatMap(Dressing::program).isPresent())
            return DataResult.error(()->"Construction 11 requires a room program");
        if ((version>=10)!=shape.flatMap(CourtShape::dressing).isPresent())
            return DataResult.error(()->"Construction 10 and later require room dressing settings");
        if ((version>=9)!=shape.isPresent())
            return DataResult.error(()->"Construction 9 and later require shape settings");
        if ((version>=7)!=routes.flatMap(RoutePolicy::paired).isPresent())
            return DataResult.error(() -> "Construction 7 and later require paired regional crossings");
        if ((version>=6)!=nodeLevels.isPresent())
            return DataResult.error(() -> "Construction 6 and later require return chamber levels");
        if ((version>=5)!=cellMasonry.isPresent() || cellMasonry.filter(id->!id.equals("create:small_andesite_bricks")).isPresent())
            return DataResult.error(() -> "Construction 5 and later require small andesite bricks for housing");
        if ((version>=2)!=rooms.isPresent() || (version>=3)!=routes.isPresent() || (version>=4)!=galleries.isPresent())
            return DataResult.error(() -> "Construction requires matching room, route and gallery policies");
        if (reference + monumental >= 100)
            return DataResult.error(() -> "Tall courts need a positive weight");
        if (!trim.equals("dndecor:andesite_sheet_metal") || !deck.equals("createdeco:industrial_iron_catwalk")
                || !table.equals("kaleidoscope_cookery:table_oak") || !basin.equals("refurbished_furniture:white_basin")
                || !sink.equals("refurbished_furniture:white_kitchen_sink") || !toilet.equals("refurbished_furniture:white_toilet"))
            return DataResult.error(() -> "Unsupported Prison fitting or finish");
        return DataResult.success(this);
    }
}
