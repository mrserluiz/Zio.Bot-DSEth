package br.ethercraft.zioia;

import com.google.gson.*;
import java.io.IOException;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;

/** One client confined to the portal worker. Never log tokens, codes, URLs or response bodies. */
final class Portal {
    static final String ROOT = "projects/ethercraft-378c3/databases/(default)/documents";
    static final String BASE = "https://firestore.googleapis.com/v1/" + ROOT;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();
    private final Path config;
    private String token;
    private long refresh;
    Portal(Path folder) { config = folder.resolve("firebase.properties"); }

    static JsonObject object(Object... kv) {
        var o = new JsonObject();
        for (int i=0; i<kv.length; i+=2) {
            String k=(String)kv[i];
            switch (kv[i+1]) {
                case JsonElement value -> o.add(k,value);
                case Boolean value -> o.addProperty(k,value);
                case String value -> o.addProperty(k,value);
                default -> throw new IllegalArgumentException(k);
            }
        }
        return o;
    }
    boolean login() throws Exception {
        if (!Files.isRegularFile(config)) return false;
        var props = new Properties();
        try (var reader=Files.newBufferedReader(config)) { props.load(reader); }
        if (!Boolean.parseBoolean(props.getProperty("enabled"))) return false;
        if (token!=null && System.currentTimeMillis()<refresh) return true;
        var response=request("https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=AIzaSyBShJWCeG1Z82GXiGRBr6zwv_y568Sx88I",
            object("email",props.getProperty("email"),"password",props.getProperty("password"),"returnSecureToken",true),false);
        if (!response.get("localId").getAsString().equals("YfZxRuJ1SfOv0L3US5ATJehh2Q32")) throw new SecurityException();
        token=response.get("idToken").getAsString();
        refresh=System.currentTimeMillis()+3_000_000L;
        return true;
    }
    private JsonObject request(String url, JsonObject body, boolean authenticated) throws Exception {
        var b=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(12));
        if (authenticated) b.header("Authorization","Bearer "+Objects.requireNonNull(token));
        if (body!=null) b.header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString()));
        var res=http.send(b.build(),HttpResponse.BodyHandlers.ofString());
        if (res.statusCode()==404 && body==null) return null;
        if (res.statusCode()==401) token=null;
        if (res.statusCode()!=200) throw new IOException("HTTP "+res.statusCode());
        return JsonParser.parseString(res.body()).getAsJsonObject();
    }
    static String key(String s) {
        if (s==null || !s.matches("[A-Za-z0-9_-]{1,128}")) throw new IllegalArgumentException("ID");
        return s;
    }
    record Doc(String path,String version,JsonObject fields) {
        String id(){return key(path.substring(path.lastIndexOf('/')+1));}
        boolean exists(){return version!=null;}
        String text(String k){return string(fields,k);}
        boolean yes(String k){return fields.has(k)&&fields.getAsJsonObject(k).has("booleanValue")&&fields.getAsJsonObject(k).get("booleanValue").getAsBoolean();}
        JsonObject put(String... pairs) {
            var f=fields.deepCopy();
            for (int i=0;i<pairs.length;i+=2) {
                if (pairs[i+1]==null) f.remove(pairs[i]);
                else f.add(pairs[i],object("stringValue",pairs[i+1]));
            }
            return write(object("update",object("name",ROOT+"/"+path,"fields",f)));
        }
        JsonObject delete(){return write(object("delete",ROOT+"/"+path));}
        private JsonObject write(JsonObject w){
            w.add("currentDocument",exists()?object("updateTime",version):object("exists",false));
            return w;
        }
    }
    static String string(JsonObject fields,String k) {
        return fields.has(k)&&fields.getAsJsonObject(k).has("stringValue")?fields.getAsJsonObject(k).get("stringValue").getAsString():"";
    }
    static Doc parse(String path,JsonObject d){
        return d==null?new Doc(path,null,new JsonObject()):new Doc(path,d.get("updateTime").getAsString(),d.getAsJsonObject("fields"));
    }
    Doc get(String path)throws Exception{return parse(path,request(BASE+"/"+path,null,true));}
    List<Doc> list(String collection)throws Exception {
        var docs=new ArrayList<Doc>();
        String page="";
        do {
            var response=request(BASE+"/"+collection+"?pageSize=250"+page,null,true);
            if(response==null) throw new IOException("collection");
            if(response.has("documents")) for(var row:response.getAsJsonArray("documents")){
                var d=row.getAsJsonObject();
                docs.add(parse(d.get("name").getAsString().substring(ROOT.length()+1),d));
            }
            page=response.has("nextPageToken")?"&pageToken="+URLEncoder.encode(response.get("nextPageToken").getAsString(),java.nio.charset.StandardCharsets.UTF_8):"";
        } while(!page.isEmpty());
        return docs;
    }
    void commit(JsonObject... writes)throws Exception {
        var batch=new JsonArray();
        for(var w:writes) if(w!=null) batch.add(w);
        if(!batch.isEmpty()) request(BASE+":commit",object("writes",batch),true);
    }
}
