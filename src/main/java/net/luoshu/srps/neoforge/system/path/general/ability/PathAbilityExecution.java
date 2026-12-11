package net.luoshu.srps.neoforge.system.path.general.ability;

import com.google.common.base.Suppliers;
import net.luoshu.srps.neoforge.entity.misc.HuntArrow;
import net.luoshu.srps.neoforge.system.skill.ImaginaryEnergyRelease;
import net.luoshu.srps.neoforge.registry.SrpsAbilityNodes;
import net.luoshu.srps.neoforge.system.skill.BoxScan;
import java.util.function.Supplier;
import net.luoshu.srps.neoforge.system.path.destruction.Ravage;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;

import net.luoshu.srps.neoforge.network.PathMovementSync;
import java.util.*;
import net.luoshu.srps.neoforge.item.PathReferencePage;
import net.luoshu.srps.neoforge.item.PathAccessory;
import net.minecraft.world.item.ItemStack;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.general.*;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.*;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.skill.ImaginaryEnergyImpact;
import net.luoshu.srps.neoforge.system.path.content.BoxSelection;
import net.luoshu.srps.neoforge.system.path.content.TransfiguredBlocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;

public final class PathAbilityExecution {
    private static final ResourceKey<DamageType> DAMAGE=ResourceKey.create(Registries.DAMAGE_TYPE,ResourceLocation.parse("srps:ability_result"));
    public record Area(Vec3 center, double radius) {}
    public static final class Frame {
        private final List<UUID> crystals,growth;
        private final Area area;
        private final List<Ravage.Hit> hits;
        private final Double value;
        private final long deadline;
        private final List<Entity> targets;
        private final PathDirectionParameter direction;
        private final String charge;
        private final int filters;
        private final PathBlockParameter block;
        private final PathPositionParameter position;
        private final List<PathDefinition.Parameter> pathParameters;

        private Frame(Double value,List<Entity> targets,PathDirectionParameter direction,String charge,int filters,PathBlockParameter block,PathPositionParameter position,List<PathDefinition.Parameter> pathParameters,List<UUID> crystals,List<UUID> growth,long deadline,Area area,List<Ravage.Hit> hits) {
            this.hits=List.copyOf(hits);
            this.area=area;
            this.deadline=deadline;
            this.crystals=List.copyOf(crystals);this.growth=List.copyOf(growth);
            this.value=value;this.targets=targets==null?null:List.copyOf(targets);this.direction=direction;
            this.charge=charge;this.filters=filters;this.block=block;this.position=position;
            this.pathParameters=List.copyOf(pathParameters);
        }
        public static Frame empty() {return new Frame(null,null,null,null,0,null,null,List.of(),List.of(),List.of(),Long.MAX_VALUE,null,List.of());}
        public List<PathDefinition.Parameter> pathParameters() {return pathParameters;}
        public boolean hasPathParameter(ResourceLocation id) {return pathParameters.stream().anyMatch(parameter -> parameter.id().equals(id));}
        public Frame provideParameters(List<PathDefinition.Parameter> parameters) {
            if(parameters.isEmpty())return this;
            return new Frame(value,targets,direction,charge,filters,block,position,Stream.concat(pathParameters.stream(),parameters.stream()).distinct().toList(),crystals,growth,deadline,area,hits);
        }
        public List<Ravage.Hit> hits() {return hits;}
        public Frame withHits(List<Ravage.Hit> hits) {
            return new Frame(value,targets,direction,charge,filters,block,position,pathParameters,crystals,growth,deadline,area,hits);
        }
        public Area area() {return area;}
        public Frame withArea(Area area) {
            if (this.area == area) return this;
            return new Frame(value,targets,direction,charge,filters,block,position,pathParameters,crystals,growth,deadline,area,hits);
        }
        public List<UUID> crystals() {return crystals;}
        public List<UUID> growth() {return growth;}
        public Frame withCrystals(List<UUID> crystals) {return new Frame(value,targets,direction,charge,filters,block,position,pathParameters,crystals,growth,deadline,area,hits);}
        public Frame withGrowth(List<UUID> growth) {return new Frame(value,targets,direction,charge,filters,block,position,pathParameters,crystals,growth,deadline,area,hits);}
        public long deadline() {return deadline;}
        public Frame withDeadline(long deadline) {return new Frame(value,targets,direction,charge,filters,block,position,pathParameters,crystals,growth,Math.min(this.deadline,deadline),area,hits);}
        public Double value() {return value;}
        public boolean hasTargets() {return targets!=null;}
        public List<Entity> targets() {return targets==null?List.of():targets;}
        public boolean hasDirection() {return direction!=null;}
        public Vec3 direction() {return direction==null || direction.positional()?Vec3.ZERO:direction.resolve(Vec3.ZERO);}
        public PathDirectionParameter motionDirection() {return direction==null?PathDirectionParameter.fixed(Vec3.ZERO):direction;}
        public String charge() {return charge;}
        public int filters() {return filters;}
        public PathBlockParameter block() {return block;}
        public Frame withValue(Double value) {return new Frame(value,targets,direction,charge,filters,block,position,pathParameters,crystals,growth,deadline,area,hits);}
        public Frame withTargets(List<Entity> targets) {return new Frame(value,Objects.requireNonNull(targets),direction,charge,filters,block,position,pathParameters,crystals,growth,deadline,area,hits);}
        public Frame withDirection(Vec3 direction) {return withMotionDirection(PathDirectionParameter.fixed(direction));}
        public Frame withMotionDirection(PathDirectionParameter direction) {return new Frame(value,targets,Objects.requireNonNull(direction),charge,filters,block,position,pathParameters,crystals,growth,deadline,area,hits);}
        public Frame withCharge(String charge) {return new Frame(value,targets,direction,charge,filters,block,position,pathParameters,crystals,growth,deadline,area,hits);}
        public Frame withFilters(int filters) {return new Frame(value,targets,direction,charge,filters,block,position,pathParameters,crystals,growth,deadline,area,hits);}
        public Frame withBlock(PathBlockParameter block) {
            return withBlockAt(block,block==null?null:new PathPositionParameter(Vec3.atCenterOf(block.pos()),block.owner()));
        }
        public Frame withBlockAt(PathBlockParameter block,PathPositionParameter position) {
            return withBlockAt(block,position,null);
        }
        public Frame withBlockAt(PathBlockParameter block,PathPositionParameter position,Area area) {
            return new Frame(value,targets,direction,charge,filters,block,position,pathParameters,crystals,growth,deadline,area,hits);
        }
        public PathPositionParameter position() {return position;}
        public Frame withPosition(PathPositionParameter position) {return new Frame(value,targets,direction,charge,filters,block,position,pathParameters,crystals,growth,deadline,null,hits);}
    }
    private final ServerPlayer player;
    private ImaginaryEnergyImpact particleImpact;
    public ImaginaryEnergyImpact particleImpact() {return particleImpact;}
    private final Entity other;
    private final double eventValue;
    private final Double offeredNumber;
    private final List<Entity> offeredTargets;
    private final PathDirectionParameter offeredDirection;
    private final PathAbilityRule.Trigger<?> trigger;
    private final PathAbilityMovement.Sample movement;
    private final PathAbilityCircuitState state;
    private final PathAbilityDesign.Graph graph;
    private final PathAbilitySourceConfig editorSources;
    private long now;
    private final PathType path;
    private final List<PathDefinition.Parameter> pathParameters;
    private int root;
    private final long activation;
    private PathParameterSettlement settlement;
    private final Map<String,PathAbilityDesign.Node> nodes=new HashMap<>();
    private final Map<String,List<String>> next=new HashMap<>();
    private double spent,motionEnergy;
    private final Map<PathAbilityDesign.Node,Set<String>> checkedUnlocks=new IdentityHashMap<>();
    private int remainingSteps=32768;
    private boolean exhausted;
    private final Map<String,Boolean> readyNodes=new HashMap<>();
    private final Map<Entity,Vec3> appliedMotion=new HashMap<>();
    private final Map<ServerPlayer,PathMovementSync.Impulse> playerImpulses=new HashMap<>();
    private record MotionChange(Entity target,Vec3 after) {}

    private PathAbilityExecution(ServerPlayer player,Entity other,double eventValue,PathAbilityMovement.Sample movement,PathType path,PathAbilityRule.Trigger<?> trigger,
                                 PathAbilityCircuitState state,PathAbilityDesign.Graph graph,PathAbilitySourceConfig editorSources) {
        this.player=player;this.other=other;this.eventValue=eventValue;this.movement=movement;
        this.path=path;this.pathParameters=trigger.pathParameters(path);this.trigger=trigger;
        this.offeredNumber=trigger.provides(PathNodeType.ValueType.NUMBER)?eventValue:null;
        this.offeredTargets=other!=null && trigger.provides(PathNodeType.ValueType.ENTITY)?List.of(other):List.of();
        this.offeredDirection=trigger.provides(PathNodeType.ValueType.VECTOR) && movement.movement().lengthSqr()>0
            ?PathDirectionParameter.fixed(movement.movement().normalize()):null;
        this.activation=state.nextActivation();
        this.state=state;this.graph=graph;this.editorSources=editorSources;now=PathRewards.time(player);
    }

    public static void trigger(ServerPlayer player,PathAbilityRule.Trigger<?> trigger,Entity other,double value) {
        trigger(player,trigger,other,value,PathAbilityMovement.Sample.EMPTY);
    }
    public static void trigger(ServerPlayer player,PathAbilityRule.Trigger<?> trigger,Entity other,double value,PathAbilityMovement.Sample movement) {
        trigger(player,trigger,other,value,movement,Frame.empty());
    }
    public static void triggerBlock(ServerPlayer player,PathAbilityRule.Trigger<?> trigger,BlockPos pos) {
        if(!trigger.hasPosition())throw Texts.error("srps.path_ability_execution.text_6");
        trigger(player,trigger,null,1,PathAbilityMovement.Sample.EMPTY,Frame.empty().withBlock(new PathBlockParameter(pos)));
    }
    public static void triggerAt(ServerPlayer player,PathAbilityRule.Trigger<?> trigger,Entity other,double value,PathPositionParameter position) {
        if(!trigger.hasPosition())throw Texts.error("srps.path_ability_execution.text_6");
        trigger(player,trigger,other,value,PathAbilityMovement.Sample.EMPTY,Frame.empty().withPosition(position));
    }
    private static void trigger(ServerPlayer player,PathAbilityRule.Trigger<?> trigger,Entity other,double value,PathAbilityMovement.Sample movement,Frame initial) {
        trigger(player,trigger,other,value,movement,initial,null);
    }
    public static BoxScan previewBoxes(ServerPlayer player,int projectileId) {
        var hit=Suppliers.memoize(() -> ImaginaryEnergyRelease.predictFlight(player));
        var forecast=new HashSet<BlockPos>();
        for(var path:PathType.values())if(PathAbilitySources.eligible(player,path)) {
            previewBoxes(player,path,PathAbilityCircuits.activeRoutes(player,path),player.getData(SrpsPathData.ABILITY_SOURCES).rules(path),
                player.getData(SrpsPathData.CIRCUIT_STATE),hit,forecast);
        }
        var inventory=player.getInventory();
        for(int i=0;i<inventory.getContainerSize();i++) {
            var page=PathReferencePage.chargedContent(inventory.getItem(i));
            if(page==null)continue;
            var preset=page.preset().resolve(player.registryAccess());
            if(preset!=null)previewBoxes(player,preset.path,preset.routes,preset.snapshot.rules(),
                player.getData(SrpsPathData.REFERENCE_STATES).get(page.copy()),hit,forecast);
        }
        return new BoxScan(player,projectileId,forecast,forecast.isEmpty()?0:hit.get().orElseThrow().ticks());
    }

    private static void previewBoxes(ServerPlayer player,PathType path,List<PathAbilityDesign.Route> routes,List<PathAbilityRule> rules,
                                     PathAbilityCircuitState state,Supplier<Optional<ImaginaryEnergyRelease.Forecast>> impact,Set<BlockPos> forecast) {
        for(var route:routes) {
            var rule=rules.get(route.root());
            var steps=route.steps();
            if(rule.trigger()!=SrpsTriggers.IMAGINARY_ENERGY_HIT || !rule.modifiers().isEmpty() || steps.size()!=2
                || route.output().kind()!=SrpsAbilityNodes.BOX_SELECT)continue;
            var selection=state==null?null:state.selected(path,route.root(),route.output().id(),player.level().dimension());
            if(selection!=null && selection.hasSelection())continue;
            impact.get().ifPresent(hit -> forecast.addAll(BoxSelection.previewCapture(player,hit.impact(),steps.getFirst())));
        }
    }

    public static void triggerParticle(ServerPlayer player,Entity other,double energy,PathPositionParameter position,ImaginaryEnergyImpact impact) {
        var initial = Frame.empty().withPosition(position);
        trigger(player,SrpsTriggers.IMAGINARY_ENERGY_HIT,other,energy,PathAbilityMovement.Sample.EMPTY,initial,impact);
    }
    private static void trigger(ServerPlayer player,PathAbilityRule.Trigger<?> trigger,Entity other,double value,PathAbilityMovement.Sample movement,Frame initial,ImaginaryEnergyImpact impact) {
        if(player.getServer()==null || !player.getServer().isSameThread() || PathAbilityEffects.isSecondary()
            || !PathAbilityRule.Trigger.availableTypes().contains(trigger) || !Double.isFinite(value))return;
        if((trigger==SrpsTriggers.HURT || trigger==SrpsTriggers.HIT) && value>0)
            initial=initial.withHits(List.of(new Ravage.Hit(value)));
        for(var path:PathType.values())if(trigger.available(path) && PathAbilitySources.eligible(player,path))
            triggerPath(player,path,trigger,other,value,movement,initial,null,null,impact);
        if(!player.isAlive() || player.isSpectator())return;
        var inventory=player.getInventory();
        for(int i=0;i<inventory.getContainerSize();i++) {
            var stack=inventory.getItem(i);
            var inscription=PathReferencePage.chargedContent(stack);
            if(inscription==null)continue;
            var preset=inscription.preset().resolve(player.registryAccess());
            if(preset!=null && preset.snapshot.rules().stream().anyMatch(rule -> rule.trigger()==trigger))
                triggerPath(player,preset.path,trigger,other,value,movement,initial,preset,stack,impact);
        }
    }
    private static void triggerPath(ServerPlayer player,PathType path,PathAbilityRule.Trigger<?> trigger,Entity other,double value,PathAbilityMovement.Sample movement,Frame initial,
                                    PathReferencePreset page,ItemStack stack,ImaginaryEnergyImpact impact) {
        var editorSources=page==null?player.getData(SrpsPathData.ABILITY_SOURCES):null;
        var inscription=stack==null?null:PathReferencePage.assignCopyId(stack);
        var state=page==null?player.getData(SrpsPathData.CIRCUIT_STATE)
            :player.getData(SrpsPathData.REFERENCE_STATES).computeIfAbsent(inscription.copy(),id -> new PathAbilityCircuitState());
        state.activate(path);
        try {
            var graph=page==null?PathAbilityCircuits.graph(player,path):page.snapshot.graph();
            if(page==null)state.validate(player,path,graph);
            var routes=page==null?PathAbilityCircuits.activeRoutes(player,path):page.routes;
            var rules=page==null?editorSources.rules(path):page.snapshot.rules();
            var roots=new LinkedHashSet<Integer>();var used=new LinkedHashSet<String>();
            for(var route:routes) {
                var rule=rules.get(route.root());
                boolean matches=rule.trigger()==trigger && rule.matches(player,path);
                if(!matches || !rule.source().accepts(value)
                    || trigger.sourceCooldown() && !state.sourceReady(path,route.root(),PathRewards.time(player)))continue;
                if(page!=null && route.output().kind().definition().usesResultCooldown(trigger)
                    && !state.ready(route.output().id(),PathRewards.time(player)))continue;
                roots.add(route.root());route.steps().forEach(node -> used.add(node.id()));
            }
            if(roots.isEmpty())return;
            if(inscription!=null) {
                if(!PathReferencePage.spendUse(stack,inscription,PathRewards.time(player)))return;
                player.getInventory().setChanged();
            }
            var execution=new PathAbilityExecution(player,other,value,movement,path,trigger,state,graph,editorSources);
            execution.particleImpact=impact;
            if(!initial.hits().isEmpty() && !execution.hasPathParameter(SrpsPaths.RAVAGE.id()))
                initial=initial.withHits(List.of());
            for(var node:graph.nodes())if(used.contains(node.id()))execution.nodes.put(node.id(),node);
            for(var edge:graph.edges())if(used.contains(edge.to()))execution.next.computeIfAbsent(edge.from(),key -> new ArrayList<>()).add(edge.to());
            state.status("srps.path_ability_execution.text_5");
            for(int root:roots) {
                execution.root=root;
                execution.settlement=new PathParameterSettlement(execution.pathParameters,PathData.getLevel(player,path),trigger,
                    (parameter,points) -> parameter.settle().accept(player,points));
                try {
                    for(var condition:rules.get(root).modifiers())execution.settlement.passed(condition.node());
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
    public PathType editorEffectOwner() {return editorSources==null?null:path;}
    private boolean stillActive(Level level) {
        if(player.isRemoved() || !player.isAlive() || player.isSpectator() || player.hasDisconnected() || player.level()!=level)return false;
        return editorSources==null || PathAbilitySources.eligible(player,path) && graph.equals(PathAbilityCircuits.graph(player,path))
            && editorSources.equals(player.getData(SrpsPathData.ABILITY_SOURCES));
    }
    public List<PathDefinition.Parameter> pathParameters() {return pathParameters;}
    public boolean hasPathParameter(ResourceLocation id) {return pathParameters.stream().anyMatch(parameter -> parameter.id().equals(id));}
    public PathParameterSettlement settlement() {return settlement;}
    public Entity eventEntity() {return other;}
    public double optionalNumber(Frame input,double fallback) {
        if(input.value()!=null)return input.value();
        return offeredNumber==null?fallback:offeredNumber;
    }
    public List<Entity> optionalTargets(Frame input,Entity fallback) {
        if(input.hasTargets())return input.targets();
        if(!offeredTargets.isEmpty())return offeredTargets;
        return fallback==null?List.of():List.of(fallback);
    }
    public Entity targetOrSelf(Frame input) {
        var targets=optionalTargets(input,player);
        return targets.isEmpty()?null:targets.getFirst();
    }
    public PathDirectionParameter optionalDirection(Frame input) {
        return input.hasDirection()?input.motionDirection():offeredDirection;
    }
    public Entity injuredEntity() {return trigger==SrpsTriggers.HURT?player:trigger==SrpsTriggers.HIT?other:null;}
    public double eventValue() {return eventValue;}
    public PathAbilityCircuitState state() {return state;}
    public boolean endsUnbranchedRoute(PathAbilityDesign.Node node) {
        if(next.containsKey(node.id()))return false;
        String current=PathAbilityDesign.rootId(root);
        for(int i=0;i<nodes.size();i++) {
            var children=next.get(current);
            if(children==null || children.size()!=1)return false;
            current=children.getFirst();
            if(current.equals(node.id()))return true;
        }
        return false;
    }
    public List<BoxSelection> previousSelections(String producer) {
        return state.previousSelections(root,producer,activation,player.level().dimension());
    }
    private final Set<PathBlockParameter> largeTerrainMoves=Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<BlockPos> scannedCells=new LinkedHashSet<>();
    private final Set<BoxSelection> terrainSelections=new LinkedHashSet<>();
    public Frame boxSelect(PathAbilityDesign.Node node,Frame input) {
        if(!trigger.imaginaryEnergy() || input.block()==null || input.position()==null
            || input.position().dimension().filter(key -> !player.level().dimension().equals(key)).isPresent())return null;
        var selection=state.selection(root,node.id(),player.level().dimension());
        if(input.block().generation()==null)terrainSelections.add(selection);
        var result=selection.apply(player,activation,input);
        if(result!=null && !selection.collecting() && result.block().generation()==null && result.block().positions().size()>64)
            largeTerrainMoves.add(result.block());
        if(result!=null && selection.collecting() && particleImpact!=null && particleImpact.boxScan()!=null) {
            scannedCells.addAll(result.block().positions());
            for(var entity:result.block().entities())scannedCells.add(entity.blockPosition());
        }
        return result;
    }
    public long time() {return now;}
    public PathAbilityMovement.Sample movement() {return movement;}
    public boolean ready(String node) {return readyNodes.computeIfAbsent(node,id -> state.ready(id,now));}
    public boolean usesResultCooldown(PathAbilityDesign.Node node) {return node.kind().definition().usesResultCooldown(trigger);}
    public void defer(PathAbilityDesign.Node node,Frame input,int ticks) {
        if(ticks<20 || ticks>100)throw Texts.error("srps.path_ability_execution.text_2");
        if(input.deadline()<=now)return;
        int delay=(int)Math.min(ticks,input.deadline()-now-1);
        if(delay==0) {settlement.passed(node,input.pathParameters());walk(node.id(),input);return;}
        int source=root;var level=player.level();
        var deferredSettlement=settlement;deferredSettlement.retain();
        boolean scheduled=state.defer(path,source,now+delay,() -> {
            try {
                if(!stillActive(level))return;
                state.activate(path);now=PathRewards.time(player);root=source;settlement=deferredSettlement;
                readyNodes.clear();appliedMotion.clear();playerImpulses.clear();
                if(editorSources!=null)state.validate(player,path,graph);
                if(now<input.deadline())walk(node.id(),input);
                playerImpulses.forEach(PathMovementSync::sendImpulse);
                if(exhausted)state.status("srps.path_ability_execution.text_1");
            } catch(IllegalArgumentException error) {state.status(Texts.message(error));}
            finally {deferredSettlement.release();}
        },deferredSettlement::release,trigger.sourceCooldown());
        if(scheduled)deferredSettlement.passed(node,input.pathParameters());else deferredSettlement.release();
    }
    public Continuation continueAfter(PathAbilityDesign.Node node) {return new Continuation(node.id());}
    public final class Continuation implements AutoCloseable {
        private final String from;
        private final int source=root;
        private final Level level=player.level();
        private final PathParameterSettlement retained=settlement;
        private boolean closed;
        private Continuation(String from) {this.from=from;retained.retain();state.retainContinuation();}
        public boolean nextTick(Runnable task,Runnable cancel) {
            return !closed && state.defer(path,source,PathRewards.time(player)+1,task,cancel,false);
        }
        public boolean active() {
            if(!closed && (exhausted || !stillActive(level)))close();
            return !closed;
        }
        public void resume(Frame input) {resumeAll(List.of(input));}
        public void resumeAll(List<Frame> inputs) {
            if(!active() || inputs.isEmpty())return;
            try {
                state.activate(path);now=PathRewards.time(player);root=source;settlement=retained;
                readyNodes.clear();appliedMotion.clear();playerImpulses.clear();
                if(editorSources!=null)state.validate(player,path,graph);
                for(var input:inputs) {
                    if(exhausted)break;
                    if(now<input.deadline())walk(from,input);
                }
                playerImpulses.forEach(PathMovementSync::sendImpulse);
                if(exhausted) {state.status("srps.path_ability_execution.text_1");close();}
            } catch(IllegalArgumentException error) {state.status(Texts.message(error));close();}
        }
        @Override public void close() {if(!closed) {closed=true;state.releaseContinuation();retained.release();}}
    }
    private void walk(String from,Frame input) {
        try {walkChildren(from,input);}
        finally {
            for(var selection:terrainSelections)selection.showTerrainResult(player,activation);
            terrainSelections.clear();
            if(!scannedCells.isEmpty()) {
                particleImpact.boxScan().capture(scannedCells);
                scannedCells.clear();
            }
        }
    }
    private void walkChildren(String from,Frame input) {
        walkChildren(from,input,null);
    }
    private void walkChildren(String from,Frame input,Set<String> credited) {
        var children=next.getOrDefault(from,List.of());
        for(String id:children) {
            if(!allowStep())return;
            var node=nodes.get(id);
            if(editorSources!=null) {
                var owned=PathNodeUnlocks.owned(player);
                if(checkedUnlocks.get(node)!=owned) {
                    PathNodeUnlocks.validate(player,node);
                    checkedUnlocks.put(node,owned);
                }
            }
            node.kind().definition().validateOrigin(trigger);
            node.kind().definition().validateParameters(node,input.pathParameters());
            settlement.ensureParameters(input.pathParameters());
            node=PathDefinition.Parameter.forExecution(node,player,input.pathParameters());
            if(node.kind()==SrpsAbilityNodes.TRANSFIGURE && largeTerrainMoves.contains(input.block()) && isSpreadTail(id)) {
                if(ready(id))new SpreadRelease(node,input).run();
                continue;
            }
            var box=node.kind()==SrpsAbilityNodes.BLOCK_RANGE?onlyChild(id,SrpsAbilityNodes.BOX_SELECT):null;
            var rangeSelection=box==null?null:state.selection(root,box.id(),player.level().dimension());
            boolean passed=false;
            for(var frame:node.kind().definition().executeFrames(this,node,input)) {
                if(!passed) {
                    if(credited==null || credited.add(id))settlement.passed(node,input.pathParameters());
                    passed=true;
                }
                if(!allowStep())return;
                walkChildren(id,frame.provideParameters(node.kind().definition().providedPathParameters(node)),credited);
                if(rangeSelection!=null && rangeSelection.finishedTerrainMove(activation))break;
            }
        }
    }
    private PathAbilityDesign.Node onlyChild(String parent,PathAbilityDesign.Kind kind) {
        var ids=next.getOrDefault(parent,List.of());
        if(ids.size()!=1)return null;
        var child=nodes.get(ids.getFirst());
        return child.kind()==kind?child:null;
    }
    private boolean isSpreadTail(String id) {
        if(trigger!=SrpsTriggers.IMAGINARY_ENERGY_HIT)return false;
        var phase=onlyChild(id,SrpsAbilityNodes.IGNORE_COLLISION);
        var toward=phase==null?null:onlyChild(phase.id(),SrpsAbilityNodes.DIRECTION);
        if(toward==null || toward.preset()!=6)return false;
        var reverse=onlyChild(toward.id(),SrpsAbilityNodes.DIRECTION);
        if(reverse==null || reverse.preset()!=5)return false;
        var motion=onlyChild(reverse.id(),SrpsAbilityNodes.MOTION);
        return motion!=null && !next.containsKey(motion.id());
    }
    private final class SpreadRelease implements Runnable {
        private final PathAbilityDesign.Node node;
        private final Frame input;
        private final Level level=player.level();
        private final int source=root;
        private final PathParameterSettlement retained=settlement;
        private final Set<String> credited=new HashSet<>();
        private final List<BlockState> expected;
        private final double seconds;
        private int cursor;

        SpreadRelease(PathAbilityDesign.Node node,Frame input) {
            this.node=node;this.input=input;seconds=optionalNumber(input,1);
            expected=input.block().positions().stream().map(level::getBlockState).toList();
            retained.retain();
        }
        @Override public void run() {
            boolean scheduled=false;
            try {
                long current=PathRewards.time(player);
                if(!stillActive(level) || exhausted || current>=input.deadline())return;
                state.activate(path);root=source;now=current;settlement=retained;
                var targets=new ArrayList<Entity>();
                var positions=input.block().positions();
                int end=Math.min(cursor+16,positions.size());
                for(;cursor<end;cursor++) {
                    var pos=positions.get(cursor);
                    if(!level.hasChunkAt(pos) || level.getBlockState(pos)!=expected.get(cursor))continue;
                    var entity=TransfiguredBlocks.create(player,pos,seconds);
                    if(entity!=null)targets.add(entity);
                }
                if(!targets.isEmpty()) {
                    if(credited.add(node.id())) {
                        retained.passed(node,input.pathParameters());
                        state.cooldown(node.id(),now);state.status("srps.transfigure_node.text_5");
                    }
                    walkChildren(node.id(),input.withTargets(targets).withFilters(0)
                        .provideParameters(node.kind().definition().providedPathParameters(node)),credited);
                }
                if(cursor<positions.size() && !exhausted)
                    scheduled=state.defer(path,source,current+1,this,retained::release,false);
            } finally {if(!scheduled)retained.release();}
        }
    }
    public boolean allowStep() {
        if(remainingSteps>0) {remainingSteps--;return true;}
        exhausted=true;return false;
    }

    public double applyMotion(double amount,List<Entity> targets,PathDirectionParameter direction) {
        if(targets.isEmpty())return 0;
        double speed = amount * (1 + PathAccessory.STAR_RAIL_PASS.get().equippedStrength(player) / 10.0);
        var changes=new ArrayList<MotionChange>();double total=0;
        for(var target:targets) {
            if(target.isPassenger() || !canMove(player,target))continue;
            if(target instanceof HuntArrow arrow && !arrow.canRedirect(player))continue;
            var vector=direction.resolve(target.position());
            if(!PathAbilityMovement.finite(vector) || vector.lengthSqr()<1e-10)continue;
            Vec3 requested=vector.normalize().scale(speed);
            Vec3 before=appliedMotion.getOrDefault(target,target.getKnownMovement());
            double actual=requested.distanceTo(before);
            if(actual<=1e-8)continue;
            changes.add(new MotionChange(target,requested));total+=actual;
        }
        if(total<=0 || !PathAbilityEffects.spend(player,total*2))return 0;
        for(var change:changes) {
            var target=change.target();appliedMotion.put(target,change.after());
            if(target instanceof ServerPlayer receiver) {
                Vec3 value=change.after();
                playerImpulses.put(receiver,new PathMovementSync.Impulse(value.x,value.y,value.z,true));
                PathAbilityMovement.flight(player,receiver,editorEffectOwner());
            } else if (target instanceof HuntArrow arrow) {
                arrow.redirect(player,change.after());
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
        return player.level().getEntities((Entity)null,new AABB(center,center).inflate(radius),
            target -> (!excludeSelf || target!=player) && target.position().distanceToSqr(center)<=radius*radius);
    }
    public static boolean canHarmEntity(ServerPlayer player,Entity target) {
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
