package br.ethercraft.zioia;
import java.time.*;
import java.nio.file.*;
import java.util.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.command.CommandSender;
final class EventEngine {
 record Region(String id,String world,int x1,int y1,int z1,int x2,int y2,int z2) {
  boolean contains(String w,int x,int y,int z){return world.equals(w)&&x>=x1&&x<=x2&&y>=y1&&y<=y2&&z>=z1&&z<=z2;}
 }
 record Event(String id,String name,boolean enabled,Instant start,Instant end,List<Region> regions,String source,Map<String,String> items,List<String> boxes,
              boolean login,boolean chest,boolean collect,boolean simulate){
  String item(String key){return Objects.requireNonNull(items.get(key),"Equipamento ausente");}
  String box(int index){return boxes.get(index%boxes.size());}
  String phase(Instant now){return !enabled?"disabled":now.isBefore(start)?"scheduled":now.isBefore(end)?"delivery":"fallback";}
 }
 private final Engine plugin;
 private volatile Map<String,Event> events=Map.of();
 Map<String,Event> all(){return events;}
 private final Map<String,String> defaults=Map.ofEntries(
  Map.entry("CAPACETE","capacete"),Map.entry("PEITORAL","peitoral"),Map.entry("CALÇA","calca"),
  Map.entry("BOTA","botas"),Map.entry("ESPADA","espada"),Map.entry("PICARETA","picareta"),
  Map.entry("LANÇA","lanca"),Map.entry("MARTELO","maca"),Map.entry("PÁ","pa"),
  Map.entry("ENXADA","enxada"),Map.entry("MACHADO","machado"));
 EventEngine(Engine plugin){this.plugin=plugin;}
 void reload() throws Exception {
  Path dir=plugin.getDataFolder().toPath().resolve("events");Files.createDirectories(dir);
  if(!Files.exists(dir.resolve("natal_2026.yml")))plugin.saveResource("events/natal_2026.yml",false);
  Map<String,Event> next=new TreeMap<>();
  try(var paths=Files.list(dir)){for(Path p:paths.filter(f->f.toString().endsWith(".yml")).toList()){
   var y=new YamlConfiguration();y.load(p.toFile());
   String id=Objects.requireNonNull(y.getString("event.id"));
   if(!id.matches("[a-z0-9_-]{1,64}")||next.containsKey(id))throw new IllegalArgumentException("Invalid event ID");
   ZoneId zone=ZoneId.of(y.getString("event.timezone","America/Sao_Paulo"));
   Instant start=LocalDateTime.parse(y.getString("event.schedule.delivery-start")).atZone(zone).toInstant();
   Instant end=LocalDateTime.parse(y.getString("event.schedule.delivery-end")).atZone(zone).toInstant();
   if(!start.isBefore(end))throw new IllegalArgumentException("Invalid schedule");
   List<Region> regions=new ArrayList<>();Set<String> ids=new HashSet<>();
   for(var m:y.getMapList("event.delivery.regions")){
    String rid=Objects.toString(m.get("id"),""),world=Objects.toString(m.get("world"),"");
    if(rid.isBlank()||world.isBlank()||!ids.add(rid))throw new IllegalArgumentException("Invalid region");
    var a=(Map<?,?>)m.get("min");var b=(Map<?,?>)m.get("max");
    Region r=new Region(rid,world,coord(a,"x"),coord(a,"y"),coord(a,"z"),coord(b,"x"),coord(b,"y"),coord(b,"z"));
    if(r.x1()>r.x2()||r.y1()>r.y2()||r.z1()>r.z2())throw new IllegalArgumentException("Inverted region");
    for(Region q:regions)if(q.world().equals(world)&&r.x1()<=q.x2()&&r.x2()>=q.x1()&&r.y1()<=q.y2()&&r.y2()>=q.y1()&&r.z1()<=q.z2()&&r.z2()>=q.z1())throw new IllegalArgumentException("Overlapping regions");
    long size=(1L+r.x2()-r.x1())*(1L+r.y2()-r.y1())*(1L+r.z2()-r.z1());
    if(Math.abs((long)r.x1())>30000000||Math.abs((long)r.x2())>30000000||Math.abs((long)r.z1())>30000000||
       Math.abs((long)r.z2())>30000000||r.y1() < -2048||r.y2()>2048||size>4096||regions.size()>=16)
      throw new IllegalArgumentException("Region too large");
    regions.add(r);
   }
   if(regions.isEmpty())throw new IllegalArgumentException("No regions");
   if(!y.getBoolean("event.delivery.owner-only",true)||!y.getBoolean("event.delivery.require-verified-identity",true)
       ||!y.getBoolean("event.fallback.require-free-slot",true)||y.getBoolean("event.fallback.expire-rewards",false))
       throw new IllegalArgumentException("Unsafe event policy");
   var items=new HashMap<String,String>();
   if(id.equals("natal_2026"))defaults.forEach((k,v)->items.put(k,"ethermoveis:natal_2026_"+v));
   var catalog=y.getConfigurationSection("event.items");
   if(catalog!=null)for(String k:catalog.getKeys(false))items.put(k,catalog.getString(k));
   var boxes=y.getStringList("event.boxes");
   if(boxes.isEmpty()&&id.equals("natal_2026"))boxes=List.of("ethermoveis:presente_02","ethermoveis:presente_03","ethermoveis:presente_04");
   String source=Portal.key(y.getString("event.source",id.equals("natal_2026")?"amigo-secreto-2026":id));
   if(items.isEmpty()||boxes.isEmpty()||next.values().stream().anyMatch(e->source.equals(e.source())))throw new IllegalArgumentException("Invalid source or catalog");
   boolean fallback=y.getBoolean("event.fallback.enabled",true);
   next.put(id,new Event(id,y.getString("event.name",id),y.getBoolean("event.enabled") && (!id.equals("natal_2026") || y.getBoolean("event.approved-after-lab",false)),start,end,List.copyOf(regions),
    source,Map.copyOf(items),List.copyOf(boxes),fallback&&y.getBoolean("event.fallback.deliver-on-login",true),
    fallback&&y.getBoolean("event.fallback.retry-on-chest-open",true),fallback&&y.getBoolean("event.fallback.collect-unclaimed",true),
    y.getBoolean("event.debug.allow-date-simulation",true)));
  }}
  events=Map.copyOf(next);
 }
 private static int coord(Map<?,?> m,String k){Object n=m.get(k);if(!(n instanceof Integer i))throw new IllegalArgumentException("Invalid coordinate");return i;}
 boolean command(CommandSender sender,String[] args){
  if(args.length<2)return false;
  switch(args[1]){
   case "list": events.values().forEach(e->sender.sendMessage(e.id()+" | "+e.phase(Instant.now())));return true;
   case "reload":try{reload();sender.sendMessage("Configurações de eventos carregadas: "+events.size());}catch(Exception e){sender.sendMessage("Configuração inválida; estado anterior preservado.");}return true;
   case "status":if(args.length<3)return false;Event e=events.get(args[2]);sender.sendMessage(e==null?"Evento desconhecido":e.id()+" | "+e.phase(Instant.now())+" | regiões="+e.regions().size()+" | "+e.start()+" — "+e.end());return true;
   default:return false;
  }
 }
}
