package br.ethercraft.zioia;
import com.google.gson.*;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.util.*;
import java.time.Duration;
final class Wiki {
 record Entry(String title,String body,String source){}
 private static final String[] TYPES={"dimensoes","economia","encantamentos","mecanicas","mobs","receitas"};
 private final Path root;
 private final String primary, fallback;
 private final boolean fallbackEnabled;
 volatile List<Entry> entries=List.of();
 volatile String status="Sem sincronização";
 Wiki(Path root){this(root,"https://ethercraftmc.web.app","https://mrserluiz.github.io/EtherCraft",true);}
 Wiki(Path root,String primary,String fallback,boolean enabled){this.root=root;this.primary=base(primary,"https://ethercraftmc.web.app");this.fallback=base(fallback,"https://mrserluiz.github.io/EtherCraft");this.fallbackEnabled=enabled;}
 private static String base(String s,String def){try{if(s==null||s.isBlank())return def;var u=URI.create(s.trim());if(!"https".equals(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||u.getQuery()!=null||u.getFragment()!=null)return def;return s.trim().replaceAll("/+$","");}catch(IllegalArgumentException ex){return def;}}
 private String source(String t,JsonObject o){String id=str(o,"id");return primary+"/pages/wiki/"+t+".html"+(id.matches("[a-zA-Z0-9_-]+")?"#"+id:"");}
 private List<Entry> category(String url,String t)throws Exception{var list=new ArrayList<Entry>();for(var e:JsonParser.parseString(read(url)).getAsJsonArray())add(list,e.getAsJsonObject(),t,source(t,e.getAsJsonObject()));if(list.isEmpty())throw new java.io.IOException("Categoria vazia");return list;}
 private List<Entry> unique(List<Entry> list){var map=new LinkedHashMap<String,Entry>();for(var e:list){String src=e.source();String key=src.contains("#")?src:src+"|"+e.title().trim().toLowerCase(Locale.ROOT);map.putIfAbsent(key,e);}return List.copyOf(map.values());}
 private Entry canonical(Entry e){String src=e.source();for(String t:TYPES){int i=src.indexOf("/pages/wiki/"+t+".html");if(i>=0)return new Entry(e.title(),e.body(),primary+src.substring(i));if(src.endsWith("/data/wiki/"+t+".json"))return new Entry(e.title(),e.body(),primary+"/pages/wiki/"+t+".html");}return e;}
 private String read(String url)throws Exception{
  var client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
  var response=client.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15)).GET().build(),HttpResponse.BodyHandlers.ofInputStream());
  try(var in=response.body()){if(response.statusCode()!=200)throw new java.io.IOException("HTTP "+response.statusCode());byte[] b=in.readNBytes(2000001);if(b.length>2000000)throw new java.io.IOException("Limite de tamanho");return new String(b,java.nio.charset.StandardCharsets.UTF_8);}
 }
 private JsonElement decode(JsonObject v){
  if(v.has("stringValue"))return v.get("stringValue");
  if(v.has("integerValue"))return v.get("integerValue");
  if(v.has("doubleValue"))return v.get("doubleValue");
  if(v.has("booleanValue"))return v.get("booleanValue");
  if(v.has("arrayValue")){var a=new JsonArray();var x=v.getAsJsonObject("arrayValue");if(x.has("values"))for(var i:x.getAsJsonArray("values"))a.add(decode(i.getAsJsonObject()));return a;}
  if(v.has("mapValue")){var x=v.getAsJsonObject("mapValue");return fields(x.has("fields")?x.getAsJsonObject("fields"):new JsonObject());}
  return JsonNull.INSTANCE;
 }
 private JsonObject fields(JsonObject f){var o=new JsonObject();for(var e:f.entrySet())o.add(e.getKey(),decode(e.getValue().getAsJsonObject()));return o;}
 private String str(JsonObject o,String k){return o.has(k)&&o.get(k).isJsonPrimitive()?o.get(k).getAsString():"";}
 private void add(List<Entry> list,JsonObject o,String type,String source){
  String title=str(o,"titulo");if(title.isBlank())title=str(o,"nome");
  String id=str(o,"id"),body=str(o,"descricao");
  if(title.isBlank()||body.isBlank()||id.contains("exemplo")||title.toLowerCase(Locale.ROOT).contains("exemplo")||body.startsWith("Modelo inicial")||body.startsWith("Área destinada")||body.startsWith("Área dedicada"))return;
  for(String k:List.of("subtitulo","efeito","aplicacao","destaques","drop","resultado","ingredientes","grade","tags","conselho","procedimento","passos"))if(o.has(k))body+=" | "+k+": "+o.get(k);
  list.add(new Entry(title,body.substring(0,Math.min(16000,body.length())),source));
 }
 void load(){try{Entry[] a=new Gson().fromJson(Files.readString(root.resolve("wiki-cache.json")),Entry[].class);entries=unique(Arrays.stream(a).map(this::canonical).toList());status="Cache local";}catch(Exception ignored){}}
 synchronized void sync(){
  try{var all=new ArrayList<Entry>();int live=0;
   for(String t:TYPES){
    String url="https://firestore.googleapis.com/v1/projects/ethercraft-378c3/databases/(default)/documents/wiki/"+t+"/entries";
    try{var docs=JsonParser.parseString(read(url+"?pageSize=300")).getAsJsonObject();var merged=new JsonArray();int pages=0;while(true){if(docs.has("documents"))for(var d:docs.getAsJsonArray("documents"))merged.add(d);if(!docs.has("nextPageToken"))break;if(++pages>=20)throw new java.io.IOException("Limite de páginas");docs=JsonParser.parseString(read(url+"?pageSize=300&pageToken="+java.net.URLEncoder.encode(docs.get("nextPageToken").getAsString(),java.nio.charset.StandardCharsets.UTF_8))).getAsJsonObject();}docs.add("documents",merged);
     if(docs.has("documents")){for(var d:docs.getAsJsonArray("documents")){var o=fields(d.getAsJsonObject().getAsJsonObject("fields"));add(all,o,t,source(t,o));}live++;continue;}
    }catch(Exception e){/* try public mirrors */}
    try{all.addAll(category(primary+"/data/wiki/"+t+".json",t));continue;}catch(Exception ignored){}
    if(fallbackEnabled&&!fallback.equals(primary))try{all.addAll(category(fallback+"/data/wiki/"+t+".json",t));continue;}catch(Exception ignored){}
    String raw="https://raw.githubusercontent.com/mrserluiz/EtherCraft/main/data/wiki/"+t+".json";
    try{all.addAll(category(raw,t));}catch(Exception ex){var previous=entries.stream().filter(x->x.source().contains("/"+t+".")).toList();if(previous.isEmpty())throw ex;all.addAll(previous);}
   }
   all=new ArrayList<>(unique(all));
   Path tmp=Files.createTempFile(root,"wiki-",".tmp");Files.writeString(tmp,new Gson().toJson(all));Files.move(tmp,root.resolve("wiki-cache.json"),StandardCopyOption.REPLACE_EXISTING);entries=List.copyOf(all);status="Sincronizado: "+live+"/6 categorias Firestore; "+all.size()+" artigos";
  }catch(Exception e){status="Falha de sincronização; cache preservado: "+e.getClass().getSimpleName();}
 }
}
