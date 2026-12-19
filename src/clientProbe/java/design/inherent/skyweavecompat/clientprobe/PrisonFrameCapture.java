/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import java.nio.file.*;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.ModList;

/** Native completed-frame readback. It does not claim that an absent optional renderer has settled. */
final class PrisonFrameCapture {
    private PrisonFrameCapture() {}
    static boolean capture(Minecraft mc,Path destination) throws Exception {
        if(mc.level==null||mc.player==null||mc.screen!=null||mc.getOverlay()!=null||!mc.isWindowActive())return false;
        if(Files.exists(destination))throw new IllegalStateException("Retain the original captured frame");
        if(ModList.get().isLoaded("sodium")) {
            var renderer=Class.forName("net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer");
            if(!(boolean)renderer.getMethod("isTerrainRenderComplete").invoke(renderer.getMethod("instance").invoke(null)))return false;
        }
        try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            if(image.getWidth()<1||image.getHeight()<1||image.getWidth()>4096||image.getHeight()>4096)
                throw new IllegalStateException("Native capture dimensions exceed the fixture bound");
            var original=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(image.asByteArray()));
            int width=Math.min(960,original.getWidth()),height=Math.max(1,original.getHeight()*width/original.getWidth());
            var small=new java.awt.image.BufferedImage(width,height,java.awt.image.BufferedImage.TYPE_INT_RGB);
            var graphics=small.createGraphics();
            try {graphics.drawImage(original,0,0,width,height,null);}finally {graphics.dispose();}
            Files.createDirectories(destination.getParent());
            if(!javax.imageio.ImageIO.write(small,"jpg",destination.toFile())||Files.size(destination)>512*1024)
                throw new IllegalStateException("Native frame exceeds the capture bound; inspect retained output");
        }
        return true;
    }
}
