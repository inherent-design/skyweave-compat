package design.inherent.skyweavecompat.client;

import design.inherent.reform.definition.FieldPath;
import design.inherent.reform.minecraft.client.ui.NumberFieldView;
import design.inherent.skyweavecompat.configuration.JsonSettings;
import design.inherent.skyweavecompat.maps.MapZoomSettings;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HoofprintFormSpecTest {
    @Test void explicitControlsUseTheOriginalSchemaAndCompleteNumericDomain() {
        var schema = MapZoomSettings.definition();
        var spec = HoofprintPreferences.specification(schema, JsonSettings.find(MapZoomSettings.FILE));
        assertSame(schema, spec.schema());
        assertEquals(2, spec.options().fields().size());
        assertEquals(2, spec.options().sectionTitles().size());
        assertEquals(1, spec.options().presentation().ranges().size(), "The original paired range supplies its own controls and box");
        assertFalse(spec.options().presentation().layout().groups().stream().anyMatch(group -> group.id().equals("map_range")),
                "Do not wrap the shared range in a duplicate authored box");
        for (var field : spec.options().fields().values()) {
            assertSame(schema, field.field().schema());
            assertInstanceOf(NumberFieldView.class, field);
        }
        var initial = spec.options().fields().get(FieldPath.ROOT.field("zoomInitial"));
        var ops = com.mojang.serialization.JsonOps.INSTANCE;
        assertTrue(initial.field().type().codec().parse(ops, new com.google.gson.JsonPrimitive(0)).isSuccess());
        assertTrue(initial.field().type().codec().parse(ops, new com.google.gson.JsonPrimitive(.015625)).isSuccess());
        assertTrue(initial.field().type().codec().parse(ops, new com.google.gson.JsonPrimitive(128)).isSuccess());
        assertFalse(initial.field().type().codec().parse(ops, new com.google.gson.JsonPrimitive(-1)).isSuccess());
        assertFalse(initial.field().type().codec().parse(ops, new com.google.gson.JsonPrimitive(129)).isSuccess());
        assertThrows(IllegalArgumentException.class, () ->
                design.inherent.reform.minecraft.client.FormSpec.forSchema(MapZoomSettings.definition())
                        .title(net.minecraft.network.chat.Component.literal("Foreign schema"))
                        .section("foreign", net.minecraft.network.chat.Component.literal("Foreign"),
                                design.inherent.reform.minecraft.client.ui.FieldViews.number(schema.field("zoomInitial", Double.class))));
    }
}
