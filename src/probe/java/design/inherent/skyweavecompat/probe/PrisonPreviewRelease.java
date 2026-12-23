/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonObject;

import java.util.concurrent.Future;

/** Shared with one native preview runner. Never holds the future or its result.
 * Cancellation alone cannot demonstrate that a running provider has returned. */
public final class PrisonPreviewRelease {
    public interface Source {
        PrisonPreviewRelease skyweave$previewRun();
    }


    private boolean started;
    private long began, ended;
    private Future.State state;




    public void execute(Runnable action) {
        if(Boolean.getBoolean("neighbors.probe.prisonJourney.sinks"))
            throw new IllegalStateException("Experimental fitting counters are unavailable on current Main");
        PrisonGenerationWatch.observing(this,action);
    }

    synchronized void sample(JsonObject result) {
        result.addProperty("providerCounters","unavailable on current Main");
    }

    public synchronized void begin() {
        started = true;
        began = System.nanoTime();
    }

    public synchronized void end(Future.State state) {
        this.state = state;
        ended = System.nanoTime();
    }

    synchronized JsonObject describe(long sampled) {
        var result = new JsonObject();
        sample(result);
        if (started) result.addProperty("startOffsetNanos", began - sampled);
        if (state != null) {
            result.addProperty("endOffsetNanos", ended - sampled);
            result.addProperty("stateAtExit", state.name());
        }
        return result;
    }
}
