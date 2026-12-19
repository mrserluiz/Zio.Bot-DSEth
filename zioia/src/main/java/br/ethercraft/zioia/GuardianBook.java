package br.ethercraft.zioia;

import java.nio.file.Path;
import java.security.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** Names are an exact lookup hint, never proof. Only the authenticated game session can consume a code. */
final class GuardianBook {
    private final Engine plugin;
    private final Path file;
    private final Properties names;
    private final SecureRandom random=new SecureRandom();
    private final Map<UUID,Long> reminders=new HashMap<>(), attempts=new HashMap<>();
    private final Map<String,String> pending=new ConcurrentHashMap<>();
    private final Set<String> loaded=new HashSet<>();
    private final Map<UUID,Player> sessions=new HashMap<>();
    GuardianBook(Engine p)throws Exception {
        plugin=p;
        file=p.getDataFolder().toPath().resolve("livro-guardiao.properties");
        names=EventFiles.read(file);
    }
    static boolean authenticated(Player player) {
        if(player==null||!player.isOnline()||Bukkit.getPlayer(player.getUniqueId())!=player)return false;
        try {
            var auth=Bukkit.getPluginManager().getPlugin("AuthMe");
            if(auth!=null){
                if(!auth.isEnabled())return false;
                var api=auth.getClass().getClassLoader().loadClass("fr.xephi.authme.api.v3.AuthMeApi");
                return Boolean.TRUE.equals(api.getMethod("isAuthenticated",Player.class)
                    .invoke(api.getMethod("getInstance").invoke(null),player));
            }
            if(Bukkit.getOnlineMode())return true;
            var fg=Bukkit.getPluginManager().getPlugin("floodgate");
            if(fg==null||!fg.isEnabled())return false;
            var api=fg.getClass().getClassLoader().loadClass("org.geysermc.floodgate.api.FloodgateApi");
            return Boolean.TRUE.equals(api.getMethod("isFloodgatePlayer",UUID.class)
                .invoke(api.getMethod("getInstance").invoke(null),player.getUniqueId()));
        } catch (ReflectiveOperationException|LinkageError e){return false;}
    }
    void scan(java.util.function.Consumer<Player> joined)throws Exception {
        long now=System.currentTimeMillis();
        sessions.entrySet().removeIf(e->!authenticated(e.getValue()));
        reminders.keySet().retainAll(sessions.keySet());
        attempts.values().removeIf(t->t<now);
        for(var p:Bukkit.getOnlinePlayers()){
            if(!authenticated(p))continue;
            UUID uuid=p.getUniqueId();
            String id=uuid.toString();
            if(!id.equals(names.getProperty(p.getName()))){
                Properties next=(Properties)names.clone();
                next.values().removeIf(id::equals);
                next.setProperty(p.getName(),id);
                EventFiles.save(file,next);
                synchronized(names){names.clear();names.putAll(next);}
            }
            if(sessions.put(uuid,p)!=p) joined.accept(p);
            if(pending.containsValue(id)&&now>=reminders.getOrDefault(uuid,0L)){
                p.sendMessage("O Livro Guardião aguarda confirmação. Use /ativar <código> somente com o código do seu próprio perfil no portal.");
                reminders.put(uuid,now+60000L*Math.max(1,plugin.getConfig().getInt("identity.reminder-minutes",30)));
            }
        }
    }
    boolean allow(Player p){
        long now=System.currentTimeMillis();
        if(!authenticated(p)||attempts.getOrDefault(p.getUniqueId(),0L)>now)return false;
        attempts.put(p.getUniqueId(),now+5000);
        return true;
    }
    private static String digest(String code)throws Exception{
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(code.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }
    private String code(boolean lab){
        byte[] bytes=new byte[8];random.nextBytes(bytes);
        return (lab?"L":"P")+HexFormat.of().withUpperCase().formatHex(bytes);
    }
    static String base(boolean lab){return lab?"minecraftIdentityLab":"minecraftIdentity";}
    void sync(Portal db,boolean lab)throws Exception {
        String b=base(lab);
        if(!loaded.contains(b)){
            var codes=db.list(b+"Codes");
            pending.keySet().removeIf(k->k.startsWith(b+"/"));
            for(var d:codes)pending.put(b+"/"+d.text("uid"),d.text("uuid"));
            loaded.add(b);
        }
        for(var r:db.list(b+"Requests")){
            try{issue(db,b,r,lab);}
            catch(Exception e){loaded.remove(b);plugin.getLogger().warning("Livro Guardião: solicitação pendente ("+e.getClass().getSimpleName()+")");}
        }
    }
    private void issue(Portal db,String b,Portal.Doc req,boolean lab)throws Exception{
        String uid=req.id(), nick=req.text("nick");
        var link=db.get(b+"/"+uid);
        if(link.text("state").equals("verified")&&!lab){db.commit(req.delete());return;}
        String uuid=names.getProperty(nick);
        boolean reset=lab&&req.text("action").equals("reset");
        if(!reset&&uuid==null&&link.text("state").equals("unknown")&&link.text("nick").equals(nick))return;
        String old=link.text("code");
        var prev=old.isEmpty()?null:db.get(b+"Codes/"+digest(old));
        if(prev!=null&&!prev.text("uid").equals(uid))throw new SecurityException();
        var owner=link.text("state").equals("verified")?db.get(b+"Owners/"+link.text("uuid")):null;
        if(owner!=null&&(!reset||!owner.text("uid").equals(uid))){db.commit(req.delete());return;}
        var removeOwner=owner==null?null:owner.delete();
        var removeCode=prev==null?null:prev.delete();
        if(reset||uuid==null){
            db.commit(link.put("state",reset?"unlinked":"unknown","nick",nick,"uuid",null,"code",null),
                removeOwner,removeCode,reset?req.delete():req.put("state","waiting"));
            pending.remove(link.path());
            return;
        }
        var reverse=db.get(b+"Owners/"+uuid);
        if(reverse.exists()){
            db.commit(link.put("state","unavailable","nick",nick,"uuid",null,"code",null),removeCode,req.delete());
            pending.remove(link.path());return;
        }
        String code=code(lab);
        var index=Portal.parse(b+"Codes/"+digest(code),null);
        db.commit(link.put("nick",nick,"uuid",uuid,"state","pending","code",code),
            index.put("uuid",uuid,"uid",uid),removeCode,req.delete());
        pending.put(link.path(),uuid);
    }
    boolean activate(Portal db,Player p,String uuid,String nick,String code,boolean debug)throws Exception{
        boolean lab=code.startsWith("L");
        if((lab&&!debug)||!code.matches("[LP][A-F0-9]{16}"))return false;
        String b=base(lab);
        var challenge=db.get(b+"Codes/"+digest(code));
        if(!challenge.text("uuid").equals(uuid))return false;
        String uid=Portal.key(challenge.text("uid"));
        var link=db.get(b+"/"+uid);
        if(!link.text("state").equals("pending")||!link.text("code").equals(code)||
           !link.text("uuid").equals(uuid)||!link.text("nick").equals(nick))return false;
        var owner=Portal.parse(b+"Owners/"+uuid,null);
        if(!Bukkit.getScheduler().callSyncMethod(plugin,()->authenticated(p)&&p.getName().equals(nick)
            &&(!lab||p.hasPermission("zioia.admin"))).get(5,java.util.concurrent.TimeUnit.SECONDS))return false;
        try {
            db.commit(link.put("state","verified","code",null),owner.put("uid",uid),challenge.delete());
        } finally {loaded.remove(b);}
        pending.remove(link.path());
        return true;
    }
    record Identity(UUID uuid,String nick){}
    Identity verified(Portal db,String uid,boolean lab)throws Exception{
        String b=base(lab);
        var d=db.get(b+"/"+Portal.key(uid));
        if(!d.text("state").equals("verified"))return null;
        UUID uuid=UUID.fromString(d.text("uuid"));
        if(!db.get(b+"Owners/"+uuid).text("uid").equals(uid))return null;
        return new Identity(uuid,d.text("nick"));
    }
}
