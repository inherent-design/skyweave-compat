/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import java.util.HexFormat;

/** Sample the same two small regions in the completed frame before JPEG compression.
 * Neither region covers the crosshair, chat, hotbar or the distance label. */
final class PrisonPingMarker {
    private static final int RADIUS=12;
    private static final int SIDE=2*RADIUS+1;

    private PrisonPingMarker() {}

    static JsonObject observe(NativeImage image) {
        int width=image.getWidth(),height=image.getHeight();
        if(height<600 || width<height)throw new IllegalStateException("Ping trial needs a landscape frame at least 600 pixels high");
        var sample=new JsonObject();
        sample.addProperty("width",width);
        sample.addProperty("height",height);
        // At 70 degrees vertical FOV the two planned views put the pier about
        // 83 units either side of center and 27 below it on a 600-high grid.
        sample.addProperty("left",patch(image,-83));
        sample.addProperty("right",patch(image,83));
        return sample;
    }

    private static String patch(NativeImage image,int offset) {
        double scale=image.getHeight()/600.0;
        byte[] luma=new byte[SIDE*SIDE];
        int index=0;
        for(int y=-RADIUS;y<=RADIUS;y++) {
            int v=(int)(image.getHeight()*.5+(27+y)*scale);
            for(int x=-RADIUS;x<=RADIUS;x++) {
                int u=(int)(image.getWidth()*.5+(offset+x)*scale);
                int pixel=image.getPixelRGBA(u,v);
                int red=pixel&255,green=(pixel>>>8)&255,blue=(pixel>>>16)&255;
                luma[index++]=(byte)((54*red+183*green+19*blue+128)>>>8);
            }
        }
        return HexFormat.of().formatHex(luma);
    }
}
