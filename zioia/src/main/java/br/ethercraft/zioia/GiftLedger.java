package br.ethercraft.zioia;

import java.io.*;
import java.nio.file.*;
import java.nio.channels.FileChannel;
import java.util.*;
import org.bukkit.Location;
import org.bukkit.inventory.ItemStack;

/** Main-thread journal. Ambiguous claims must be reviewed, never replayed automatically. */
final class GiftLedger {
 enum State { CARRIED, PLACING, PLACED, OPENING, CLAIM_PENDING, DELIVERED, REVIEW }
 record Entry(UUID id, UUID owner, String variant, State state, UUID world,
              double x, double y, double z, float yaw, UUID furniture, byte[] reward) {
  Entry { reward = reward.clone(); }
  @Override public byte[] reward(){ return reward.clone(); }
 }
 private final Path root;
 GiftLedger(Engine engine){root=engine.getDataFolder().toPath().resolve("gift-ledger");}
 private Path path(UUID id){return root.resolve(id+".properties");}
 synchronized Optional<Entry> read(UUID id)throws IOException {
  Path p=path(id);
  if(Files.notExists(p))return Optional.empty();
  Properties v=new Properties();
  try(var in=Files.newInputStream(p)){v.load(in);}
  return Optional.of(new Entry(id,UUID.fromString(v.getProperty("owner")),v.getProperty("variant"),
   State.valueOf(v.getProperty("state")),uuid(v.getProperty("world")),
   Double.parseDouble(v.getProperty("x")),Double.parseDouble(v.getProperty("y")),
   Double.parseDouble(v.getProperty("z")),Float.parseFloat(v.getProperty("yaw")),
   uuid(v.getProperty("furniture")),Base64.getDecoder().decode(v.getProperty("reward"))));
 }
 private static UUID uuid(String s){return s==null||s.isEmpty()?null:UUID.fromString(s);}
 private static String str(UUID id){return id==null?"":id.toString();}
 private void write(Entry e)throws IOException {
  Files.createDirectories(root);
  Properties p=new Properties();
  p.setProperty("owner",e.owner().toString());p.setProperty("variant",e.variant());
  p.setProperty("state",e.state().name());p.setProperty("world",str(e.world()));
  p.setProperty("x",Double.toString(e.x()));p.setProperty("y",Double.toString(e.y()));
  p.setProperty("z",Double.toString(e.z()));p.setProperty("yaw",Float.toString(e.yaw()));
  p.setProperty("furniture",str(e.furniture()));
  p.setProperty("reward",Base64.getEncoder().encodeToString(e.reward()));
  Path tmp=Files.createTempFile(root,"gift-",".tmp");
  try {
   try(var out=Files.newOutputStream(tmp)){p.store(out,"ZioIA gift journal");}
   try(var channel=FileChannel.open(tmp,StandardOpenOption.WRITE)){channel.force(true);}
   Files.move(tmp,path(e.id()),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
  } finally {Files.deleteIfExists(tmp);}
 }
 synchronized Entry register(UUID owner,ItemStack reward,String version)throws IOException {
  UUID id=UUID.nameUUIDFromBytes(("zioia:"+version+":"+owner).getBytes(java.nio.charset.StandardCharsets.UTF_8));
  var old=read(id);
  if(old.isPresent()){
   Entry e=old.get();
   if(!e.owner().equals(owner)||!Arrays.equals(e.reward(),reward.serializeAsBytes()))
    throw new IllegalStateException("Registro legado divergente");
   return e;
  }
  Entry e=new Entry(id,owner,"ethermoveis:presente_02",State.CARRIED,null,0,0,0,0,null,reward.serializeAsBytes());
  write(e);return e;
 }
 synchronized Entry transition(UUID id,UUID owner,State expected,State next,Location loc,UUID furniture)throws IOException {
  Entry e=read(id).orElseThrow();
  if(!e.owner().equals(owner)||e.state()!=expected)throw new IllegalStateException("Proprietário ou estado divergente");
  boolean allowed=switch(expected){
   case CARRIED -> next==State.PLACING;
   case PLACING -> next==State.PLACED||next==State.REVIEW;
   case PLACED -> next==State.OPENING||next==State.REVIEW;
   case OPENING -> next==State.CLAIM_PENDING||next==State.REVIEW;
   case CLAIM_PENDING -> next==State.DELIVERED||next==State.REVIEW;
   default -> false;
  };
  if(!allowed)throw new IllegalStateException("Transição inválida");
  if(next==State.PLACED&&(loc==null||loc.getWorld()==null||furniture==null))throw new IllegalArgumentException("Localização e mobília obrigatórias");
  Entry updated=new Entry(id,owner,e.variant(),next,loc==null?e.world():loc.getWorld().getUID(),
   loc==null?e.x():loc.getX(),loc==null?e.y():loc.getY(),loc==null?e.z():loc.getZ(),
   loc==null?e.yaw():loc.getYaw(),furniture==null?e.furniture():furniture,e.reward());
  write(updated);return updated;
 }
 synchronized void confirmReviewedDelivery(UUID id,UUID owner)throws IOException {
  Entry e=read(id).orElseThrow();
  if(e.state()!=State.REVIEW||!e.owner().equals(owner))throw new IllegalStateException("Entrega divergente");
  write(new Entry(id,owner,e.variant(),State.DELIVERED,e.world(),e.x(),e.y(),e.z(),e.yaw(),e.furniture(),e.reward()));
 }
}
