package br.ethercraft.zioia;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.BoundingBox;
import java.util.*;
final class Rescue implements Listener {
 private final Engine plugin;
 private final Map<UUID,Long> damage=new HashMap<>(), cooldown=new HashMap<>();
 private final Set<UUID> active=new HashSet<>();
 Rescue(Engine p){plugin=p; Bukkit.getPluginManager().registerEvents(this,p);}
 @EventHandler(ignoreCancelled=true) public void damage(EntityDamageEvent e){if(e.getEntity() instanceof Player p)damage.put(p.getUniqueId(),System.currentTimeMillis());if(e instanceof org.bukkit.event.entity.EntityDamageByEntityEvent hit){if(hit.getDamager() instanceof Player attacker)damage.put(attacker.getUniqueId(),System.currentTimeMillis());if(hit.getDamager() instanceof org.bukkit.entity.Projectile projectile && projectile.getShooter() instanceof Player shooter)damage.put(shooter.getUniqueId(),System.currentTimeMillis());}}
 @EventHandler public void quit(PlayerQuitEvent e){active.remove(e.getPlayer().getUniqueId());}
 private boolean eligible(Player p){
  var c=plugin.getConfig(); var l=p.getLocation();
  return c.getBoolean("rescue.enabled") && c.getStringList("rescue.allowed-worlds").contains(p.getWorld().getName())
   && p.getGameMode()==GameMode.SURVIVAL && !p.isDead() && !p.isInsideVehicle() && !p.isFlying() && !p.isGliding()
   && !p.getScoreboardTags().contains("zio_tutorial") && !p.getScoreboardTags().contains("zio_cutscene")
   && !p.getScoreboardTags().contains("zio_no_rescue")
   && System.currentTimeMillis()-damage.getOrDefault(p.getUniqueId(),0L)>60000
   && c.getBoolean("rescue.zone-reviewed",false)
   && l.getX()>=c.getDouble("rescue.zone.min-x") && l.getX()<=c.getDouble("rescue.zone.max-x")
   && l.getY()>=c.getDouble("rescue.zone.min-y") && l.getY()<=c.getDouble("rescue.zone.max-y")
   && l.getZ()>=c.getDouble("rescue.zone.min-z") && l.getZ()<=c.getDouble("rescue.zone.max-z");
 }
 private boolean collision(World w,BoundingBox b){
  for(int x=(int)Math.floor(b.getMinX());x<=Math.floor(b.getMaxX());x++)
   for(int y=(int)Math.floor(b.getMinY());y<=Math.floor(b.getMaxY());y++)
    for(int z=(int)Math.floor(b.getMinZ());z<=Math.floor(b.getMaxZ());z++){
     if(!w.isChunkLoaded(x>>4,z>>4)||y<w.getMinHeight()||y>=w.getMaxHeight())return false;
     for(var shape:w.getBlockAt(x,y,z).getCollisionShape().getBoundingBoxes())
      if(shape.clone().shift(x,y,z).overlaps(b))return true;
    }
  return false;
 }
 private boolean trapped(Player p){
  var b=p.getBoundingBox();var w=p.getWorld();
  // Conservative: only actual body overlap, not merely a surrounding enclosure.
  return collision(w,b.clone().expand(-0.04));
 }
 void request(Player p){
  UUID id=p.getUniqueId();var c=plugin.getConfig();
  if(!eligible(p)||System.currentTimeMillis()<cooldown.getOrDefault(id,0L)||!active.add(id)){p.sendMessage(plugin.speak("Não consigo usar essa magia aqui. Peça ajuda à administração."));return;}
  var origin=p.getLocation();int seconds=Math.max(20,Math.min(60,c.getInt("rescue.seconds",20)));
  p.sendMessage(plugin.speak("Tente se mover e saltar. Vou verificar se consigo ajudar!"));
  new org.bukkit.scheduler.BukkitRunnable(){
   int ticks,attempts; final Set<String> directions=new HashSet<>();
   public void run(){
    if(!active.contains(id)||!p.isOnline()||!eligible(p)||!p.getWorld().equals(origin.getWorld())||p.getLocation().distanceSquared(origin)>0.64||!trapped(p)){finish("Não consegui confirmar o bloqueio. Procure um caminho seguro ou peça ajuda à administração.");return;}
    var input=p.getCurrentInput();boolean move=input.isForward()||input.isBackward()||input.isLeft()||input.isRight()||input.isJump();
    if(move){attempts++;if(input.isForward())directions.add("f");if(input.isBackward())directions.add("b");if(input.isLeft())directions.add("l");if(input.isRight())directions.add("r");if(input.isJump())directions.add("j");}
    ticks++;p.sendActionBar(net.kyori.adventure.text.Component.text("Zio está analisando... "+Math.min(seconds,ticks)+"/"+seconds));
    if(ticks<seconds)return;
    if(attempts<seconds/2||directions.size()<2){finish("Preciso que tente sair em mais de uma direção.");return;}
    World w=Bukkit.getWorld(c.getString("rescue.spawn-world","world"));if(w==null){finish("Não encontrei um destino seguro.");return;}
    Location dest=new Location(w,c.getDouble("rescue.spawn-x",-515.5),c.getDouble("rescue.spawn-y",67),c.getDouble("rescue.spawn-z",765.5));
    if(!w.isChunkLoaded(dest.getBlockX()>>4,dest.getBlockZ()>>4)||!w.getWorldBorder().isInside(dest)||!dest.clone().subtract(0,1,0).getBlock().getType().isSolid()||!dest.getBlock().isEmpty()||!dest.clone().add(0,1,0).getBlock().isEmpty()){finish("Não encontrei um destino seguro.");return;}
    if(!p.teleport(dest,PlayerTeleportEvent.TeleportCause.PLUGIN)){finish("A magia não conseguiu alcançar você.");return;}
    cooldown.put(id,System.currentTimeMillis()+Math.max(30,c.getInt("rescue.cooldown-minutes",30))*60000L);
    plugin.getLogger().info("Rescue "+id+" from "+origin+" to "+dest);
    p.getWorld().spawnParticle(Particle.PORTAL,p.getLocation().add(0,1,0),30,0.4,0.5,0.4,0.1);
    finish("Prontinho! Tome cuidado em suas próximas aventuras.");
   }
   void finish(String s){active.remove(id);cancel();if(p.isOnline()){p.sendActionBar(net.kyori.adventure.text.Component.empty());p.sendMessage(plugin.speak(s));}}
  }.runTaskTimer(plugin,0L,20L);
 }
}
