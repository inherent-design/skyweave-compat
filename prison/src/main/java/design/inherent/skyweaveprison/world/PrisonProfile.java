package design.inherent.skyweaveprison.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;

/** Encoded into the saved generator; resource reload never silently edits an occupied profile. */
public record PrisonProfile(String identity, int schema, int floorY, int doorWidth, int doorHeight,
                            long salt, Map<String, Template> templates) {
    public record Template(String floor, String wall, String ceiling, String light, int height) {
        public static final Codec<Template> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("floor").forGetter(Template::floor),
                Codec.STRING.fieldOf("wall").forGetter(Template::wall),
                Codec.STRING.fieldOf("ceiling").forGetter(Template::ceiling),
                Codec.STRING.fieldOf("light").forGetter(Template::light),
                Codec.intRange(6, 16).fieldOf("height").forGetter(Template::height)).apply(i, Template::new));
        public Template {
            for (var block : new String[]{floor, wall, ceiling, light})
                if (block == null || !block.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))
                    throw new IllegalArgumentException("Invalid template block ID: " + block);
            if (height < 6 || height > 16) throw new IllegalArgumentException("Template height must be 6–16 blocks");
        }
    }
    public static final Codec<PrisonProfile> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("identity").forGetter(PrisonProfile::identity),
            Codec.intRange(1, 1).fieldOf("schema").forGetter(PrisonProfile::schema),
            Codec.intRange(16, 224).fieldOf("floor_y").forGetter(PrisonProfile::floorY),
            Codec.intRange(3, 5).fieldOf("door_width").forGetter(PrisonProfile::doorWidth),
            Codec.intRange(3, 5).fieldOf("door_height").forGetter(PrisonProfile::doorHeight),
            Codec.LONG.fieldOf("salt").forGetter(PrisonProfile::salt),
            Codec.unboundedMap(Codec.STRING, Template.CODEC).fieldOf("templates").forGetter(PrisonProfile::templates)
    ).apply(i, PrisonProfile::new));
    public PrisonProfile {
        if (identity == null || !identity.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))
            throw new IllegalArgumentException("Generation profile needs a namespaced identity");
        if (schema != 1 || floorY < 16 || floorY > 224 || doorWidth < 3 || doorWidth > 5
                || (doorWidth & 1) == 0 || doorHeight < 3 || doorHeight > 5)
            throw new IllegalArgumentException("Unsupported generation profile or connector dimensions");
        templates = Map.copyOf(templates);
        if (!templates.keySet().equals(java.util.Set.of("hall", "room", "service", "courtyard")))
            throw new IllegalArgumentException("Provide exactly hall, room, service, and courtyard templates");
    }
    public Template template(RegionPlan.District district) {
        return templates.get(district.name().toLowerCase(java.util.Locale.ROOT));
    }
}
