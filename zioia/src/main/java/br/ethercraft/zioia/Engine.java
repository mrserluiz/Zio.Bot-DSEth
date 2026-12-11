package br.ethercraft.zioia;
import org.bukkit.plugin.java.JavaPlugin;
import java.nio.file.*;
import java.util.concurrent.*;
public final class Engine extends JavaPlugin {
 private ExecutorService worker;
 private volatile String state="Não testado";
 private volatile boolean busy;
 @Override public void onEnable(){
  worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"ZioIA-probe");t.setDaemon(true);return t;});
  getDataFolder().mkdirs();
  getCommand("zioai").setExecutor((sender,cmd,label,args)->{
   String sub=args.length==0?"status":args[0];
   if(sub.equals("status")){sender.sendMessage("ZioIA: "+state+" | Inferência desativada");return true;}
   if(sub.equals("diagnostico")){
    sender.sendMessage("OS: "+System.getProperty("os.name")+" | Arquitetura: "+System.getProperty("os.arch")+" | Java: "+System.getProperty("java.version"));
    sender.sendMessage("CPU JVM: "+Runtime.getRuntime().availableProcessors()+" | Heap máximo MiB: "+Runtime.getRuntime().maxMemory()/1048576+" | TPS: "+getServer().getTPS()[0]);
    if(busy){sender.sendMessage("Teste em andamento");return true;}busy=true;
    worker.submit(()->{try{Path p=getDataFolder().toPath().resolve("native-probe.so").toAbsolutePath();if(!Files.isRegularFile(p)){state="Biblioteca de teste ausente";return;}System.load(p.toString());state="Biblioteca nativa carregada";}catch(LinkageError|RuntimeException e){state="Falha nativa: "+e.getClass().getSimpleName();}finally{busy=false;}});
    sender.sendMessage("Diagnóstico assíncrono iniciado; consulte /zioai status.");return true;
   }
   sender.sendMessage("/zioai status | diagnostico");return true;
  });
 }
 @Override public void onDisable(){if(worker!=null)worker.shutdownNow();}
}
