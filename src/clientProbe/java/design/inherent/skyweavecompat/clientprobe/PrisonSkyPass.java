/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.pipeline.RenderTarget;
import design.inherent.skyweaveprison.PrisonContent;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import net.minecraft.client.Minecraft;
import org.lwjgl.system.MemoryStack;
import static org.lwjgl.opengl.GL11C.*;
import static org.lwjgl.opengl.GL20C.GL_CURRENT_PROGRAM;
import static org.lwjgl.opengl.GL21C.GL_PIXEL_PACK_BUFFER_BINDING;
import static org.lwjgl.opengl.GL30C.*;

/** Capture-only diagnostics. Never switch targets or change pixel storage.
 * The completed screenshot remains the authority for visible output. */
final class PrisonSkyPass {
    private PrisonSkyPass() {}

    // Use the live resource stack at capture time, including after reload.
    static JsonObject sources(Minecraft mc,JsonObject row) throws Exception {
        var hashes=new JsonObject();
        var origins=new JsonObject();
        row.add("skySources",hashes);
        row.add("skyResourcePacks",origins);
        for(var suffix:List.of("json","vsh","fsh")) {
            var key=PrisonContent.id("shaders/core/night_ceiling."+suffix);
            var resource=mc.getResourceManager().getResourceOrThrow(key);
            origins.addProperty(suffix,resource.sourcePackId());
            try(var stream=resource.open()) {
                byte[] bytes=stream.readNBytes(65537);
                if(bytes.length>65536)throw new IllegalStateException("Oversized ceiling input "+key);
                hashes.addProperty(suffix,HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
            }
        }
        return hashes;
    }

    static JsonObject target(RenderTarget main) {
        var row=new JsonObject();
        int draw=glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        row.addProperty("main",main.frameBufferId);
        row.addProperty("draw",draw);
        row.addProperty("read",glGetInteger(GL_READ_FRAMEBUFFER_BINDING));
        row.addProperty("drawBuffer",glGetInteger(GL_DRAW_BUFFER));
        row.addProperty("program",glGetInteger(GL_CURRENT_PROGRAM));
        row.addProperty("mainColor",main.getColorTextureId());
        row.addProperty("mainDepth",main.getDepthTextureId());
        row.addProperty("depthTest",glIsEnabled(GL_DEPTH_TEST));
        row.addProperty("depthFunc",glGetInteger(GL_DEPTH_FUNC));
        row.addProperty("depthWrites",glGetBoolean(GL_DEPTH_WRITEMASK));
        row.addProperty("blend",glIsEnabled(GL_BLEND));
        if(draw>0) {
            row.addProperty("color",attachment(GL_COLOR_ATTACHMENT0));
            row.addProperty("depth",attachment(GL_DEPTH_ATTACHMENT));
        }
        int[] port=new int[4];
        glGetIntegerv(GL_VIEWPORT,port);
        row.addProperty("viewport",java.util.Arrays.toString(port));
        return row;
    }

    private static int attachment(int point) {
        if(glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER,point,
                GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE)!=GL_TEXTURE)return -1;
        return glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER,point,GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);
    }

    static JsonObject zenith(RenderTarget main,int x,int y) {
        var row=target(main);
        if(main.frameBufferId<=0||row.get("read").getAsInt()!=main.frameBufferId
                ||row.get("draw").getAsInt()!=main.frameBufferId||glGetInteger(GL_READ_BUFFER)!=GL_COLOR_ATTACHMENT0
                ||row.get("color").getAsInt()<=0||row.get("depth").getAsInt()<=0
                ||x<0||y<0||x>=main.viewWidth||y>=main.viewHeight
                ||glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING)!=0||glGetInteger(GL_PACK_SKIP_ROWS)!=0
                ||glGetInteger(GL_PACK_SKIP_PIXELS)!=0||glGetBoolean(GL_PACK_SWAP_BYTES)) {
            row.addProperty("sample","unavailable");
            return row;
        }
        try(var stack=MemoryStack.stackPush()) {
            var pixel=stack.malloc(4);
            var depth=stack.mallocFloat(1);
            glReadPixels(x,y,1,1,GL_RGBA,GL_UNSIGNED_BYTE,pixel);
            glReadPixels(x,y,1,1,GL_DEPTH_COMPONENT,GL_FLOAT,depth);
            row.addProperty("sample","main");
            row.addProperty("x",x);
            row.addProperty("yFromBottom",y);
            row.addProperty("zenithDepth",depth.get(0));
            row.addProperty("zenithLuma",(54*(pixel.get(0)&255)+183*(pixel.get(1)&255)+19*(pixel.get(2)&255))>>8);
        }
        return row;
    }
}
