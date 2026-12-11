package br.ethercraft.zioia;
import org.bukkit.plugin.java.JavaPlugin;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
public final class Engine extends JavaPlugin {
 private ExecutorService worker;
 private final AtomicBoolean busy=new AtomicBoolean();
 private volatile Process process;
 private volatile String state="Desativada";
 private volatile boolean enabled;
 private volatile boolean closing;
 @Override public void onEnable(){
  worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"ZioIA-inference");t.setDaemon(true);return t;});
  getDataFolder().mkdirs();
  getCommand("zioai").setExecutor((sender,cmd,label,args)->{
   String sub=args.length==0?"status":args[0];
   Path root=getDataFolder().toPath().toAbsolutePath(), bin=root.resolve("llama-cli"), model=root.resolve("models/llama-3.2-3b-instruct-q4_k_m.gguf");
   switch(sub){
    case "status" -> sender.sendMessage("ZioIA: "+state+" | ativa="+enabled+" | ocupada="+busy.get());
    case "diagnostico" -> sender.sendMessage("OS: "+System.getProperty("os.name")+" | CPU: "+Runtime.getRuntime().availableProcessors()+" | TPS: "+getServer().getTPS()[0]+" | binário: "+Files.isExecutable(bin)+" | modelo: "+Files.isRegularFile(model));
    case "carregar" -> {if(!Files.isExecutable(bin)||!Files.isRegularFile(model)){sender.sendMessage("Binário executável ou modelo ausente.");break;}enabled=true;state="Pronta para teste";sender.sendMessage("Inferência habilitada sob demanda.");}
    case "descarregar" -> {enabled=false;Process p=process;if(p!=null)p.destroyForcibly();state="Desativada";sender.sendMessage(state);}
    case "perguntar","benchmark" -> {
     if(!enabled||closing){sender.sendMessage("Use /zioai carregar primeiro.");break;}
     if(getServer().getTPS()[0]<19||getServer().getAverageTickTime()>50){sender.sendMessage("Servidor sob carga. Teste adiado.");break;}
     String prompt=sub.equals("benchmark")?"Responda em português: o que é Minecraft?":String.join(" ",java.util.Arrays.copyOfRange(args,1,args.length));
     if(prompt.isBlank()||prompt.length()>1000){sender.sendMessage("Pergunta de 1 a 1000 caracteres.");break;}
     if(!busy.compareAndSet(false,true)){sender.sendMessage("IA ocupada.");break;}
     sender.sendMessage("Inferência iniciada.");
     worker.submit(()->{Path out=null;Process p=null;String result;long start=System.nanoTime();
      try{out=Files.createTempFile(root,"inference-",".txt");if(closing||!enabled)throw new IllegalStateException();
       p=new ProcessBuilder(bin.toString(),"-m",model.toString(),"-t","1","-c","2048","-n","128","--temp","0.3","-p","Você é Zio, assistente do EtherCraft. Responda em português, brevemente. "+prompt,"-no-cnv","--no-display-prompt").redirectError(ProcessBuilder.Redirect.DISCARD).redirectOutput(out.toFile()).start();process=p;
       if(closing||!enabled){p.destroyForcibly();throw new IllegalStateException();}
       if(!p.waitFor(90,TimeUnit.SECONDS)){p.destroyForcibly();result="Tempo limite excedido.";}else if(p.exitValue()!=0){result="Motor retornou código "+p.exitValue();}else{try(var in=Files.newInputStream(out)){result=new String(in.readNBytes(8192),java.nio.charset.StandardCharsets.UTF_8).trim();}if(result.isBlank())result="Resposta vazia.";}
      }catch(Exception e){result="Falha de inferência: "+e.getClass().getSimpleName();}finally{if(p!=null&&p.isAlive())p.destroyForcibly();process=null;busy.set(false);if(out!=null)try{Files.deleteIfExists(out);}catch(Exception ignored){}}
      String msg=result+" | "+((System.nanoTime()-start)/1000000)+" ms";if(!closing)try{getServer().getScheduler().runTask(this,()->sender.sendMessage(msg));}catch(RuntimeException ignored){}
     });
    }
    default -> sender.sendMessage("/zioai status | diagnostico | carregar | descarregar | perguntar | benchmark");
   }return true;
  });
 }
 @Override public void onDisable(){closing=true;enabled=false;Process p=process;if(p!=null)p.destroyForcibly();if(worker!=null)worker.shutdownNow();}
}
