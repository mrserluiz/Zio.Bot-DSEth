package br.ethercraft.zioia;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import java.util.List;

/** Local administrator-only probe; no Firebase or production event writes. */
final class ZioEvents {
 static ItemStack build(Player player,String id) throws ReflectiveOperationException {
  var provider=Bukkit.getPluginManager().getPlugin("CraftEngine");
  if(provider==null||!provider.isEnabled())throw new IllegalStateException("CraftEngine indisponível");
  var api=Class.forName("net.momirealms.craftengine.bukkit.api.CraftEngineItems",true,provider.getClass().getClassLoader());
  var definition=api.getMethod("byId",String.class).invoke(null,id);
  if(definition==null)throw new IllegalStateException("Item ausente: "+id);
  var item=(ItemStack)definition.getClass().getMethod("buildBukkitItem",Player.class).invoke(definition,player);
  if(item==null||item.getType().isAir())throw new IllegalStateException("Item inválido");
  item=item.clone();item.setAmount(1);return item;
 }
 static void verify(ItemStack item,String id) throws ReflectiveOperationException {
  var provider=Bukkit.getPluginManager().getPlugin("CraftEngine");
  var api=Class.forName("net.momirealms.craftengine.bukkit.api.CraftEngineItems",true,provider.getClass().getClassLoader());
  if(!id.equals(String.valueOf(api.getMethod("getCustomItemId",ItemStack.class).invoke(null,item))))throw new IllegalStateException("Identidade CraftEngine perdida");
 }
 static ItemStack box(Engine engine,Player player,String title,String message) throws ReflectiveOperationException {
  var reward=build(player,"ethermoveis:natal_2026_picareta");
  var rm=reward.getItemMeta();rm.displayName(Component.text(title));rm.lore(List.of(Component.text(message)));
  if(!reward.setItemMeta(rm))throw new IllegalStateException("Meta recompensa");
  verify(reward,"ethermoveis:natal_2026_picareta");
  var box=build(player,"ethermoveis:presente_02");var bm=box.getItemMeta();
  bm.displayName(Component.text("Presente de teste — Para: "+player.getName()));
  bm.lore(List.of(Component.text("Amigo fictício | DEBUG"),Component.text("Coloque no chão e agache para abrir.")));
  var pdc=bm.getPersistentDataContainer();
  pdc.set(new org.bukkit.NamespacedKey(engine,"gift_debug"),org.bukkit.persistence.PersistentDataType.STRING,"v552");
  pdc.set(new org.bukkit.NamespacedKey(engine,"gift_reward"),org.bukkit.persistence.PersistentDataType.BYTE_ARRAY,reward.serializeAsBytes());
  pdc.set(new org.bukkit.NamespacedKey(engine,"gift_recipient"),org.bukkit.persistence.PersistentDataType.STRING,player.getUniqueId().toString());
  if(!box.setItemMeta(bm))throw new IllegalStateException("Meta caixa");
  verify(box,"ethermoveis:presente_02");
  return box;
 }
 static void test(Engine engine, org.bukkit.command.CommandSender sender, String[] args) {
  if (!sender.hasPermission("zioia.admin")) return;
  if (!(sender instanceof Player player)) { sender.sendMessage("Execute como jogador administrador."); return; }
  if (args.length == 2 && args[1].equals("verificar")) {
   if (!engine.getConfig().getBoolean("events.debug-enabled", false)) return;
   try {
    var inspection = InventoryGuard.inspectLegacy(engine, player);
    if (inspection.count() == 0) { sender.sendMessage("Nenhuma caixa V5.5.1 encontrada."); return; }
    sender.sendMessage("Caixa V5.5.1: proprietário, identidade e prêmio válidos. Encantamentos: " + inspection.reward().getEnchantments());
   } catch (Exception | LinkageError ex) {
    sender.sendMessage("Caixa requer revisão: " + ex.getMessage());
   }
   return;
  }
  if (args.length != 2 || !args[1].equals("teste")) { sender.sendMessage("/zioia evento teste | verificar"); return; }
  if (!engine.getConfig().getBoolean("events.debug-enabled", false)) { sender.sendMessage("Debug desativado: events.debug-enabled."); return; }
  if (player.getInventory().firstEmpty() < 0) { sender.sendMessage("Libere um slot no inventário."); return; }
  try {
   var provider=Bukkit.getPluginManager().getPlugin("CraftEngine");
   if(provider==null || !provider.isEnabled()) throw new IllegalStateException("CraftEngine indisponível");
   var loader=provider.getClass().getClassLoader();
   var keyType=Class.forName("net.momirealms.craftengine.core.util.Key",true,loader);
   var key=keyType.getMethod("of",String.class).invoke(null,"ethermoveis:natal_2026_picareta");
   var api=Class.forName("net.momirealms.craftengine.bukkit.api.CraftEngineItems",true,loader);
   Object custom=api.getMethod("byId",keyType).invoke(null,key);
   if(custom instanceof java.util.Optional<?> optional) custom=optional.orElseThrow();
   if(custom==null) throw new IllegalStateException("Item não encontrado");
   Object built=custom.getClass().getMethod("buildBukkitItem",Player.class).invoke(custom,player);
   if(!(built instanceof ItemStack original) || original.getType().isAir()) throw new IllegalStateException("Item inválido");
   ItemStack item=original.clone();item.setAmount(1);
   var meta=item.getItemMeta();
   meta.displayName(Component.text("Picareta da Estrela de Natal [TESTE]").decoration(TextDecoration.ITALIC,false));
   meta.lore(List.of(Component.text("Desejamos muitas felicidades, "+player.getName()+", que seu Natal seja incrível.").decoration(TextDecoration.ITALIC,false),Component.text("EtherCraft | Natal 2026 | DEBUG")));
   meta.getPersistentDataContainer().set(new org.bukkit.NamespacedKey(engine,"gift_debug"),org.bukkit.persistence.PersistentDataType.STRING,java.util.UUID.randomUUID().toString());
   if(!item.setItemMeta(meta)) throw new IllegalStateException("Falha ao personalizar");
   if(!key.equals(api.getMethod("getCustomItemId",ItemStack.class).invoke(null,item))) throw new IllegalStateException("Identidade CraftEngine perdida");
   if(!player.getInventory().addItem(item).isEmpty()) throw new IllegalStateException("Inventário cheio");
   sender.sendMessage("Zio: Seu presente de teste chegou!");
  } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
   engine.getLogger().warning("ZioEvents debug: "+ex);
   sender.sendMessage("Teste interrompido. Consulte o log; API CraftEngine ainda não validada.");
  }
 }
}
