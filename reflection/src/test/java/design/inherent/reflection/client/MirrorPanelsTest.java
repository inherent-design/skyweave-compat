package design.inherent.reflection.client;

import java.util.*;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;
import static design.inherent.reflection.client.MirrorPanels.*;
import static org.junit.jupiter.api.Assertions.*;

class MirrorPanelsTest {
    private static Panel wall(int nz,int plane,int left,int width) {
        return new Panel(new MirrorView(0,nz,plane,left,0,width,3),List.of(new CeilingMesh.Face(0,0,width,3)));
    }

    @Test void edgeConnectivitySurvivesSeamsAndPermutationWithoutFillingHoles() {
        var cells=new ArrayList<Cell>();
        for(int u=15;u<18;u++) for(int y=0;y<3;y++) if(u!=16 || y!=1) cells.add(new Cell(0,-1,0,u,y));
        cells.add(new Cell(0,-1,0,18,3));
        cells.add(new Cell(0,1,0,15,0));
        var result=connect(cells);
        assertEquals(3,result.size());
        assertEquals(3,result.getFirst().plane().width());
        assertEquals(8,result.getFirst().faces().stream().mapToInt(f->(f.endX()-f.x())*(f.endZ()-f.z())).sum());
        Collections.reverse(cells);
        assertEquals(result,connect(cells));
    }

    @Test void oversizedWallPartitionsWithoutLosingTiles() {
        var row=new ArrayList<Cell>();
        for(int x=-17;x<17;x++) row.add(new Cell(0,1,2,x,4));
        assertEquals(List.of(16,16,2),connect(row).stream().map(p->p.plane().width()).toList());
    }

    @Test void opposingReturnsRemainDistinctAndBounded() {
        var front=wall(-1,-4,-2,4);
        var back=wall(1,0,-2,4);
        var eye=new Vector3d(0,1,2);
        var views=plan(front,eye,List.of(front,back),16);
        assertEquals(16,views.size());
        assertEquals(16,views.stream().map(View::path).distinct().count());
        for(int k=0;k<16;k++) {
            assertEquals(k,views.get(k).depth());
            assertEquals(k-1,views.get(k).parent());
            assertEquals(k*4+2,views.get(k).panel().plane().depth(views.get(k).eye()),1e-6);
        }
        assertEquals(1,plan(front,eye,List.of(front,back),1).size());
    }

    @Test void siblingsClipAgainstOccupiedRectanglesAndRespectFacing() {
        var front=wall(-1,-4,-3,6);
        var eye=new Vector3d(0,1,2);
        var children=List.of(wall(1,0,-3,1),wall(1,0,2,1),wall(1,0,23,1),wall(-1,0,1,1));
        var views=plan(front,eye,children,2);
        assertEquals(3,views.size());
        assertEquals(0,views.get(2).parent());
        var split=new Panel(front.plane(),List.of(new CeilingMesh.Face(0,0,1,3),new CeilingMesh.Face(5,0,6,3)));
        assertEquals(1,plan(split,eye,children,2).size());
    }

    @Test void areaBiasCannotStarveOtherRootsAndEvictionPreservesLiveViews() {
        var roots=new ArrayList<Panel>();
        for(int k=0;k<8;k++) roots.add(wall(-1,-4,k*3,k==0?3:1));
        var eye=new Vector3d(0,1,2);
        var schedule=new PanelSchedule();
        for(int i=0;i<8;i++) assertEquals(i,schedule.choose(roots,eye));
        var age=new int[8];
        for(int i=0;i<100;i++) {
            age[schedule.choose(roots,eye)]=i;
            assertTrue(i-Arrays.stream(age).min().orElseThrow()<=10);
        }
        roots.set(3,wall(-1,-4,40,1));
        assertEquals(3,schedule.choose(roots,eye));
        schedule.clear();
        assertEquals(-1,schedule.slot(roots.getFirst()));
    }

    @Test void insertingAndRemovingASiblingPreservesOnlyExactPaths() {
        int base=BounceSchedule.LIMIT;
        Path[] keys=new Path[2*base];
        MirrorFrame[] frames=new MirrorFrame[keys.length];
        Integer[] images=new Integer[keys.length];
        int[] depths=new int[keys.length];
        var eye=new Vector3d(0,1,2);
        var root=new View(new Path(null,wall(-1,-4,-2,4)),eye,0,-1);
        var old=new View(new Path(root.path(),wall(1,0,-2,4)),eye,1,0);
        var inserted=new View(new Path(root.path(),wall(1,0,3,2)),eye,1,0);
        var two=List.of(root,old);
        align(two,base,keys,images,depths,frames,true);
        images[base+1]=73;
        frames[base+1]=new MirrorFrame(9,4,eye);
        depths[base+1]=5;
        depths[0]=7;
        align(List.of(root,inserted,old),base,keys,images,depths,frames,false);
        assertEquals(0,depths[base+1]);
        assertEquals(73,images[base+2]);
        assertEquals(4,frames[base+2].oldest());
        assertEquals(5,depths[base+2]);
        align(two,base,keys,images,depths,frames,false);
        assertEquals(73,images[base+1]);
        assertEquals(5,depths[base+1]);
        assertNull(keys[base+2]);
        align(two,base,keys,images,depths,frames,true);
        assertEquals(0,depths[base+1]);
        assertNull(frames[base+1]);
        assertEquals(7,depths[0]);
    }
}
