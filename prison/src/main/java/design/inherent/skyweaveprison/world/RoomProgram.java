/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import static design.inherent.skyweaveprison.world.CourtRooms.*;

/** All rolls use the accepted main's seed and room address, before district clipping. */
public record RoomProgram(int institution,int occupation,int decay,int annex,int rupture,int exposure,
                          int repeatLimit,int lootScale,int falloff,Map<String,Rule> rooms,Optional<Integer> regionPitch) {
    public RoomProgram(int institution,int occupation,int decay,int annex,int rupture,int exposure,
                       int repeatLimit,int lootScale,int falloff,Map<String,Rule> rooms) {
        this(institution,occupation,decay,annex,rupture,exposure,repeatLimit,lootScale,falloff,rooms,Optional.empty());
    }
    static final Codec<Integer> PERCENT=Codec.intRange(0,100);
    static final Set<String> POOLS=Set.of("personal","scrap","tools","records","food","supplies","cloth","medical");
    public record Rule(int weight,int score,int top,String pool,int scorePermille) {
        public Rule(int weight,int score,int top,String pool) { this(weight,score,top,pool,1000); }
        static final Codec<Rule> CODEC=RecordCodecBuilder.<Rule>create(i->i.group(
            PERCENT.fieldOf("weight").forGetter(Rule::weight),
            PERCENT.fieldOf("score").forGetter(Rule::score),
            Codec.intRange(0,3).fieldOf("top").forGetter(Rule::top),
            Codec.STRING.fieldOf("pool").forGetter(Rule::pool),
            Codec.intRange(1,4000).optionalFieldOf("score_permille",1000).forGetter(Rule::scorePermille)
        ).apply(i,Rule::new)).validate(r->POOLS.contains(r.pool) && (!r.pool.equals("scrap") || r.top==0) && (r.top==0)==(r.score==0)
                ?DataResult.success(r):DataResult.error(()->"Invalid prison loot pool or tier"));
    }
    static final Codec<RoomProgram> CODEC=RecordCodecBuilder.<RoomProgram>create(i->i.group(
        PERCENT.fieldOf("institution").forGetter(RoomProgram::institution),
        PERCENT.fieldOf("occupation").forGetter(RoomProgram::occupation),
        PERCENT.fieldOf("decay").forGetter(RoomProgram::decay),
        PERCENT.fieldOf("annex").forGetter(RoomProgram::annex),
        PERCENT.fieldOf("rupture").forGetter(RoomProgram::rupture),
        PERCENT.fieldOf("exposure").forGetter(RoomProgram::exposure),
        Codec.intRange(1,6).fieldOf("repeat_limit").forGetter(RoomProgram::repeatLimit),
        Codec.intRange(0,200).fieldOf("loot_scale").forGetter(RoomProgram::lootScale),
        Codec.intRange(2,16).fieldOf("falloff").forGetter(RoomProgram::falloff),
        Codec.unboundedMap(Codec.STRING,Rule.CODEC).fieldOf("rooms").forGetter(RoomProgram::rooms),
        Codec.intRange(512,2048).optionalFieldOf("region_pitch").forGetter(RoomProgram::regionPitch)
    ).apply(i,RoomProgram::new)).validate(p->{
        var keys=new HashSet<>(Set.of("pantry","changing","holding","interview","loading","plant","exercise",
                "recreation","morgue","evidence","lift"));
        for(var f:Family.values()) keys.add(id(f));
        return keys.equals(p.rooms.keySet())?DataResult.success(p):DataResult.error(()->"Expected all prison room rules");
    });
    public RoomProgram { rooms=Collections.unmodifiableMap(new TreeMap<>(rooms)); }
    static String id(Family family) { return family.name().toLowerCase(Locale.ROOT); }
    static long address(long seed,Room r) {
        return seed ^ (long)r.side()*0x531da1479L ^ ((long)r.floor()<<32) ^ (r.center()+64L)*7919L ^ id(r.family()).hashCode();
    }
    record State(String condition,int layout,boolean marked,String attachment) {}
    State resolve(long seed,Room r) {
        var rng=new SplittableRandom(address(seed,r));
        boolean kept=rng.nextInt(100)<occupation;
        boolean worn=rng.nextInt(100)<decay;
        String condition=kept?"staffed":worn?"abandoned":"worn";
        int layout=rng.nextInt(r.family()==Family.KITCHEN?5:2);
        boolean marked=rng.nextInt(100)<institution;
        String wing=rng.nextInt(100)>=annex ? "" : switch(r.family()) {
            case KITCHEN -> "pantry";
            case GUARD,SHOWERS -> "changing";
            case EXECUTION -> "holding";
            case INTAKE -> rng.nextBoolean()?"holding":"evidence";
            case ADMIN -> "interview";
            case FORGE,CLOTH,WORKSHOP -> "loading";
            case MAINTENANCE -> "plant";
            case DOUBLE,GALLERY,ISOLATION -> "exercise";
            case RADIAL,SPLIT,DORM -> "recreation";
            case INFIRMARY -> "morgue";
            case CHECKPOINT -> "lift";
            default -> "";
        };
        return new State(condition,layout,marked,wing);
    }
    // The hidden maintenance stash uses a separate roll. Respect disabled supplies and the room cap.
    int stock(String name,String condition,long key,boolean hidden) {
        var rule=rooms.get(name);
        if (!hidden || lootScale==0 || rule.top<2) return tier(name,condition,key);
        return rule.top==3 && new SplittableRandom(key).nextInt(falloff)==0 ? 3 : 2;
    }

    static int conditionScale(String condition) {
        return switch(condition) {case "staffed" -> 165; case "abandoned" -> 45; default -> 100;};
    }

    int tier(String name,String condition,long key) {
        var rule=rooms.get(name);
        var rng=new SplittableRandom(key);
        int conditionScale=conditionScale(condition);
        // Preserve legacy random sequences and fractional scores without rounding.
        int threshold=rule.score*lootScale*conditionScale;
        if(rule.scorePermille==1000 ? rng.nextInt(1_000_000)>=threshold
                : rng.nextInt(1_000_000_000)>=(long)threshold*rule.scorePermille) return 0;
        int result=1;
        while(result<rule.top && rng.nextInt(falloff)==0) result++;
        return result;
    }
}
