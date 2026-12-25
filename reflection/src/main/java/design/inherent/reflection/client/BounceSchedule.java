/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.reflection.client;

import java.util.Arrays;

/** Refresh the nearest return first, then propagate one deeper image toward the eye per grant. */
final class BounceSchedule {
    static final int LIMIT=16;
    private final int[] reaches=new int[LIMIT];
    private int cursor;
    private boolean nearDue;
    private int sinceNear;
    void invalidate() {
        Arrays.fill(reaches,0);
        cursor=1;
        sinceNear=0;
        nearDue=false;
    }
    int next(int length) {
        return next(length,true);
    }

    int next(int length,boolean urgent) {
        if(length<1 || length>LIMIT) throw new IllegalArgumentException("Invalid mirror chain");
        if(length==1) return 0;
        // Once warm, keep a moving player's second image responsive while
        // the smaller views continue to propagate toward the front.
        if(nearDue && cursor>1 && (urgent || sinceNear>=3)) {
            sinceNear=0;
            nearDue=false;
            return 1;
        }
        int at=cursor<1 || cursor>=length ? 1 : cursor;
        sinceNear=at==1?0:sinceNear+1;
        cursor=at==1?length-1:at-1;
        nearDue=at>1 && reaches[0]==length;
        return at;
    }
    int completed(int index) { return reaches[index]; }
    void recordDepth(int index,int depth) { reaches[index]=depth; }
    void record(int index,boolean child) {
        reaches[index]=1+(child?reaches[index+1]:0);
    }
    static int width(int quality,int index) {
        return Math.max(24,(192+96*quality)>>Math.min(4,index));
    }
}
