package net.luoshu.srps.neoforge;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerMenu;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import java.util.*;
import java.util.function.Consumer;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.progression.PathLeveling;
import net.luoshu.srps.neoforge.system.path.general.command.PathCommands;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.ui.ability.PathAbilityMenu;
import net.luoshu.srps.neoforge.ui.overview.*;
import net.luoshu.srps.neoforge.ui.tree.PathSkillTreeMenu;
import net.minecraft.gametest.framework.*;
import net.minecraft.commands.CommandSource;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.MenuProvider;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;
import com.lowdragmc.lowdraglib2.gui.sync.SyncValue;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEventListener;
import net.luoshu.srps.neoforge.ui.energy.ImaginaryEnergyMenu;

@GameTestHolder("srps_ui")
@PrefixGameTestTemplate(false)
public final class LocalizationMenuGameTests {
    @GameTest(template="empty")
    public static void cumulativeTierHold(GameTestHelper helper) {
        var player=new FakePlayer(helper.getLevel(),new GameProfile(UUID.randomUUID(),"TierTest"));
        player.containerMenu=new net.minecraft.world.inventory.HopperMenu(1,player.getInventory());
        var path=net.luoshu.srps.neoforge.registry.SrpsPaths.TRAILBLAZE;
        PathData.set(player,PathData.get(player).withSelection(PathData.get(player).selection().unlock(path)));
        PathData.setLevel(player,path,20);
        PathData.setPathExp(player,path,500);
        var kind=net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.CONSTANT;
        var plan=PathNodeUnlocks.plan(kind);
        var target=plan.branches().getLast();
        var selection=PathNodeUnlocks.Selection.tier(plan,target);
        var chain=selection.branches();
        var initial=Set.of(plan.branches().getFirst().id(),chain.get(1).id());
        player.setData(net.luoshu.srps.neoforge.registry.SrpsPathData.NODE_UNLOCKS,initial);
        int price=chain.stream().filter(branch -> !initial.contains(branch.id())).mapToInt(PathNodeUnlocks.Branch::price).sum();
        PathTierPurchases.begin(player,path,selection,"cancel");
        helper.runAtTickTime(3,() -> PathTierPurchases.cancel(player,"cancel"));
        helper.runAtTickTime(5,() -> PathTierPurchases.begin(player,path,selection,"timeout"));
        helper.runAtTickTime(15,() -> {
            PathTierPurchases.tick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
            helper.assertTrue(PathTierPurchases.progress(player,selection)==0,"missed_heartbeat_cancels");
            PathTierPurchases.begin(player,path,selection,"finish");
            PathTierPurchases.cancel(player,"cancel");
        });
        for(int tick=16;tick<=46;tick++) {
            final int time=tick;
            helper.runAtTickTime(time,() -> {
                if(time%4==0)PathTierPurchases.heartbeat(player,"finish");
                PathTierPurchases.tick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
                if(time<45)helper.assertTrue(PathData.getPathExp(player,path)==500 && initial.equals(PathNodeUnlocks.owned(player)),"no_charge_before_completion");
                if(time==46) {
                    var expected=new HashSet<>(initial);
                    chain.forEach(branch -> expected.add(branch.id()));
                    helper.assertTrue(PathData.getPathExp(player,path)==500-price && expected.equals(PathNodeUnlocks.owned(player)),"one_charge_at_level_20");
                    helper.succeed();
                }
            });
        }
    }
    @GameTest(template="empty")
    public static void cumulativeLevelHold(GameTestHelper helper) {
        var player=new FakePlayer(helper.getLevel(),new GameProfile(UUID.randomUUID(),"LevelTest"));
        player.containerMenu=new net.minecraft.world.inventory.HopperMenu(1,player.getInventory());
        var path=net.luoshu.srps.neoforge.registry.SrpsPaths.TRAILBLAZE;
        PathData.set(player,PathData.get(player).withSelection(PathData.get(player).selection().unlock(path)));
        PathData.setLevel(player,path,10);
        var target=new PathLeveling.Target(15);
        PathData.setPathExp(player,path,125);
        PathTierPurchases.begin(player,path,target,"first");
        helper.runAtTickTime(2,() -> {
            PathData.setPathExp(player,path,124.5);
            PathTierPurchases.tick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
            helper.assertTrue(!target.available(player,path) && PathTierPurchases.progress(player,target)==0,"insufficient_total_cancels");
            helper.assertTrue(PathData.getLevel(player,path)==10 && PathData.getPathExp(player,path)==124.5,"no_partial_level_purchase");
            PathData.setPathExp(player,path,125);
            PathTierPurchases.begin(player,path,target,"finish");
        });
        for(int tick=3;tick<=33;tick++) {
            final int time=tick;
            helper.runAtTickTime(time,() -> {
                if(time%4==0)PathTierPurchases.heartbeat(player,"finish");
                PathTierPurchases.tick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
                if(time<32)helper.assertTrue(PathData.getLevel(player,path)==10 && PathData.getPathExp(player,path)==125,"no_early_upgrade");
                if(time==33) {
                    helper.assertTrue(PathData.getLevel(player,path)==15 && PathData.getPathExp(player,path)==0,"target_level_exact_cost");
                    helper.assertTrue(!target.available(player,path),"reached_level_cannot_repeat");
                    helper.succeed();
                }
            });
        }
    }
    @GameTest(template="empty")
    public static void firstWireShortcut(GameTestHelper helper) throws ReflectiveOperationException {
        var player=new FakePlayer(helper.getLevel(),new GameProfile(UUID.randomUUID(),"FirstWire"));
        var path=net.luoshu.srps.neoforge.registry.SrpsPaths.TRAILBLAZE;
        PathData.set(player,PathData.get(player).withSelection(PathData.get(player).selection().unlock(path)));
        var locked=PathAbilityMenu.create(player,path).ui.rootElement;
        helper.assertTrue(!locked.select("#ability-add-node").findFirst().orElseThrow().isActive(),"add_requires_interface");

        PathData.setLevel(player,path,20);
        var menu=PathAbilityMenu.create(player,path).ui.rootElement;
        var canvas=(net.luoshu.srps.neoforge.ui.ability.PathAbilityCanvas)menu.select("#ability-canvas").findFirst().orElseThrow();
        var guide=menu.select("#first-wire-guide").findFirst().orElseThrow();
        var field=UIElement.class.getDeclaredField("syncValues");
        field.setAccessible(true);
        var guideVisibility=((SyncValue<?>)((List<?>)field.get(guide)).getFirst()).valueProvider;
        helper.assertTrue(Boolean.FALSE.equals(guideVisibility.get()),"no_guide_before_first_node_unlock");
        helper.assertTrue(menu.select("#ability-add-node").findFirst().orElseThrow().isActive(),"unlocked_add_active");
        canvas.openNodePalette();
        helper.assertTrue(displayed(menu.select("#ability-link-editor").findFirst().orElseThrow()),"add_opens_trigger_first");
        helper.assertTrue(!displayed(menu.select("#ability-node-palette").findFirst().orElseThrow()),"palette_waits_for_trigger");

        var trigger=net.luoshu.srps.neoforge.registry.SrpsTriggers.HIT;
        var apply=menu.select("#ability-link-confirm").findFirst().orElseThrow();
        helper.assertTrue(!apply.isActive(),"apply_waits_for_trigger");
        var click=UIEvent.create(UIEvents.MOUSE_DOWN);
        click.target=menu.select("#ability-trigger-"+trigger.elementId()).findFirst().orElseThrow();
        var onClick=Button.class.getDeclaredField("onClick");
        onClick.setAccessible(true);
        ((UIEventListener)onClick.get(click.target)).handleEvent(click);
        helper.assertTrue(apply.isActive(),"selecting_trigger_enables_apply");
        PathAbilitySources.configureRule(player,path,0,new PathAbilityRule(trigger,List.of()));
        canvas.openNodePalette();
        var kind=net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.CONSTANT;
        var node=menu.select("#graph-add-"+kind.elementId()).findFirst().orElseThrow();
        helper.assertTrue(displayed(menu.select("#ability-node-palette").findFirst().orElseThrow())
            && !displayed(menu.select("#ability-link-editor").findFirst().orElseThrow())
            && !displayed(menu.select("#graph-category-judgment").findFirst().orElseThrow())
            && !displayed(node),"configured_trigger_skips_conditions_and_respects_unlocks");

        var plan=PathNodeUnlocks.plan(kind);
        player.setData(net.luoshu.srps.neoforge.registry.SrpsPathData.NODE_UNLOCKS,Set.of(plan.branches().getFirst().id()));
        canvas.openNodePalette();
        canvas.openNodePalette();
        helper.assertTrue(Boolean.TRUE.equals(guideVisibility.get()),"guide_after_first_node_unlock");
        helper.assertTrue(displayed(node) && node.isActive(),"unlocked_first_node_available");
        PathAbilityCircuits.place(player,path,PathAbilityDesign.rootId(0),plan.initial().relocated("first",270,35));
        helper.assertTrue(PathAbilityCircuits.graph(player,path).edges().contains(new PathAbilityDesign.Edge("root.0","first")),
            "first_node_connected_to_configured_interface");
        helper.assertTrue(Boolean.FALSE.equals(guideVisibility.get()),"first_wire_completes_guide");
        helper.succeed();
    }

    private static boolean displayed(UIElement element) {
        return element.getStyleBag().computeCandidate(com.lowdragmc.lowdraglib2.gui.ui.layout.LayoutProperties.DISPLAY)
            !=dev.vfyjxf.taffy.style.TaffyDisplay.NONE;
    }

    @GameTest(template = "empty")
    public static void commandAndMenus(GameTestHelper helper) throws Exception {
        var player=new FakePlayer(helper.getLevel(),new GameProfile(UUID.randomUUID(),"LocalizationTest")) {
            @Override public OptionalInt openMenu(MenuProvider provider,Consumer<RegistryFriendlyByteBuf> writer) {
                if(provider==null)return OptionalInt.empty();
                containerMenu=provider.createMenu(1,getInventory(),this);
                var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),registryAccess());
                try {
                    provider.writeClientSideData(containerMenu,buffer);
                    if(writer!=null)writer.accept(buffer);
                } finally {buffer.release();}
                return OptionalInt.of(1);
            }
        };
        var dispatcher=helper.getLevel().getServer().getCommands().getDispatcher();
        var messages=new ArrayList<Component>();
        var source=player.createCommandSourceStack().withSource(new CommandSource() {
            @Override public void sendSystemMessage(Component message) {messages.add(message);}
            @Override public boolean acceptsSuccess() {return true;}
            @Override public boolean acceptsFailure() {return true;}
            @Override public boolean shouldInformAdmins() {return false;}
        });
        helper.assertTrue(dispatcher.execute(PathCommands.OPEN_UI,source)==1,"open_command_result");
        helper.assertTrue(messages.isEmpty(),"open_command_no_chat_feedback");
        verifyMenu(helper,player,"paths-shell");
        var overview=((ModularUIContainerMenu)player.containerMenu).getModularUI();
        helper.assertTrue(overview.getElementById("main-navigation-energy")!=null,"overview_energy_navigation");
        helper.assertTrue(overview.getElementById("paths-shell").select("#main-navigation-toggle").findAny().isPresent(),"navigation_inside_page");
        helper.assertTrue(!overview.getElementById("main-navigation-choices").isVisible(),"navigation_starts_collapsed");
        ImaginaryEnergyMenu.open(player);
        verifyMenu(helper,player,"imaginary-energy-shell");
        var energy=((ModularUIContainerMenu)player.containerMenu).getModularUI();
        helper.assertTrue(energy.getElementById("main-navigation-paths")!=null,"energy_return_navigation");
        helper.assertTrue(energy.getElementById("imaginary-energy-shell").select("#main-navigation-toggle").findAny().isPresent(),"energy_navigation_inside_page");
        helper.assertTrue(!energy.getElementById("main-navigation-choices").isVisible(),"energy_navigation_starts_collapsed");
        helper.assertTrue(energy.getElementById("energy-release-chart")!=null,"energy_radar_present");
        helper.assertTrue(energy.getElementById("ability-preset-more") instanceof Button
            && energy.getElementById("ability-preset-dialog") instanceof Dialog, "energy_preset_controls");
        helper.assertTrue(energy.getElementById("energy-path-open")!=null,"energy_path_editor_entry");
        helper.assertTrue(energy.getElementById("energy-frame-relative") instanceof com.lowdragmc.lowdraglib2.gui.ui.elements.Button button
            && button.hasClass("path-icon-action") && !button.isDisplayed(), "launch_frame_only_in_drawing_board");
        for (var axis : net.luoshu.srps.neoforge.system.skill.EnergyReleaseSettings.Axis.values())
            helper.assertTrue(energy.getElementById("energy-release-"+axis.id) instanceof Slider.Horizontal,"energy_parameter_slider");
        helper.assertTrue(energy.getElementById("main-navigation-energy").hasClass("selected-navigation-tab"),"energy_tab_selected");
        PathMenu.open(player);
        verifyMenu(helper,player,"paths-shell");
        helper.assertTrue(dispatcher.execute(PathCommands.OPEN_UI,source)==1,"reopen_defaults_to_paths");
        helper.assertTrue(messages.isEmpty(),"reopen_command_no_chat_feedback");
        verifyMenu(helper,player,"paths-shell");
        helper.assertTrue(dispatcher.execute("srps get",source)==1,"get_command_result");
        helper.assertTrue(!messages.isEmpty(),"get_command_keeps_feedback");
        var original=player.registryAccess().registryOrThrow(PathReferencePreset.REGISTRY).get(ResourceLocation.parse("srps_ui:second_wind"));
        var reprint=new PathReferencePreset.Reference(ResourceLocation.parse("test:healing_note"),original);
        PathAbilityPresets.learn(player,reprint);
        for(var path:PathType.enabledValues()) {
            helper.assertTrue(dispatcher.execute(PathCommands.OPEN_UI+" "+path.getSerializedName(),source)==1,"targeted_path_command");
            verifyMenu(helper,player,"paths-shell");
            helper.assertTrue(((ModularUIContainerMenu)player.containerMenu).getModularUI()
                .getElementById("path-page-"+path.elementId())!=null,"targeted_path_destination");
            var state=PathData.get(player);
            PathData.set(player,state.withSelection(state.selection().unlock(path)));
            for(int level:new int[]{1,20,100}) {
                PathData.setLevel(player,path,level);
                PathMenu.open(player,path);
                verifyMenu(helper,player,"paths-shell");
                PathSkillTreeMenu.open(player,path);
                verifyMenu(helper,player,"skill-tree-shell");
                if(level==100 && PathAbilitySources.supported(path))
                    PathAbilityPresets.store(player,path,"options",PathAbilityPresets.capture(player,path));
                PathAbilityMenu.open(player,path);
                verifyMenu(helper,player,"ability-shell");
                if(level==100 && PathAbilitySources.supported(path))verifyPresetName(helper,player,path==reprint.path());
                var snapshot=PathPreviewSnapshot.capture(player,path,false);
                if(snapshot.contains("next")) {
                    var text=Component.Serializer.fromJson(snapshot.getString("next"),player.registryAccess());
                    helper.assertTrue(text!=null && !text.getString().contains("srps."),"preview_component");
                }
            }
        }
        messages.clear();
        helper.assertTrue(dispatcher.execute("srps node_demo",source)==1,"node_demo_command_result");
        verifyMenu(helper,player,"ability-shell");
        helper.assertTrue(messages.isEmpty(),"node_demo_no_chat_feedback");
        player.closeContainer();
        helper.succeed();
    }

    private static void verifyMenu(GameTestHelper helper,FakePlayer player,String id) {
        helper.assertTrue(player.containerMenu instanceof ModularUIContainerMenu,"menu_created:"+id);
        var menu=(ModularUIContainerMenu)player.containerMenu;
        var ui=menu.getModularUI();
        helper.assertTrue(ui.getElementById(id)!=null,"menu_root:"+id);
        var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),player.registryAccess());
        try {
            ui.syncManager.writeInitialData(buffer);
            helper.assertTrue(buffer.readableBytes()>1,"menu_initial_sync:"+id);
        } finally {buffer.release();}
    }

    @SuppressWarnings("unchecked")
    private static void verifyPresetName(GameTestHelper helper,FakePlayer player,boolean hasReprint) throws ReflectiveOperationException {
        var ui=((ModularUIContainerMenu)player.containerMenu).getModularUI();
        var list=ui.getElementById("ability-preset-list");
        var field=UIElement.class.getDeclaredField("syncValues");
        field.setAccessible(true);
        var values=(List<SyncValue<?>>)field.get(list);
        var names=(ListTag)values.getFirst().getValue();
        helper.assertTrue(names.size()==(hasReprint?2:1)
            && names.getCompound(0).getString("id").equals("options") && !names.getCompound(0).contains("name"),"preset_name_sync_literal");
        if(hasReprint)helper.assertTrue(names.getCompound(1).getString("id").equals("test:healing_note")
            && names.getCompound(1).getString("name").equals("reference_preset.srps.second_wind"),"archived_preset_translation_key_synced");
        var selector=(Selector<String>)ui.getElementById("ability-preset-selector");
        selector.setCandidates(List.of("options"));
        selector.setSelected("options",false);
        var label=(Label)selector.preview.getChildren().getFirst();
        helper.assertTrue(label.getText().equals(Component.literal("options")),"preset_name_display_literal");
    }

    @GameTest(template = "empty")
    public static void componentRoundTrip(GameTestHelper helper) {
        for(var text:List.of(Component.empty(),Texts.component(""),
            Texts.component("srps.ability_node_tooltip.text_7",25),
            Texts.message(Texts.error("srps.ability_node_tooltip.text_6","srps.parameter.number")),
            Component.literal("options"))) {
            var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),helper.getLevel().registryAccess());
            try {
                ComponentSerialization.STREAM_CODEC.encode(buffer,text);
                var decoded=ComponentSerialization.STREAM_CODEC.decode(buffer);
                helper.assertTrue(decoded.equals(text),"component_stream_round_trip");
                helper.assertTrue(!buffer.isReadable(),"component_stream_consumed");
                var json=Component.Serializer.toJson(text,helper.getLevel().registryAccess());
                var restored=Component.Serializer.fromJson(json,helper.getLevel().registryAccess());
                helper.assertTrue(restored!=null && text.getString().equals(restored.getString()),"component_json_text:"+json);
                helper.assertTrue(json.equals(Component.Serializer.toJson(restored,helper.getLevel().registryAccess())),"component_json_structure:"+json);
            } finally {buffer.release();}
        }
        helper.succeed();
    }
}
