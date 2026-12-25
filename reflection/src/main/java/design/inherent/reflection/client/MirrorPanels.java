/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.reflection.client;

import java.util.*;
import org.joml.Vector3d;

/** Stable planar components in wall coordinates. Partition only oversized components. */
final class MirrorPanels {
    record Cell(int nx,int nz,int plane,int u,int y) {
        Cell offset(int dx,int dy) { return new Cell(nx,nz,plane,u+dx,y+dy); }
    }
    record Panel(MirrorView plane,List<CeilingMesh.Face> faces) {
        double importance(Vector3d eye) {
            var center=plane.point(0,0).add(plane.point(plane.width(),plane.height())).mul(.5);
            double distance=Math.max(.01,center.distanceSquared(eye));
            int area=0;
            for(var f:faces) area+=(f.endX()-f.x())*(f.endZ()-f.z());
            return area*plane.depth(eye)/(distance*Math.sqrt(distance));
        }
    }
    private static final Comparator<Cell> ORDER=Comparator.comparingInt(Cell::nx).thenComparingInt(Cell::nz)
            .thenComparingInt(Cell::plane).thenComparingInt(Cell::u).thenComparingInt(Cell::y);

    static List<Panel> connect(Collection<Cell> cells) {
        var remaining=new TreeSet<>(ORDER);
        remaining.addAll(cells);
        var result=new ArrayList<Panel>();
        var queue=new ArrayDeque<Cell>();
        while(!remaining.isEmpty()) {
            var seed=remaining.pollFirst();
            queue.add(seed);
            int left=seed.u,low=seed.y,right=left,high=low;
            var members=new ArrayList<Cell>();
            while(!queue.isEmpty()) {
                var cell=queue.remove();
                members.add(cell);
                for(int k=0;k<4;k++) {
                    var n=cell.offset(k==0?-1:k==1?1:0,k==2?-1:k==3?1:0);
                    if(n.u<right-15 || n.u>left+15 || n.y<high-15 || n.y>low+15 || !remaining.remove(n)) continue;
                    left=Math.min(left,n.u); right=Math.max(right,n.u);
                    low=Math.min(low,n.y); high=Math.max(high,n.y);
                    queue.add(n);
                }
            }
            int[] rows=new int[16];
            for(var cell:members) rows[cell.y-low]|=1<<(cell.u-left);
            result.add(new Panel(new MirrorView(seed.nx,seed.nz,seed.plane,left,low,right-left+1,high-low+1),
                    CeilingMesh.partition(rows)));
        }
        return List.copyOf(result);
    }

    // Parent identity is part of the key. Opposed panels may revisit one another.
    record Path(Path parent,Panel panel) {}
    record View(Path path,Vector3d eye,int depth,int parent) {
        Panel panel() { return path.panel(); }
    }

    /** Move complete path histories together. An insertion must not overwrite a later match. */
    static <T> void align(List<View> views,int base,Path[] keys,T[] images,int[] reaches,MirrorFrame[] frames,boolean reset) {
        int end=base+BounceSchedule.LIMIT;
        if(reset) Arrays.fill(keys,base,end,null);
        for(int i=base;i<base+views.size();i++) {
            var path=views.get(i-base).path;
            if(path.equals(keys[i])) continue;
            for(int k=base;k<end;k++) if(path.equals(keys[k])) {
                var swap=images[i]; images[i]=images[k]; images[k]=swap;
                var key=keys[i]; keys[i]=keys[k]; keys[k]=key;
                var frame=frames[i]; frames[i]=frames[k]; frames[k]=frame;
                int depth=reaches[i]; reaches[i]=reaches[k]; reaches[k]=depth;
                break;
            }
        }
        for(int i=base;i<end;i++) {
            var path=i-base<views.size()?views.get(i-base).path:null;
            if(path==null || !path.equals(keys[i])) { reaches[i]=0; frames[i]=null; }
            keys[i]=path;
        }
    }

    /** Breadth first so a facing pair cannot reserve every slot before its siblings. */
    static List<View> plan(Panel root,Vector3d eye,List<Panel> candidates,int depth) {
        return plan(root,eye,candidates,depth,null,0);
    }

    static List<View> plan(Panel root,Vector3d eye,List<Panel> candidates,int depth,Path[] prior,int base) {
        var views=new ArrayList<View>();
        views.add(new View(new Path(null,root),eye,0,-1));
        for(int i=0;i<views.size() && views.size()<BounceSchedule.LIMIT;i++) {
            var parent=views.get(i);
            if(parent.depth+1>=depth) break;
            var virtual=parent.panel().plane.reflect(parent.eye);
            var children=new ArrayList<Panel>();
            for(var child:candidates) {
                double d=child.plane.depth(virtual);
                if(d<.06 || d>256) continue;
                if(intersects(parent.panel(),virtual,child)) children.add(child);
                else if(prior!=null && intersects(parent.panel(),virtual,child,1.0/32)) {
                    var path=new Path(parent.path(),child);
                    for(int n=base;n<base+BounceSchedule.LIMIT;n++)
                        if(path.equals(prior[n])) { children.add(child); break; }
                }
            }
            // Only rank when oversubscribed. Keep stable siblings in wall order
            // as the eye crosses the midpoint between equally sized openings.
            if(children.size()>4)
                children.sort(Comparator.comparingDouble((Panel p)->p.importance(virtual)).reversed());
            for(int k=0;k<Math.min(4,children.size()) && views.size()<BounceSchedule.LIMIT;k++)
                views.add(new View(new Path(parent.path,children.get(k)),virtual,parent.depth+1,i));
        }
        return views;
    }

    // Project child rectangles through the reflected eye onto occupied parent
    // rectangles. The native depth buffer and both face meshes clip exact pixels.
    static boolean intersects(Panel parent,Vector3d eye,Panel child) {
        return intersects(parent,eye,child,0);
    }

    static boolean intersects(Panel parent,Vector3d eye,Panel child,double margin) {
        var p=parent.plane;
        double distance=-p.depth(eye);
        double u=-p.nz()*eye.x+p.nx()*eye.z-p.left(), v=eye.y-p.bottom();
        for(var f:child.faces) {
            var a=child.plane.point(f.x(),f.z());
            var b=child.plane.point(f.endX(),f.endZ());
            double da=p.depth(a), db=p.depth(b);
            if(Math.max(da,db)<=.002 || Math.min(da,db)>=32) continue;
            // Clip a perpendicular span which crosses the wall.
            if(da<0) { a.lerp(b,-da/(db-da)); da=0; }
            if(db<0) { b.lerp(a,-db/(da-db)); db=0; }
            double ua=u+(-p.nz()*(a.x-eye.x)+p.nx()*(a.z-eye.z))*distance/(distance+da);
            double ub=u+(-p.nz()*(b.x-eye.x)+p.nx()*(b.z-eye.z))*distance/(distance+db);
            double near=distance/(distance+Math.min(da,db)), far=distance/(distance+Math.max(da,db));
            double bottom=child.plane.bottom()+f.z()-eye.y, top=child.plane.bottom()+f.endZ()-eye.y;
            double lo=v+bottom*(bottom<0?near:far), hi=v+top*(top>0?near:far);
            for(var r:parent.faces)
                if(Math.min(ua,ub)<r.endX()+margin && Math.max(ua,ub)>r.x()-margin && lo<r.endZ()+margin && hi>r.z()-margin) return true;
        }
        return false;
    }
}
