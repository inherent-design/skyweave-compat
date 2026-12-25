package design.inherent.reflection.client;

import org.joml.Vector3d;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MirrorFrameTest {
    @Test void inverseProjectionMatchesAnIndependentObjectAcrossAllFacings() {
        for(int[] n:new int[][]{{0,1},{0,-1},{1,0},{-1,0}}) {
            var plane=new MirrorView(n[0],n[1],0,0,0,5,4);
            var old=plane.point(2,1).add(n[0]*3,0,n[1]*3);
            var eye=plane.point(3,2).add(n[0]*4,0,n[1]*4);
            var frame=new MirrorFrame(5,2,old);
            assertEquals(0,frame.drift(plane,old).length(),1e-6);
            var d=frame.drift(plane,eye);
            // Object at wall coordinates (1,3), six blocks out from the mirror.
            double u=(3*6+1*4)/10.0/5, v=(2*6+3*4)/10.0/4;
            double z=(1-3.002/9)/(1-3.002/48);
            assertEquals(15.0/9/5,u+(d.x+d.z*u)*z,.0001);
            assertEquals(15.0/9/4,v+(d.y+d.z*v)*z,.0001);
        }
    }

    @Test void aSettledChainPropagatesWithoutRepeatedNearTurns() {
        var schedule=new BounceSchedule();
        schedule.recordDepth(0,5);
        for(int expected:new int[]{1,4,3,2,1,4,3,2,1}) assertEquals(expected,schedule.next(5,false));
    }

    @Test void grazingOverlapUsesOnlyPreviouslyAdmittedPaths() {
        var faces=java.util.List.of(new CeilingMesh.Face(0,0,1,1));
        var root=new MirrorPanels.Panel(new MirrorView(0,-1,0,0,0,1,1),faces);
        var opposite=new MirrorPanels.Panel(new MirrorView(0,1,-2,-3,0,1,1),faces);
        var both=java.util.List.of(root,opposite);
        var eye=new Vector3d(.01,.5,-2);
        var prior=new MirrorPanels.Path[16];
        prior[1]=new MirrorPanels.Path(new MirrorPanels.Path(null,root),opposite);
        assertEquals(1,MirrorPanels.plan(root,eye,both,2).size());
        assertEquals(2,MirrorPanels.plan(root,eye,both,2,prior,0).size());
        assertEquals(1,MirrorPanels.plan(root,new Vector3d(.2,.5,-2),both,2,prior,0).size());
        assertEquals(1,MirrorPanels.plan(root,eye,java.util.List.of(root),2,prior,0).size());
    }
}
