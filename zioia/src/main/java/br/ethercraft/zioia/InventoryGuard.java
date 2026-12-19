package br.ethercraft.zioia;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/** Main-thread, read-only verification of legacy debug boxes. */
final class InventoryGuard {
 record Inspection(int count, ItemStack box, ItemStack reward) {}
 static Inspection inspectLegacy(Engine engine, Player player) throws ReflectiveOperationException {
  var marker = new NamespacedKey(engine, "gift_debug");
  var recipient = new NamespacedKey(engine, "gift_recipient");
  var payload = new NamespacedKey(engine, "gift_reward");
  int count = 0;
  ItemStack box = null;
  for (ItemStack item : player.getInventory().getContents()) {
   if (item == null || !item.hasItemMeta()) continue;
   var pdc = item.getItemMeta().getPersistentDataContainer();
   if (!"v551".equals(pdc.get(marker, PersistentDataType.STRING))) continue;
   count += item.getAmount();
   box = item;
  }
  if (count == 0) return new Inspection(0, null, null);
  if (count != 1) throw new IllegalStateException("Caixas duplicadas: revisão necessária");
  var pdc = box.getItemMeta().getPersistentDataContainer();
  if (!player.getUniqueId().toString().equals(pdc.get(recipient, PersistentDataType.STRING)))
   throw new IllegalStateException("Destinatário inválido");
  ZioEvents.verify(box, "ethermoveis:presente_02");
  byte[] bytes = pdc.get(payload, PersistentDataType.BYTE_ARRAY);
  if (bytes == null || bytes.length == 0) throw new IllegalStateException("Prêmio ausente");
  ItemStack reward = ItemStack.deserializeBytes(bytes);
  if (reward.getAmount() != 1 || reward.getType().isAir()) throw new IllegalStateException("Prêmio inválido");
  ZioEvents.verify(reward, "ethermoveis:natal_2026_picareta");
  if (!reward.hasItemMeta() || !reward.getItemMeta().hasDisplayName() || !reward.getItemMeta().hasLore())
   throw new IllegalStateException("Personalização ausente");
  return new Inspection(count, box.clone(), reward);
 }
}
