package net.luoshu.srps.neoforge.path.general.talent;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import java.util.EnumMap;
import java.util.Map;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

// 保存逐命途时长分支，购买与等级门槛由服务端统一检查。
public record PathTalentDurations(Map<PathType,Integer> purchased) {
    public static final PathTalentDurations EMPTY=new PathTalentDurations(Map.of());
    public static final Codec<PathTalentDurations> CODEC=Codec.unboundedMap(PathType.CODEC,Codec.intRange(0,9))
        .xmap(PathTalentDurations::new,PathTalentDurations::purchased);
    public static final StreamCodec<ByteBuf,PathTalentDurations> STREAM_CODEC=new StreamCodec<>() {
        @Override public PathTalentDurations decode(ByteBuf buffer) {
            var map=new EnumMap<PathType,Integer>(PathType.class);
            for(var path:PathType.values())map.put(path,buffer.readInt());
            return new PathTalentDurations(map);
        }
        @Override public void encode(ByteBuf buffer,PathTalentDurations value) {
            for(var path:PathType.values())buffer.writeInt(value.purchased.getOrDefault(path,0));
        }
    };
    public PathTalentDurations {
        purchased=Map.copyOf(purchased);
        if(purchased.values().stream().anyMatch(value -> value<0 || value>9))throw new IllegalArgumentException("时长节点数量无效");
    }
    public static int owned(Player player,PathType path) {return player.getData(PathData.TALENT_DURATIONS).purchased.getOrDefault(path,0);}
    public static int index(int level) {
        if(level<20 || level>100 || level%10!=0)throw new IllegalArgumentException("时长节点等级无效");
        return level/10-1;
    }
    public static int price(int level) {return index(level)*10;}
    public static int seconds(Player player,PathType path) {
        int available=(int)Math.clamp(PathData.getLevel(player,path)/10-1,0,9);
        return 10+Math.min(owned(player,path),available)*5;
    }
    public static void purchase(ServerPlayer player,PathType path,int level) {
        int step=index(level);
        if(player.getServer()==null || !player.getServer().isSameThread())throw new IllegalArgumentException("请在服务端操作");
        if(!player.isAlive() || player.isSpectator())throw new IllegalArgumentException("当前无法解锁时长节点");
        if(!PathDetectorTalents.supported(path) || !PathData.get(player).selection().unlocked().contains(path))
            throw new IllegalArgumentException("此命途尚未开放检测组件");
        if(PathData.getLevel(player,path)<level)throw new IllegalArgumentException("达到"+level+"级后解锁此时长节点");
        int owned=owned(player,path);
        if(step<=owned)throw new IllegalArgumentException("此时长节点已解锁");
        if(step!=owned+1)throw new IllegalArgumentException("请先解锁前一个时长节点");
        int cost=price(level);double points=PathData.getPathExp(player,path);
        if(points<cost)throw new IllegalArgumentException("命途点数不足：需要"+cost+"点");
        var map=new EnumMap<PathType,Integer>(PathType.class);map.putAll(player.getData(PathData.TALENT_DURATIONS).purchased);map.put(path,step);
        var updated=new PathTalentDurations(map);
        PathData.setPathExp(player,path,points-cost);player.setData(PathData.TALENT_DURATIONS,updated);
    }
}
