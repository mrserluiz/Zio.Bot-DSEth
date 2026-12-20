package br.ethercraft.zioia;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.joml.Matrix4f;

/** Visual entities only. The journal owns the actual reward and its delivery timer. */
final class GiftBurst extends BukkitRunnable {
    private final Location at;
    private final ItemStack box,reward;
    private final Material color;
    private final List<Display> parts=new ArrayList<>();
    private ItemDisplay shell,prize;
    private int age;
    private final String model;
    private AutoCloseable tracker;

    private AutoCloseable openModel(){
        AutoCloseable handle=null;
        try{
            var bm=Bukkit.getPluginManager().getPlugin("BetterModel");
            if(bm==null||!bm.isEnabled())return null;
            var cl=bm.getClass().getClassLoader();
            var api=cl.loadClass("kr.toxicity.model.api.BetterModel");
            var adapter=cl.loadClass("kr.toxicity.model.api.bukkit.platform.BukkitAdapter");
            var location=cl.loadClass("kr.toxicity.model.api.platform.PlatformLocation");
            var player=cl.loadClass("kr.toxicity.model.api.platform.PlatformPlayer");
            var renderer=((Optional<?>)api.getMethod("model",String.class).invoke(null,model)).orElseThrow();
            var floor=at.clone().subtract(0,.38,0);
            handle=(AutoCloseable)renderer.getClass().getMethod("create",location)
                .invoke(renderer,adapter.getMethod("adapt",Location.class).invoke(null,floor));
            var spawn=handle.getClass().getMethod("spawn",player);
            var adapt=adapter.getMethod("adapt",org.bukkit.entity.Player.class);
            for(var viewer:at.getWorld().getPlayers())
                if(viewer.getLocation().distanceSquared(at)<=32*32)spawn.invoke(handle,adapt.invoke(null,viewer));
            if(!Boolean.TRUE.equals(handle.getClass().getMethod("animate",String.class).invoke(handle,"exploboom")))
                throw new IllegalStateException("exploboom");
            return handle;
        }catch(Exception|LinkageError e){
            if(handle!=null)try{handle.close();}catch(Exception ignored){}
            Bukkit.getLogger().warning("GiftBurst fallback "+model+" "+e.getClass().getSimpleName());
            return null;
        }
    }

    GiftBurst(Location floor,ItemStack box,ItemStack reward,String variant){
        at=floor.clone().add(0,.38,0);
        at.setYaw(0);at.setPitch(0);
        model="xmas_gift_"+variant.substring(variant.lastIndexOf('_')+1);
        this.box=box;this.reward=reward;
        color=switch(variant.substring(variant.lastIndexOf('_')+1)){
            case "00" -> Material.RED_WOOL;
            case "02" -> Material.LIME_WOOL;
            case "03" -> Material.CYAN_WOOL;
            case "04" -> Material.PURPLE_WOOL;
            case "05" -> Material.PINK_WOOL;
            default -> Material.GOLD_BLOCK;
        };
    }
    private <T extends Display> T part(Class<T> type){
        T d=at.getWorld().spawn(at,type,x->{x.setPersistent(false);x.setGravity(false);x.setInvulnerable(true);});
        parts.add(d);
        d.setInterpolationDuration(1);
        return d;
    }
    private void pose(Display d,Matrix4f m){
        d.setTransformationMatrix(m);d.setInterpolationDelay(0);
    }
    private void cube(Material mat){
        part(BlockDisplay.class).setBlock(mat.createBlockData());
    }
    private Matrix4f block(Matrix4f parent,float x,float y,float z,float w,float h,float depth){
        return new Matrix4f(parent).translate(x,y,z).scale(w,h,depth).translate(-.5f,-.5f,-.5f);
    }
    private void burst(){
        shell.remove();parts.clear();
        cube(color);cube(Material.GOLD_BLOCK);cube(Material.GOLD_BLOCK);
        for(int i=0;i<4;i++){cube(color);cube(Material.GOLD_BLOCK);}
    }
    private void reveal(){
        prize=part(ItemDisplay.class);
        prize.setItemStack(reward);
        prize.setBillboard(Display.Billboard.VERTICAL);
        at.getWorld().playSound(at,Sound.ENTITY_FIREWORK_ROCKET_BLAST,1f,1.15f);
        at.getWorld().spawnParticle(Particle.EXPLOSION,at,1);
        at.getWorld().spawnParticle(Particle.FIREWORK,at,42,.18,.2,.18,.13);
    }
    public void run(){
        try{frame();}catch(RuntimeException|LinkageError ex){
            close();Bukkit.getLogger().warning("GiftBurst: "+ex.getClass().getSimpleName());
        }
    }
    private void frame(){
        int t=age++;
        World world=at.getWorld();
        if(t==0){
            tracker=openModel();
            if(tracker==null){shell=part(ItemDisplay.class);shell.setItemStack(box);}
            world.playSound(at,Sound.BLOCK_NOTE_BLOCK_PLING,.8f,1.3f);
        }
        if(tracker!=null){
            if(t==10)world.playSound(at,Sound.ENTITY_FIREWORK_ROCKET_LAUNCH,.7f,1.3f);
            if(t<18)return;
            if(t==18)reveal();
        }else{
        if(t<12){
            float shake=(float)Math.sin(t*1.7)*t*.017f;
            pose(shell,new Matrix4f().rotateZ(shake).scale(1+t*.012f));
            world.spawnParticle(Particle.END_ROD,at,2,.28,.25,.28,.015);
            return;
        }
        if(t==12){burst();reveal();}
        float u=(t-12)/21f;
        if(u<=1){
            float shrink=Math.min(1,4*(1-u));
            var lid=new Matrix4f().translate(.32f*u,.29f+7.2f*u*(1-u),-.35f*u)
                .rotateY(u*3).rotateX(u*5).scale(shrink);
            pose(parts.get(0),block(lid,0,0,0,.86f,.2f,.86f));
            pose(parts.get(1),block(lid,0,.01f,0,.16f,.21f,.87f));
            pose(parts.get(2),block(lid,0,.01f,0,.87f,.21f,.16f));
            for(int i=0;i<4;i++){
                var side=new Matrix4f().rotateY(i*1.5707963f)
                    .translate(0,2.7f*u*(1-u)-.08f,.34f+u*1.15f).rotateX(3*u).scale(shrink);
                pose(parts.get(3+2*i),block(side,0,0,0,.7f,.58f,.08f));
                pose(parts.get(4+2*i),block(side,0,0,0,.15f,.59f,.09f));
            }
        }else if(t==34)for(int i=0;i<11;i++)parts.get(i).remove();
        }
        float v=Math.min(1,(t-(tracker==null?12:18))/18f);
        float y=1.05f*v+2.5f*v*(1-v)+.06f*(float)Math.sin(t*.4);
        pose(prize,new Matrix4f().translate(0,y,0).rotateY(6.283185f*v)
            .scale(.82f*Math.min(1,(60-t)/8f)));
        if(t==30)world.playSound(at,Sound.ENTITY_PLAYER_LEVELUP,.65f,1.6f);
        if(t%3==0)world.spawnParticle(Particle.END_ROD,at.clone().add(0,y,0),2,.18,.14,.18,.01);
        if(t>=59)close();
    }
    void close(){
        cancel();
        if(tracker!=null){try{tracker.close();}catch(Exception ignored){}tracker=null;}
        for(Display d:parts)d.remove();
        parts.clear();
    }
}
