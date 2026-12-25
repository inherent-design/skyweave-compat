package design.inherent.reflection.client;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.lwjgl.opengl.GL;
import static org.lwjgl.opengl.GL15C.*;
import static org.lwjgl.opengl.GL33C.*;

/** Timestamp pairs avoid nesting TIME_ELAPSED queries owned by other renderers. */
@EventBusSubscriber(modid="reflection",value=Dist.CLIENT)
public final class RenderBudget {
    private static final FrameBudget account=new FrameBudget();
    private static long start;
    private static int from,to;
    private static boolean pending,timing;

    @SubscribeEvent public static void begin(RenderFrameEvent.Pre event) {
        start=System.nanoTime();
        int limit=Minecraft.getInstance().options.framerateLimit().get();
        account.begin(limit>=260?60:limit);
        if(pending && glGetQueryObjecti(to,GL_QUERY_RESULT_AVAILABLE)!=0
                && glGetQueryObjecti(from,GL_QUERY_RESULT_AVAILABLE)!=0) {
            account.gpuSample(glGetQueryObjectui64(to,GL_QUERY_RESULT)-glGetQueryObjectui64(from,GL_QUERY_RESULT));
            pending=false;
        }
    }

    @SubscribeEvent public static void end(RenderFrameEvent.Post event) {
        account.finish(System.nanoTime()-start);
    }

    public static FrameBudget shared() { return account; }

    static void measure() {
        if(pending || !GL.getCapabilities().OpenGL33) return;
        if(from==0) {
            if(glGetQueryi(GL_TIMESTAMP,GL_QUERY_COUNTER_BITS)==0) return;
            from=glGenQueries();
            to=glGenQueries();
        }
        glQueryCounter(from,GL_TIMESTAMP);
        timing=true;
    }

    static void complete() {
        if(!timing) return;
        glQueryCounter(to,GL_TIMESTAMP);
        timing=false;
        pending=true;
    }

    static void release() {
        if(from!=0) { glDeleteQueries(from); glDeleteQueries(to); }
        from=to=0;
        timing=pending=false;
    }
}
