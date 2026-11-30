package design.inherent.skyweavecompat.client.fwa;

import net.minecraft.world.item.ItemStack;

/** Presentation snapshot populated only by the native full RecordItem decoder. */
public interface JukeboxContents {
    ItemStack skyweave$recordSource();
    void skyweave$recordSource(ItemStack source);
}
