package design.inherent.skyweavecompat.configuration;

import design.inherent.reform.definition.Schema;
import design.inherent.skyweavecompat.terrain.structure.SearchSettings;
import design.inherent.skyweavecompat.wayfinder.WayfinderSettings;

/** Native server policies and local host forms share these exact typed identities. */
public final class PolicyDefinitions {
    public static final Schema<WayfinderSettings> WAYFINDER =
            ReformDocuments.record(WayfinderSettings.FILE, WayfinderSettings.class, WayfinderSettings.DEFAULT);
    public static final Schema<SearchSettings> SEARCH =
            ReformDocuments.record(SearchSettings.FILE, SearchSettings.class, SearchSettings.DEFAULT);
    private PolicyDefinitions() {}
}
