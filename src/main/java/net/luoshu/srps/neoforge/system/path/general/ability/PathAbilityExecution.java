package net.luoshu.srps.neoforge.system.path.general.ability;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;

import net.luoshu.srps.neoforge.network.PathMovementSync;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.PathDefinition;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.phys.Vec3;

public final class PathAbilityExecution {
    private static final ResourceKey<DamageType> DAMAGE=ResourceKey.create(Registries.DAMAGE_TYPE,ResourceLocation.parse("srps:ability_result"));
    public static final class Frame {
        private final List<java.util.UUID> crystals,growth;
        private final Double value;
        private final long deadline;
        private final List<Entity> targets;
        private final PathDirectionParameter direction;
        private final String charge;
        private final int filters;
        private final PathBlockParameter block;
        private final PathPositionParameter position;
        private final List<PathDefinition.Parameter> pathParameters;

        private Frame(Double value,List<Entity> targets,PathDirectionParameter direction,String charge,int filters,PathBlockParameter block,PathPositionParameter position,List<PathDefinition.Parameter> pathParameters,List<java.util.UUID> crystals,List<java.util.UUID> growth,long deadline) {
            this.deadline=deadline;
            this.crystals=List.copyOf(crystals);this.growth=List.copyOf(growth);
            this.value=value;this.targets=List.copyOf(targets);this.direction=direction;
            this.charge=charge;this.filters=filters;this.block=block;this.position=position;
            this.pathParameters=List.copyOf(pathParameters);
        }
        public static Frame empty() {return new Frame(null,List.of(),null,null,0,null,null,List.of(),List.of(),List.of(),Long.MAX_VALUE);}
        public List<PathDefinition.Parameter> pathParameters() {return pathParameters;}
        public boolean hasPathParameter(ResourceLocation id) {return pathParameters.stream().anyMatch(parameter -> parameter.id().equals(id));}
        public Frame provideParameters(List<PathDefinition.Parameter> parameters) {
            if(parameters.isEmpty())return this;
            return new Frame(value,targets,direction,charge,filters,block,position,java.util.stream.Stream.concat(pathParameters.stream(),parameters.stream()).distinct().toList(),crystals,growth,deadline);
        }
        public List<java.util.UUID> crystals() {return crystals;}
        public List<java.util.UUID> growth() {return growth;}
        public Frame withCrystals(List<java.util.UUID> crystals) {return new Frame(value,targets,direction,charge,filters,block,position,pathParameters,crystals,growth,deadline);}
        public Frame withGrowth(List<java.util.UUID> growth) {return new Frame(value,targets,direction,charge,filters,block,position,pathParameters,crystals,growth,deadline);}
        public long deadline() {return deadline;}
        public Frame withDeadline(long deadline) {return new Frame(value,targets,direction,charge,filters,block,position,pathParameters,crystals,growth,Math.min(this.deadline,deadline));}
        public Double value() {return value;}
        public List<Entity> targets() {return targets;}
        public boolean hasDirection() {return direction!=null;}
        public Vec3 direction() {return direction==null || direction.positional()?Vec3.ZERO:direction.resolve(Vec3.ZERO);}
        public PathDirectionParameter motionDirection() {return direction==null?PathDirectionParameter.fixed(Vec3.ZERO):direction;}
        public String charge() {return charge;}
        public int filters() {return filters;}
        public PathBlockParameter block() {return block;}
        public Frame withValue(Double value) {return new Frame(value,targets,direction,charge,filters,block,position,pathParameters,crystals,growth,deadline);}
        public Frame withTargets(List<Entity> targets) {return new Frame(value,targets,direction,charge,filters,block,position,pathParameters,crystals,growth,deadline);}
        public Frame withDirection(Vec3 direction) {return withMotionDirection(PathDirectionParameter.fixed(direction));}
        public Frame withMotionDirection(PathDirectionParameter direction) {return new Frame(value,targets,java.util.Objects.requireNonNull(direction),charge,filters,block,position,pathParameters,crystals,growth,deadline);}
        public Frame withCharge(String charge) {return new Frame(value,targets,direction,charge,filters,block,position,pathParameters,crystals,growth,deadline);}
        public Frame withFilters(int filters) {return new Frame(value,targets,direction,charge,filters,block,position,pathParameters,crystals,growth,deadline);}
        public Frame withBlock(PathBlockParameter block) {return new Frame(value,targets,direction,charge,filters,block,block==null?null:new PathPositionParameter(Vec3.atCenterOf(block.pos()),block.owner()),pathParameters,crystals,growth,deadline);}
        public PathPositionParameter position() {return position;}
        public Frame withPosition(PathPositionParameter position) {return new Frame(value,targets,direction,charge,filters,block,position,pathParameters,crystals,growth,deadline);}
    }
    private final ServerPlayer player;
    private final Entity other;
    private final double eventValue;
    private final PathAbilityMovement.Sample movement;
    private final PathAbilityCircuitState state;
    private long now;
    private final PathType path;
    private final List<PathDefinition.Parameter> pathParameters;
    private int root;
    private PathParameterSettlement settlement;
    private final Map<String,PathAbilityDesign.Node> nodes=new HashMap<>();
    private final Map<String,List<String>> next=new HashMap<>();
    private double spent,motionEnergy;
    private int remainingSteps=32768;
    private boolean exhausted;
    private final Map<String,Boolean> readyNodes=new HashMap<>();
    private final Map<Entity,Vec3> appliedMotion=new HashMap<>();
    private final Map<ServerPlayer,PathMovementSync.Impulse> playerImpulses=new HashMap<>();
    private record MotionChange(Entity target,Vec3 after,Vec3 impulse) {}

    private PathAbilityExecution(ServerPlayer player,Entity other,double eventValue,PathAbilityMovement.Sample movement,PathType path,PathAbilityRule.Trigger<?> trigger) {
        this.player=player;this.other=other;this.eventValue=eventValue;this.movement=movement;
        this.path=path;this.pathParameters=trigger.pathParameters(path);
        state=player.getData(SrpsPathData.CIRCUIT_STATE);now=PathRewards.time(player);
    }

    public static void trigger(ServerPlayer player,PathAbilityRule.Trigger<?> trigger,Entity other,double value) {
        trigger(player,trigger,other,value,PathAbilityMovement.Sample.EMPTY);
    }
    public static void trigger(ServerPlayer player,PathAbilityRule.Trigger<?> trigger,Entity other,double value,PathAbilityMovement.Sample movement) {
        trigger(player,trigger,other,value,movement,Frame.empty());
    }
    public static void triggerBlock(ServerPlayer player,PathAbilityRule.Trigger<?> trigger,net.minecraft.core.BlockPos pos) {
        if(!trigger.hasPosition())throw Texts.error("srps.path_ability_execution.text_6");
        trigger(player,trigger,null,1,PathAbilityMovement.Sample.EMPTY,Frame.empty().withBlock(new PathBlockParameter(pos)));
    }
    private static void trigger(ServerPlayer player,PathAbilityRule.Trigger<?> trigger,Entity other,double value,PathAbilityMovement.Sample movement,Frame initial) {
        if(player.getServer()==null || !player.getServer().isSameThread() || PathAbilityEffects.isSecondary()
            || !PathAbilityRule.Trigger.availableTypes().contains(trigger) || !Double.isFinite(value))return;
        for(var path:PathType.values())if(trigger.available(path) && PathAbilitySources.eligible(player,path))
            triggerPath(player,path,trigger,other,value,movement,initial);
    }
    private static void triggerPath(ServerPlayer player,PathType path,PathAbilityRule.Trigger<?> trigger,Entity other,double value,PathAbilityMovement.Sample movement,Frame initial) {
        var state=player.getData(SrpsPathData.CIRCUIT_STATE);state.activate(path);
        try {
            var graph=PathAbilityCircuits.graph(player,path);
            state.validate(player,path,graph);
            var roots=new LinkedHashSet<Integer>();var used=new LinkedHashSet<String>();
            for(var route:PathAbilityCircuits.activeRoutes(player,path)) {
                var rule=PathAbilitySources.rule(player,path,route.root());
                boolean matches=rule.trigger()==trigger && rule.matches(player,path);
                if(!matches || !rule.source().accepts(value)
                    || !state.sourceReady(path,route.root(),PathRewards.time(player)))continue;
                roots.add(route.root());route.steps().forEach(node -> used.add(node.id()));
            }
            if(roots.isEmpty())return;
            var execution=new PathAbilityExecution(player,other,value,movement,path,trigger);
            for(var node:graph.nodes())if(used.contains(node.id()))execution.nodes.put(node.id(),node);
            for(var edge:graph.edges())if(used.contains(edge.to()))execution.next.computeIfAbsent(edge.from(),key -> new ArrayList<>()).add(edge.to());
            state.status("srps.path_ability_execution.text_5");
            for(int root:roots) {
                execution.root=root;
                execution.settlement=new PathParameterSettlement(execution.pathParameters,PathData.getLevel(player,path),(parameter,points) -> {
                    parameter.settle().accept(player,points);
                });
                try {
                    for(var condition:PathAbilitySources.rule(player,path,root).modifiers())execution.settlement.passed(condition.node());
                    execution.walk(PathAbilityDesign.rootId(root),initial.provideParameters(execution.pathParameters));
                } finally {execution.settlement.release();}
            }
            execution.playerImpulses.forEach(PathMovementSync::sendImpulse);
            if(execution.spent>0) {
                state.status(Texts.component("srps.path_ability_execution.text_4", PathAbilityDesign.Node.number(execution.spent)));
            } else if(execution.motionEnergy>0)state.status("srps.path_ability_execution.text_3");
            if(execution.exhausted)state.status("srps.path_ability_execution.text_1");
        } catch(IllegalArgumentException error) {state.status(Texts.message(error));}
    }

    public void recordMotion(double energy) {motionEnergy+=energy;}
    public ServerPlayer player() {return player;}
    public PathType path() {return path;}
    public List<PathDefinition.Parameter> pathParameters() {return pathParameters;}
    public boolean hasPathParameter(ResourceLocation id) {return pathParameters.stream().anyMatch(parameter -> parameter.id().equals(id));}
    public PathParameterSettlement settlement() {return settlement;}
    public Entity eventEntity() {return other;}
    public double eventValue() {return eventValue;}
    public PathAbilityCircuitState state() {return state;}
    public long time() {return now;}
    public PathAbilityMovement.Sample movement() {return movement;}
    public boolean ready(String node) {return readyNodes.computeIfAbsent(node,id -> state.ready(id,now));}
    public void defer(PathAbilityDesign.Node node,Frame input,int ticks) {
        if(ticks<20 || ticks>100)throw Texts.error("srps.path_ability_execution.text_2");
        if(input.deadline()<=now)return;
        int delay=(int)Math.min(ticks,input.deadline()-now-1);
        if(delay==0) {settlement.passed(node,input.pathParameters());walk(node.id(),input);return;}
        int source=root;var level=player.level();
        var graph=PathAbilityCircuits.graph(player,path);
        var sources=player.getData(SrpsPathData.ABILITY_SOURCES);
        var deferredSettlement=settlement;deferredSettlement.retain();
        boolean scheduled=state.defer(path,source,now+delay,() -> {
            try {
                if(player.isRemoved() || !player.isAlive() || player.hasDisconnected() || player.level()!=level
                    || !PathAbilitySources.eligible(player,path) || !graph.equals(PathAbilityCircuits.graph(player,path))
                    || !sources.equals(player.getData(SrpsPathData.ABILITY_SOURCES)))return;
                state.activate(path);now=PathRewards.time(player);root=source;settlement=deferredSettlement;
                readyNodes.clear();appliedMotion.clear();playerImpulses.clear();
                state.validate(player,path,graph);
                if(now<input.deadline())walk(node.id(),input);
                playerImpulses.forEach(PathMovementSync::sendImpulse);
                if(exhausted)state.status("srps.path_ability_execution.text_1");
            } catch(IllegalArgumentException error) {state.status(Texts.message(error));}
            finally {deferredSettlement.release();}
        },deferredSettlement::release);
        if(scheduled)deferredSettlement.passed(node,input.pathParameters());else deferredSettlement.release();
    }
    public Continuation continueAfter(PathAbilityDesign.Node node) {return new Continuation(node.id());}
    public final class Continuation implements AutoCloseable {
        private final String from;
        private final int source=root;
        private final net.minecraft.world.level.Level level=player.level();
        private final PathAbilityDesign.Graph graph=PathAbilityCircuits.graph(player,path);
        private final PathAbilitySourceConfig sources=player.getData(SrpsPathData.ABILITY_SOURCES);
        private final PathParameterSettlement retained=settlement;
        private boolean closed;
        private Continuation(String from) {this.from=from;retained.retain();}
        public boolean active() {
            if(!closed && (exhausted || player.isRemoved() || !player.isAlive() || player.hasDisconnected() || player.level()!=level
                || !PathAbilitySources.eligible(player,path) || !graph.equals(PathAbilityCircuits.graph(player,path))
                || !sources.equals(player.getData(SrpsPathData.ABILITY_SOURCES))))close();
            return !closed;
        }
        public void resume(Frame input) {
            if(!active() || PathRewards.time(player)>=input.deadline())return;
            try {
                state.activate(path);now=PathRewards.time(player);root=source;settlement=retained;
                readyNodes.clear();appliedMotion.clear();playerImpulses.clear();
                state.validate(player,path,graph);walk(from,input);
                playerImpulses.forEach(PathMovementSync::sendImpulse);
                if(exhausted) {state.status("srps.path_ability_execution.text_1");close();}
            } catch(IllegalArgumentException error) {state.status(Texts.message(error));close();}
        }
        @Override public void close() {if(!closed) {closed=true;retained.release();}}
    }
    private void walk(String from,Frame input) {
        var children=next.getOrDefault(from,List.of());
        for(String id:children) {
            if(!allowStep())return;
            var node=nodes.get(id);
            node.kind().definition().validateParameters(node,input.pathParameters());
            settlement.ensureParameters(input.pathParameters());
            boolean passed=false;
            for(var frame:node.kind().definition().executeFrames(this,node,input)) {
                if(!passed) {settlement.passed(node,input.pathParameters());passed=true;}
                if(!allowStep())return;
                walk(id,frame.provideParameters(node.kind().definition().providedPathParameters(node)));
            }
        }
    }
    private boolean allowStep() {
        if(remainingSteps>0) {remainingSteps--;return true;}
        exhausted=true;return false;
    }

    public double applyMotion(double amount,List<Entity> targets,PathDirectionParameter direction,boolean replace) {
        if(targets.isEmpty())return 0;
        var changes=new ArrayList<MotionChange>();double total=0;
        for(var target:targets) {
            if(target.isPassenger() || !canMove(player,target))continue;
            var vector=direction.resolve(target.position());
            if(!PathAbilityMovement.finite(vector) || vector.lengthSqr()<1e-10)continue;
            Vec3 requested=vector.normalize().scale(amount);
            Vec3 before=appliedMotion.getOrDefault(target,target.getKnownMovement());
            Vec3 change=replace?requested.subtract(before):requested;
            Vec3 after=before.add(change);
            double actual=after.subtract(before).length();
            if(actual<=1e-8)continue;
            changes.add(new MotionChange(target,after,after.subtract(before)));total+=actual;
        }
        if(total<=0 || !PathAbilityEffects.spend(player,total*2))return 0;
        for(var change:changes) {
            var target=change.target();appliedMotion.put(target,change.after());
            if(target instanceof ServerPlayer receiver) {
                Vec3 value=replace?change.after():change.impulse();
                playerImpulses.merge(receiver,new PathMovementSync.Impulse(value.x,value.y,value.z,replace),PathMovementSync.Impulse::then);
                PathAbilityMovement.flight(player,receiver,path);
            } else {target.setDeltaMovement(change.after());target.hurtMarked=true;}
        }
        motionEnergy+=total*2;return total;
    }

    public double applyHealth(double value,Entity target,boolean heal) {
        if(target==null || !target.isAlive() || target.isSpectator() || target.level()!=player.level())return 0;
        double amount=value;
        if(heal) {
            if(!(target instanceof LivingEntity living))return 0;
            amount=Math.min(amount,living.getMaxHealth()-living.getHealth());
        } else if(!canHarmEntity(player,target))return 0;
        if(amount<=1e-8)return 0;
        float before=target instanceof LivingEntity living?living.getHealth():0;
        boolean[] damaged={false};double requested=amount;
        if(!PathAbilityEffects.spend(player,requested*2))return 0;
        PathAbilityEffects.secondary(() -> {
            if(heal)((LivingEntity)target).heal((float)requested);
            else damaged[0]=target.hurt(new DamageSource(player.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE),player),(float)requested);
        });
        double actual=target instanceof LivingEntity living?Math.clamp(heal?living.getHealth()-before:before-living.getHealth(),0,requested):(damaged[0]?requested:0);

        spent+=actual;
        return actual;
    }

    public static List<Entity> rangeTargets(ServerPlayer player,Entity center,double radius,boolean excludeSelf) {
        return player.level().getEntities((Entity)null,center.getBoundingBox().inflate(radius),
            target -> (!excludeSelf || target!=player) && target.distanceToSqr(center)<=radius*radius);
    }
    public static List<Entity> rangeTargets(ServerPlayer player,Vec3 center,double radius,boolean excludeSelf) {
        return player.level().getEntities((Entity)null,new net.minecraft.world.phys.AABB(center,center).inflate(radius),
            target -> (!excludeSelf || target!=player) && target.position().distanceToSqr(center)<=radius*radius);
    }
    private static boolean canHarmEntity(ServerPlayer player,Entity target) {
        if(target instanceof LivingEntity living)return canHarm(player,living);
        return target!=player && target.isAlive() && !target.isSpectator() && !target.isInvulnerable()
            && target.level()==player.level() && !player.isAlliedTo(target) && !target.isAlliedTo(player);
    }
    private static boolean canMove(ServerPlayer player,Entity target) {return target==player || canHarmEntity(player,target);}

    public static boolean canHarm(ServerPlayer player,LivingEntity target) {
        return target!=player && target.isAlive() && !target.isSpectator() && !target.isInvulnerable()
            && target.level()==player.level() && !player.isAlliedTo(target) && !target.isAlliedTo(player)
            && !(target instanceof TamableAnimal pet && player.getUUID().equals(pet.getOwnerUUID()))
            && (!(target instanceof ServerPlayer opponent) || !opponent.getAbilities().invulnerable
                && player.serverLevel().getServer().isPvpAllowed() && player.canHarmPlayer(opponent));
    }
}
