/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.reflection.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.util.List;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import static org.lwjgl.opengl.GL20C.glUniform1i;
import static org.lwjgl.opengl.GL20C.glUniform3f;
import static org.lwjgl.opengl.GL20C.glGetUniformLocation;
import org.joml.Vector3d;
import static org.lwjgl.opengl.GL11C.*;
import static org.lwjgl.opengl.GL13C.*;
import static org.lwjgl.opengl.GL14C.GL_DEPTH_COMPONENT24;
import static org.lwjgl.opengl.GL15C.*;
import static org.lwjgl.opengl.GL20C.GL_CURRENT_PROGRAM;
import static org.lwjgl.opengl.GL30C.*;

final class MirrorSurface {
    private static ShaderInstance shader;
    private MirrorSurface() {}

    static boolean available() { return shader!=null; }
    static void reload(RegisterShadersEvent event) {
        MirrorPass.reload();
        shader=null;
        try {
            var program=new ShaderInstance(event.getResourceProvider(),ResourceLocation.fromNamespaceAndPath("reflection","mirror"),
                    DefaultVertexFormat.POSITION_TEX);
            event.registerShader(program,loaded->{
                if(loaded.getUniform("MirrorClip")!=null) shader=loaded;
            });
        } catch(IOException | RuntimeException failure) {
            LogUtils.getLogger().warn("Using solid mirror",failure);
        }
    }

    private static int color,depthCopy,width,height;

    static void release() {
        if(color!=0) {
            glDeleteTextures(color);
            glDeleteTextures(depthCopy);
            color=depthCopy=0;
        }
    }

    // SCREEN never renders a second camera. Take a private snapshot to avoid sampling
    // the attachments being written, and discard any ray leaving this frame.
    static void screen(RenderTarget target, Matrix4f clip,Vector3d eye,List<MirrorPanels.Panel> panels) {
        int read=glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        int unit=glGetInteger(GL_ACTIVE_TEXTURE);
        glActiveTexture(GL_TEXTURE1);
        int previous=glGetInteger(GL_TEXTURE_BINDING_2D);
        try {
            glBindFramebuffer(GL_READ_FRAMEBUFFER,target.frameBufferId);
            if(color==0 || width!=target.viewWidth || height!=target.viewHeight) {
                release();
                width=target.viewWidth;
                height=target.viewHeight;
                color=snapshot(GL_RGBA8);
                depthCopy=snapshot(GL_DEPTH_COMPONENT24);
            }
            glBindTexture(GL_TEXTURE_2D,color);
            glCopyTexSubImage2D(GL_TEXTURE_2D,0,0,0,0,0,width,height);
            glBindTexture(GL_TEXTURE_2D,depthCopy);
            glCopyTexSubImage2D(GL_TEXTURE_2D,0,0,0,0,0,width,height);
            for(var panel:panels) draw(clip,panel.plane(),eye,panel.faces(),color,-1,0,0,null);
        } finally {
            glBindFramebuffer(GL_READ_FRAMEBUFFER,read);
            glBindTexture(GL_TEXTURE_2D,previous);
            glActiveTexture(unit);
        }
    }

    private static int snapshot(int format) {
        int id=glGenTextures();
        glBindTexture(GL_TEXTURE_2D,id);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
        glCopyTexImage2D(GL_TEXTURE_2D,0,format,0,0,width,height,0);
        return id;
    }

    static void draw(Matrix4f matrix,MirrorView plane,Vector3d eye,
                     List<CeilingMesh.Face> faces,int texture,int bounce,int extraBounces,int sceneDepth,MirrorFrame frame) {
        int program=glGetInteger(GL_CURRENT_PROGRAM),depth=glGetInteger(GL_DEPTH_FUNC);
        int array=glGetInteger(GL_VERTEX_ARRAY_BINDING),buffer=glGetInteger(GL_ARRAY_BUFFER_BINDING);
        boolean test=glIsEnabled(GL_DEPTH_TEST),blend=glIsEnabled(GL_BLEND),mask=glGetBoolean(GL_DEPTH_WRITEMASK);
        int unit=glGetInteger(GL_ACTIVE_TEXTURE);
        glActiveTexture(GL_TEXTURE0);
        int previous=glGetInteger(GL_TEXTURE_BINDING_2D);
        glActiveTexture(GL_TEXTURE1);
        int oldDepth=glGetInteger(GL_TEXTURE_BINDING_2D);
        try {
            if(frame!=null) glBindTexture(GL_TEXTURE_2D,sceneDepth);
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D,texture);
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL_LEQUAL);
            RenderSystem.depthMask(false);
            RenderSystem.disableBlend();
            GlStateManager._glUseProgram(shader.getId());
            var clip=shader.getUniform("MirrorClip");
            clip.set(matrix);
            glUniform1i(glGetUniformLocation(shader.getId(),"Reflection"),0);
            glUniform1i(glGetUniformLocation(shader.getId(),"SceneDepth"),1);
            var drift=frame==null ? new org.joml.Vector4f() : frame.drift(plane,eye);
            glUniform3f(glGetUniformLocation(shader.getId(),"Drift"),drift.x,drift.y,drift.z);
            glUniform1i(glGetUniformLocation(shader.getId(),"Bounce"),bounce);
            if(bounce>0) glUniform1i(glGetUniformLocation(shader.getId(),"LastBounce"),extraBounces);
            glUniform3f(glGetUniformLocation(shader.getId(),"Normal"),plane.nx(),0,plane.nz());
            clip.upload();
            var batch=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
            for(var face:faces) {
                vertex(batch,plane,eye,face.x(),face.z());
                vertex(batch,plane,eye,face.x(),face.endZ());
                vertex(batch,plane,eye,face.endX(),face.endZ());
                vertex(batch,plane,eye,face.endX(),face.z());
            }
            BufferUploader.draw(batch.buildOrThrow());
        } finally {
            glActiveTexture(GL_TEXTURE1);
            glBindTexture(GL_TEXTURE_2D,oldDepth);
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D,previous);
            glActiveTexture(unit);
            GlStateManager._glUseProgram(program);
            BufferUploader.invalidate();
            GlStateManager._glBindVertexArray(array);
            GlStateManager._glBindBuffer(GL_ARRAY_BUFFER,buffer);
            if(blend) RenderSystem.enableBlend();
            RenderSystem.depthMask(mask);
            RenderSystem.depthFunc(depth);
            if(!test) RenderSystem.disableDepthTest();
        }
    }

    private static void vertex(BufferBuilder batch,MirrorView plane,Vector3d eye,int u,int v) {
        var p=plane.point(u,v).sub(eye);
        batch.addVertex((float)p.x,(float)p.y,(float)p.z).setUv((float)u/plane.width(),(float)v/plane.height());
    }
}
