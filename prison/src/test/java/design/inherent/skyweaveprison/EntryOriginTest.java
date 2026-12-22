package design.inherent.skyweaveprison;

import java.util.UUID;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EntryOriginTest {
    @Test void returnIsBoundToOneSaveAndCaller() {
        var world=UUID.randomUUID();
        var caller=UUID.randomUUID();
        var entry=new EntryOrigin(world,caller,UUID.randomUUID(),Level.OVERWORLD,new Vec3(-8.125,70.5,16),-95,17);
        var bytes=entry.encode();
        assertEquals(entry, EntryOrigin.decode(bytes.copy(),world,caller));
        assertNull(EntryOrigin.decode(bytes,world,UUID.randomUUID()));
        assertNull(EntryOrigin.decode(bytes,UUID.randomUUID(),caller));
        bytes.putDouble("x",Double.NaN);
        assertNull(EntryOrigin.decode(bytes,world,caller));
        bytes=entry.encode();
        bytes.remove("entry");
        assertNull(EntryOrigin.decode(bytes,world,caller));
    }
}
