package br.ethercraft.zioia;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import java.util.List;

/** Local administrator-only probe; no Firebase or production event writes. */
final class ZioEvents {
 static void test(Engine engine, org.bukkit.command.CommandSender sender, String[] args) {
  if (!sender.hasPermission("zioia.admin")) return;
  if (!(sender instanceof Player player)) { sender.sendMessage("Execute como jogador administrador."); return; }
  if (args.length != 2 || !args[1].equals("teste")) { sender.sendMessage("/zioia evento teste"); return; }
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
