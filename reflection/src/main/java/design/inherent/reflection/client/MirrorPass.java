/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.reflection.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.pipeline.RenderTarget;
import design.inherent.reflection.Reflection;
import design.inherent.reflection.MirrorOptions;
import java.util.function.Predicate;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import com.mojang.logging.LogUtils;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector3d;

/** The Prison index supplies loaded surfaces. Every camera uses the player's existing world. */
public final class MirrorPass {
    public record Tile(BlockPos pos,Direction face) {
        int nx() { return face.getStepX(); }
        int nz() { return face.getStepZ(); }
        int plane() { return pos.getX()*nx()+pos.getZ()*nz()+Math.max(0,nx()+nz()); }
        int u() { return -nz()*pos.getX()+nx()*pos.getZ()+Math.min(0,nx()-nz()); }
    }
    private static final Map<Long,List<Tile>> tiles=new HashMap<>();
    private static String version(String id) {
        return ModList.get().getModContainerById(id).map(mod->mod.getModInfo().getVersion().toString()).orElse(null);
    }
    private static final boolean supported=MirrorSupport.available(version("veil"),version("iris"));
    private static boolean capturing,failed,targetRequested;
    private static final PanelSchedule schedule=new PanelSchedule();
    private static final Map<MirrorPanels.Cell,Tile> nearby=new HashMap<>();
    private static List<MirrorPanels.Panel> panels=List.of();
    private static ChunkPos origin;
    private static int originY;
    private static Reflection.Visibility lastMode;
    private static boolean dirty;
    private static Vector3d sampledEye;
    private static Vec3 sampledLook;
    private static MirrorOptions.Settings previous;
    private static long next;


    public static void shaders(RegisterShadersEvent event) { if(supported) MirrorSurface.reload(event); }
    public static boolean available() { return supported && MirrorSurface.available(); }
    private static int texture,completedViews,drawnPanels;
    private static long oldestCapture;
    private MirrorPass() {}

    public static void index(long key,List<Tile> found) {
        if(found.isEmpty()) remove(key);
        else if(!found.equals(tiles.put(key,List.copyOf(found)))) dirty=true;
    }
    public static void forget(long key,BlockPos pos) {
        var list=tiles.get(key);
        if(list!=null) index(key,list.stream().filter(tile->!tile.pos.equals(pos)).toList());
    }
    public static void remove(long key) { if(tiles.remove(key)!=null) dirty=true; }
    public static void sweep(java.util.function.LongPredicate loaded) {
        if(tiles.keySet().removeIf(key->!loaded.test(key))) dirty=true;
    }
    public static void reset() {
        tiles.clear();
        reload();
    }
    static void reload() {
        dirty=true;
        nearby.clear();
        panels=List.of();
        schedule.clear();
        texture=completedViews=0;
        sampledEye=null;
        next=0;
        origin=null;
        sampledLook=null;
        previous=null;
        lastMode=null;
        drawnPanels=0;
        oldestCapture=0;
        retireTargets();
        failed=false;
    }

    private static void retireTargets() {
        // A delayed deletion must never collect a replacement level's first capture.
        RenderSystem.assertOnRenderThread();
        MirrorSurface.release();
        if(targetRequested) {
            targetRequested=false;
            VeilMirror.release();
            RenderBudget.release();
        }
    }

    public static void render(RenderLevelStageEvent event,Predicate<RenderTarget> mainSurface) {
        if(!available() || capturing || failed) return;
        drawnPanels=texture=completedViews=0;
        oldestCapture=0;
        if(tiles.isEmpty() && !dirty) return;
        var mc=Minecraft.getInstance();
        if(event.getCamera()!=mc.gameRenderer.getMainCamera() || !mainSurface.test(mc.getMainRenderTarget())) return;
        var settings=MirrorOptions.current();
        var mode=settings.effective(Reflection.visibility());
        int limit=settings.depth()-1;
        var center=new ChunkPos(event.getCamera().getBlockPosition());
        int section=event.getCamera().getBlockPosition().getY()>>4;
        if(dirty || !center.equals(origin) || section!=originY) {
            originY=section;
            var previousPanels=panels;
            origin=center;
            nearby.clear();
            for(int x=center.x-1;x<=center.x+1;x++) for(int z=center.z-1;z<=center.z+1;z++) {
                var list=tiles.get(ChunkPos.asLong(x,z));
                if(list!=null) for(var tile:list) if(Math.abs((tile.pos.getY()>>4)-section)<=2)
                    nearby.put(new MirrorPanels.Cell(tile.nx(),tile.nz(),tile.plane(),tile.u(),tile.pos.getY()),tile);
            }
            panels=MirrorPanels.connect(nearby.keySet());
            dirty=!previousPanels.equals(panels);
        }
        if(dirty && !panels.isEmpty()) {
            if(targetRequested) VeilMirror.retain(panels);
            dirty=false;
        }
        if(dirty || lastMode!=mode || !settings.equals(previous)) {
            if(targetRequested) {
                if(panels.isEmpty() || mode!=Reflection.Visibility.REFLECTED) retireTargets();
                else VeilMirror.invalidate();
            }
            schedule.clear();
            dirty=false;
            lastMode=mode;
            texture=completedViews=0;
            next=0;
            previous=settings;
        }
        if(mode==Reflection.Visibility.SOLID || panels.isEmpty()) return;
        var at=event.getCamera().getPosition();
        var eye=new Vector3d(at.x,at.y,at.z);
        var look=Vec3.directionFromRotation(event.getCamera().getXRot(),event.getCamera().getYRot());
        var visible=new ArrayList<MirrorPanels.Panel>();
        var readyRoots=new ArrayList<MirrorPanels.Panel>();
        for(var panel:panels) {
            var plane=panel.plane();
            boolean front=plane.depth(eye)>=.06 && plane.depth(eye)<=12;
            if(!front) continue;
            boolean seen=false, ready=true;
            for(var face:panel.faces()) for(int y=face.z();y<face.endZ();y++) for(int u=face.x();u<face.endX();u++) {
                var tile=nearby.get(new MirrorPanels.Cell(plane.nx(),plane.nz(),(int)plane.plane(),plane.left()+u,plane.bottom()+y));
                if(!mc.levelRenderer.isSectionCompiled(tile.pos)) ready=false;
                if(!seen && at.distanceToSqr(Vec3.atCenterOf(tile.pos))<=144 &&
                        event.getFrustum().isVisible(new AABB(tile.pos)) && visible(at,tile)) seen=true;
            }
            if(ready && seen) readyRoots.add(panel);
            if(seen) visible.add(panel);
        }
        if(visible.isEmpty()) return;
        visible.sort(Comparator.comparingDouble((MirrorPanels.Panel p)->p.importance(eye)).reversed());
        if(visible.size()>PanelSchedule.ROOTS) visible.subList(PanelSchedule.ROOTS,visible.size()).clear();
        var clip=new org.joml.Matrix4f(event.getProjectionMatrix()).mul(event.getModelViewMatrix());
        var budget=RenderBudget.shared();
        long now=System.nanoTime();
        boolean moving=sampledEye==null || sampledEye.distanceSquared(eye)>.0001 || sampledLook.dot(look)<.99995;
        if(mode==Reflection.Visibility.SCREEN) {
            MirrorSurface.screen(mc.getMainRenderTarget(),clip,eye,visible);
            return;
        }
        readyRoots.retainAll(visible);
        if(!readyRoots.isEmpty() && now>=next && budget.acquire(settings.backoff())) {
            capturing=true;
            long began=System.nanoTime();
            try {
                targetRequested=true;
                RenderBudget.measure();
                int slot=schedule.choose(readyRoots,eye);
                var views=VeilMirror.plan(slot,schedule.owners[slot],eye,panels,settings.depth());
                VeilMirror.capture(slot,views,event.getPartialTick(),settings.quality(budget.quality()),limit);
                sampledEye=eye;
                sampledLook=look;
            } catch(RuntimeException | LinkageError failure) {
                failed=true;
                LogUtils.getLogger().warn("Using solid mirrors until resource reload",failure);
                return;
            } finally {
                capturing=false;
                RenderBudget.complete();
                budget.charge(System.nanoTime()-began);
                next=began+budget.interval(moving,settings.rate(),settings.backoff());
            }
        }
        if(!targetRequested || !mainSurface.test(mc.getMainRenderTarget())) return;
        for(var panel:visible) {
            int slot=schedule.slot(panel);
            int image=VeilMirror.texture(slot,panel,eye);
            if(image==0 || !readyRoots.contains(panel) && now-VeilMirror.captured(slot)>500_000_000L) continue;
            drawnPanels++;
            oldestCapture=Math.max(oldestCapture,now-VeilMirror.captured(slot));
            texture=image;
            completedViews=Math.max(completedViews,VeilMirror.completed(slot));
            VeilMirror.draw(slot,clip,panel,eye,limit);
        }
    }

    private static boolean visible(Vec3 eye,Tile tile) {
        var target=Vec3.atCenterOf(tile.pos).add(.501*tile.nx(),0,.501*tile.nz());
        if(clear(eye,target)) return true;
        // The centre can be hidden behind a pillar or a doorway edge.
        for(int i=0;i<4;i++) {
            double u=(i&1)==0?-.44:.44;
            if(clear(eye,target.add(-u*tile.nz(),i<2?-.44:.44,u*tile.nx()))) return true;
        }
        return false;
    }

    private static boolean clear(Vec3 eye,Vec3 target) {
        var mc=Minecraft.getInstance();
        var hit=mc.level.clip(new net.minecraft.world.level.ClipContext(eye,target,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,mc.player) {
            @Override public net.minecraft.world.phys.shapes.VoxelShape getBlockShape(
                    net.minecraft.world.level.block.state.BlockState state,
                    net.minecraft.world.level.BlockGetter level, BlockPos pos) {
                // Glass and grated platforms collide, but can still show part of the mirror.
                return state.isSolidRender(level,pos) ? super.getBlockShape(state,level,pos)
                        : net.minecraft.world.phys.shapes.Shapes.empty();
            }
        });
        return hit.getType()==net.minecraft.world.phys.HitResult.Type.MISS;
    }
}
