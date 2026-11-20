package net.luoshu.srps.neoforge.system.path.preservation;

import com.mojang.serialization.Codec;
import java.util.*;
import net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity;
import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.luoshu.srps.neoforge.registry.SrpsEntities;
import net.luoshu.srps.neoforge.system.path.content.PhasingEntities;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent;

public final class AmberCrystalGrowth {
    public enum Mode implements StringRepresentable {
        VERTICAL("vertical", "srps.amber.growth_vertical"),
        HORIZONTAL("horizontal", "srps.amber.growth_horizontal"),
        ALGORITHM("algorithm", "srps.amber.growth_algorithm");

        public static final Codec<Mode> CODEC = StringRepresentable.fromEnum(Mode::values);
        private final String id;
        private final String label;

        Mode(String id, String label) {
            this.id = id;
            this.label = label;
        }

        @Override public String getSerializedName() {return id;}
        public String label() {return label;}
    }

    private static final int COMPLETION_TICKS=32;
    private static final Map<ServerLevel,Map<UUID,Wave>> WORK=new WeakHashMap<>();
    private static final Set<ServerLevel> SCHEDULED=new HashSet<>();
    private record Follow(PathAbilityExecution.Frame input,PathAbilityExecution.Continuation continuation) {}
    private static final Map<ServerLevel,Map<UUID,Follow>> FOLLOW=new WeakHashMap<>();
    private AmberCrystalGrowth() {}
    static void clear() {SCHEDULED.clear();WORK.clear();FOLLOW.values().forEach(entries -> entries.values().forEach(follow -> follow.continuation().close()));FOLLOW.clear();}
    static void unload(Object level) {
        SCHEDULED.remove(level);WORK.remove(level);var entries=FOLLOW.remove(level);
        if(entries!=null)entries.values().forEach(follow -> follow.continuation().close());
    }
    static void loaded(ServerLevel level,CompoundTag growth) {
        if(growth.getBoolean("pending") || growth.getInt("waves")>0)SCHEDULED.add(level);
    }
    static void follow(ServerPlayer player,List<Member> members,List<UUID> ids,PathAbilityExecution.Frame input,Supplier<PathAbilityExecution.Continuation> continuation) {
        var requested=new HashSet<>(ids);var batches=new HashSet<UUID>();
        for(var member:members)if(requested.contains(member.id()) && player.getUUID().equals(member.owner()) && member.algorithm().hasUUID("batch"))batches.add(member.algorithm().getUUID("batch"));
        var entries=FOLLOW.computeIfAbsent(player.serverLevel(),key -> new HashMap<>());
        for(var batch:batches) {
            var previous=entries.put(batch,new Follow(input,continuation.get()));
            if(previous!=null)previous.continuation().close();
        }
    }
    public static void cancel(ServerLevel level,UUID batch) {
        if(!SCHEDULED.contains(level) && WORK.getOrDefault(level,Map.of()).isEmpty() && FOLLOW.getOrDefault(level,Map.of()).isEmpty())return;
        var jobs=WORK.get(level);if(jobs!=null)jobs.remove(batch);
        var followers=FOLLOW.get(level);if(followers!=null)finishFollow(followers,batch);
        for(var member:AmberCrystals.members(level))if(member.algorithm().hasUUID("batch") && member.algorithm().getUUID("batch").equals(batch))member.growth(new CompoundTag());
    }
    private static void finishFollow(Map<UUID,Follow> entries,UUID batch) {
        var follow=entries.remove(batch);if(follow!=null)follow.continuation().close();
    }
    private static void resume(Follow follow,ServerPlayer player,List<Member> members) {
        var blocks=new ArrayList<BlockPos>();var entities=new ArrayList<TransfiguredBlockEntity>();var ids=new ArrayList<UUID>();
        for(var member:members)if(member.live(player.serverLevel())) {
            ids.add(member.id());if(member.block()!=null)blocks.add(member.block().getBlockPos());else entities.add(member.entity());
        }
        if(ids.isEmpty())return;
        follow.continuation().resume(follow.input().withBlock(new PathBlockParameter(blocks,Optional.of(player),entities,follow.input().block()==null?null:follow.input().block().generation()))
            .withTargets(new ArrayList<>(entities)).withFilters(0).withCrystals(ids).withGrowth(ids));
    }
    public static CompoundTag algorithm(UUID batch,PathShapeParameter shape,int count,int layer,BlockPos offset) {
        var tag=new CompoundTag();tag.putUUID("batch",batch);tag.putBoolean("shell",shape.form()==PathShapeParameter.Form.SHELL);tag.putString("shape",shape.form().getSerializedName());
        if(shape.direction()!=null) {
            var vector=new CompoundTag();vector.putDouble("x",shape.direction().x);vector.putDouble("y",shape.direction().y);vector.putDouble("z",shape.direction().z);tag.put("direction",vector);
        }
        tag.putString("facing",shape.facing().getSerializedName());tag.putInt("seed_count",count);tag.putInt("layer",layer);tag.putLong("offset",offset.asLong());return tag;
    }
    public static PathShapeParameter shape(CompoundTag algorithm) {
        var facing=Direction.byName(algorithm.getString("facing"));
        var form=algorithm.contains("shape")?PathShapeParameter.Form.CODEC.parse(NbtOps.INSTANCE,algorithm.get("shape")).getOrThrow()
            :algorithm.getBoolean("shell")?PathShapeParameter.Form.SHELL:PathShapeParameter.Form.WALL;
        if(algorithm.contains("direction",10)) {
            var vector=algorithm.getCompound("direction");
            return new PathShapeParameter(form,new Vec3(vector.getDouble("x"),vector.getDouble("y"),vector.getDouble("z")));
        }
        return new PathShapeParameter(form,facing==null?Direction.NORTH:facing);
    }
    record Member(AmberCrystalBlockEntity block,TransfiguredBlockEntity entity) {
        CompoundTag algorithm() {return block!=null?block.algorithm:entity.blockData.getCompound("algorithm");}
        CompoundTag growth() {return block!=null?block.growth:entity.blockData.getCompound("growth");}
        void growth(CompoundTag tag) {if(block!=null) {block.growth=tag;block.setChanged();}else entity.blockData.put("growth",tag);}
        UUID id() {return block!=null?block.id:entity.blockData.getUUID("crystal_id");}
        UUID owner() {return block!=null?block.owner:entity.blockData.hasUUID("owner")?entity.blockData.getUUID("owner"):null;}
        boolean grown() {return block!=null?block.grown:entity.blockData.getBoolean("grown");}
        long expires() {return block!=null?block.expires:entity.blockData.getLong("expires");}
        BlockPos offset() {return BlockPos.of(algorithm().getLong("offset"));}
        Vec3 position() {return block!=null?Vec3.atBottomCenterOf(block.getBlockPos()):entity.position();}
        BlockState state() {return block!=null?block.getBlockState():entity.getBlockState();}
        CompoundTag data(ServerLevel level) {return block!=null?block.saveWithoutMetadata(level.registryAccess()):entity.blockData.copy();}
        boolean live(ServerLevel level) {return block!=null?!block.isRemoved() && level.getBlockEntity(block.getBlockPos())==block:entity.isAlive() && level.getEntity(entity.getUUID())==entity;}
        void remove(ServerLevel level) {if(!live(level))return;if(block!=null)level.removeBlock(block.getBlockPos(),false);else entity.discard();}
    }
    private static CompoundTag growth(int waves,boolean pending,long ready,long completeAt,Mode mode) {
        var tag=new CompoundTag();tag.putInt("waves",waves);tag.putBoolean("pending",pending);tag.putLong("ready_at",ready);tag.putLong("complete_at",completeAt);
        if (mode != Mode.ALGORITHM) tag.putString("mode", mode.getSerializedName());
        return tag;
    }
    static List<UUID> start(ServerPlayer player,List<Member> members,List<UUID> ids,int waves,Mode mode) {
        if(waves<1 || waves>10)return List.of();
        waves=Math.min(waves,5);
        var requested=new HashSet<>(ids);var batches=new HashSet<UUID>();var accepted=new ArrayList<UUID>();
        for(var member:members)if(requested.contains(member.id()) && player.getUUID().equals(member.owner()) && !member.grown() && member.algorithm().hasUUID("batch")) {
            var batch=member.algorithm().getUUID("batch");
            if(WORK.getOrDefault(player.serverLevel(),Map.of()).containsKey(batch)
                || member.growth().getInt("waves") > 0 || member.growth().getBoolean("pending"))continue;
            batches.add(batch);accepted.add(member.id());
        }
        for(var member:members)if(member.algorithm().hasUUID("batch") && batches.contains(member.algorithm().getUUID("batch")))
            member.growth(growth(waves,false,player.level().getGameTime()+1,player.level().getGameTime()+COMPLETION_TICKS,mode));
        if(!accepted.isEmpty())SCHEDULED.add(player.serverLevel());
        return List.copyOf(accepted);
    }
    static final class Sources {
        private record Point(Member member,BlockPos offset,int order) {}
        private static final class Branch {
            final Point point;
            final int axis;
            Branch left,right;
            Branch(Point point,int axis) {this.point=point;this.axis=axis;}
        }
        private Branch root;
        private final List<Point> points=new ArrayList<>();
        private int size;
        private Point best;
        private double distance;
        Sources(List<Member> members) {
            for(var member:members)points.add(new Point(member,member.offset(),size++));
            root=build(points,0);
        }
        private static int coordinate(BlockPos pos,int axis) {return axis==0?pos.getX():axis==1?pos.getY():pos.getZ();}
        private static Branch build(List<Point> points,int axis) {
            if(points.isEmpty())return null;
            points.sort(Comparator.comparingInt(p -> coordinate(p.offset(),axis)));
            int middle=points.size()/2;var branch=new Branch(points.get(middle),axis);
            branch.left=build(points.subList(0,middle),(axis+1)%3);
            branch.right=build(points.subList(middle+1,points.size()),(axis+1)%3);return branch;
        }
        void add(Member member) {
            var point=new Point(member,member.offset(),size++);points.add(point);
            if(size%128==0) {root=build(points,0);return;}
            if(root==null) {root=new Branch(point,0);return;}
            var branch=root;
            while(true) {
                boolean left=coordinate(point.offset(),branch.axis)<coordinate(branch.point.offset(),branch.axis);
                var next=left?branch.left:branch.right;
                if(next!=null) {branch=next;continue;}
                next=new Branch(point,(branch.axis+1)%3);
                if(left)branch.left=next;else branch.right=next;return;
            }
        }
        Member nearest(ServerLevel level,BlockPos offset,Member fallback) {
            best=null;distance=Double.POSITIVE_INFINITY;search(root,level,offset);return best==null?fallback:best.member();
        }
        private void search(Branch branch,ServerLevel level,BlockPos offset) {
            if(branch==null)return;
            var point=branch.point;double candidate=point.offset().distSqr(offset);
            if((candidate<distance || candidate==distance && (best==null || point.order()<best.order())) && point.member().live(level)) {
                best=point;distance=candidate;
            }
            double delta=coordinate(offset,branch.axis)-coordinate(point.offset(),branch.axis);
            search(delta<0?branch.left:branch.right,level,offset);
            if(delta*delta<=distance)search(delta<0?branch.right:branch.left,level,offset);
        }
    }
    private static final class Wave {
        final int layer,remaining;
        final long completeAt;
        final Mode mode;
        final List<BlockPos> offsets;
        final List<Member> sources;
        final Map<BlockPos, Member> spreadSources;
        int cursor;
        Wave(List<Member> members,long now) {
            completeAt=members.stream().mapToLong(m -> m.growth().contains("complete_at")?m.growth().getLong("complete_at"):now+COMPLETION_TICKS).min().orElse(now+COMPLETION_TICKS);
            var pending=members.stream().filter(m -> m.growth().getBoolean("pending")).findFirst();
            var seed=pending.orElseGet(() -> Collections.max(members, Comparator.comparingInt(member -> member.algorithm().getInt("layer"))));
            var algorithm=seed.algorithm();
            mode=Mode.CODEC.parse(NbtOps.INSTANCE, seed.growth().get("mode") == null
                ? StringTag.valueOf(Mode.ALGORITHM.getSerializedName()) : seed.growth().get("mode")).result().orElse(Mode.ALGORITHM);
            layer=algorithm.getInt("layer")+(pending.isPresent()?0:1);
            remaining=Math.max(0,seed.growth().getInt("waves")-(pending.isPresent()?0:1));
            sources=List.copyOf(members);
            spreadSources = mode == Mode.ALGORITHM ? Map.of() : spread(members, layer, mode);
            offsets = mode == Mode.ALGORITHM
                ? shape(algorithm).offsets(algorithm.getInt("seed_count"), layer)
                : List.copyOf(spreadSources.keySet());
        }
    }
    private static Map<BlockPos, Member> spread(List<Member> members, int layer, Mode mode) {
        var occupied = new HashSet<BlockPos>();
        for (var member : members) occupied.add(member.offset());
        Iterable<Direction> directions = mode == Mode.VERTICAL
            ? List.of(Direction.UP, Direction.DOWN) : Direction.Plane.HORIZONTAL;
        var candidates = new LinkedHashMap<BlockPos, Member>();
        for (var member : members) {
            if (member.algorithm().getInt("layer") >= layer) continue;
            for (var direction : directions) {
                var offset = member.offset().relative(direction);
                if (!occupied.contains(offset)) candidates.putIfAbsent(offset, member);
            }
        }
        return candidates;
    }
    static void tick(ServerLevel level) {
        if(!SCHEDULED.remove(level) && WORK.getOrDefault(level,Map.of()).isEmpty()
            && FOLLOW.getOrDefault(level,Map.of()).isEmpty())return;
        var groups=new LinkedHashMap<UUID,List<Member>>();
        for(var member:AmberCrystals.members(level))if(member.algorithm().hasUUID("batch")) {
            loaded(level,member.growth());
            groups.computeIfAbsent(member.algorithm().getUUID("batch"),id -> new ArrayList<>()).add(member);
        }
        var jobs=WORK.computeIfAbsent(level,key -> new LinkedHashMap<>());jobs.keySet().retainAll(groups.keySet());
        var followers=FOLLOW.computeIfAbsent(level,key -> new HashMap<>());
        for(var batch:List.copyOf(followers.keySet()))if(!groups.containsKey(batch) || !followers.get(batch).continuation().active())finishFollow(followers,batch);
        int sharedBudget=64;
        long now=level.getGameTime();
        for(var entry:groups.entrySet()) {
            var batch=entry.getKey();var group=entry.getValue();
            if(!(level.getPlayerByUUID(group.getFirst().owner()) instanceof ServerPlayer player) || !player.isAlive()) {finishFollow(followers,batch);continue;}
            for(int round=0;round<10 && !group.isEmpty();round++) {
                long deadline=group.stream().mapToLong(Member::expires).min().orElse(now);
                if(!jobs.containsKey(batch)) {
                    if(group.stream().noneMatch(m -> m.growth().getBoolean("pending") || m.growth().getInt("waves")>0
                        && (m.growth().getLong("ready_at")<=now || m.expires()-now<=m.growth().getInt("waves")+2))) {
                        if(group.stream().allMatch(m -> m.growth().getInt("waves")==0))finishFollow(followers,batch);
                        break;
                    }
                    if(group.stream().noneMatch(m -> m.growth().getBoolean("pending"))
                        && group.stream().anyMatch(m -> m.algorithm().getInt("layer")>=10)) {finishFollow(followers,batch);break;}
                    jobs.put(batch,new Wave(group,now));
                }
                var wave=jobs.get(batch);
                deadline=Math.min(deadline,wave.completeAt);
                boolean replace = wave.mode == Mode.ALGORITHM;
                int work=wave.offsets.size()-wave.cursor;
                if (replace) work += (int)group.stream().filter(m -> m.algorithm().getInt("layer")<wave.layer).count();
                long slice=Math.max(1,(deadline-now-2)/(wave.remaining+1));
                int allowance=Math.max(sharedBudget,(int)(work==0?0:1+(work-1)/slice)),budget=allowance;
                var existing=new HashSet<BlockPos>();
                for(var member:group)if(member.algorithm().getInt("layer")==wave.layer)existing.add(member.offset());
                var anchor=Vec3.ZERO;
                for(var member:group)anchor=anchor.add(member.position().subtract(Vec3.atLowerCornerOf(member.offset())));
                anchor=anchor.scale(1.0/group.size());
                var sources=replace ? new Sources(group) : null;
                var follow=followers.get(batch);
                var blocks=follow==null?null:follow.input().block();
                var generation=blocks==null?null:blocks.generation();
                while(budget>0 && wave.cursor<wave.offsets.size()) {
                    var offset=wave.offsets.get(wave.cursor++);budget--;
                    if(existing.contains(offset))continue;
                    var source=replace ? sources.nearest(level,offset,wave.sources.getFirst()) : wave.spreadSources.get(offset);
                    if (!replace && !source.live(level)) continue;
                    var position = replace ? anchor.add(Vec3.atLowerCornerOf(offset))
                        : source.position().add(Vec3.atLowerCornerOf(offset.subtract(source.offset())));
                    var created=place(player,batch,wave,source,offset,position);
                    if(created!=null) {
                        if(generation!=null && generation.selected())
                            generation.grew(source.id(),created.id(),BlockPos.containing(created.position()));
                        existing.add(offset);group.add(created);
                        if (replace) sources.add(created);
                    }
                }
                sharedBudget=Math.max(0,sharedBudget-(allowance-budget));
                if(wave.cursor<wave.offsets.size())break;
                var current=AmberCrystals.members(level).stream().filter(m -> m.algorithm().hasUUID("batch") && m.algorithm().getUUID("batch").equals(batch)).toList();
                var producedMembers = current.stream().filter(m -> m.algorithm().getInt("layer")==wave.layer).toList();
                boolean produced = !producedMembers.isEmpty();
                if(produced && replace) {
                    int beforeCleanup=budget;
                    for(var old:current)if(old.algorithm().getInt("layer")<wave.layer && old.live(level) && budget>0) {old.remove(level);budget--;}
                    sharedBudget=Math.max(0,sharedBudget-(beforeCleanup-budget));
                    if(current.stream().anyMatch(m -> m.algorithm().getInt("layer")<wave.layer && m.live(level)))break;
                }
                for (var member : current) if (member.live(level)) {
                    member.growth(produced ? growth(wave.remaining,false,now+1,wave.completeAt,wave.mode) : new CompoundTag());
                }
                jobs.remove(batch);
                try {if(produced && followers.containsKey(batch))resume(followers.get(batch),player,producedMembers);}
                finally {if(!produced || wave.remaining==0)finishFollow(followers,batch);}
                if(!produced || wave.remaining==0 || deadline-now-2>wave.remaining)break;
                group=AmberCrystals.members(level).stream().filter(m -> m.algorithm().hasUUID("batch") && m.algorithm().getUUID("batch").equals(batch)).collect(Collectors.toCollection(ArrayList::new));
            }
        }
    }
    private static boolean old(AmberCrystalBlockEntity crystal,UUID batch,int layer) {
        return crystal.algorithm.hasUUID("batch") && crystal.algorithm.getUUID("batch").equals(batch) && crystal.algorithm.getInt("layer")<layer;
    }
    private static boolean old(TransfiguredBlockEntity entity,UUID batch,int layer) {
        if(entity.blockData==null)return false;var algorithm=entity.blockData.getCompound("algorithm");
        return algorithm.hasUUID("batch") && algorithm.getUUID("batch").equals(batch) && algorithm.getInt("layer")<layer;
    }
    private static Member place(ServerPlayer player,UUID batch,Wave wave,Member source,BlockPos offset,Vec3 position) {
        var level=player.serverLevel();var pos=BlockPos.containing(position);
        if(!AmberCrystals.valid(player,pos) || player.isSpectator() || !player.mayBuild() || !level.mayInteract(player,pos))return null;
        var previous=level.getBlockEntity(pos);var previousState=level.getBlockState(pos);
        boolean replace = wave.mode == Mode.ALGORITHM;
        boolean replacing=replace && previous instanceof AmberCrystalBlockEntity crystal && old(crystal,batch,wave.layer);
        if(!level.getBlockState(pos).isAir() && !replacing)return null;
        var bounds=source.entity()!=null?source.entity().getBoundingBox().move(position.subtract(source.position())).deflate(1.0E-6):new AABB(pos).deflate(1.0E-6);
        for(var entity:level.getEntities(null,bounds))if(!(entity instanceof LivingEntity) && entity.canBeCollidedWith() && !(replace && entity instanceof TransfiguredBlockEntity carried && old(carried,batch,wave.layer)))return null;
        for(var at:BlockPos.betweenClosed(BlockPos.containing(bounds.minX,bounds.minY,bounds.minZ),BlockPos.containing(bounds.maxX,bounds.maxY,bounds.maxZ))) {
            if(replace && level.getBlockEntity(at) instanceof AmberCrystalBlockEntity crystal && old(crystal,batch,wave.layer))continue;
            var collision=level.getBlockState(at).getCollisionShape(level,at);
            if(!collision.isEmpty() && collision.toAabbs().stream().anyMatch(box -> box.move(at).intersects(bounds)))return null;
        }
        var tag=source.data(level);tag.putUUID("crystal_id",UUID.randomUUID());tag.putBoolean("grown",true);
        var algorithm=source.algorithm().copy();algorithm.putInt("layer",wave.layer);algorithm.putLong("offset",offset.asLong());tag.put("algorithm",algorithm);
        tag.put("growth",growth(wave.remaining,true,level.getGameTime()+1,wave.completeAt,wave.mode));
        Member created;
        if(source.entity()==null) {
            var state=source.state();
            var event=new BlockEvent.EntityPlaceEvent(
                BlockSnapshot.create(level.dimension(),level,pos),level.getBlockState(pos.below()),player) {
                @Override public BlockState getPlacedBlock() {return state;}
                @Override public BlockState getState() {return state;}
            };
            PathAbilityEffects.secondary(() -> NeoForge.EVENT_BUS.post(event));
            if(event.isCanceled() || level.getBlockEntity(pos)!=previous || !level.getBlockState(pos).equals(previousState))return null;
            if(replacing)level.removeBlock(pos,false);
            if(!level.setBlock(pos,state,3) || !(level.getBlockEntity(pos) instanceof AmberCrystalBlockEntity child))return null;
            child.loadWithComponents(tag,level.registryAccess());child.setChanged();AmberCrystals.register(level,child);created=new Member(child,null);
        } else {
            var parent=source.entity();var saved=parent.saveWithoutId(new CompoundTag());
            var child=new TransfiguredBlockEntity(SrpsEntities.TRANSFIGURED_BLOCK.get(),level);saved.putUUID("UUID",child.getUUID());child.load(saved);
            child.blockData=tag;child.setPos(position);child.setDeltaMovement(parent.getDeltaMovement());
            child.tickCount=parent.tickCount;child.fallDistance=parent.fallDistance;child.noPhysics=parent.noPhysics;
            child.horizontalCollision=parent.horizontalCollision;child.verticalCollision=parent.verticalCollision;child.setOnGround(parent.onGround());
            var appearance=child.appearance().copy();appearance.put("blockEntity",new CompoundTag());child.appearance(appearance);
            if(!level.addFreshEntity(child))return null;
            PhasingEntities.inherit(parent,child);if(replacing)level.removeBlock(pos,false);created=new Member(null,child);
        }
        if (replace) for(var entity:level.getEntities(null,bounds))if(entity instanceof TransfiguredBlockEntity carried && old(carried,batch,wave.layer))carried.discard();
        return created;
    }
}
