/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.reflection.client;

import foundry.veil.api.client.render.VeilLevelPerspectiveRenderer;
import foundry.veil.api.client.render.framebuffer.AdvancedFbo;
import foundry.veil.api.compat.IrisCompat;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import static org.lwjgl.opengl.GL11C.*;
import static org.lwjgl.opengl.GL30C.*;

/** Each path has a private target. Finish a child before sampling it in its parent. */
final class VeilMirror {
    private static final int LIMIT=BounceSchedule.LIMIT;
    private static final AdvancedFbo[] targets=new AdvancedFbo[PanelSchedule.ROOTS*LIMIT];
    // At most one unpublished target per distinct width, shared across roots and depths.
    private static final java.util.Map<Integer,AdvancedFbo> spare=new java.util.HashMap<>();
    private static final MirrorFrame[] frames=new MirrorFrame[targets.length];
    private static long generation;

    static List<MirrorPanels.View> plan(int slot,MirrorPanels.Panel root,Vector3d eye,List<MirrorPanels.Panel> panels,int depth) {
        return MirrorPanels.plan(root,eye,panels,depth,keys,slot*LIMIT);
    }

    static void draw(int slot,Matrix4f clip,MirrorPanels.Panel panel,Vector3d eye,int limit) {
        int i=slot*LIMIT;
        MirrorSurface.draw(clip,panel.plane(),eye,panel.faces(),color(i),0,limit,
                targets[i].getDepthTextureAttachment().getId(),frames[i]);
    }

    private static final MirrorPanels.Path[] keys=new MirrorPanels.Path[targets.length];
    private static final int[] reaches=new int[targets.length];
    private static final Vector3d[] eyes=new Vector3d[PanelSchedule.ROOTS];
    private static final BounceSchedule[] schedules=new BounceSchedule[PanelSchedule.ROOTS];

    private static final long[] captured=new long[PanelSchedule.ROOTS];
    static long captured(int slot) { return captured[slot]; }
    static int completed(int slot) { return reaches[slot*LIMIT]; }

    static int texture(int slot,MirrorPanels.Panel panel,Vector3d eye) {
        if(slot<0 || eyes[slot]==null || eyes[slot].distanceSquared(eye)>4) return 0;
        int id=slot*LIMIT;
        return keys[id]!=null && keys[id].panel().equals(panel) ? color(id) : 0;
    }

    private static int color(int id) {
        return reaches[id]==0 ? 0 : targets[id].getColorTextureAttachment(0).getId();
    }

    static void retain(List<MirrorPanels.Panel> panels) {
        for(int i=0;i<keys.length;i++) if(keys[i]!=null && !panels.contains(keys[i].panel())) {
            int base=i/LIMIT*LIMIT;
            java.util.Arrays.fill(frames,base,base+LIMIT,null);
            java.util.Arrays.fill(keys,base,base+LIMIT,null);
            java.util.Arrays.fill(reaches,base,base+LIMIT,0);
            eyes[i/LIMIT]=null;
        }
    }

    static void invalidate() {
        java.util.Arrays.fill(frames,null);
        java.util.Arrays.fill(keys,null);
        java.util.Arrays.fill(reaches,0);
        java.util.Arrays.fill(eyes,null);
        java.util.Arrays.fill(captured,0);
        java.util.Arrays.fill(schedules,null);
    }

    static void capture(int slot,List<MirrorPanels.View> views,DeltaTracker time,int quality,int extraBounces) {
        if(VeilLevelPerspectiveRenderer.isRenderingPerspective()) return;
        boolean iris=IrisCompat.INSTANCE!=null && IrisCompat.INSTANCE.areShadersLoaded();
        int base=slot*LIMIT;
        var eye=views.getFirst().eye();
        boolean reset=eyes[slot]==null || eyes[slot].distanceSquared(eye)>4 ||
                !views.getFirst().path().equals(keys[base]);
        if(reset) schedules[slot]=new BounceSchedule();
        if(reset) eyes[slot]=null;
        // A sibling moving in or out of the aperture can change breadth-first indices.
        MirrorPanels.align(views,base,keys,targets,reaches,frames,reset);
        var schedule=schedules[slot];
        long current=++generation;
        var near=frames[base+1];
        // Reserve the next near turn when it would drift over two capture pixels.
        // With a stable eye, propagate deeper generations first.
        boolean urgent=near==null;
        if(near!=null) {
            var child=views.get(1);
            var drift=near.drift(child.panel().plane(),child.eye());
            urgent=(Math.max(Math.abs(drift.x),Math.abs(drift.y))+Math.abs(drift.z))
                    *targets[base+1].getWidth()>2 && current-near.generation()>1;
        }
        int secondary=schedule.next(views.size(),urgent);
        for(int i=secondary;i>=0;i=i==0?-1:0) {
            var view=views.get(i);
            var plane=view.panel().plane();
            var reflected=plane.reflect(view.eye());
            int width=BounceSchedule.width(quality,view.depth()),height=width/3;
            int id=base+i;
            var target=spare.computeIfAbsent(width,w->AdvancedFbo.withSize(w,height)
                    .addColorTextureBuffer().setDepthTextureBuffer().build(true));
            MirrorTarget.clear(target.getId());
            var result=render(target,plane,view.eye(),reflected,time,iris);
            if(result==null || result.getId()!=target.getId() || !result.isDepthTextureAttachment()) return;
            int depth=1;
            long oldest=current;
            for(int k=i+1;k<views.size();k++) {
                var child=views.get(k);
                if(child.parent()!=i || reaches[base+k]==0) continue;
                int previous=glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
                int[] viewport=new int[4];
                glGetIntegerv(GL_VIEWPORT,viewport);
                try {
                    glBindFramebuffer(GL_DRAW_FRAMEBUFFER,target.getId());
                    glViewport(0,0,width,height);
                    var panel=child.panel();
                    MirrorSurface.draw(plane.projection(view.eye()).rotate(plane.rotation()),panel.plane(),
                            reflected,panel.faces(),color(base+k),child.depth(),extraBounces,
                            targets[base+k].getDepthTextureAttachment().getId(),frames[base+k]);
                    oldest=Math.min(oldest,frames[base+k].oldest());
                    depth=Math.max(depth,1+reaches[base+k]);
                } finally {
                    glBindFramebuffer(GL_DRAW_FRAMEBUFFER,previous);
                    glViewport(viewport[0],viewport[1],viewport[2],viewport[3]);
                }
            }
            // The published attachment stays readable until rendering and composition succeed.
            var old=targets[id];
            spare.remove(width);
            targets[id]=target;
            if(old!=null) {
                var surplus=spare.put(old.getWidth(),old);
                if(surplus!=null) surplus.free();
            }
            frames[id]=new MirrorFrame(current,oldest,view.eye());
            reaches[id]=depth;
            if(i==0) {
                eyes[slot]=new Vector3d(eye);
                captured[slot]=System.nanoTime();
            }
            schedule.recordDepth(i,depth);
        }
    }

    private static AdvancedFbo render(AdvancedFbo target,MirrorView plane,Vector3d eye,Vector3d reflected,DeltaTracker time,boolean iris) {
        // Keep viewport uniforms aligned without resizing the main attachments.
        var mc=Minecraft.getInstance();
        var main=mc.getMainRenderTarget();
        var window=mc.getWindow();
        int windowWidth=window.getWidth(),windowHeight=window.getHeight();
        int[] viewport=iris?new int[4]:null;
        if(iris) glGetIntegerv(GL_VIEWPORT,viewport);
        int w=main.width,h=main.height,vw=main.viewWidth,vh=main.viewHeight;
        try {
            MirrorScope.enter();
            if(iris) {
                // Veil skips the window override when Flashback is installed.
                window.setWidth(target.getWidth());
                window.setHeight(target.getHeight());
                main.width=main.viewWidth=target.getWidth();
                main.height=main.viewHeight=target.getHeight();
            }
            return VeilLevelPerspectiveRenderer.render(target,new Matrix4f(),plane.projection(eye),reflected,
                    plane.rotation(),3f,time,true);
        } finally {
            MirrorScope.clear();
            if(iris) {
                window.setWidth(windowWidth);
                window.setHeight(windowHeight);
                main.width=w;
                main.height=h;
                main.viewWidth=vw;
                main.viewHeight=vh;
                glViewport(viewport[0],viewport[1],viewport[2],viewport[3]);
                MirrorPrograms.restore();
            }
        }
    }

    static void release() {
        invalidate();
        spare.values().forEach(AdvancedFbo::free);
        spare.clear();
        for(int i=0;i<targets.length;i++) {
            if(targets[i]!=null) targets[i].free();
            targets[i]=null;
        }
    }
}
