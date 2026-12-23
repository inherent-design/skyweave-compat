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

    static JsonObject observe(NativeImage image,int fov) {
        int width=image.getWidth(),height=image.getHeight();
        if(height<600 || width<height)throw new IllegalStateException("Ping trial needs a landscape frame at least 600 pixels high");
        var sample=new JsonObject();
        sample.addProperty("width",width);
        sample.addProperty("height",height);
        // Same pier and fixed sample area at both supported camera settings.
        if(fov!=70 && fov!=90)throw new IllegalArgumentException("Unexpected ping field of view");
        int x=fov==90?58:83, y=fov==90?19:27;
        sample.addProperty("left",patch(image,-x,y));
        sample.addProperty("right",patch(image,x,y));
        return sample;
    }

    private static String patch(NativeImage image,int offset,int down) {
        double scale=image.getHeight()/600.0;
        byte[] luma=new byte[SIDE*SIDE];
        int index=0;
        for(int y=-RADIUS;y<=RADIUS;y++) {
            int v=(int)(image.getHeight()*.5+(down+y)*scale);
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
