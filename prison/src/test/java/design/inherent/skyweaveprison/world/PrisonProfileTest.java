package design.inherent.skyweaveprison.world;

import static org.junit.jupiter.api.Assertions.*;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PrisonProfileTest {
    private final PrisonProfile.Template room=new PrisonProfile.Template("minecraft:stone","minecraft:stone","minecraft:stone","minecraft:sea_lantern",8);
    private Map<String,PrisonProfile.Template> templates(){return Map.of("hall",room,"room",room,"service",room,"courtyard",room);}
    @Test void invalidConnectorAndProfileShapesRefuseBeforeGeneration() {
        assertThrows(IllegalArgumentException.class,()->new PrisonProfile("test:profile",1,80,4,4,1,templates()));
        assertThrows(IllegalArgumentException.class,()->new PrisonProfile("test:profile",2,80,3,4,1,templates()));
        assertThrows(IllegalArgumentException.class,()->new PrisonProfile("test:profile",1,250,3,4,1,templates()));
        assertThrows(IllegalArgumentException.class,()->new PrisonProfile("test:profile",1,80,3,4,1,Map.of("room",room)));
        assertThrows(IllegalArgumentException.class,()->new PrisonProfile.Template("unqualified","minecraft:stone","minecraft:stone","minecraft:sea_lantern",8));
    }
    @Test void profileDoesNotRetainTheAuthorsMutableMap() {
        var values=new java.util.HashMap<>(templates());var p=new PrisonProfile("test:profile",1,80,3,4,1,values);values.clear();
        assertEquals(4,p.templates().size());assertThrows(UnsupportedOperationException.class,()->p.templates().clear());
    }
}
