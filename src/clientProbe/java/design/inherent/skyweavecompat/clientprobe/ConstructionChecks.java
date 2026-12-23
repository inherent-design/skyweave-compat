package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import net.minecraft.world.item.ItemStack;

final class ConstructionChecks {
    private ConstructionChecks() {}

    @FunctionalInterface interface AccessCheck { void check() throws Exception; }

    static JsonArray widgetOwners(net.minecraft.client.gui.screens.Screen screen) {
        var rows = new JsonArray(); if (screen == null) return rows;
        record Node(net.minecraft.client.gui.components.events.GuiEventListener value, int depth) {}
        var todo = new java.util.ArrayDeque<Node>(); screen.children().forEach(x -> todo.add(new Node(x, 0)));
        int inspected = 0;
        while (!todo.isEmpty() && inspected++ < 128) {
            var node = todo.removeFirst(); var value = node.value();
            if (value instanceof net.minecraft.client.gui.components.AbstractWidget widget) {
                var row = new JsonObject(); row.addProperty("class", value.getClass().getName()); row.addProperty("x", widget.getX()); row.addProperty("y", widget.getY());
                row.addProperty("width", widget.getWidth()); row.addProperty("height", widget.getHeight()); row.addProperty("visible", widget.visible); row.addProperty("message", widget.getMessage().getString()); rows.add(row);
            }
            if (node.depth() < 6 && value instanceof net.minecraft.client.gui.components.events.ContainerEventHandler container)
                container.children().forEach(x -> todo.add(new Node(x, node.depth() + 1)));
        }
        return rows;
    }

    static boolean inventoryMatches(net.minecraft.world.entity.player.Inventory inventory, List<ItemStack> expected) {
        int actual = 0, wanted = expected.stream().mapToInt(ItemStack::getCount).sum();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            var stack = inventory.getItem(i); actual += stack.getCount();
            if (!stack.isEmpty() && expected.stream().noneMatch(e -> ItemStack.isSameItemSameComponents(e, stack))) return false;
        }
        if (actual != wanted) return false;
        for (var exemplar : expected) {
            int have = 0, need = 0;
            for (int i = 0; i < inventory.getContainerSize(); i++) if (ItemStack.isSameItemSameComponents(inventory.getItem(i), exemplar)) have += inventory.getItem(i).getCount();
            for (var item : expected) if (ItemStack.isSameItemSameComponents(item, exemplar)) need += item.getCount();
            if (have != need) return false;
        }
        return true;
    }
}
