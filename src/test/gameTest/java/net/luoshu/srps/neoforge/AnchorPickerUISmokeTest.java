package net.luoshu.srps.neoforge;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import java.util.*;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.content.TeleportNode;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.trailblaze.TeleportAnchors;
import net.luoshu.srps.neoforge.ui.ability.PathAbilityMenu;
import net.minecraft.client.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import static net.luoshu.srps.neoforge.UiTestInteractions.*;

@EventBusSubscriber(modid="srps", value=Dist.CLIENT)
public final class AnchorPickerUISmokeTest {
    private static int stage,ticks;
    private static volatile boolean saved;
    private static volatile int targetId = -1;
    private static volatile Vec3 anchorLanding;
    private static final String ANCHOR = "teleport-anchor-probe";

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("srps.anchorPickerSmoke")) return;
        var mc = Minecraft.getInstance();
        mc.options.pauseOnLostFocus = false;
        if (++ticks > 1000) throw new AssertionError("anchor_ui_timeout_"+stage);
        var server = mc.getSingleplayerServer();
        if (mc.player==null || server==null || ticks<(stage==0?80:16)) return;
        var playerId = mc.player.getUUID();
        var path = SrpsPaths.TRAILBLAZE;
        if (stage==0) {
            server.execute(() -> {
                var player = server.getPlayerList().getPlayer(playerId);
                PathRewards.unlock(player,path);
                PathData.setLevel(player,path,100);
                MainPathManager.select(player,path);
                TeleportGameTests.unlockNodes(player,SrpsAbilityNodes.TELEPORT);
                player.getInventory().setItem(4,new ItemStack(SrpsBlocks.TELEPORT_ANCHOR.get()));
                player.getInventory().setItem(7,new ItemStack(SrpsBlocks.TELEPORT_ANCHOR.get()));
                var node = new PathAbilityDesign.Node("probe",SrpsAbilityNodes.TELEPORT,300,50);
                PathAbilityCircuits.applyPreset(player,path,new PathAbilityDesign.Graph(List.of(node),List.of()),
                    Collections.nCopies(5,new PathAbilityRule(SrpsTriggers.HIT,List.of())));
                PathAbilityMenu.open(player,path);
            });
        } else if (stage==18 || stage==19) {
            var target = mc.level.getEntity(targetId);
            if (target==null) return;
            if (stage==18) {
                mc.gameMode.attack(mc.player,target);
            } else {
                if (target.position().distanceToSqr(anchorLanding)>0.04) return;
                System.out.println("anchor_picker_hit_sent_target_to_bound_drop_client_confirmed");
                mc.stop();
            }
        } else {
            if (!(mc.screen instanceof ModularUIContainerScreen screen)) return;
            var ui = screen.getMenu().getModularUI();
            switch(stage) {
                case 1 -> click(screen,"graph-toggle-probe");
                case 2 -> {
                    var anchor = element(screen,ANCHOR);
                    var siblings = anchor.getParent().getChildren();
                    if (siblings.indexOf(anchor)!=siblings.indexOf(element(screen,"teleport-input"))+1)
                        throw new AssertionError("anchor_option_order");
                    Screenshot.grab(mc.gameDirectory,"anchor-options.png",mc.getMainRenderTarget(),m -> {});
                    click(screen,ANCHOR);
                }
                case 3 -> {
                    if (ui.select("#anchor-slot-7").findAny().isEmpty()) return;
                    var row = element(screen,"anchor-slot-7");
                    var point = center(screen,row);
                    hover(screen,point);
                    var hit = ui.getLastHoveredElement();
                    Screenshot.grab(mc.gameDirectory,"anchor-inventory.png",mc.getMainRenderTarget(),m -> {});
                    if (hit!=row && (hit==null || !row.isAncestorOf(hit)))
                        throw new AssertionError("anchor_row_hit_"+row.getSizeWidth()+"x"+row.getSizeHeight()+"_"+point+"_"+(hit==null?"none":hit.getId()+hit.getClasses()));
                    click(screen,"anchor-slot-7");
                }
                case 4 -> {
                    if (!element(screen,"anchor-slot-7").hasClass("selected-rule")) throw new AssertionError("anchor_selection");
                    Screenshot.grab(mc.gameDirectory,"anchor-picker.png",mc.getMainRenderTarget(),m -> {});
                    click(screen,"anchor-bind");
                }
                case 5 -> {
                    if (ui.select("#anchor-binding-dialog").findAny().isPresent()) return;
                    if (!element(screen,ANCHOR).hasClass("selected-rule")) throw new AssertionError("anchor_draft_selection");
                    click(screen,"graph-setting-confirm-probe");
                }
                case 6 -> {
                    var definition = (TeleportNode)SrpsAbilityNodes.TELEPORT.definition();
                    if (definition.parameters(PathAbilityCircuits.graph(mc.player,path).nodes().getFirst()).anchor().isEmpty()) return;
                    server.execute(() -> {
                        var player = server.getPlayerList().getPlayer(playerId);
                        var id = player.getInventory().getItem(7).get(TeleportAnchors.ID);
                        saved = id!=null && !player.getInventory().getItem(4).has(TeleportAnchors.ID)
                            && definition.parameters(PathAbilityCircuits.graph(player,path).nodes().getFirst()).anchor().equals(Optional.of(id));
                        PathAbilityMenu.open(player,path);
                    });
                }
                case 7 -> {
                    if (!saved) throw new AssertionError("anchor_server_save");
                    click(screen,"graph-toggle-probe");
                }
                case 8 -> click(screen,ANCHOR);
                case 9 -> {
                    if (ui.select("#anchor-slot-7").findAny().isEmpty()) return;
                    if (!element(screen,"anchor-slot-7").hasClass("selected-rule")) throw new AssertionError("anchor_reopen");
                    click(screen,"anchor-cancel");
                }
                case 10 -> {
                    if (ui.select("#anchor-binding-dialog").findAny().isPresent()) throw new AssertionError("anchor_cancel");
                    click(screen,"ability-add-node");
                }
                case 11 -> click(screen,"graph-add-"+SrpsAbilityNodes.TELEPORT.elementId());
                case 12 -> click(screen,"ability-canvas");
                case 13 -> {
                    var settings = element(screen,"graph-connection-setting");
                    var buttons = settings.select(".graph-setting-choice").toList();
                    if (!buttons.get(0).getId().equals("teleport-input") || !buttons.get(1).getId().startsWith("teleport-anchor-"))
                        throw new AssertionError("anchor_placement_option_order");
                    Screenshot.grab(mc.gameDirectory,"anchor-placement-options.png",mc.getMainRenderTarget(),m -> {});
                    click(screen,buttons.get(1).getId());
                }
                case 14 -> {
                    if (ui.select("#anchor-slot-4").findAny().isEmpty()) return;
                    click(screen,"anchor-slot-4");
                }
                case 15 -> click(screen,"anchor-bind");
                case 16 -> {
                    if (ui.select("#anchor-binding-dialog").findAny().isPresent()) return;
                    click(screen,"graph-connection-confirm");
                }
                case 17 -> {
                    var graph = PathAbilityCircuits.graph(mc.player,path);
                    if (graph.nodes().size()!=2) return;
                    var definition = (TeleportNode)SrpsAbilityNodes.TELEPORT.definition();
                    var ids = graph.nodes().stream().map(node -> definition.parameters(node).anchor().orElseThrow()).distinct().count();
                    if (ids!=2 || graph.edges().size()!=1) throw new AssertionError("anchor_placement_save");
                    System.out.println("anchor_picker_ui_passed_order_select_bind_save_reopen_cancel_and_placement");
                    mc.player.closeContainer();
                    server.execute(() -> {
                        var player=server.getPlayerList().getPlayer(playerId);
                        var level=player.serverLevel();
                        var drop=player.drop(player.getInventory().removeItemNoUpdate(4),false);
                        anchorLanding=player.position().add(7,1,0);
                        drop.setNoGravity(true);
                        drop.setDeltaMovement(Vec3.ZERO);
                        drop.setPos(anchorLanding);
                        var target=EntityType.PIG.create(level);
                        target.setNoAi(true);
                        target.setNoGravity(true);
                        target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
                        target.setPos(player.position().add(1.5,0,0));
                        level.addFreshEntity(target);
                        targetId=target.getId();
                    });
                }
            }
        }
        System.out.println("anchor_picker_ui_stage_"+stage);
        stage++;
        ticks=0;
    }
}
