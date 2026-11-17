package net.luoshu.srps.neoforge.ui.overview;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import net.luoshu.srps.neoforge.client.ui.*;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.data.*;
import net.luoshu.srps.neoforge.system.path.general.progression.*;
import net.luoshu.srps.neoforge.ui.common.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public final class PathDetailActions {
    private PathDetailActions() {}
    static final class Confirmation {
        PathType previous;
        boolean emptyPrimary;
        long holdStarted;
        boolean confirm(PathSelection selection) {
            var expected=previous;boolean empty=emptyPrimary;previous=null;emptyPrimary=false;
            return empty?selection.primary().isEmpty():expected!=null && selection.primary().filter(expected::equals).isPresent();
        }
        void startHold(long now) {if(holdStarted==0)holdStarted=now;}
        void cancelHold() {holdStarted=0;}
        boolean finishHold(long now) {
            long started=holdStarted;holdStarted=0;
            return started!=0 && now-started>=3_000_000_000L;
        }
    }
    public static UIElement create(Player player,PathType path,UIElement root,Component[] message) {
        var tools=new UIElement().addClass("path-detail-tools").addClass("tooltip-icon-list");
        var upgrade=PathUiSupport.action(player,"srps.path_detail_actions.text_14",server -> {
            if(!PathData.get(server).selection().unlocked().contains(path))throw Texts.error("srps.path_selection.text_2");
            PathLeveling.upgrade(server,path);
        },message);
        upgrade.setId("path-upgrade");upgrade.addClass("path-icon-action").addClass("path-upgrade-action");upgrade.removeChild(upgrade.text);
        var upgradeInfo=new BindableValue<Component>(Component.empty());upgradeInfo.setDisplay(false);
        upgradeInfo.registerValueListener(value -> upgrade.style(s -> s.tooltips(Texts.component("srps.path_detail_actions.text_14"),Texts.component(value))));
        upgradeInfo.bind(DataBindingBuilder.componentS2C(() -> PathData.getLevel(player,path)>=100?Texts.component("srps.path_detail_actions.text_13"):
            Texts.component("srps.path_detail_actions.text_12", PathLeveling.nextCost(PathData.getLevel(player,path)))).build());
        PathUiSupport.enabled(tools,upgrade,() -> PathData.get(player).selection().unlocked().contains(path) && PathData.getLevel(player,path)<100
            && PathData.getPathExp(player,path)>=PathLeveling.nextCost(PathData.getLevel(player,path)));
        var slot=new UIElement().addClass("path-primary-slot");
        var select=new Button().setText("");select.setId("path-select");select.addClass("path-icon-action");select.removeChild(select.text);
        var abandon=new Button().setText("");abandon.setId("path-abandon");abandon.addClass("path-icon-action").addClass("danger-action");abandon.removeChild(abandon.text);
        select.style(s -> s.tooltips(Texts.component("srps.path_detail_actions.text_11")));
        abandon.style(s -> s.tooltips(Texts.component("srps.path_detail_actions.text_10"),Texts.component("srps.path_detail_actions.text_9"),Texts.component("srps.path_detail_actions.text_8")));
        select.setActive(false);abandon.setActive(false);abandon.setDisplay(false);
        slot.addChildren(select,abandon);
        var back=PathUiSupport.action(player,"srps.path_detail_actions.text_7",PathMenu::open,message);back.setId("path-back");back.addClass("path-icon-action").addClass("path-return-action");back.removeChild(back.text);
        back.style(s -> s.tooltips(Texts.component("srps.path_detail_actions.text_7")));
        tools.addChildren(upgrade,upgradeInfo,new UIElement().addClass("path-action-divider"),slot,new UIElement().addClass("path-detail-spacer"),back);
        var dialog=new Dialog() {
            @Override public void close() {setDisplay(false);if(player.level().isClientSide())tools.sendMessage("path.cancel");}
        };
        dialog.setId("path-switch-dialog");dialog.addClass("path-confirm-dialog").addClass("danger-dialog");
        dialog.setTitle(Texts.format("srps.path_detail_actions.text_6"));dialog.setAutoClose(true).setClickOutsideClose(false);dialog.setDisplay(false);
        dialog.style(s -> s.zIndex(PathUiLayers.PRESETS));dialog.buttonContainer.setDisplay(false);
        dialog.overlay.layout(l -> l.width(240).maxWidthPercent(94));
        var warning=new Label();warning.addClass("path-confirm-copy");warning.textStyle(s -> s.adaptiveHeight(true));
        var confirm=new Button().setText(Texts.component("srps.path_detail_actions.text_5"));confirm.setId("path-switch-confirm");confirm.addClass("danger-action");
        var cancel=new Button().setText(Texts.component("srps.path_ability_canvas.text_18"));cancel.setId("path-switch-cancel");
        confirm.setOnClick(e -> {if(e.button==0) {tools.sendMessage("path.confirm");dialog.setDisplay(false);}});
        cancel.setOnClick(e -> {if(e.button==0)dialog.close();});
        dialog.contentContainer.addChildren(warning,new UIElement().addClass("path-confirm-actions").addChildren(cancel,confirm));
        root.addChild(dialog);
        var confirmation=new Confirmation();long[] clientStart={0};boolean[] pressing={false};int[] gesture={0};
        Runnable cancelHold=() -> {
            if(!pressing[0])return;
            pressing[0]=false;clientStart[0]=0;tools.sendMessage("path.hold.cancel");
        };
        select.setOnClick(e -> {if(e.button==0)tools.sendMessage("path.select");});
        abandon.setOnClick(e -> {
            if(e.button!=0 || pressing[0])return;
            pressing[0]=true;clientStart[0]=0;
            var request=new CompoundTag();request.putInt("gesture",++gesture[0]);tools.sendMessage("path.hold.start",request);
        });
        abandon.addEventListener(UIEvents.MOUSE_UP,e -> cancelHold.run());
        abandon.addEventListener(UIEvents.MOUSE_LEAVE,e -> cancelHold.run());
        var state=new BindableValue<Integer>(0);state.setDisplay(false);
        state.registerValueListener(value -> {
            select.setDisplay(value!=2);select.setActive(value==1);
            abandon.setDisplay(value==2);abandon.setActive(value==2);
            if(player.level().isClientSide()) {cancelHold.run();dialog.setDisplay(false);}
        });
        state.bind(DataBindingBuilder.intValS2C(() -> PathData.get(player).selection().primary().filter(path::equals).isPresent()?2:
            PathData.get(player).selection().unlocked().contains(path)?1:0).build());tools.addChild(state);
        tools.onMessage("path.select",tag -> {
            if(!(player instanceof ServerPlayer server) || !available(server))return;
            confirmation.previous=null;confirmation.emptyPrimary=false;
            if(!PathData.get(server).selection().unlocked().contains(path)) {message[0]=Texts.component("srps.path_selection.text_2");return;}
            var primary=PathData.get(server).selection().primary();
            if(primary.filter(path::equals).isPresent())return;
            if(primary.isEmpty() && !tag.getBoolean("confirm")) {MainPathManager.select(server,path);message[0]=Texts.component("srps.path_detail_actions.text_2");return;}
            confirmation.previous=primary.orElse(null);confirmation.emptyPrimary=primary.isEmpty();
            var response=new CompoundTag();primary.ifPresent(value -> response.putString("previous",value.displayName()));
            tools.sendMessage("path.warning",response);
        });
        tools.onMessage("path.warning",tag -> {
            if(!player.level().isClientSide())return;
            warning.setText(tag.contains("previous")?Texts.component("srps.path_detail_actions.text_4", tag.getString("previous"), path.displayName())
                :Texts.component("srps.inactive_path.confirm",path.displayName()));
            if(root.getModularUI()!=null)root.getModularUI().select("#ability-node-tooltip").forEach(tooltip -> tooltip.setDisplay(false));
            dialog.setDisplay(true);dialog.focus();
        });
        tools.onMessage("path.cancel",tag -> {if(player instanceof ServerPlayer) {confirmation.previous=null;confirmation.emptyPrimary=false;}});
        tools.onMessage("path.confirm",tag -> {
            if(!(player instanceof ServerPlayer server) || !available(server))return;
            if(!confirmation.confirm(PathData.get(server).selection())) {message[0]=Texts.component("srps.path_detail_actions.text_3");return;}
            try {MainPathManager.select(server,path);message[0]=Texts.component("srps.path_detail_actions.text_2");}
            catch(IllegalArgumentException error) {message[0]=Texts.component(Texts.message(error));}
        });
        tools.onMessage("path.hold.start",tag -> {
            if(!(player instanceof ServerPlayer server) || !available(server) || !PathData.get(server).selection().primary().filter(path::equals).isPresent())return;
            confirmation.startHold(System.nanoTime());
            tools.sendMessage("path.hold.ready",tag);
        });
        tools.onMessage("path.hold.ready",tag -> {if(player.level().isClientSide() && pressing[0] && tag.getInt("gesture")==gesture[0])clientStart[0]=System.nanoTime();});
        tools.onMessage("path.hold.cancel",tag -> {if(player instanceof ServerPlayer)confirmation.cancelHold();});
        tools.onMessage("path.hold.finish",tag -> {
            if(!(player instanceof ServerPlayer server))return;
            boolean complete=confirmation.finishHold(System.nanoTime());
            if(!available(server) || !complete)return;
            try {MainPathManager.abandon(server,path);message[0]=Texts.component("srps.path_detail_actions.text_1");}
            catch(IllegalArgumentException error) {message[0]=Texts.component(Texts.message(error));}
        });
        if(player.level().isClientSide()) {
            PathConstellationTransition.bind(back,path,true);
            PathVisuals.frame(tools,false);PathVisuals.frame(dialog.overlay,false);
            PathVisuals.actionIcon(upgrade,"upgrade",() -> 0);
            PathVisuals.actionIcon(select,"select",() -> 0);PathVisuals.actionIcon(back,"back",() -> 0);
            PathVisuals.actionIcon(abandon,"abandon",() -> clientStart[0]==0?0:Math.min(1,(System.nanoTime()-clientStart[0])/3_000_000_000.0));
            tools.addEventListener(UIEvents.TICK,e -> {
                if(select.isActive() && InactivePathNotice.consume(path)) {
                    var request=new CompoundTag();request.putBoolean("confirm",true);tools.sendMessage("path.select",request);
                }
                if(!pressing[0])return;
                var minecraft=Minecraft.getInstance();
                if(!minecraft.isWindowActive() || !abandon.isSelfOrChildHover() || !abandon.isDisplayed() || !abandon.isActive()
                    || GLFW.glfwGetMouseButton(minecraft.getWindow().getWindow(),0)!=GLFW.GLFW_PRESS) {cancelHold.run();return;}
                if(clientStart[0]!=0 && System.nanoTime()-clientStart[0]>=3_000_000_000L) {
                    pressing[0]=false;clientStart[0]=0;tools.sendMessage("path.hold.finish");
                }
            });
        }
        return tools;
    }
    private static boolean available(ServerPlayer player) {return player.isAlive() && !player.isSpectator();}
}
