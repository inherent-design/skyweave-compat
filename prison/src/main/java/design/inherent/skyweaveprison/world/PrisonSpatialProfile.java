package design.inherent.skyweaveprison.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.Optional;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Complete saved inputs for the new structural generator; no legacy template/grid adapter. */
public record PrisonSpatialProfile(String identity,int schema,long salt,int verticalOffset,
                                   String wall,String floor,String detail,String light,String stairs,Optional<CourtPolicy> construction) {
    public PrisonSpatialProfile(String identity,int schema,long salt,int verticalOffset,String wall,String floor,
                                String detail,String light,String stairs) {
        this(identity,schema,salt,verticalOffset,wall,floor,detail,light,stairs,Optional.empty());
    }
    public static final Codec<PrisonSpatialProfile> CODEC=RecordCodecBuilder.<PrisonSpatialProfile>create(i->i.group(
            Codec.STRING.fieldOf("identity").forGetter(PrisonSpatialProfile::identity),
            Codec.intRange(1,1).fieldOf("schema").forGetter(PrisonSpatialProfile::schema),
            Codec.LONG.fieldOf("salt").forGetter(PrisonSpatialProfile::salt),
            Codec.intRange(0,64).fieldOf("vertical_offset").forGetter(PrisonSpatialProfile::verticalOffset),
            Codec.STRING.fieldOf("wall").forGetter(PrisonSpatialProfile::wall),
            Codec.STRING.fieldOf("floor").forGetter(PrisonSpatialProfile::floor),
            Codec.STRING.fieldOf("detail").forGetter(PrisonSpatialProfile::detail),
            Codec.STRING.fieldOf("light").forGetter(PrisonSpatialProfile::light),
            Codec.STRING.fieldOf("stairs").forGetter(PrisonSpatialProfile::stairs),
            CourtPolicy.CODEC.optionalFieldOf("construction").forGetter(PrisonSpatialProfile::construction)
    ).apply(i,PrisonSpatialProfile::new)).validate(profile -> profile.validConstruction()
            ? DataResult.success(profile) : DataResult.error(() -> "Unsupported court network profile"));

    boolean validConstruction() {
        return construction.isPresent()==identity.equals("skyweave_prison:court_network")
                && (construction.isEmpty() || verticalOffset==32);
    }

    public PrisonSpatialProfile {
        if (!identifier(identity) || schema!=1 || verticalOffset<0 || verticalOffset>64)
            throw new IllegalArgumentException("Unsupported spatial profile identity, schema, or vertical offset");
        for (String block : new String[]{wall,floor,detail,light,stairs})
            if (!identifier(block)) throw new IllegalArgumentException("Spatial palette needs namespaced block IDs");
    }
    private static boolean identifier(String value) {
        return value!=null && value.length()<=160 && value.matches("[a-z0-9_.-]+:[a-z0-9_./-]+");
    }
}
