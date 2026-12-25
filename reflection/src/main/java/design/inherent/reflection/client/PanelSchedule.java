package design.inherent.reflection.client;

import java.util.*;
import org.joml.Vector3d;
import static design.inherent.reflection.client.MirrorPanels.Panel;

/** One world-render grant shared by all roots. Area can buy at most two turns. */
final class PanelSchedule {
    static final int ROOTS=8;
    final Panel[] owners=new Panel[ROOTS];
    private final long[] last=new long[ROOTS];
    private long turn;

    void clear() {
        Arrays.fill(owners,null);
        Arrays.fill(last,0);
        turn=0;
    }

    int slot(Panel panel) {
        for(int i=0;i<ROOTS;i++) if(panel.equals(owners[i])) return i;
        return -1;
    }

    int choose(List<Panel> visible,Vector3d eye) {
        if(visible.isEmpty() || visible.size()>ROOTS) throw new IllegalArgumentException();
        int selected=-1;
        double best=Double.NEGATIVE_INFINITY;
        for(var panel:visible) {
            int slot=slot(panel);
            if(slot<0) {
                selected=-1;
                for(int i=0;i<ROOTS;i++)
                    if(owners[i]==null || !visible.contains(owners[i]) && (selected<0 || last[i]<last[selected])) {
                        selected=i;
                        if(owners[i]==null) break;
                    }
                owners[selected]=panel;
                break;
            }
            double score=turn-last[slot]+Math.min(2,panel.importance(eye)*4);
            if(score>best) { best=score; selected=slot; }
        }
        last[selected]=++turn;
        return selected;
    }
}
