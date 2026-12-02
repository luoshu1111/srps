package net.luoshu.srps.neoforge.system.path.content;

import java.util.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.luoshu.srps.neoforge.system.path.elation.EntityResize;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid="srps")
public final class CollisionWindow {
    private static final Map<ServerLevel,Map<Entity,Set<CollisionWindow>>> WATCHED=new IdentityHashMap<>();
    private final ServerLevel level;
    private final Set<Entity> sources;
    private final PathAbilityExecution.Continuation continuation;
    private final PathAbilityExecution.Frame input;
    private final Map<UUID,Long> nextContactTick=new HashMap<>();
    private final Map<Entity,Double> hits=new LinkedHashMap<>();
    private final long end;
    private int remaining;

    private CollisionWindow(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input,Set<Entity> sources,int limit) {
        level=context.player().serverLevel();
        end=Math.min(context.time()+200,input.deadline());
        this.sources=sources;
        remaining=limit;
        this.input=input.withFilters(0).withArea(null).withCharge(null);
        continuation=context.continueAfter(node);
    }

    static List<PathAbilityExecution.Frame> start(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input,int limit) {
        var sources=new LinkedHashSet<>(context.optionalTargets(input,context.player()));
        sources.removeIf(entity -> !entity.isAlive() || entity.level()!=context.player().level());
        if(sources.isEmpty() || context.time()>=input.deadline())return List.of();
        var window=new CollisionWindow(context,node,input,sources,limit);
        window.overlaps();
        var first=window.output();
        if(window.remaining>0 && window.continuation.nextTick(window::tick,window::close)) {
            var watched=WATCHED.computeIfAbsent(window.level,ignored -> new IdentityHashMap<>());
            for(var entity:sources)watched.computeIfAbsent(entity,ignored -> new HashSet<>()).add(window);
            if(first.isEmpty())context.settlement().passed(node,input.pathParameters());
        } else window.close();
        return first;
    }

    private static double strength(Entity mover,double speed) {
        double scale=mover instanceof LivingEntity living ? living.getScale()
            : mover instanceof TransfiguredBlockEntity block ? block.resizeScale() : EntityResize.applied(mover);
        double product=scale*speed*20;
        return product>0 ? -30*Math.expm1(-product/30) : 0;
    }

    private void accept(Entity entity,double strength) {
        long now=level.getGameTime();
        if(now>=end || hits.size()>=remaining || !entity.isAlive())return;
        var id=entity.getUUID();
        if(now>=nextContactTick.getOrDefault(id,Long.MIN_VALUE) && hits.putIfAbsent(entity,strength)==null)
            nextContactTick.put(id,now+20);
    }

    private void overlaps() {
        for(var source:sources) {
            if(!source.isAlive() || source.level()!=level)continue;
            double value=strength(source,source.getKnownMovement().length());
            for(var entity:level.getEntities(source,source.getBoundingBox().inflate(1e-6)))accept(entity,value);
            if(hits.size()>=remaining)break;
        }
    }

    private List<PathAbilityExecution.Frame> output() {
        var frames=new ArrayList<PathAbilityExecution.Frame>();
        var targets=new ArrayList<Entity>();
        double value=0;
        for(var hit:hits.entrySet()) {
            var entity=hit.getKey();
            if(!entity.isAlive() || entity.level()!=level)continue;
            if(!targets.isEmpty() && value!=hit.getValue()) {
                frames.add(input.withValue(value).withTargets(targets));
                targets.clear();
            }
            value=hit.getValue();
            targets.add(entity);
            remaining--;
        }
        if(!targets.isEmpty())frames.add(input.withValue(value).withTargets(targets));
        hits.clear();
        return frames;
    }

    private void tick() {
        boolean scheduled=false;
        try {
            if(!continuation.active())return;
            if(level.getGameTime()<end)overlaps();
            var frames=output();
            if(!frames.isEmpty())continuation.resumeAll(frames);
            if(level.getGameTime()+1<=end && remaining>0 && continuation.active()
                && sources.stream().anyMatch(entity -> entity.isAlive() && entity.level()==level))
                scheduled=continuation.nextTick(this::tick,this::close);
        } finally {if(!scheduled)close();}
    }

    private void close() {
        var watched=WATCHED.get(level);
        if(watched!=null) {
            for(var source:sources) {
                var windows=watched.get(source);
                if(windows!=null && windows.remove(this) && windows.isEmpty())watched.remove(source);
            }
            if(watched.isEmpty())WATCHED.remove(level);
        }
        continuation.close();
    }

    private record Contact(Entity entity,double distanceSquared) {}

    public static void moved(Entity mover,AABB origin,Vec3 motion) {
        if(!(mover.level() instanceof ServerLevel level) || !WATCHED.containsKey(level))return;
        swept(mover,origin,motion,strength(mover,motion.length()));
    }
    private static void swept(Entity mover,AABB origin,Vec3 motion,double value) {
        if(!(mover.level() instanceof ServerLevel level))return;
        var watched=WATCHED.get(level);
        if(watched==null || motion.lengthSqr()<1e-10)return;
        var path=new PathAbilityMovement.Segment(origin,motion);
        var outgoing=watched.get(mover);
        var bounds=origin.expandTowards(motion).inflate(1e-6);
        var candidates=level.getEntities(mover,bounds,entity -> outgoing!=null || watched.containsKey(entity));
        if(candidates.isEmpty())return;
        var contacts=new ArrayList<Contact>();
        for(var other:candidates) {
            double distance=PathAbilityMovement.contactDistanceSquared(path,other.getBoundingBox().inflate(1e-6));
            if(Double.isFinite(distance))contacts.add(new Contact(other,distance));
        }
        contacts.sort(Comparator.comparingDouble(Contact::distanceSquared).thenComparingInt(contact -> contact.entity().getId()));
        for(var contact:contacts) {
            var other=contact.entity();
            if(outgoing!=null)outgoing.forEach(window -> window.accept(other,value));
            var incoming=watched.get(other);
            if(incoming!=null)incoming.forEach(window -> window.accept(mover,value));
        }
    }

    @SubscribeEvent public static void projectile(EntityTickEvent.Post event) {
        if(event.getEntity() instanceof Projectile projectile && projectile.level() instanceof ServerLevel level && WATCHED.containsKey(level)) {
            var motion=projectile.position().subtract(projectile.xo,projectile.yo,projectile.zo);
            moved(projectile,projectile.getBoundingBox().move(motion.scale(-1)),motion);
        }
    }
    @SubscribeEvent public static void impact(ProjectileImpactEvent event) {
        if(event.getEntity().level() instanceof ServerLevel level && event.getRayTraceResult() instanceof EntityHitResult hit) {
            var watched=WATCHED.get(level);
            if(watched==null)return;
            var projectile=event.getEntity();
            double value=strength(projectile,projectile.getDeltaMovement().length());
            swept(projectile,projectile.getBoundingBox(),hit.getLocation().subtract(projectile.position()),value);
            var outgoing=watched.get(projectile);
            if(outgoing!=null)outgoing.forEach(window -> window.accept(hit.getEntity(),value));
            var incoming=watched.get(hit.getEntity());
            if(incoming!=null)incoming.forEach(window -> window.accept(projectile,value));
        }
    }
    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if(event.getLevel() instanceof ServerLevel level) {
            var watched=WATCHED.remove(level);
            if(watched!=null)watched.values().stream().flatMap(Set::stream).distinct().forEach(CollisionWindow::close);
        }
    }
}
