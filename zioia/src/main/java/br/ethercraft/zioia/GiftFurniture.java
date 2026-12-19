package br.ethercraft.zioia;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/** Shared CraftEngine listener. Legacy boxes keep their original ledger. */
final class GiftFurniture implements Listener {
 private final Engine engine;
 private final GiftLedger ledger;
 private ClassLoader loader;
 private final EventDelivery delivery;
 GiftFurniture(Engine e,EventDelivery d){delivery=d;engine=e;ledger=new GiftLedger(e);}
 private Object call(Object o,String name)throws ReflectiveOperationException{return o.getClass().getMethod(name).invoke(o);}
 private UUID id(Player p,String version){return UUID.nameUUIDFromBytes(("zioia:"+version+":"+p.getUniqueId()).getBytes(java.nio.charset.StandardCharsets.UTF_8));}
 @SuppressWarnings("unchecked")
 void register() {
  var ce=Bukkit.getPluginManager().getPlugin("CraftEngine");
  if(ce==null||!ce.isEnabled())return;
  loader=ce.getClass().getClassLoader();
  try{
   for(String name:List.of("FurniturePlaceEvent","FurnitureInteractEvent","FurnitureBreakEvent","FurnitureHitEvent")){
    Class<? extends Event> type=Class.forName("net.momirealms.craftengine.bukkit.api.event."+name,true,loader).asSubclass(Event.class);
    Bukkit.getPluginManager().registerEvent(type,this,EventPriority.HIGHEST,(l,event)->handle(name,event),engine,false);
   }
  }catch(ReflectiveOperationException|LinkageError ex){HandlerList.unregisterAll(this);engine.getLogger().warning("GiftFurniture unavailable: "+ex);}
 }
 private void handle(String name,Event event){
  if(!(event instanceof Cancellable c))return;
  boolean gift=false;
  try{
   Object f=call(event,"furniture");
   if(delivery!=null&&delivery.handle(name,event,c,f))return;
   Object source=call(f,"sourceItem");
   if(source==null)return;
   Object raw=call(source,"getBukkitItem");
   if(!(raw instanceof ItemStack box)||!box.hasItemMeta())return;
   var pdc=box.getItemMeta().getPersistentDataContainer();
   String version=pdc.get(new NamespacedKey(engine,"gift_debug"),PersistentDataType.STRING);
   if(!"v551".equals(version)&&!"v552".equals(version))return;
   gift=true;
   Player p=(Player)call(event,"player");
   if(c.isCancelled())return;
   if(!engine.getConfig().getBoolean("events.debug-enabled",false)||!p.hasPermission("zioia.admin")||
      !p.getUniqueId().toString().equals(pdc.get(new NamespacedKey(engine,"gift_recipient"),PersistentDataType.STRING))){
    c.setCancelled(true);return;
   }
   ZioEvents.verify(box,"ethermoveis:presente_02");
   UUID giftId=id(p,version), furniture=(UUID)call(f,"uuid");
   if(name.equals("FurniturePlaceEvent")){
    byte[] bytes=pdc.get(new NamespacedKey(engine,"gift_reward"),PersistentDataType.BYTE_ARRAY);
    if(bytes==null)throw new IllegalStateException("Prêmio ausente");
    ItemStack reward=ItemStack.deserializeBytes(bytes);
    ZioEvents.verify(reward,"ethermoveis:natal_2026_picareta");
    if(reward.getAmount()!=1||!reward.hasItemMeta()||!reward.getItemMeta().hasDisplayName()||!reward.getItemMeta().hasLore())throw new IllegalStateException("Prêmio inválido");
    var entry=ledger.register(p.getUniqueId(),reward,version);
    if(entry.state()!=GiftLedger.State.CARRIED){c.setCancelled(true);return;}
    ledger.transition(giftId,p.getUniqueId(),GiftLedger.State.CARRIED,GiftLedger.State.PLACING,null,null);
    Bukkit.getScheduler().runTask(engine,()->{
     try{
      boolean valid=(Boolean)call(f,"isValid");
      Location loc=valid?(Location)call(f,"location"):null;
      ledger.transition(giftId,p.getUniqueId(),GiftLedger.State.PLACING,valid?GiftLedger.State.PLACED:GiftLedger.State.REVIEW,loc,valid?furniture:null);
      p.sendMessage(valid?"DEBUG: caixa registrada no chão.":"DEBUG: colocação requer revisão.");
     }catch(Exception ex){engine.getLogger().warning("Gift placement requires review: "+ex);}
    });
    return;
   }
   c.setCancelled(true);
   var entry=ledger.read(giftId).orElseThrow();
   if(entry.state()!=GiftLedger.State.PLACED||!furniture.equals(entry.furniture()))return;
   if(name.equals("FurnitureInteractEvent")&&p.isSneaking()){
    if(p.getInventory().firstEmpty()<0){p.sendMessage("Libere um espaço no inventário.");return;}
    new GiftOpening(engine,ledger,loader).open(p,entry,f);
   }
  }catch(Exception|LinkageError ex){
   if(gift)c.setCancelled(true);
   engine.getLogger().warning("GiftFurniture: "+ex.getClass().getSimpleName()+" "+ex.getMessage());
  }
 }
}
