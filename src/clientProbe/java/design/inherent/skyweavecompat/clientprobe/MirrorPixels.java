/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import static org.lwjgl.opengl.GL30C.*;

/** Synchronous readback for diagnostic windows only. Exclude these from timing comparisons. */
public final class MirrorPixels {
    static JsonArray samples;
    private static int width;
    private static final int[] first=new int[384*128], last=new int[384*128];
    private MirrorPixels() {}

    public static void before() {
        if(samples==null) return;
        int[] viewport=new int[4];
        glGetIntegerv(GL_VIEWPORT,viewport);
        width=viewport[2];
        if(width<24 || width>384 || viewport[3]!=width/3) { width=0; return; }
        read(first);
    }

    public static void after() {
        if(samples==null || width==0) return;
        read(last);
        int changed=0,lit=0;
        for(int i=0;i<width*(width/3);i++) {
            if(((first[i]^last[i])&0xffffff)==0) continue;
            changed++;
            if((last[i]&0xf0f0f0)!=0) lit++;
        }
        var row=new JsonArray();
        row.add(width); row.add(changed); row.add(lit);
        samples.add(row);
        width=0;
    }

    private static void read(int[] data) {
        int old=glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        try {
            glBindFramebuffer(GL_READ_FRAMEBUFFER,glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING));
            glReadPixels(0,0,width,width/3,GL_RGBA,GL_UNSIGNED_BYTE,data);
        } finally {
            glBindFramebuffer(GL_READ_FRAMEBUFFER,old);
        }
    }
}
