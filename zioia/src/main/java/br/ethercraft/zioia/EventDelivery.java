package br.ethercraft.zioia;

import java.nio.file.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataHolder;
import static org.bukkit.persistence.PersistentDataType.STRING;
import net.kyori.adventure.text.Component;
import static br.ethercraft.zioia.GiftRecord.State.*;

/** Paper and CraftEngine calls run on the main thread. Physical actions require an existing entitlement. */
final class EventDelivery {
    private final Engine plugin;
    private final Path dir;
    private final NamespacedKey tag,claim;
    final Map<String,GiftRecord> records=new LinkedHashMap<>();
    private final Map<String,GiftBurst> trackers=new HashMap<>();
    private final Map<UUID,Long> clicked=new HashMap<>();
    private final EventEngine events;
    
    private static final String CE="net.momirealms.craftengine.";
    EventDelivery(Engine p,EventEngine events)throws Exception {
        plugin=p;this.events=events;
        tag=new NamespacedKey(p,"event_gift");claim=new NamespacedKey(p,"gift_claim");
        dir=p.getDataFolder().toPath().resolve("event-ledger");
        Files.createDirectories(dir);
        try(var paths=Files.list(dir)){
            for(Path path:paths.filter(x->x.toString().endsWith(".properties")).toList()){
                var r=GiftRecord.load(path);
                records.put(r.order.id(),r);
            }
        }
    }
    private static Object call(Object target,String name)throws Exception{
        return target.getClass().getMethod(name).invoke(target);
    }
    private static Class<?> ce(String name)throws Exception{
        var provider=Bukkit.getPluginManager().getPlugin("CraftEngine");
        if(provider==null||!provider.isEnabled())throw new IllegalStateException("CraftEngine");
        return provider.getClass().getClassLoader().loadClass(CE+name);
    }
    private Class<?> api()throws Exception{return ce("bukkit.api.CraftEngineFurniture");}
    private String mark(PersistentDataHolder holder){return holder.getPersistentDataContainer().get(tag,STRING);}
    private Entity base(Object f)throws Exception{return (Entity)call(f,"bukkitEntity");}
    private boolean enabled(GiftRecord r){
        var e=events.all().get(r.order.event());
        return e!=null&&(r.order.lab()?plugin.getConfig().getBoolean("events.debug-enabled"):e.enabled());
    }
    GiftRecord accept(GiftRecord.Order order,GuardianBook.Identity identity)throws Exception{
        GiftRecord r=records.get(order.id());
        if(r==null){
            r=new GiftRecord(dir,order);
            r.save(RESERVED,null);
            records.put(order.id(),r);
        }
        r.authorized=false;
        if(r.terminal()||!enabled(r)||identity==null)return r;
        UUID owner=order.npc()?new UUID(0,0):identity.uuid();
        if(r.owner!=null&&!owner.equals(r.owner))return r;
        if(r.owner==null){
            r.owner=owner;r.nick=order.npc()?"Zio":identity.nick();
            r.save(r.state,r.spot);
        }
        r.authorized=true;
        r.freshUntil=order.lab()?System.currentTimeMillis()+90000:Long.MAX_VALUE;
        return r;
    }
    private Location free(EventEngine.Event e){
        var areas=new ArrayList<>(e.regions());Collections.shuffle(areas);
        for(var area:areas){
            World w=Bukkit.getWorld(area.world());
            if(w==null)continue;
            int nx=area.x2()-area.x1()+1,nz=area.z2()-area.z1()+1,total=nx*nz*(area.y2()-area.y1()+1);
            var cells=new ArrayList<Integer>(total);
            for(int n=0;n<total;n++)cells.add(n);
            Collections.shuffle(cells);
            for(int i=0;i<Math.min(total,128);i++){
                int j=cells.get(i),x=area.x1()+j%nx,y=area.y1()+j/nx/nz,z=area.z1()+j/nx%nz;
                if(y<=w.getMinHeight()||y+1>=w.getMaxHeight()||!w.isChunkGenerated(x>>4,z>>4))continue;
                if(!w.isChunkLoaded(x>>4,z>>4)){w.getChunkAtAsync(x>>4,z>>4,false);continue;}
                if(!w.getBlockAt(x,y-1,z).getType().isSolid()||!w.getBlockAt(x,y,z).isEmpty()||!w.getBlockAt(x,y+1,z).isEmpty())continue;
                Location l=new Location(w,x+.5,y,z+.5);
                if(!w.getNearbyEntities(l.clone().add(0,.75,0),.48,.8,.48).isEmpty())continue;
                boolean occupied=false;
                for(var entity:l.getChunk().getEntities()){
                    Location a=entity.getLocation();
                    if(a.getBlockX()==x&&a.getBlockZ()==z&&Math.abs(a.getY()-y)<1.8){occupied=true;break;}
                }
                for(var r:records.values()){
                    var s=r.spot;
                    if(s!=null&&s.world().equals(w.getUID())&&Math.abs(s.x()-l.getX())<.99&&Math.abs(s.z()-l.getZ())<.99&&Math.abs(s.y()-y)<1.9){occupied=true;break;}
                }
                if(!occupied)return l;
            }
        }
        return null;
    }
    private void attach(GiftRecord r,Object f,GiftRecord.State state)throws Exception{
        if(!(Boolean)call(f,"isValid")||!r.order.box().equals(call(f,"id").toString()))throw new IllegalStateException("Modelo");
        var l=(Location)call(f,"location");
        var entity=base(f);
        entity.getPersistentDataContainer().set(tag,STRING,r.order.id());
        var label=l.getWorld().spawn(l.clone().add(0,.92,0),ArmorStand.class,a->{
            a.setInvisible(true);a.setMarker(true);a.setGravity(false);a.setInvulnerable(true);a.setSilent(true);
            a.customName(Component.text("Para: "+r.nick));a.setCustomNameVisible(true);
            a.getPersistentDataContainer().set(tag,STRING,r.order.id());
        });
        r.save(state,new GiftRecord.Spot(l.getWorld().getUID(),l.getX(),l.getY(),l.getZ(),entity.getUniqueId(),label.getUniqueId()));
    }
    void advance(GiftRecord r,boolean closed,boolean clean)throws Exception{
        if(r.terminal()||!enabled(r)||r.animating)return;
        var e=events.all().get(r.order.event());
        if(clean&&r.order.lab()){
            if(r.spot!=null)remove(r,lookup(r));
            r.save(CLEANED,null);
        }else if(closed&&e.collect()){
            if(r.state==TREE)remove(r,lookup(r));
            else if(r.state!=RESERVED)return;
            r.save(r.order.npc()?CLEANED:QUEUED,null);
        }else if(!closed&&r.authorized&&r.state==RESERVED&&r.freshUntil>System.currentTimeMillis()){
            Location l=free(e);
            if(l==null)return;
            Class<?> key=ce("core.util.Key");
            Object id=key.getMethod("of",String.class).invoke(null,r.order.box());
            var place=api().getMethod("place",Location.class,key,String.class,boolean.class);
            r.save(REVIEW,null);
            Object f=place.invoke(null,l,id,"ground",false);
            attach(r,f,TREE);
        }
    }
    private Object lookup(GiftRecord r)throws Exception{
        var s=r.spot;
        World w=Objects.requireNonNull(Bukkit.getWorld(s.world()));
        Location l=new Location(w,s.x(),s.y(),s.z());
        if(!w.isChunkLoaded(l.getBlockX()>>4,l.getBlockZ()>>4)){
            w.getChunkAtAsync(l.getBlockX()>>4,l.getBlockZ()>>4,false);
            throw new IllegalStateException("Chunk pendente");
        }
        Entity entity=w.getEntity(s.furniture());
        if(entity==null||!r.order.id().equals(mark(entity))||entity.getLocation().distanceSquared(l)>2){
            r.save(REVIEW,s);throw new IllegalStateException("Local divergente");
        }
        return api().getMethod("getLoadedFurnitureByMetaEntity",Entity.class).invoke(null,entity);
    }
    private void remove(GiftRecord r,Object f)throws Exception{
        var s=r.spot;
        if(f==null||!s.furniture().equals(base(f).getUniqueId())||!r.order.box().equals(call(f,"id").toString())
            ||!r.order.id().equals(mark(base(f))))throw new IllegalStateException("Caixa divergente");
        var method=api().getMethod("remove",ce("core.entity.furniture.Furniture"),boolean.class,boolean.class);
        r.save(REVIEW,s);
        method.invoke(null,f,false,false);
        if((Boolean)call(f,"isValid"))throw new IllegalStateException("Remoção incompleta");
        var label=Bukkit.getEntity(s.label());
        if(label instanceof ArmorStand&&r.order.id().equals(mark(label)))label.remove();
    }
    private ItemStack build(GiftRecord r,Player p,boolean box)throws Exception{
        String id=box?r.order.box():r.order.item();
        var item=ZioEvents.build(p,id);
        var meta=item.getItemMeta();
        meta.displayName(Component.text(box?"Presente para "+r.nick:r.order.title()));
        if(box)meta.lore(List.of(Component.text("Coloque no chão e clique agachado para abrir."),Component.text("Clique sem agachar para levar.")));
        else meta.lore(r.order.lore().lines().map(Component::text).toList());
        meta.getPersistentDataContainer().set(box?tag:claim,STRING,r.order.id());
        if(!item.setItemMeta(meta))throw new IllegalStateException("Metadados");
        ZioEvents.verify(item,id);
        return item;
    }
    private void give(GiftRecord r,Player p,ItemStack item,boolean box)throws Exception{
        var id=UUID.fromString(r.order.id());
        var key=box?tag:claim;
        r.save(REVIEW,null);
        if(GiftOpening.count(p,key,id)!=0||!p.getInventory().addItem(item).isEmpty()||GiftOpening.count(p,key,id)!=1)
            throw new IllegalStateException("Inventário divergente");
        p.saveData();
        r.save(box?CARRIED:DELIVERED,null);
        p.sendMessage(box?"Presente guardado. Coloque no chão e clique agachado para abrir.":"Presente entregue! Feliz Natal!");
    }
    void retry(Player p,boolean chest){
        if(!GuardianBook.authenticated(p)||p.isDead())return;
        for(var r:records.values()){
            if(r.state!=QUEUED||!enabled(r)||r.animating||!r.usable(p.getUniqueId()))continue;
            var e=events.all().get(r.order.event());
            if(chest?!e.chest():!e.login())continue;
            if(p.getInventory().firstEmpty()<0){p.sendMessage("Você tem um presente pendente. Libere um espaço e abra um baú.");return;}
            try {give(r,p,build(r,p,false),false);}
            catch(Exception ex){warn(r,ex);}
        }
    }
    void warn(GiftRecord r,Exception e){plugin.getLogger().warning("Entrega "+r.order.id()+" "+r.state+" "+e.getClass().getSimpleName());}
    private void close(String id){
        var tracker=trackers.remove(id);
        if(tracker!=null)try{tracker.close();}catch(Exception ignored){}
    }
    void shutdown(){for(String id:List.copyOf(trackers.keySet()))close(id);}
    boolean handle(String name,Event event,Cancellable c,Object f)throws Exception{
        boolean placing=name.equals("FurniturePlaceEvent");
        String id=mark(base(f));
        if(id==null){
            Object source=call(f,"sourceItem");
            if(source!=null&&call(source,"getBukkitItem") instanceof ItemStack item&&item.hasItemMeta())id=mark(item.getItemMeta());
        }
        if(id==null)return false;
        if(c.isCancelled())return true;
        c.setCancelled(true);
        var r=records.get(id);
        if(r==null||!enabled(r)||!(call(event,"player") instanceof Player p)||!GuardianBook.authenticated(p))return true;
        if(!r.usable(p.getUniqueId())){
            if(name.equals("FurnitureInteractEvent"))p.sendMessage("Este presente está reservado para "+r.nick+".");
            return true;
        }
        if(!r.order.box().equals(call(f,"id").toString()))return true;
        if(placing){
            if(r.state!=CARRIED)return true;
            r.save(REVIEW,null);
            Bukkit.getScheduler().runTask(plugin,()->{
                try {
                    if(!(Boolean)call(f,"isValid")){
                        if(GiftOpening.count(p,tag,UUID.fromString(r.order.id()))==1)r.save(CARRIED,null);
                        return;
                    }
                    attach(r,f,HOME);
                }catch(Exception ex){warn(r,ex);}
            });
            c.setCancelled(false);return true;
        }
        if(!name.equals("FurnitureInteractEvent")||(r.state!=TREE&&r.state!=HOME)||!base(f).getUniqueId().equals(r.spot.furniture()))return true;
        var config=events.all().get(r.order.event());
        if(r.state==TREE&&!r.order.lab()&&!config.phase(java.time.Instant.now()).equals("delivery"))return true;
        long now=System.currentTimeMillis();
        if(clicked.getOrDefault(p.getUniqueId(),0L)>now)return true;
        clicked.put(p.getUniqueId(),now+400);
        if(p.getInventory().firstEmpty()<0){p.sendMessage("Libere um espaço no inventário.");return true;}
        boolean box=!p.isSneaking();
        ItemStack item=build(r,p,box);
        Location at=((Location)call(f,"location")).clone();
        remove(r,f);
        if(box){give(r,p,item,true);return true;}
        r.save(QUEUED,null);
        r.animating=true;
        try{
            var visual=new GiftBurst(at,ZioEvents.build(p,r.order.box()),item.clone(),r.order.box());
            visual.runTaskTimer(plugin,0L,1L);
            trackers.put(id,visual);
        }catch(Exception|LinkageError ex){plugin.getLogger().warning("Efeito indisponível: "+ex.getClass().getSimpleName());}
        Bukkit.getScheduler().runTaskLater(plugin,()->{
            close(r.order.id());r.animating=false;
            if(r.state!=QUEUED||!enabled(r)||!GuardianBook.authenticated(p)||!r.usable(p.getUniqueId())||p.isDead())return;
            if(p.getInventory().firstEmpty()<0){p.sendMessage("Libere espaço e abra um baú para receber seu presente.");return;}
            try{give(r,p,item,false);}catch(Exception ex){warn(r,ex);}
        },60L);
        return true;
    }
}
