package design.inherent.skyweaveprison.world;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import design.inherent.skyweaveprison.state.GenerationFingerprint;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PrisonSpatialProfileTest {
    private static PrisonSpatialProfile profile(long salt,int offset) {
        return new PrisonSpatialProfile("test:spatial",1,salt,offset,"minecraft:stone_bricks",
                "minecraft:polished_andesite","minecraft:polished_deepslate","minecraft:sea_lantern","minecraft:stone_brick_stairs");
    }
    @Test void savedInputsRoundtripWithoutAnAuthoredTemplateOrLegacyFloorGrid() {
        for (int offset : new int[]{0,64}) for (long salt : new long[]{0,Long.MIN_VALUE}) {
            var p=profile(salt,offset);var json=PrisonSpatialProfile.CODEC.encodeStart(JsonOps.INSTANCE,p).getOrThrow();
            assertEquals(p,PrisonSpatialProfile.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow());
            assertFalse(json.getAsJsonObject().has("pieces"));assertFalse(json.getAsJsonObject().has("templates"));
            assertEquals(9,json.getAsJsonObject().size());
        }
    }
    @Test void unsupportedSchemaAndOutOfBoundsOffsetsRefuseBeforeNativeWrites() {
        var json=PrisonSpatialProfile.CODEC.encodeStart(JsonOps.INSTANCE,profile(1,0)).getOrThrow().getAsJsonObject();
        json.addProperty("schema",2);assertTrue(PrisonSpatialProfile.CODEC.parse(JsonOps.INSTANCE,json).isError());
        json.addProperty("schema",1);json.addProperty("vertical_offset",65);
        assertTrue(PrisonSpatialProfile.CODEC.parse(JsonOps.INSTANCE,json).isError());
        assertThrows(IllegalArgumentException.class,()->profile(0,-1));
        assertThrows(IllegalArgumentException.class,()->profile(0,65));
        assertThrows(IllegalArgumentException.class,()->new PrisonSpatialProfile("bad",1,0,0,
                "minecraft:stone","minecraft:stone","minecraft:stone","minecraft:sea_lantern","minecraft:stone_brick_stairs"));
        assertThrows(IllegalArgumentException.class,()->new PrisonSpatialProfile("test:valid",1,0,0,
                "minecraft:bad block","minecraft:stone","minecraft:stone","minecraft:sea_lantern","minecraft:stone_brick_stairs"));
    }
    private static JsonObject envelope(PrisonSpatialProfile p) {
        var result=new JsonObject();result.addProperty("type","skyweave_prison:spatial_labyrinth");
        result.addProperty("layout_revision",1);result.add("profile",PrisonSpatialProfile.CODEC.encodeStart(JsonOps.INSTANCE,p).getOrThrow());
        var biomes=new JsonObject();biomes.addProperty("type","minecraft:fixed");biomes.addProperty("biome","minecraft:the_void");
        result.add("biome_source",biomes);return result;
    }
    @Test void seedPaletteSaltAndHeightRemainPartOfTheExistingSavedIdentityAuthority() {
        var a=envelope(profile(0,0));var b=a.deepCopy();
        var expected=GenerationFingerprint.of(42,a,"");
        assertEquals(expected,GenerationFingerprint.of(42,b,""));
        assertNotEquals(expected,GenerationFingerprint.of(43,a,""));
        assertNotEquals(expected,GenerationFingerprint.of(42,envelope(profile(1,0)),""));
        assertNotEquals(expected,GenerationFingerprint.of(42,envelope(profile(0,1)),""));
        b.getAsJsonObject("profile").addProperty("wall","minecraft:andesite");
        assertNotEquals(expected,GenerationFingerprint.of(42,b,""));
    }
}
