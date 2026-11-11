package net.luoshu.srps.neoforge.ui.overview;

import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import net.luoshu.srps.neoforge.client.ui.PathVisuals;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.ui.common.PathUiLayers;
import net.luoshu.srps.neoforge.ui.common.PathUiSupport;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

// 主命途操作复用同一图形位置，切换确认与长按均由服务端复核。
public final class PathDetailActions {
    private PathDetailActions() {}
    static final class Confirmation {
        PathType previous;
        long holdStarted;
        boolean confirm(net.luoshu.srps.neoforge.system.path.general.data.PathSelection selection) {
            var expected=previous;previous=null;
            return expected!=null && selection.primary().filter(expected::equals).isPresent();
        }
        void startHold(long now) {if(holdStarted==0)holdStarted=now;}
        void cancelHold() {holdStarted=0;}
        boolean finishHold(long now) {
            long started=holdStarted;holdStarted=0;
            return started!=0 && now-started>=3_000_000_000L;
        }
    }
    public static UIElement create(Player player,PathType path,UIElement root,String[] message) {
        var tools=new UIElement().addClass("path-detail-tools").addClass("tooltip-icon-list");
        var upgrade=PathUiSupport.action(player,"提升命途等级",server -> {
            if(!PathData.get(server).selection().unlocked().contains(path))throw new IllegalArgumentException("此命途尚未开启");
            net.luoshu.srps.neoforge.system.path.general.progression.PathLeveling.upgrade(server,path);
        },message);
        upgrade.setId("path-upgrade");upgrade.addClass("path-icon-action").addClass("path-upgrade-action");upgrade.removeChild(upgrade.text);
        var upgradeInfo=new BindableValue<String>("");upgradeInfo.setDisplay(false);
        upgradeInfo.registerValueListener(value -> upgrade.style(s -> s.tooltips(Component.literal("提升命途等级"),Component.literal(value))));
        upgradeInfo.bind(DataBindingBuilder.stringS2C(() -> PathData.getLevel(player,path)>=100?"已达最高等级":
            "消耗 "+net.luoshu.srps.neoforge.system.path.general.progression.PathLeveling.nextCost(PathData.getLevel(player,path))+" 命途点数").build());
        PathUiSupport.enabled(tools,upgrade,() -> PathData.get(player).selection().unlocked().contains(path) && PathData.getLevel(player,path)<100
            && PathData.getPathExp(player,path)>=net.luoshu.srps.neoforge.system.path.general.progression.PathLeveling.nextCost(PathData.getLevel(player,path)));
        var slot=new UIElement().addClass("path-primary-slot");
        var select=new Button().setText("");select.setId("path-select");select.addClass("path-icon-action");select.removeChild(select.text);
        var abandon=new Button().setText("");abandon.setId("path-abandon");abandon.addClass("path-icon-action").addClass("danger-action");abandon.removeChild(abandon.text);
        select.style(s -> s.tooltips(Component.literal("设为主命途")));
        abandon.style(s -> s.tooltips(Component.literal("背离此命途"),Component.literal("长按3秒，松开取消"),Component.literal("保留已获等级与解锁")));
        select.setActive(false);abandon.setActive(false);abandon.setDisplay(false);
        slot.addChildren(select,abandon);
        var back=PathUiSupport.action(player,"返回命途星图",PathMenu::open,message);back.setId("path-back");back.addClass("path-icon-action").addClass("path-return-action");back.removeChild(back.text);
        back.style(s -> s.tooltips(Component.literal("返回命途星图")));
        tools.addChildren(upgrade,upgradeInfo,new UIElement().addClass("path-action-divider"),slot,new UIElement().addClass("path-detail-spacer"),back);
        var dialog=new Dialog() {
            @Override public void close() {setDisplay(false);if(player.level().isClientSide())tools.sendMessage("path.cancel");}
        };
        dialog.setId("path-switch-dialog");dialog.addClass("path-confirm-dialog").addClass("danger-dialog");
        dialog.setTitle("切换主命途");dialog.setAutoClose(true).setClickOutsideClose(false);dialog.setDisplay(false);
        dialog.style(s -> s.zIndex(PathUiLayers.PRESETS));dialog.buttonContainer.setDisplay(false);
        dialog.overlay.layout(l -> l.width(240).maxWidthPercent(94));
        var warning=new Label();warning.addClass("path-confirm-copy");warning.textStyle(s -> s.adaptiveHeight(true));
        var confirm=new Button().setText("背离并设为主命途");confirm.setId("path-switch-confirm");confirm.addClass("danger-action");
        var cancel=new Button().setText("取消");cancel.setId("path-switch-cancel");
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
            confirmation.previous=null;
            if(!PathData.get(server).selection().unlocked().contains(path)) {message[0]="此命途尚未开启";return;}
            var primary=PathData.get(server).selection().primary();
            if(primary.filter(path::equals).isPresent())return;
            if(primary.isEmpty()) {MainPathManager.select(server,path);message[0]="已设为主命途";return;}
            confirmation.previous=primary.get();var response=new CompoundTag();response.putString("previous",primary.get().displayName());
            tools.sendMessage("path.warning",response);
        });
        tools.onMessage("path.warning",tag -> {
            if(!player.level().isClientSide())return;
            warning.setText("将背离「"+tag.getString("previous")+"」，并将「"+path.displayName()+"」设为主命途。\n保留已获等级与解锁。");
            if(root.getModularUI()!=null)root.getModularUI().select("#ability-node-tooltip").forEach(tooltip -> tooltip.setDisplay(false));
            dialog.setDisplay(true);dialog.focus();
        });
        tools.onMessage("path.cancel",tag -> {if(player instanceof ServerPlayer)confirmation.previous=null;});
        tools.onMessage("path.confirm",tag -> {
            if(!(player instanceof ServerPlayer server) || !available(server))return;
            if(!confirmation.confirm(PathData.get(server).selection())) {message[0]="主命途已变化，请重新选择";return;}
            try {MainPathManager.select(server,path);message[0]="已设为主命途";}
            catch(IllegalArgumentException error) {message[0]=error.getMessage();}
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
            try {MainPathManager.abandon(server,path);message[0]="已背离此命途";}
            catch(IllegalArgumentException error) {message[0]=error.getMessage();}
        });
        if(player.level().isClientSide()) {
            net.luoshu.srps.neoforge.client.ui.PathConstellationTransition.bind(back,path,true);
            PathVisuals.frame(tools,false);PathVisuals.frame(dialog.overlay,false);
            PathVisuals.actionIcon(upgrade,"upgrade",() -> 0);
            PathVisuals.actionIcon(select,"select",() -> 0);PathVisuals.actionIcon(back,"back",() -> 0);
            PathVisuals.actionIcon(abandon,"abandon",() -> clientStart[0]==0?0:Math.min(1,(System.nanoTime()-clientStart[0])/3_000_000_000.0));
            tools.addEventListener(UIEvents.TICK,e -> {
                if(!pressing[0])return;
                var minecraft=net.minecraft.client.Minecraft.getInstance();
                if(!minecraft.isWindowActive() || !abandon.isSelfOrChildHover() || !abandon.isDisplayed() || !abandon.isActive()
                    || org.lwjgl.glfw.GLFW.glfwGetMouseButton(minecraft.getWindow().getWindow(),0)!=org.lwjgl.glfw.GLFW.GLFW_PRESS) {cancelHold.run();return;}
                if(clientStart[0]!=0 && System.nanoTime()-clientStart[0]>=3_000_000_000L) {
                    pressing[0]=false;clientStart[0]=0;tools.sendMessage("path.hold.finish");
                }
            });
        }
        return tools;
    }
    private static boolean available(ServerPlayer player) {return player.isAlive() && !player.isSpectator();}
}
