package br.ethercraft.zioia;
import com.google.gson.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.Bukkit;

final class GiftDebug {
 private final Engine engine;
 private final AtomicBoolean busy=new AtomicBoolean();
 private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
 private static final String DOC="https://firestore.googleapis.com/v1/projects/ethercraft-378c3/databases/(default)/documents/zio_gift_debug/v552";
 private static final UUID RECIPIENT=UUID.fromString("d16dd2fa-2075-4835-bdfe-257055317817");
 GiftDebug(Engine e){engine=e;}
 private JsonObject req(String url,String token,String method,JsonObject body)throws Exception{
  var b=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20));
  if(token!=null)b.header("Authorization","Bearer "+token);
  if(body!=null)b.header("Content-Type","application/json");
  b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body.toString()));
  var res=http.send(b.build(),HttpResponse.BodyHandlers.ofString());
  if(res.statusCode()==404&&method.equals("GET"))return null;
  if(res.statusCode()!=200)throw new java.io.IOException("HTTP "+res.statusCode());
  return JsonParser.parseString(res.body()).getAsJsonObject();
 }
 private String field(JsonObject f,String k){return f.getAsJsonObject(k).get("stringValue").getAsString();}
 private JsonObject state(String value){var v=new JsonObject();v.addProperty("stringValue",value);var f=new JsonObject();f.add("state",v);var o=new JsonObject();o.add("fields",f);return o;}
 private JsonObject patch(String token,String version,String state)throws Exception{return req(DOC+"?updateMask.fieldPaths=state&currentDocument.updateTime="+URLEncoder.encode(version,java.nio.charset.StandardCharsets.UTF_8),token,"PATCH",state(state));}
 void poll(){
  if(!engine.getConfig().getBoolean("events.debug-enabled",false)||!busy.compareAndSet(false,true))return;
  Bukkit.getScheduler().runTaskAsynchronously(engine,()->{try{
   var props=new Properties();try(var reader=Files.newBufferedReader(engine.getDataFolder().toPath().resolve("firebase.properties"))){props.load(reader);}
   if(!Boolean.parseBoolean(props.getProperty("enabled","false")))return;
   var auth=new JsonObject();auth.addProperty("email",props.getProperty("email"));auth.addProperty("password",props.getProperty("password"));auth.addProperty("returnSecureToken",true);
   var login=req("https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=AIzaSyBShJWCeG1Z82GXiGRBr6zwv_y568Sx88I",null,"POST",auth);
   if(!login.get("localId").getAsString().equals("YfZxRuJ1SfOv0L3US5ATJehh2Q32"))throw new SecurityException();
   String token=login.get("idToken").getAsString();
   var doc=req(DOC,token,"GET",null);if(doc==null)return;
   var f=doc.getAsJsonObject("fields");if(field(f,"state").equals("delivered")){var id=UUID.nameUUIDFromBytes(("zioia:v552:"+RECIPIENT).getBytes(java.nio.charset.StandardCharsets.UTF_8));var entry=new GiftLedger(engine).read(id);if(entry.isPresent()&&entry.get().state()==GiftLedger.State.DELIVERED)patch(token,doc.get("updateTime").getAsString(),"opened");else if(entry.isPresent()&&entry.get().state()==GiftLedger.State.REVIEW)patch(token,doc.get("updateTime").getAsString(),"review");return;}if(!field(f,"state").equals("pending")||!field(f,"recipient").equals(RECIPIENT.toString()))return;
   String title=field(f,"title"),message=field(f,"message");
   if(title.isBlank()||title.length()>64||message.isBlank()||message.length()>500)return;
   var ready=Bukkit.getScheduler().callSyncMethod(engine,()->{var p=Bukkit.getPlayer(RECIPIENT);return p!=null&&p.isOnline()&&p.getInventory().firstEmpty()>=0;});
   if(!ready.get(10,TimeUnit.SECONDS))return;
   var claimed=patch(token,doc.get("updateTime").getAsString(),"processing");
   var delivered=Bukkit.getScheduler().callSyncMethod(engine,()->{
    var p=Bukkit.getPlayer(RECIPIENT);if(p==null||!p.isOnline()||p.getInventory().firstEmpty()<0)return false;
    var box=ZioEvents.box(engine,p,title,message);
    if(!p.getInventory().addItem(box).isEmpty())return false;
    if(java.util.Arrays.stream(p.getInventory().getContents()).filter(java.util.Objects::nonNull).filter(i->i.isSimilar(box)).mapToInt(org.bukkit.inventory.ItemStack::getAmount).sum()!=1)return false;
    p.saveData();p.sendMessage("Zio: Seu presente de teste chegou!");return true;
   });
   boolean ok;try{ok=delivered.get(20,TimeUnit.SECONDS);}catch(Exception ex){engine.getLogger().warning("Gift debug requires review: "+ex.getClass().getSimpleName());return;}
   patch(token,claimed.get("updateTime").getAsString(),ok?"delivered":"review");
  }catch(Exception ex){engine.getLogger().warning("Gift debug: "+ex.getClass().getSimpleName()+" "+ex.getMessage());}finally{busy.set(false);}});
 }
}
