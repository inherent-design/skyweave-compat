/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.mojang.blaze3d.platform.NativeImage;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.ModList;

/** Sample the completed native image before JPEG compression. Avoid a
 * full-size PNG encode, heap copy and decode for every arranged view. */
final class PrisonFrameCapture {
    private PrisonFrameCapture() {}

    static boolean capture(Minecraft mc,Path destination,Consumer<NativeImage> observe) throws Exception {
        if(mc.level==null||mc.player==null||mc.screen!=null||mc.getOverlay()!=null||!mc.isWindowActive())return false;
        if(Files.exists(destination))throw new IllegalStateException("Retain the original captured frame");
        if(ModList.get().isLoaded("sodium")) {
            var renderer=Class.forName("net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer");
            if(!(boolean)renderer.getMethod("isTerrainRenderComplete").invoke(renderer.getMethod("instance").invoke(null)))return false;
        }
        var target=mc.getMainRenderTarget();
        if(target.width<1||target.height<1||target.width>4096||target.height>4096)
            throw new IllegalStateException("Native capture dimensions exceed the fixture bound");
        try(var image=net.minecraft.client.Screenshot.takeScreenshot(target)) {
            var preview=preview(image);
            Files.createDirectories(destination.getParent());
            try(var out=Files.newOutputStream(destination,StandardOpenOption.CREATE_NEW);
                var memory=new javax.imageio.stream.MemoryCacheImageOutputStream(out)) {
                if(!javax.imageio.ImageIO.write(preview,"jpg",memory))
                    throw new IllegalStateException("Missing JPEG writer");
            }
            if(Files.size(destination)>512*1024)
                throw new IllegalStateException("Native frame exceeds the capture bound, inspect retained output");
            observe.accept(image);
        }
        return true;
    }

    // Box average all native samples, including one-pixel stars.
    private static BufferedImage preview(NativeImage image) {
        int w=image.getWidth(),h=image.getHeight();
        int width=Math.min(960,w),height=Math.max(1,h*width/w);
        var result=new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB);
        for(int y=0;y<height;y++)for(int x=0;x<width;x++) {
            int r=0,g=0,b=0,n=0;
            for(int v=y*h/height;v<(y+1)*h/height;v++)for(int u=x*w/width;u<(x+1)*w/width;u++) {
                int pixel=image.getPixelRGBA(u,v);
                r+=pixel&255;
                g+=(pixel>>>8)&255;
                b+=(pixel>>>16)&255;
                n++;
            }
            result.setRGB(x,y,(r/n<<16)|(g/n<<8)|b/n);
        }
        return result;
    }
}
