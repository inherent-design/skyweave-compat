/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.dh;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2;
import com.seibel.distanthorizons.core.util.FullDataPointUtil;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Compare incoming values in the destination's ID space; native assignment/remapping stays unchanged. */
@Mixin(value=FullDataSourceV2.class,remap=false)
abstract class ParentMaterialChangeMixin {
    @WrapOperation(method={"updateFromOneBelowDetailLevel","updateFromSameDetailLevel"},at=@At(value="INVOKE",
            target="Lit/unimi/dsi/fastutil/longs/LongArrayList;getLong(I)J",ordinal=1),require=1)
    private long skyweave$parentMaterial(LongArrayList column,int index,Operation<Long> original,
            @Local(argsOnly=true) int[] remapping) {
        long value=original.call(column,index);
        if(value==FullDataPointUtil.EMPTY_DATA_POINT)return value;
        return FullDataPointUtil.setId(value,remapping[FullDataPointUtil.getId(value)]);
    }
}
