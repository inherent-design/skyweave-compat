/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.client;

import com.google.gson.GsonBuilder;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.client.model.IQuadTransformer;
import net.neoforged.neoforge.client.model.QuadTransformers;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CeilingBackingTest {
    // Validate the pinned loader's face contract independently of the pack
    // checkout. The client observer separately checks the actual winning model.
    @Test void nativeFaceParserAndVertexEncodingMatchTheStaticControl() {
        var gson = new GsonBuilder()
                .registerTypeAdapter(BlockElementFace.class, new BlockElementFace.Deserializer())
                .registerTypeAdapter(BlockFaceUV.class, new BlockFaceUV.Deserializer()).create();
        var face = gson.fromJson("""
                {"texture":"#all","cullface":"down","neoforge_data":{
                  "block_light":13,"sky_light":0,"ambient_occlusion":false,"color":"ff7297de"
                }}""", BlockElementFace.class);
        assertEquals(Direction.DOWN, face.cullForDirection());
        var data = face.faceData();
        assertFalse(data.ambientOcclusion());
        int[] vertices = new int[4 * IQuadTransformer.STRIDE];
        var quad = new BakedQuad(vertices, -1, Direction.DOWN, null, true, data.ambientOcclusion());
        QuadTransformers.applyingLightmap(data.blockLight(), data.skyLight()).processInPlace(quad);
        QuadTransformers.applyingColor(data.color()).processInPlace(quad);
        for (int i = 0; i < vertices.length; i += IQuadTransformer.STRIDE) {
            assertEquals(LightTexture.pack(13, 0), vertices[i + IQuadTransformer.UV2]);
            assertEquals(0xffde9772, vertices[i + IQuadTransformer.COLOR]);
        }
    }
}
