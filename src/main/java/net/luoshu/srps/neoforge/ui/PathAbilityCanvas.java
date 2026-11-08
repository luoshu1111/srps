package net.luoshu.srps.neoforge.ui;

import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.event.*;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.*;
import net.luoshu.srps.neoforge.client.ui.PathVisuals;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.joml.Vector2f;

// 检测组件与词条卡片共享画布坐标，拖动端口建立受校验的连接。
public final class PathAbilityCanvas extends GraphView {
    private final Player player;
    private final PathType path;
    private final String[] message;
    private final EnumMap<AffixType,Card> cards=new EnumMap<>(AffixType.class);
    private final EnumMap<AffixType,Integer> selected=new EnumMap<>(AffixType.class);
    private final Card detector=new Card();
    private final Label localHint=new Label();
    private int pendingSlot=-1;
    private float pointerX,pointerY;
    private boolean wireMoved;
    private AffixType expanded;
    private boolean initialized;
    private record Move(Card card,float x,float y) {}
    private record Connection(int slot) {}
    private static final class Card {
        final UIElement element=new UIElement();
        UIElement options;
        float x,y;
        boolean moved;
    }
    public PathAbilityCanvas(Player player,PathType path,String[] message) {
        this.player=player;this.path=path;this.message=message;
        setId("ability-canvas");addClass("ability-canvas");
        graphViewStyle(s -> s.allowPan(true).allowZoom(true).minScale(.35f).maxScale(1.5f)
            .gridLineColor(0x162C3B47).gridAccentColor(0x24455665));
        contentRoot.setAllowHitTest(false);contentRoot.layout(l -> l.width(1800).height(1400));
        if(!PathDetectorTalents.supported(path)) {
            message[0]="能力配置尚未开放，效果与组件待确认。";
            var notice=new Label().setText("能力与词条待配置").addClass("ability-local-hint");
            notice.setAllowHitTest(false);notice.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(12).top(12));
            addChild(notice);
            if(player.level().isClientSide())PathVisuals.frame(this,false);
            return;
        }
        onMessage("purchase.cancel",tag -> {if(player instanceof ServerPlayer server)PathTalentPurchases.cancel(server);});
        onMessage("ability.connect",tag -> {
            if(!(player instanceof ServerPlayer server))return;
            try {
                var affix=AffixType.valueOf(tag.getString("affix"));
                PathDetectorTalents.install(server,path,tag.getInt("slot"),affix,tag.getInt("tier"));
                message[0]="已连接槽"+(tag.getInt("slot")+1)+" → "+affix.displayName()+" "+affix.tierLabel(tag.getInt("tier"));
            } catch(IllegalArgumentException exception) {message[0]=exception.getMessage();}
        });
        var wires=new UIElement();wires.setAllowHitTest(false);
        wires.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0).width(1800).height(1400));
        addContentChild(wires);
        if(player.level().isClientSide())wires.getStyle().backgroundTexture((g,mx,my,x,y,w,h,pt) -> {
            for(int slot=0;slot<5;slot++) {
                var link=PathDetectorTalents.slot(player,path,slot);
                if(link.isEmpty())continue;
                var card=cards.get(link.affix());if(card==null)continue;
                boolean available=slot<PathDetectorTalents.slotCount(PathData.getLevel(player,path));
                PathVisuals.curve(g,x+detector.x+198,y+detector.y+54+slot*28,x+card.x,y+card.y+12,available?0xFFD5E7EF:0xFF4E5A65);
            }
            if(pendingSlot>=0)PathVisuals.curve(g,x+detector.x+198,y+detector.y+54+pendingSlot*28,x+pointerX,y+pointerY,0xFF9BACB9);
        });
        buildDetector();
        for(var affix:PathDetectorTalents.configurableAffixes(path))buildAffix(affix);
        layoutCards();
        localHint.setId("ability-local-hint");localHint.addClass("ability-local-hint");
        localHint.setText("拖动右侧端口连接词条");localHint.setAllowHitTest(false);
        localHint.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(8).bottom(6).widthPercent(95));addChild(localHint);
        if(player.level().isClientSide()) {
            PathVisuals.frame(this,false);
            addEventListener(UIEvents.TICK,e -> {
                if(!initialized && getContentWidth()>0) {resetView();initialized=true;}
                for(var affix:cards.keySet()) {
                    if(selected.getOrDefault(affix,-1)<0)for(int i=0;i<5;i++) {
                        var slot=PathDetectorTalents.slot(player,path,i);
                        if(!slot.isEmpty() && slot.affix()==affix)selected.put(affix,slot.tier());
                    }
                }
            });
        }
    }
    private void buildDetector() {
        detector.x=35;detector.y=35;
        var box=detector.element;box.setId("detector-card");box.addClass("ability-detector-card");
        box.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(detector.x).top(detector.y).width(198).height(198));
        var title=new Label();title.setId("detector-header");title.addClass("ability-node-heading");
        title.setText(PathDetectorTalents.detectorName(path));movable(title,detector);box.addChild(title);
        var note=new Label();note.addClass("ability-node-note");
        note.bind(DataBindingBuilder.componentS2C(() -> Component.literal(PathData.getLevel(player,path)<20?"20级开启 · 可预览连接组件":"持续"+PathTalentDurations.seconds(player,path)+"秒 · 设为主命途生效")).build());box.addChild(note);
        for(int i=0;i<5;i++) {
            final int slot=i;
            var label=new Label();label.addClass("ability-socket-label");
            label.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(8).top(47+slot*28).width(152).height(18));
            label.bind(DataBindingBuilder.componentS2C(() -> {
                var link=PathDetectorTalents.slot(player,path,slot);
                return Component.literal("槽"+(slot+1)+" · "+(slot>=PathDetectorTalents.slotCount(PathData.getLevel(player,path))
                    ?((slot+1)*20)+"级开放":link.isEmpty()?"未连接":link.affix().displayName()+" "+link.affix().tierLabel(link.tier())));
            }).build());box.addChild(label);
            var unlink=PathMenu.action(player,"×",p -> PathDetectorTalents.uninstall(p,path,slot),message);unlink.setId("ability-unlink-"+slot);
            unlink.addClass("ability-unlink");unlink.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(166).top(47+slot*28).width(16).height(16));fixedText(unlink);box.addChild(unlink);
            var port=new Button().setText("");port.setId("ability-port-"+slot);port.addClass("ability-port");
            port.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(192).top(48+slot*28).width(12).height(12));
            port.addEventListener(UIEvents.MOUSE_DOWN,e -> {
                if(e.button!=0)return;e.stopPropagation();
                pendingSlot=slot;wireMoved=false;pointerX=detector.x+198;pointerY=detector.y+54+slot*28;
                localHint.setText("槽"+(slot+1)+"：拖到词条卡片，或点击词条左侧端口");port.startDrag(new Connection(slot),null);
            });
            port.addEventListener(UIEvents.DRAG_SOURCE_UPDATE,e -> {
                if(!(e.dragHandler.draggingObject instanceof Connection))return;
                var pos=contentRoot.worldToLocalLayoutOffset(new Vector2f(e.x,e.y));pointerX=pos.x;pointerY=pos.y;
                wireMoved|=Math.abs(e.x-e.dragStartX)+Math.abs(e.y-e.dragStartY)>3;
            });
            port.addEventListener(UIEvents.DRAG_END,e -> {if(wireMoved)pendingSlot=-1;});
            box.addChild(port);
        }
        addContentChild(box);
        if(player.level().isClientSide())PathVisuals.frame(box,false);
    }
    private void buildAffix(AffixType affix) {
        String id=affix.name().toLowerCase(Locale.ROOT);
        var card=new Card();cards.put(affix,card);
        selected.put(affix,PathDetectorTalents.isSpecialty(path,affix)?0:-1);
        for(int slot=0;slot<5;slot++) {
            var installed=PathDetectorTalents.slot(player,path,slot);
            if(!installed.isEmpty() && installed.affix()==affix)selected.put(affix,installed.tier());
        }
        card.element.setId("affix-card-"+id);card.element.addClass("ability-affix-card");
        card.element.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).width(220).height(66));
        var header=new UIElement().addClass("ability-card-header");
        var name=new Label().setText(affix.displayName()).addClass("ability-affix-name");name.setId("affix-header-"+id);movable(name,card);header.addChild(name);
        var toggle=new Button().setText("展开");toggle.setId("affix-toggle-"+id);toggle.addClass("ability-expand");
        toggle.setOnClick(e -> {if(e.button==0)toggle(affix);});fixedText(toggle);header.addChild(toggle);card.element.addChild(header);
        var owned=new Label();owned.setId("affix-state-"+id);owned.addClass("ability-node-note");
        owned.bind(DataBindingBuilder.componentS2C(() -> {
            int tier=PathDetectorTalents.unlockedTier(player,path,affix);
            int level=PathDetectorTalents.requiredLevel(path,affix);
            return Component.literal(PathData.getLevel(player,path)<level?level+"级开放 · 可展开预览":tier<0?"未解锁 · 展开后解锁档位":"已解锁至 "+affix.tierLabel(tier));
        }).build());card.element.addChild(owned);
        var choice=new Label();choice.addClass("ability-node-note");choice.setId("affix-choice-"+id);card.element.addChild(choice);
        if(player.level().isClientSide())choice.addEventListener(UIEvents.TICK,e -> {
            int tier=selected.getOrDefault(affix,-1);
            choice.setText(tier<0?"尚未选档位":"当前选档 "+affix.tierLabel(tier));
        });
        var options=new UIElement().addClass("ability-affix-options");options.setId("affix-options-"+id);options.setDisplay(false);card.options=options;
        for(int i=0;i<=PathDetectorTalents.maxTier(path,affix);i++) {
            final int tier=i;var row=new UIElement().addClass("ability-tier-row");
            var select=new Button().setText(affix.tierLabel(tier));select.setId("affix-tier-"+id+"-"+tier);select.addClass("ability-tier-select");
            select.setOnClick(e -> {
                if(e.button!=0)return;
                if(PathDetectorTalents.unlockedTier(player,path,affix)<tier || PathData.getLevel(player,path)<PathDetectorTalents.requiredLevel(path,affix))return;
                sendMessage("purchase.cancel",new CompoundTag());
                selected.put(affix,tier);localHint.setText("已选 "+affix.displayName()+" "+affix.tierLabel(tier)+"；从检测接口连接到词条");
            });fixedText(select);row.addChild(select);
            PathMenu.enabled(row,select,() -> PathData.getLevel(player,path)>=PathDetectorTalents.requiredLevel(path,affix) && PathDetectorTalents.unlockedTier(player,path,affix)>=tier);
            var buy=PathMenu.purchaseAction(player,path,affix,tier,message);buy.setId("affix-buy-"+id+"-"+tier);buy.addClass("ability-tier-buy");
            bindText(buy,() -> PathDetectorTalents.unlockedTier(player,path,affix)>=tier?"已解锁":"按住 "+PathDetectorTalents.bulkPrice(player,path,affix,tier)+"点累计");fixedText(buy);row.addChild(buy);
            PathMenu.enabled(row,buy,() -> PathData.getLevel(player,path)>=PathDetectorTalents.requiredLevel(path,affix) && tier>PathDetectorTalents.unlockedTier(player,path,affix));
            options.addChild(row);
        }
        var preview=new Label();preview.addClass("ability-affix-preview");
        if(player.level().isClientSide())preview.addEventListener(UIEvents.TICK,e -> {
            int tier=selected.getOrDefault(affix,-1);
            preview.setText(tier<0?"请选择已解锁的档位":PathDetectorTalents.preview(player,path,affix,tier));
        });options.addChild(preview);card.element.addChild(options);
        var input=new Button().setText("");input.setId("affix-input-"+id);input.addClass("ability-port");
        input.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(-6).top(6).width(12).height(12));
        input.setOnClick(e -> {if(e.button==0 && pendingSlot>=0)connect(pendingSlot,affix);});card.element.addChild(input);
        card.element.addEventListener(UIEvents.DRAG_PERFORM,e -> {
            if(e.dragHandler.draggingObject instanceof Connection link && pendingSlot>=0) {connect(link.slot(),affix);e.stopPropagation();}
        });
        addContentChild(card.element);
        if(player.level().isClientSide())PathVisuals.frame(card.element,false);
    }
    private void connect(int slot,AffixType affix) {
        int tier=selected.getOrDefault(affix,-1);
        if(tier<0 || PathDetectorTalents.unlockedTier(player,path,affix)<tier) {
            localHint.setText("请先展开并选择已解锁的 "+affix.displayName()+" 档位");pendingSlot=-1;return;
        }
        var tag=new CompoundTag();tag.putInt("slot",slot);tag.putString("affix",affix.name());tag.putInt("tier",tier);
        sendMessage("ability.connect",tag);pendingSlot=-1;localHint.setText("连接结果见下方提示；同种词条只连接一次");
    }
    private void movable(UIElement handle,Card card) {
        handle.addEventListener(UIEvents.MOUSE_DOWN,e -> {
            if(e.button==0) {e.stopPropagation();handle.startDrag(new Move(card,card.x,card.y),null);}
        });
        handle.addEventListener(UIEvents.DRAG_SOURCE_UPDATE,e -> {
            if(!(e.dragHandler.draggingObject instanceof Move move))return;
            var start=contentRoot.getLocalMouse(e.dragStartX,e.dragStartY);var mouse=contentRoot.getLocalMouse(e.x,e.y);
            card.x=Math.clamp(move.x()+mouse.x-start.x,-500,1500);card.y=Math.clamp(move.y()+mouse.y-start.y,-500,1200);card.moved=true;
            card.element.layout(l -> l.left(card.x).top(card.y));
        });
    }
    private void toggle(AffixType affix) {
        if(player.level().isClientSide())sendMessage("purchase.cancel",new CompoundTag());
        expanded=expanded==affix?null:affix;
        for(var entry:cards.entrySet()) {
            boolean show=entry.getKey()==expanded;entry.getValue().options.setDisplay(show);
            entry.getValue().element.layout(l -> l.height(show?94+(PathDetectorTalents.maxTier(path,entry.getKey())+1)*22:66));
        }
        layoutCards();
    }
    private void layoutCards() {
        float[] nextY={24,24};int index=0;
        for(var entry:cards.entrySet()) {
            int col=index++%2;var card=entry.getValue();
            if(!card.moved) {
                card.x=330+col*260;card.y=nextY[col];card.element.layout(l -> l.left(card.x).top(card.y));
            }
            nextY[col]+=entry.getKey()==expanded?118+(PathDetectorTalents.maxTier(path,entry.getKey())+1)*22:96;
        }
    }
    public void resetView() {
        setScale(Math.clamp(getContentWidth()/870f,.4f,1f));setOffsetX(-12);setOffsetY(-8);refreshContentTransform();
    }
    @Override protected void refreshContentTransform() {
        contentRoot.transform(t -> t.pivot(0,0).translate(-getOffsetX()*getScale(),-getOffsetY()*getScale()).scale(getScale()));
    }
    @Override protected void onMouseWheel(UIEvent event) {
        if(!isSelfOrChildHover() || !isMouseOverContent(event.x,event.y))return;
        float old=getScale(),next=Math.clamp(old+event.deltaY*.1f,.35f,1.5f);
        if(next!=old) {
            var mouse=getLocalMouse(event.x,event.y);
            float x=mouse.x-getPositionX(),y=mouse.y-getPositionY();
            setOffsetX(getOffsetX()+x/old-x/next);setOffsetY(getOffsetY()+y/old-y/next);setScale(next);
        }
        event.stopPropagation();
    }
    public void collapseAll() {
        pendingSlot=-1;expanded=null;
        for(var card:cards.values()) {card.options.setDisplay(false);card.element.layout(l -> l.height(66));}
        layoutCards();
    }
    public boolean cancelOrCollapse() {
        if(player.level().isClientSide())sendMessage("purchase.cancel",new CompoundTag());
        if(pendingSlot>=0) {pendingSlot=-1;localHint.setText("已取消连线");return true;}
        if(expanded!=null) {collapseAll();return true;}
        return false;
    }
    private static void fixedText(Button button) {
        button.textStyle(s -> s.adaptiveWidth(false).adaptiveHeight(false));button.text.layout(l -> l.widthPercent(100).heightPercent(100));
    }
    private static void bindText(Button button,java.util.function.Supplier<String> text) {
        var value=new BindableValue<Component>(Component.empty());value.setDisplay(false);value.registerValueListener(button::setText);
        value.bind(DataBindingBuilder.componentS2C(() -> Component.literal(text.get())).build());button.addChild(value);
    }
}
