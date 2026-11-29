/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.*;
import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.task.ItemTask;
import dev.ftb.mods.ftbquests.quest.reward.ItemReward;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.*;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import org.infernalstudios.questlog.core.QuestManager;
import org.infernalstudios.questlog.core.quests.objectives.item.AbstractItemObjective;
import org.infernalstudios.questlog.core.quests.objectives.item.ItemObtainObjective;

/** Original loaded quest definitions and predicates; no progress, inventory or reward claim writes. */
final class ParachutistProgressionProbe {
    static JsonObject run(MinecraftServer server) {
        var out = new JsonObject();
        try {
            boolean canopyChoices = Boolean.getBoolean("neighbors.probe.parachutistCanopyProgression");
            String expectedTag = "create_skyweave:" + (canopyChoices ? "flight_equipment" : "wingsuits");
            check(server.isSameThread(), "Quest control left the native server thread");
            version("ftbquests", "2101.1.38"); version("questlog", "3.5.4");
            check(design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.FTB_ITEM_FILTERS), "Authored quest filter adaptation is inactive");
            check(!ModList.get().isLoaded("reliable_gliders") && BuiltInRegistries.ITEM.keySet().stream().noneMatch(id -> id.getNamespace().equals("reliable_gliders")), "Retired item registry remains active");
            var file = ServerQuestFile.INSTANCE;
            check(file != null, "Native FTB server quest loader is unavailable");
            var found = file.getTask(0x38ED03F29127A33FL);
            check(found instanceof ItemTask, "Stable authored wingsuit task is absent or changed type");
            var task = (ItemTask)found;
            check(task.getQuest().getId() == 0x1FC99B6CCF4C5F0AL, "Native quest identity changed");
            check(task.getMaxProgress() == 1 && !task.consumesResources(), "Authored count/consumption changed");
            check(task.getItemStack().is(Items.PAPER), "Native task did not load the authored filter stack");
            var selector = task.getItemStack().get(DataComponents.CUSTOM_DATA).copyTag().getCompound("skyweave_compat:quest_items");
            check(selector.getInt("schema") == 1 && selector.getString("tag").equals(expectedTag), "Loaded native selector differs");
            var rewards = task.getQuest().getRewards();
            check(rewards.size() == 1 && rewards.iterator().next() instanceof ItemReward, "Native FTB reward shape changed");
            var reward = (ItemReward)rewards.iterator().next();
            var bread = reward.getItem();
            check(reward.getId() == 0x0BEEC050F3AC9AC9L && bread.is(Items.BREAD) && bread.getCount() == 1 && reward.getCount() == 2, "Native FTB reward changed");

            var actor = FakePlayerFactory.get(server.overworld(), new GameProfile(UUID.fromString("e0110000-0000-0000-0000-000000000001"), "E0QuestPolicy"));
            var journal = new QuestManager(actor); journal.createAllQuests();
            var quest = journal.getQuest(ResourceLocation.parse("questlog:travel/glider"));
            check(quest != null && quest.objectives.size() == 1 && quest.prerequisites.isEmpty() && quest.rewards.size() == 1, "Native journal definition or stable identity changed");
            check(quest.objectives.getFirst() instanceof ItemObtainObjective, "Native journal objective type changed");
            var objective = (ItemObtainObjective)quest.objectives.getFirst();
            check(objective.getRequiredAmount() == 1 && objective.getUnits() == 0, "Native journal count/initial progress changed");
            check(quest.rewards.getFirst() instanceof org.infernalstudios.questlog.core.quests.rewards.ItemReward, "Native journal reward type changed");
            var journalBread = ((org.infernalstudios.questlog.core.quests.rewards.ItemReward)quest.rewards.getFirst()).getStack();
            check(journalBread.is(Items.BREAD) && journalBread.getCount() == 2, "Native journal reward changed");
            var journalTest = AbstractItemObjective.class.getDeclaredMethod("test", ItemStack.class); journalTest.setAccessible(true);

            var tag = TagKey.create(Registries.ITEM, ResourceLocation.parse(expectedTag));
            var tagged = server.registryAccess().registryOrThrow(Registries.ITEM).getTag(tag).orElseThrow();
            check(tagged.size() == (canopyChoices ? 18 : 17), "Native optional flight-equipment tag family differs");
            var positives = new JsonArray();
            for (var holder : tagged) {
                var stack = holder.value().getDefaultInstance();
                boolean wing = holder.value() instanceof com.diggydwarff.parachutist.WingsuitItem;
                check(wing || (canopyChoices && holder.value() == design.inherent.skyweavecompat.parachutist.CanopyModule.item()), "Foreign item admitted to flight-equipment objective");
                if (wing) stack.setDamageValue(17);
                else stack = design.inherent.skyweavecompat.parachutist.CanopyModule.create(
                        BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:parachute")).getDefaultInstance(),
                        BuiltInRegistries.ITEM.get(ResourceLocation.parse("travelersbackpack:blank_upgrade")).getDefaultInstance());
                stack.set(DataComponents.CUSTOM_NAME, Component.literal("E0 named flight equipment"));
                var before = stack.copy();
                check(task.test(stack) && (Boolean)journalTest.invoke(objective, stack), "Native authored objective refused a tagged wing");
                check(ItemStack.matches(before, stack), "Native predicate changed the candidate stack");
                positives.add(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
            }
            var rejected = new ArrayList<ItemStack>();
            rejected.add(Items.PAPER.getDefaultInstance()); rejected.add(Items.STONE.getDefaultInstance()); rejected.add(ItemStack.EMPTY);
            for (var entry : BuiltInRegistries.ITEM.entrySet()) {
                var id = entry.getKey().location();
                if (id.getNamespace().equals("parachutist") && !(entry.getValue() instanceof com.diggydwarff.parachutist.WingsuitItem)) rejected.add(entry.getValue().getDefaultInstance());
            }
            for (var stack : rejected) check(!task.test(stack) && !(Boolean)journalTest.invoke(objective, stack), "Native authored objective accepted a retired/unrelated item");
            out.addProperty("nativeDisplayChoices", "not exercised: actual ClientQuestFile must be read on the client thread");
            out.add("nativeCrafting", ParachutistCraftingProbe.run(server));
            check(objective.getUnits() == 0, "Predicate control changed journal progress");
            out.addProperty("ftbTask", task.getCodeString()); out.addProperty("journalId", quest.getId().toString());
            out.add(canopyChoices ? "acceptedEquipment" : "acceptedWingsuits", positives); out.addProperty("negativeCases", rejected.size());
            out.addProperty("selectorTag", expectedTag);
            out.addProperty("acceptedBackpackUpgrade", canopyChoices);
            out.addProperty("ftbLoadedTasks", file.getAllTasks().size()); out.addProperty("journalLoadedQuests", journal.getAllQuests().size());
            out.addProperty("progressWritten", false); out.addProperty("rewardsClaimed", false);
            out.addProperty("scope", "Original native loaded task, tag predicates and reward definitions with a fixture actor; display candidates only on a physical client. No connected acquisition, team progress, reward grant, GUI or saved-world migration acceptance.");
            out.addProperty("passed", true);
        } catch (Throwable failure) { failure.printStackTrace(); out.addProperty("passed", false); out.addProperty("error", failure.toString()); }
        return out;
    }
    private static void version(String id, String version) {
        check(ModList.get().getModContainerById(id).orElseThrow().getModInfo().getVersion().toString().equals(version), "Unexpected native quest provider: " + id);
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
