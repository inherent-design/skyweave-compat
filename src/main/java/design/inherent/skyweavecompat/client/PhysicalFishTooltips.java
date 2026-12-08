package design.inherent.skyweavecompat.client;

import java.math.BigDecimal;
import java.math.MathContext;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Disclosure for new measured specimens; historical/native-only records keep their existing display. */
public final class PhysicalFishTooltips {
    private PhysicalFishTooltips() {}
    public static boolean measured(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()
                .getCompound("skyweave_compat").contains("physical_measurements", Tag.TAG_COMPOUND);
    }
    public static String precise(float value) {
        return BigDecimal.valueOf(value).round(new MathContext(3)).stripTrailingZeros().toPlainString();
    }
}
