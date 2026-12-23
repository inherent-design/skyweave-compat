package design.inherent.skyweavecompat.terrain;

import com.google.gson.Gson;
import java.util.HashMap;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.sathrek.sky_archipelago.worldgen.generator.field.IslandShapeArchetype;
import org.sathrek.sky_archipelago.worldgen.generator.field.TerrainColumn;
import org.sathrek.sky_archipelago.worldgen.generator.field.model.IslandDescriptor;
import org.sathrek.sky_archipelago.worldgen.generator.field.model.IslandFamily;
import static org.junit.jupiter.api.Assertions.*;

class AtlasIslandsTest {
    private static IslandContext.Body body(int y, long seed) {
        var descriptor = new IslandDescriptor(IslandFamily.ANCHOR_PLATEAU, -100, y, 30,
                64, 48, 64, 0.25, IslandShapeArchetype.CLASSIC, 28, 100, 48,
                1, -3, 24, 21, .4, seed);
        return new IslandContext.Body(descriptor, new TerrainColumn(y-100,y+18),
                IslandGeometry.geologicalFrame(descriptor), y+28, false);
    }

    @Test void retainBothOverlappingSpansAndDistinguishEmptyColumns() {
        var data = new HashMap<String,Object>();
        var context = new IslandContext(List.of(body(410,12L),body(220,-1L)));
        var capture = AtlasIslands.sampler(data, GenerationProfile.INITIAL,
                (x,z) -> x == -100 ? context : IslandContext.EMPTY, island -> new ClusterLayout.Cell(-1,0));
        var first = new HashMap<String,Object>();
        var second = new HashMap<String,Object>();
        var empty = new HashMap<String,Object>();
        assertEquals(428,capture.sample(-100,30,first));
        assertEquals(428,capture.sample(-100,31,second));
        assertEquals(first,second);
        assertNull(capture.sample(0,0,empty));
        assertEquals(List.of(),empty.get("spans"));
        assertEquals(List.of(List.of("-1,0:18446744073709551615",120,238,false,248),
                List.of("-1,0:12",310,428,false,438)), first.get("spans"));
        data.put("points",List.of(first,second,empty));
        var encoded = new Gson().toJsonTree(data).getAsJsonObject();
        var palette = encoded.getAsJsonObject("islands");
        assertEquals(2,palette.size());
        var record = palette.getAsJsonObject("-1,0:12");
        assertEquals(0.25,record.get("rotation").getAsDouble());
        assertEquals(438,record.get("plateau").getAsInt());
        assertEquals(48,record.get("rz").getAsInt());
        assertEquals(2400,encoded.getAsJsonObject("profile").get("spacing").getAsInt());
        assertTrue(encoded.getAsJsonObject("shapeProfile").has("outline"));
    }
}
