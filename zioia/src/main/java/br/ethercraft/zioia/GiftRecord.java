package br.ethercraft.zioia;

import java.util.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.io.IOException;

/** One entitlement per event/recipient/ordinal. Only the main thread mutates the journal. */
final class GiftRecord {
    enum State { RESERVED, TREE, CARRIED, HOME, QUEUED, DELIVERED, CLEANED, REVIEW }
    record Order(String event,String run,String uid,int index,boolean npc,String item,String title,String lore,String box) {
        Order {
            if(!item.matches("[a-z0-9_-]+:[a-z0-9_./-]+")||!box.matches("[a-z0-9_-]+:[a-z0-9_./-]+")
                ||title.isBlank()||title.length()>64||lore.isBlank()||lore.length()>500||title.matches("(?s).*\\p{Cntrl}.*"))
                throw new IllegalArgumentException("Pedido inválido");
        }
        boolean lab(){return !run.isEmpty();}
        String id(){
            String key=String.join(":",lab()?"lab":"live",event,run,uid,Integer.toString(index),Boolean.toString(npc));
            return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)).toString();
        }
    }
    record Spot(UUID world,double x,double y,double z,UUID furniture,UUID label){}
    final Order order;
    final Path file;
    State state;
    Spot spot;
    UUID owner;
    String nick;
    boolean authorized;
    long freshUntil;
    boolean animating;
    private static final com.google.gson.Gson JSON=new com.google.gson.Gson();

    GiftRecord(Path dir,Order o){
        order=o;file=dir.resolve(o.id()+".properties");state=State.RESERVED;
    }
    static GiftRecord load(Path file)throws Exception{
        Properties p=EventFiles.read(file);
        GiftRecord r=new GiftRecord(file.getParent(),JSON.fromJson(p.getProperty("order"),Order.class));
        if(!file.equals(r.file))throw new IOException("Identificador divergente");
        r.state=State.valueOf(p.getProperty("state"));
        r.spot=JSON.fromJson(p.getProperty("location"),Spot.class);
        r.owner=JSON.fromJson(p.getProperty("owner"),UUID.class);
        r.nick=p.getProperty("nick","");
        return r;
    }
    void save(State target,Spot location)throws IOException{
        var data=new Properties();
        data.setProperty("order",JSON.toJson(order));
        data.setProperty("state",target.name());
        data.setProperty("owner",JSON.toJson(owner));
        data.setProperty("nick",Objects.toString(nick,""));
        data.setProperty("location",JSON.toJson(location));
        data.setProperty("updated",Instant.now().toString());
        try {EventFiles.save(file,data);}
        catch(IOException e){state=State.REVIEW;throw e;}
        state=target;spot=location;
    }
    boolean usable(UUID player){
        return !order.npc&&authorized&&System.currentTimeMillis()<freshUntil&&player.equals(owner);
    }
    boolean terminal(){return state==State.DELIVERED||state==State.CLEANED||state==State.REVIEW;}
}
