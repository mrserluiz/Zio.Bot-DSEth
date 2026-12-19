package br.ethercraft.zioia;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

final class GiftOpening {
 private final Engine engine;
 private final GiftLedger ledger;
 private final ClassLoader ce;
 GiftOpening(Engine e,GiftLedger l,ClassLoader c){engine=e;ledger=l;ce=c;}
 void open(Player p,GiftLedger.Entry entry,Object furniture)throws Exception {
  UUID id=entry.id(),owner=p.getUniqueId();
  ItemStack reward=ItemStack.deserializeBytes(entry.reward());
  ZioEvents.verify(reward,"ethermoveis:natal_2026_picareta");
  if(reward.getAmount()!=1||p.getInventory().firstEmpty()<0)return;
  Location loc=((Location)furniture.getClass().getMethod("location").invoke(furniture)).clone();
  var api=Class.forName("net.momirealms.craftengine.bukkit.api.CraftEngineFurniture",true,ce);
  var type=Class.forName("net.momirealms.craftengine.core.entity.furniture.Furniture",true,ce);
  var remove=api.getMethod("remove",type,boolean.class,boolean.class);
  ledger.transition(id,owner,GiftLedger.State.PLACED,GiftLedger.State.OPENING,loc,entry.furniture());
  try {
   remove.invoke(null,furniture,false,false);
   if((Boolean)furniture.getClass().getMethod("isValid").invoke(furniture))throw new IllegalStateException("Mobília ainda válida");
   ledger.transition(id,owner,GiftLedger.State.OPENING,GiftLedger.State.CLAIM_PENDING,null,null);
  }catch(Exception ex){
   ledger.transition(id,owner,GiftLedger.State.OPENING,GiftLedger.State.REVIEW,null,null);
   throw ex;
  }
  Object tracker=spawn(loc,p);
  Bukkit.getScheduler().runTaskLater(engine,()->{
   try{if(tracker!=null)tracker.getClass().getMethod("close").invoke(tracker);}
   catch(Exception|LinkageError ex){engine.getLogger().warning("Gift visual cleanup: "+ex);}
   try{deliver(id,owner);}catch(Exception ex){engine.getLogger().warning("Gift claim requires review: "+id+" "+ex);}
  },60L);
 }
 private Object spawn(Location loc,Player p){
  Object tracker=null;
  try{
   var bm=Bukkit.getPluginManager().getPlugin("BetterModel");
   if(bm==null||!bm.isEnabled())return null;
   var cl=bm.getClass().getClassLoader();
   var api=Class.forName("kr.toxicity.model.api.BetterModel",true,cl);
   var adapter=Class.forName("kr.toxicity.model.api.bukkit.platform.BukkitAdapter",true,cl);
   var location=Class.forName("kr.toxicity.model.api.platform.PlatformLocation",true,cl);
   var player=Class.forName("kr.toxicity.model.api.platform.PlatformPlayer",true,cl);
   var renderer=((Optional<?>)api.getMethod("model",String.class).invoke(null,"treasure_pig_walk")).orElseThrow();
   tracker=renderer.getClass().getMethod("create",location).invoke(renderer,adapter.getMethod("adapt",Location.class).invoke(null,loc));
   tracker.getClass().getMethod("spawn",player).invoke(tracker,adapter.getMethod("adapt",Player.class).invoke(null,p));
   return tracker;
  }catch(Exception|LinkageError ex){
   if(tracker!=null)try{tracker.getClass().getMethod("close").invoke(tracker);}catch(Exception ignored){}
   engine.getLogger().warning("Gift visual unavailable: "+ex);return null;
  }
 }
 private void deliver(UUID id,UUID owner)throws Exception {
  var entry=ledger.read(id).orElseThrow();
  if(entry.state()!=GiftLedger.State.CLAIM_PENDING||!entry.owner().equals(owner))return;
  Player p=Bukkit.getPlayer(owner);
  if(p==null||!p.isOnline()||p.getInventory().firstEmpty()<0){p=null;ledger.transition(id,owner,GiftLedger.State.CLAIM_PENDING,GiftLedger.State.REVIEW,null,null);return;}
  var reward=ItemStack.deserializeBytes(entry.reward());
  var key=new NamespacedKey(engine,"gift_claim");
  var meta=reward.getItemMeta();
  meta.getPersistentDataContainer().set(key,PersistentDataType.STRING,id.toString());
  if(!reward.setItemMeta(meta))throw new IllegalStateException("Meta inválida");
  ZioEvents.verify(reward,"ethermoveis:natal_2026_picareta");
  if(count(p,key,id)!=0){ledger.transition(id,owner,GiftLedger.State.CLAIM_PENDING,GiftLedger.State.REVIEW,null,null);return;}
  // Never automatically replay an ambiguous inventory write.
  ledger.transition(id,owner,GiftLedger.State.CLAIM_PENDING,GiftLedger.State.REVIEW,null,null);
  if(!p.getInventory().addItem(reward).isEmpty()||count(p,key,id)!=1)throw new IllegalStateException("Entrega não confirmada");
  p.saveData();
  ledger.confirmReviewedDelivery(id,owner);
  p.sendMessage("Zio: Feliz Natal! Seu presente foi entregue.");
 }
 private int count(Player p,NamespacedKey key,UUID id){
  int n=0;
  for(var item:p.getInventory().getContents())if(item!=null&&item.hasItemMeta()&&id.toString().equals(item.getItemMeta().getPersistentDataContainer().get(key,PersistentDataType.STRING)))n+=item.getAmount();
  return n;
 }
}
