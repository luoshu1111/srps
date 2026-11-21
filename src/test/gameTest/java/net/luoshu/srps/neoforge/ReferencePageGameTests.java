package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.item.PathReferencePage;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("srps_ui")
@PrefixGameTestTemplate(false)
public final class ReferencePageGameTests {
    @GameTest(template="empty") public static void creativeTabListsItemsAndPresets(GameTestHelper h) {
        var level=h.getLevel();
        var access=level.registryAccess();
        var tab=BuiltInRegistries.CREATIVE_MODE_TAB.get(ResourceLocation.parse("srps:main"));
        var parameters=new CreativeModeTab.ItemDisplayParameters(level.enabledFeatures(),false,access);
        tab.buildContents(parameters);
        h.assertTrue(tab.getIconItem().is(SrpsBlocks.TELEPORT_ANCHOR.asItem()),"anchor_tab_icon");
        BuiltInRegistries.ITEM.holders().filter(item -> item.key().location().getNamespace().equals("srps"))
            .forEach(item -> h.assertTrue(tab.contains(item.value().getDefaultInstance()),"registered_item_in_tab"));
        var presets=access.registryOrThrow(PathReferencePreset.REGISTRY);
        var ids=new HashSet<ResourceLocation>();
        var player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"CreativePage"));
        for(var stack:tab.getDisplayItems()) {
            var page=stack.get(PathReferencePage.CONTENT);
            if(page==null)continue;
            var id=page.preset().id();
            h.assertTrue(ids.add(id) && page.preset().resolve(access)==presets.get(id),"one_page_per_preset");
            presets.get(id).uses.ifPresent(uses -> h.assertTrue(stack.getMaxDamage()==uses*page.wear(),"creative_page_uses"));
            h.assertTrue(stack.getHoverName().getString().equals(
                Texts.resolve(page.preset().titleKey(access))),"searchable_preset_title");
            var first=stack.copy();
            var second=stack.copy();
            first.inventoryTick(level,player,0,false);
            second.inventoryTick(level,player,1,false);
            h.assertTrue(!first.get(PathReferencePage.CONTENT).copy().equals(second.get(PathReferencePage.CONTENT).copy())
                && first.get(PathReferencePage.CONTENT).preset().equals(page.preset()),"independent_creative_copies");
        }
        h.assertTrue(ids.equals(presets.keySet()),"all_registered_presets_in_tab");
        h.succeed();
    }

    @GameTest(template="empty") public static void referenceSingleFileRegistration(GameTestHelper h) {
        var access=h.getLevel().registryAccess();
        var original=access.registryOrThrow(PathReferencePreset.REGISTRY).get(ResourceLocation.parse("srps_ui:second_wind"));
        var file=new com.google.gson.JsonObject();
        file.addProperty("name","example.reference.name");
        file.addProperty("description","example.reference.description");
        file.addProperty("vector",PathAbilityPresets.share(original.path,original.snapshot));
        var ops=com.mojang.serialization.JsonOps.INSTANCE;
        var preset=PathReferencePreset.CODEC.parse(ops,file).getOrThrow();
        h.assertTrue(preset.weight==1 && preset.path==original.path && preset.snapshot.equals(original.snapshot),"share_supplies_entire_vector");
        var synced=PathReferencePreset.CODEC.encodeStart(ops,preset).flatMap(encoded -> PathReferencePreset.CODEC.parse(ops,encoded)).getOrThrow();
        var ref=new PathReferencePreset.Reference(ResourceLocation.parse("example:archived"),synced);
        var restored=PathReferencePreset.Reference.CODEC.encodeStart(ops,ref).flatMap(encoded -> PathReferencePreset.Reference.CODEC.parse(ops,encoded)).getOrThrow();
        h.assertTrue(restored.titleKey(access).equals("example.reference.name")
            && restored.description(access).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents text
            && text.getKey().equals("example.reference.description"),"custom_translation_keys_survive_registry_and_archive");
        file.addProperty("name","example invalid");
        h.assertTrue(PathReferencePreset.CODEC.parse(ops,file).error().isPresent(),"invalid_translation_key_rejected");
        h.succeed();
    }

    @GameTest(template="empty") public static void referenceChestPool(GameTestHelper h) {
        var level=h.getLevel();
        var table=level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE,ResourceLocation.parse("minecraft:chests/simple_dungeon")));
        var params=new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN,Vec3.ZERO).create(LootContextParamSets.CHEST);
        var ids=new HashSet<ResourceLocation>();
        for(int seed=1;seed<=256;seed++)for(var stack:table.getRandomItems(params,seed))if(stack.is(PathReferencePage.ITEM)) {
            var page=stack.get(PathReferencePage.CONTENT);
            h.assertTrue(page!=null && page.preset().resolve(level.registryAccess())!=null,"resolved_at_chest_generation");
            ids.add(page.preset().id());
            var uses=page.preset().resolve(level.registryAccess()).uses;
            if(uses.isPresent())h.assertTrue(stack.getMaxDamage()==page.wear()*uses.get(),"chest_page_uses");
            else h.assertTrue(stack.getMaxDamage()>=Math.max(5,page.wear()*3) && stack.getMaxDamage()<=64,"legacy_page_durability");
            var restored=ItemStack.parse(level.registryAccess(),stack.save(level.registryAccess())).orElseThrow();
            h.assertTrue(ItemStack.matches(stack,restored),"item_round_trip");
        }
        h.assertTrue(ids.containsAll(List.of(ResourceLocation.parse("srps_ui:second_wind"),ResourceLocation.parse("srps_ui:return_stroke"))),"both_presets_in_vanilla_chest");
        h.succeed();
    }

    @GameTest(template="empty") public static void referenceShareAndDelayedFinalUse(GameTestHelper h) {
        var level=h.getLevel();
        var player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"ReferenceWait"));
        var path=SrpsPaths.ABUNDANCE;
        var graph=new PathAbilityDesign.Graph(List.of(new PathAbilityDesign.Node("wait",SrpsAbilityNodes.WAIT_TRIGGER,200,200),
            new PathAbilityDesign.Node("heal",SrpsAbilityNodes.HEAL,310,200)),List.of(
                new PathAbilityDesign.Edge("root.0","wait"),new PathAbilityDesign.Edge("wait","heal")));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));
        rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        var snapshot=new PathAbilityPresets.Snapshot(graph,rules);
        var file=new com.google.gson.JsonObject();
        file.addProperty("path",path.getSerializedName());
        file.addProperty("preset",PathAbilityPresets.share(path,snapshot));
        var preset=PathReferencePreset.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,file).getOrThrow();
        var ref=new PathReferencePreset.Reference(ResourceLocation.parse("srps_ui:second_wind"),preset);
        h.assertTrue(ref.resolve(level.registryAccess()).snapshot.equals(snapshot),"older_working_edition_remains_fixed");
        var stack=new ItemStack(PathReferencePage.ITEM.get());
        var page=new PathReferencePage.Inscription(ref,UUID.randomUUID(),preset.wear);
        stack.set(PathReferencePage.CONTENT,page);
        stack.setDamageValue(stack.getMaxDamage()-1);
        player.getInventory().setItem(17,stack);
        player.setHealth(8);
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        h.assertTrue(stack.isEmpty() && player.getHealth()==8,"last_charge_starts_wait");
        var state=player.getData(SrpsPathData.REFERENCE_STATES).get(page.copy());
        h.assertTrue(state!=null && state.hasPending(),"isolated_deferred_state");
        player.setData(SrpsPathData.ABILITY_SOURCES,PathAbilitySourceConfig.EMPTY.with(path,4,new PathAbilityRule(SrpsTriggers.HURT,List.of())));
        PathAbilitySources.clearRuntime(player,path);
        state.resume(net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards.time(player)+20);
        h.assertTrue(!state.hasPending() && player.getHealth()==9,"paid_effect_survives_breakage_and_editor_changes");
        h.succeed();
    }

    @GameTest(template="empty") public static void referenceLearnAndCarry(GameTestHelper h) {
        var level=h.getLevel();
        var player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"ReferenceTest"));
        var random=RandomSource.create(7263);
        var stack=ItemStack.EMPTY;
        for(int i=0;i<100;i++) {
            stack=PathReferencePage.roll(level.registryAccess(),random);
            if(stack.get(PathReferencePage.CONTENT).preset().id().getPath().equals("second_wind"))break;
        }
        var page=stack.get(PathReferencePage.CONTENT);
        var reference=page.preset();
        var path=reference.path();
        var current=reference.resolve(level.registryAccess());
        h.assertTrue(current!=null && !current.missing(PathNodeUnlocks.owned(player)).isEmpty(),"locked_nodes_reported");
        var editor=PathAbilityPresets.capture(player,path);
        player.setItemInHand(InteractionHand.OFF_HAND,stack);
        var key=reference.id().toString();
        for(int i=0;i<2;i++)stack.use(level,player,InteractionHand.OFF_HAND);
        h.assertTrue(PathAbilityPresets.names(player,path).equals(List.of(key)) && stack.getDamageValue()==0,"idempotent_learning");
        var stale=new PathReferencePreset.Reference(reference.id(),path,new PathAbilityPresets.Stored("{}"));
        h.assertTrue(stale.resolve(level.registryAccess())==current,"stable_id_recovers_changed_node_schema");
        var archived=new PathReferencePreset.Reference(ResourceLocation.parse("test:removed"),path,reference.backup());
        h.assertTrue(archived.resolve(level.registryAccess()).snapshot.equals(current.snapshot),"removed_pack_preserves_snapshot");
        player.setHealth(10);
        PathAbilityExecution.trigger(player,SrpsTriggers.HURT,null,1);
        h.assertTrue(stack.getDamageValue()==0,"unmatched_trigger_preserves_durability");
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        h.assertTrue(player.getHealth()==11 && stack.getDamageValue()==page.wear(),"carried_page_executes_without_unlocks_or_interface");
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        h.assertTrue(stack.getDamageValue()==page.wear(),"cooldown_preserves_durability");
        h.assertTrue(editor.equals(PathAbilityPresets.capture(player,path)),"editor_is_untouched");
        PathData.set(player,PathData.get(player).withSelection(PathData.get(player).selection().unlock(path)));
        PathData.setLevel(player,path,20);
        boolean rejected=false;
        try {PathAbilityPresets.delete(player,path,key);}catch(IllegalArgumentException expected) {rejected=true;}
        h.assertTrue(rejected && PathAbilityPresets.prepare(player,path,key).snapshot().equals(current.snapshot),"protected_from_server_side_deletion");
        player.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        player.getInventory().setItem(12,stack);
        stack.setDamageValue(stack.getMaxDamage()-1);
        player.getData(SrpsPathData.REFERENCE_STATES).clear();
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        h.assertTrue(stack.isEmpty() && player.getHealth()==12 && PathAbilityPresets.names(player,path).contains(key),"final_activation_from_inventory_preserves_collection");
        h.succeed();
    }
}
