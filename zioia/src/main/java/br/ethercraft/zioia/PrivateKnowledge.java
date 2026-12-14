package br.ethercraft.zioia;
import com.google.gson.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
final class PrivateKnowledge {
 private final Path root;
 private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
 private static final String BASE="https://firestore.googleapis.com/v1/projects/ethercraft-378c3/databases/(default)/documents/zio_conhecimento";
 private static final String KEY="AIzaSyBShJWCeG1Z82GXiGRBr6zwv_y568Sx88I";
 volatile Map<String,List<String>> index=Map.of();
 volatile String persona="";
 volatile String status="Não sincronizado";
 String answer(String q){var a=index.get(Narrative.norm(q));return a==null?null:a.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(a.size()));}
 private JsonObject request(String url,String token,JsonObject body)throws Exception{
  var b=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20));
  if(token!=null)b.header("Authorization","Bearer "+token);
  if(body!=null)b.header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString()));
  var response=http.send(b.build(),HttpResponse.BodyHandlers.ofInputStream());
  try(var in=response.body()){if(response.statusCode()!=200)throw new java.io.IOException("HTTP "+response.statusCode());byte[] bytes=in.readNBytes(2000001);if(bytes.length>2000000)throw new java.io.IOException("Limite");return JsonParser.parseString(new String(bytes,java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();}
 }
 PrivateKnowledge(Path root){this.root=root;}
 private String str(JsonObject o,String key){return o.has(key)?o.getAsJsonObject(key).get("stringValue").getAsString():"";}
 private List<String> array(JsonObject o,String key){var a=new ArrayList<String>();if(o.has(key)){var v=o.getAsJsonObject(key).getAsJsonObject("arrayValue");if(v.has("values"))for(var x:v.getAsJsonArray("values"))a.add(x.getAsJsonObject().get("stringValue").getAsString());}return a;}
 private void add(Map<String,List<String>> map,String q,List<String> a){String k=Narrative.norm(q);if(!k.isBlank()&&!a.isEmpty())map.putIfAbsent(k,List.copyOf(a));}
 void sync(){
  try{
   var p=new Properties();try(var reader=Files.newBufferedReader(root.resolve("firebase.properties"))){p.load(reader);}
   if(!Boolean.parseBoolean(p.getProperty("enabled","false"))){status="Desativado";return;}
   var body=new JsonObject();body.addProperty("email",p.getProperty("email"));body.addProperty("password",p.getProperty("password"));body.addProperty("returnSecureToken",true);
   var auth=request("https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key="+KEY,null,body);
   if(!auth.get("localId").getAsString().equals("YfZxRuJ1SfOv0L3US5ATJehh2Q32"))throw new SecurityException();
   String token=auth.get("idToken").getAsString();
   var next=new LinkedHashMap<String,List<String>>();
   var context=new StringBuilder();
   for(String doc:List.of("identidade","lore_reservada")){var fs=request(BASE+"/"+doc,token,null).getAsJsonObject("fields");for(var e:fs.entrySet())if(e.getValue().getAsJsonObject().has("stringValue")&&!e.getKey().equals("tipo"))context.append(e.getKey()).append(": ").append(str(fs,e.getKey())).append("\n");}
   String newPersona=context.substring(0,Math.min(2400,context.length()));
   var fields=request(BASE+"/dialogos",token,null).getAsJsonObject("fields");
   for(var e:fields.entrySet()){if(!e.getValue().getAsJsonObject().has("stringValue"))continue;String s=str(fields,e.getKey());int i=s.indexOf(" | Resposta: ");if(s.startsWith("Pergunta: ")&&i>10)add(next,s.substring(10,i),List.of(s.substring(i+13)));}
   String page="";
   for(int i=0;i<30;i++){var data=request(BASE+"/dialogos/entradas?pageSize=100"+page,token,null);if(data.has("documents"))for(var d:data.getAsJsonArray("documents")){var f=d.getAsJsonObject().getAsJsonObject("fields");var a=array(f,"respostas");for(String q:array(f,"perguntas"))add(next,q,a);}if(!data.has("nextPageToken")){index=Map.copyOf(next);persona=newPersona;status="Firebase: "+index.size()+" perguntas";return;}page="&pageToken="+URLEncoder.encode(data.get("nextPageToken").getAsString(),java.nio.charset.StandardCharsets.UTF_8);}
   throw new java.io.IOException("Limite de páginas");
  }catch(Exception e){status="Falha Firebase: "+e.getClass().getSimpleName()+"; índice anterior preservado";}
 }
}
