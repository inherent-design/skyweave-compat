/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client;

import com.simibubi.create.content.decoration.copycat.CopycatModel;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Keep the native material renderer reachable instead of selecting only the placeholder's solid layer. */
@Pseudo
@Mixin(targets="com.bearing.linearbearing.registrate.ClientModHandler$1",remap=false)
abstract class LinearCopycatMaterialsMixin extends CopycatModel {
    protected LinearCopycatMaterialsMixin(BakedModel original) { super(original); }

    @Override public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        if(data.get(MATERIAL_PROPERTY)==null)return super.getRenderTypes(state,random,data);
        var material=getMaterial(data);var model=getModelOf(material);
        return model==this?super.getRenderTypes(state,random,data):model.getRenderTypes(material,random,ModelData.EMPTY);
    }
}
