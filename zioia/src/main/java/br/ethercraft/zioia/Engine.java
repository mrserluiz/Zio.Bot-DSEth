package br.ethercraft.zioia;
import org.bukkit.plugin.java.JavaPlugin;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
public final class Engine extends JavaPlugin implements org.bukkit.event.Listener {
 private Rescue rescue;
 private EventEngine eventEngine;
 private EventService eventService;
 String speak(String s){return reply(s);}
 private boolean nearNpc(org.bukkit.entity.Player p){
  if(!p.isOnline()||p.getScoreboardTags().contains("zio_tutorial")||p.getScoreboardTags().contains("zio_cutscene"))return false;
  try{
   var provider=getServer().getPluginManager().getPlugin("NpcPlugin-Paper");
   if(provider==null||!provider.isEnabled())return false;
   var manager=Class.forName("de.eisi05.npc.api.manager.NpcManager",true,provider.getClass().getClassLoader());
   var id=java.util.UUID.fromString(getConfig().getString("chat.npc-uuid",""));
   var found=(java.util.Optional<?>)manager.getMethod("fromUUID",java.util.UUID.class).invoke(null,id);
   if(found.isEmpty())return false;
   Object npc=found.get();Class<?> type=npc.getClass();
   if(!(Boolean)type.getMethod("isEnabled").invoke(npc))return false;
   var tags=(java.util.Set<?>)type.getMethod("getTags").invoke(npc);
   if(tags.contains("zio_busy")||tags.contains("zio_tutorial")||tags.contains("zio_cutscene"))return false;
   var viewers=(java.util.Set<?>)type.getMethod("getViewers").invoke(npc);
   if(!viewers.contains(p.getUniqueId()))return false;
   var loc=(org.bukkit.Location)type.getMethod("getLocation").invoke(npc);
   return loc!=null&&p.getWorld().equals(loc.getWorld())&&loc.distanceSquared(p.getLocation())<=Math.pow(Math.max(1,Math.min(16,getConfig().getDouble("chat.radius",5))),2);
  }catch(ReflectiveOperationException|RuntimeException|LinkageError ex){return false;}
 }
 private final java.util.Set<java.util.UUID> localDispatch=new java.util.HashSet<>();
 @org.bukkit.event.EventHandler(ignoreCancelled=true) public void localChat(io.papermc.paper.event.player.AsyncChatEvent e){
  String q=net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(e.message());
  if(!Narrative.norm(q).matches(".*\\bzio\\b.*")||q.length()>1000)return;
  var p=e.getPlayer();getServer().getScheduler().runTask(this,()->{if(!nearNpc(p))return;localDispatch.add(p.getUniqueId());try{p.performCommand("zio "+q);}finally{localDispatch.remove(p.getUniqueId());}});
 }


 private ExecutorService worker;
 private final java.util.Map<java.util.UUID,Long> lastChat=new java.util.LinkedHashMap<>();
 private Wiki wiki;
 private PrivateKnowledge knowledge;
 private final AtomicBoolean privateSync=new AtomicBoolean();
 private void syncPrivate(){if(!privateSync.compareAndSet(false,true))return;getServer().getScheduler().runTaskAsynchronously(this,()->{try{knowledge.sync();getLogger().info(knowledge.status);}finally{privateSync.set(false);}});}
 private String personality;
 private boolean persist;
 private final java.util.concurrent.atomic.AtomicBoolean syncing=new java.util.concurrent.atomic.AtomicBoolean();
 private void syncWiki(){if(!syncing.compareAndSet(false,true))return;getServer().getScheduler().runTaskAsynchronously(this,()->{try{wiki.sync();}finally{syncing.set(false);}});}
 private Path memoryPath(String user){return getDataFolder().toPath().resolve("memory").resolve(java.util.UUID.nameUUIDFromBytes(user.getBytes(java.nio.charset.StandardCharsets.UTF_8))+".txt");}
 private String recall(String user){if(history.containsKey(user))return history.get(user);if(persist)try{Path p=memoryPath(user);if(System.currentTimeMillis()-Files.getLastModifiedTime(p).toMillis()<86400000L&&Files.size(p)<4096)return Files.readString(p);Files.deleteIfExists(p);}catch(Exception ignored){}return "";}
 private void remember(String user,String value){bounded(history,user,value);if(persist)try{Path p=memoryPath(user);Files.createDirectories(p.getParent());Files.writeString(p,value);}catch(Exception e){getLogger().warning("Memória: "+e.getClass().getSimpleName());}}
 public java.util.concurrent.CompletableFuture<String> askOfficial(String question){
  var future=new java.util.concurrent.CompletableFuture<String>();
  Runnable task=()->{String answer=facts.get(norm(question));if(answer!=null){future.complete(answer);return;}var entry=findArticle(question);future.complete(entry==null?"Não encontrei informação oficial.":narrative(entry));};
  if(closing||question==null||question.length()>1000){future.complete("Consulta indisponível.");return future;}
  if(org.bukkit.Bukkit.isPrimaryThread())task.run();else try{getServer().getScheduler().runTask(this,task);}catch(Exception e){future.completeExceptionally(e);}return future.orTimeout(10,TimeUnit.SECONDS);
 }
 private Wiki.Entry findArticle(String question){return Narrative.find(question,wiki.entries);}
 private String reply(String value){return org.bukkit.ChatColor.translateAlternateColorCodes('&',getConfig().getString("chat.prefix","&l&5Zio&f: "))+value;}
 private String narrative(Wiki.Entry e){getLogger().info("Wiki: "+e.title()+" | "+e.source());return Narrative.answer(e);}

 private final AtomicBoolean busy=new AtomicBoolean();
 private volatile Process process;
 private volatile String state="Desativada";
 private volatile boolean enabled;
 private volatile boolean closing;
 private final java.util.Map<String,String> facts=new java.util.LinkedHashMap<>();
 private final java.util.Map<String,String> history=new java.util.LinkedHashMap<>(32,0.75f,true);
 private final java.util.Map<String,String> cache=new java.util.LinkedHashMap<>(32,0.75f,true);
 private long rulesHits,cacheHits,modelCalls;
 private String norm(String s){return java.text.Normalizer.normalize(s,java.text.Normalizer.Form.NFD).replaceAll("\\p{M}","").toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9 ]"," ").replaceAll(" +"," ").trim();}
 private void loadFacts(){
  facts.clear();facts.put("quem e voce","Sou a Zio! Uma aventureira sempre disposta a ajudar.");
  facts.put("ip bedrock","Bedrock: enx-cirion-13.enx.host, porta 10091.");
  facts.put("como entrar pelo bedrock","Bedrock: enx-cirion-13.enx.host, porta 10091.");
  facts.put("site",getConfig().getString("site.primary-url","https://ethercraftmc.web.app")+"/");
  Path file=getDataFolder().toPath().resolve("knowledge.properties");
  try{if(!Files.exists(file))Files.writeString(file,"# Pergunta=Resposta oficial. Use perguntas normalizadas sem acentos.\\n".replace("\\n","\n"),java.nio.charset.StandardCharsets.UTF_8);
   var props=new java.util.Properties();try(var reader=Files.newBufferedReader(file)){props.load(reader);}
   for(String k:props.stringPropertyNames())if(facts.size()<200&&k.length()<200&&props.getProperty(k).length()<1500)facts.put(norm(k),props.getProperty(k));
  }catch(Exception e){getLogger().warning("Knowledge: "+e);}
  cache.clear();
 }
 private void bounded(java.util.Map<String,String> map,String key,String value){map.put(key,value);while(map.size()>100)map.remove(map.keySet().iterator().next());}

 private boolean contextSensitive(String p){return true;} // Cache de respostas generativas desativado até validação de privacidade.
 private String inspect(Path p){
  try{return p+" | existe="+Files.exists(p)+" | arquivo="+Files.isRegularFile(p)+" | leitura="+Files.isReadable(p)+" | execução="+Files.isExecutable(p)+(Files.isRegularFile(p)?" | bytes="+Files.size(p):"");}
  catch(Exception e){return p+" | "+e;}
 }
 private boolean gguf(Path p){
  try(var in=Files.newInputStream(p)){return java.util.Arrays.equals(in.readNBytes(4),new byte[]{71,71,85,70});}
  catch(Exception e){return false;}
 }
 private boolean prepare(Path p){
  try{if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))return false;
   if(!Files.isExecutable(p)){var perms=Files.getPosixFilePermissions(p);perms.add(java.nio.file.attribute.PosixFilePermission.OWNER_EXECUTE);Files.setPosixFilePermissions(p,perms);}
   return Files.isExecutable(p);
  }catch(Exception e){getLogger().warning("Permissão: "+e);return false;}
 }
 @Override public void onEnable(){
  worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"ZioIA-inference");t.setDaemon(true);return t;});
  getDataFolder().mkdirs();
  getConfig().addDefault("site.primary-url","https://ethercraftmc.web.app");
  getConfig().addDefault("site.fallback-url","https://mrserluiz.github.io/EtherCraft");
  getConfig().addDefault("site.fallback-enabled",true);
  getConfig().addDefault("personality","Você é uma aventureira do EtherCraft. Responda em português em até duas frases.");
  getConfig().addDefault("memory.persist",false);
  getConfig().addDefault("events.debug-enabled",false);
  getConfig().addDefault("identity.reminder-minutes",30);
  getConfig().addDefault("chat.prefix","&l&5Zio&f: ");
  getConfig().addDefault("chat.npc-uuid","");
  getConfig().addDefault("chat.radius",5);
  getConfig().addDefault("rescue.enabled",false);
  getConfig().addDefault("rescue.zone-reviewed",false);
  getConfig().addDefault("rescue.allowed-worlds",java.util.List.of("world"));
  getConfig().addDefault("rescue.seconds",20);
  getConfig().addDefault("rescue.cooldown-minutes",30);
  getConfig().options().copyDefaults(true);saveConfig();
  eventEngine=new EventEngine(this);try{eventEngine.reload();}catch(Exception e){getLogger().warning("EventEngine: configuração inválida; eventos desativados.");}
  try{eventService=new EventService(this,eventEngine);}
  catch(Exception ex){getLogger().severe("Serviço de eventos indisponível: "+ex.getClass().getSimpleName());}
  new GiftFurniture(this,eventService==null?null:eventService.delivery).register();

  rescue=new Rescue(this);getServer().getPluginManager().registerEvents(this,this);
  personality=getConfig().getString("personality");persist=getConfig().getBoolean("memory.persist");
  wiki=new Wiki(getDataFolder().toPath(),getConfig().getString("site.primary-url"),getConfig().getString("site.fallback-url","https://mrserluiz.github.io/EtherCraft"),getConfig().getBoolean("site.fallback-enabled",true));wiki.load();loadFacts();
  knowledge=new PrivateKnowledge(getDataFolder().toPath());
  getServer().getScheduler().runTaskTimer(this,this::syncPrivate,20L,6000L);
  getServer().getServicesManager().register(Engine.class,this,this,org.bukkit.plugin.ServicePriority.Normal);
  getServer().getScheduler().runTaskTimer(this,this::syncWiki,20L,36000L);
  getServer().getScheduler().runTaskTimer(this,()->{Process p=process;if(p!=null&&p.isAlive()&&(getServer().getTPS()[0]<18||getServer().getAverageTickTime()>60)){getLogger().warning("Inferência interrompida por carga do servidor.");p.destroyForcibly();}},20L,20L);
  getCommand("zio").setExecutor((sender,cmd,label,args)->{
   if(!sender.hasPermission("zioia.chat")){sender.sendMessage("Sem permissão para conversar com Zio.");return true;}
   if(args.length==0){sender.sendMessage(reply("Olá, aventureiro(a)! O que deseja saber?"));return true;}
   if(sender instanceof org.bukkit.entity.Player p){long now=System.currentTimeMillis();if(now-lastChat.getOrDefault(p.getUniqueId(),0L)<2000){sender.sendMessage(reply("Um instante, por favor!"));return true;}lastChat.put(p.getUniqueId(),now);while(lastChat.size()>1000)lastChat.remove(lastChat.keySet().iterator().next());}
   String[] forwarded=args[0].equalsIgnoreCase("perguntar")?args:new String[args.length+1];if(forwarded!=args){forwarded[0]="perguntar";System.arraycopy(args,0,forwarded,1,args.length);}
   return handle(sender,cmd,label,forwarded);
  });
  getCommand("zioai").setExecutor(this::handle);
 }
 private boolean handle(org.bukkit.command.CommandSender sender,org.bukkit.command.Command cmd,String label,String[] args){
   String sub=args.length==0?"status":args[0];
   Path root=getDataFolder().toPath().toAbsolutePath(), bin=root.resolve("llama-cli"), model=root.resolve("models/llama-3.2-3b-instruct-q4_k_m.gguf");
   if(!cmd.getName().equalsIgnoreCase("zio")&&!sender.hasPermission("zioia.admin")){sender.sendMessage("Sem permissão.");return true;}
   switch(sub){
    case "evento" -> {if(!cmd.getName().equalsIgnoreCase("zio"))if((eventService==null||!eventService.command(sender,args))&&!eventEngine.command(sender,args))ZioEvents.test(this,sender,args);}
    case "artigos" -> wiki.entries.stream().filter(Narrative::valid).forEach(e->sender.sendMessage(e.title()+" | "+e.source()));
    case "buscar" -> {var e=findArticle(String.join(" ",java.util.Arrays.copyOfRange(args,1,args.length)));sender.sendMessage(e==null?"Sem resultado":e.title()+" | "+e.source());}
    case "sincronizar" -> {syncWiki();syncPrivate();sender.sendMessage("Sincronização da Wiki e da biblioteca solicitada.");
     new org.bukkit.scheduler.BukkitRunnable(){int elapsed;public void run(){
      if(!syncing.get()&&!privateSync.get()){cancel();if(sender instanceof org.bukkit.entity.Player viewer && viewer.isOnline())viewer.sendActionBar(net.kyori.adventure.text.Component.empty());sender.sendMessage(wiki.status+" | "+knowledge.status);return;}
      if(sender instanceof org.bukkit.entity.Player viewer && viewer.isOnline())viewer.sendActionBar(net.kyori.adventure.text.Component.text("Zio está atualizando suas memórias"+ ".".repeat(1+elapsed++%3)));
     }}.runTaskTimer(this,0L,20L);
    }
    case "wiki" -> sender.sendMessage(wiki.status+" | artigos em memória: "+wiki.entries.size()+" | "+knowledge.status);
    case "conhecimento" -> {loadFacts();sender.sendMessage("Base local recarregada: "+facts.size()+" respostas.");}
    case "esquecer" -> {String id=sender instanceof org.bukkit.entity.Player player?player.getUniqueId().toString():sender.getName();history.remove(id);try{Files.deleteIfExists(memoryPath(id));sender.sendMessage("Memória limpa.");}catch(Exception e){sender.sendMessage("Falha ao apagar memória persistente.");}}
    case "metricas" -> sender.sendMessage("Java: "+rulesHits+" | Cache: "+cacheHits+" | Llama: "+modelCalls);
    case "status" -> sender.sendMessage("ZioIA: "+state+" | ativa="+enabled+" | ocupada="+busy.get());
    case "npc" -> {if(sender instanceof org.bukkit.entity.Player viewer)sender.sendMessage("NPC próxima e disponível: "+nearNpc(viewer)+" | UUID: "+getConfig().getString("chat.npc-uuid",""));else sender.sendMessage("Execute dentro do jogo.");}
    case "diagnostico" -> {
     sender.sendMessage("OS: "+System.getProperty("os.name")+" | CPU: "+Runtime.getRuntime().availableProcessors()+" | TPS: "+getServer().getTPS()[0]);
     sender.sendMessage("Pasta real: "+root.normalize());
     sender.sendMessage(inspect(bin));sender.sendMessage(inspect(model));
     sender.sendMessage("Cabeçalho GGUF: "+gguf(model));
     try(var entries=Files.list(root)){entries.limit(20).forEach(p->sender.sendMessage("Pasta contém: "+p.getFileName()));}catch(Exception e){sender.sendMessage("Listagem: "+e);}
     try(var entries=Files.list(root.resolve("models"))){entries.limit(20).forEach(p->sender.sendMessage("Modelo encontrado: "+p.getFileName()));}catch(Exception e){sender.sendMessage("Listagem models: "+e);}
    }
    case "permissoes" -> sender.sendMessage("Executável: "+prepare(bin));
    case "carregar" -> {
     if(sender instanceof org.bukkit.entity.Player viewer)viewer.sendActionBar(net.kyori.adventure.text.Component.text("Zio está despertando..."));
     getServer().getScheduler().runTaskLater(this,()->{
      boolean ok=prepare(bin)&&Files.isRegularFile(model)&&gguf(model);
      if(ok){enabled=true;state="Pronta para teste";}
      if(sender instanceof org.bukkit.entity.Player viewer && viewer.isOnline())viewer.sendActionBar(net.kyori.adventure.text.Component.text(ok?"Zio está pronta!":"Zio não conseguiu despertar."));
      sender.sendMessage(ok?"Inferência habilitada sob demanda.":"Binário executável ou modelo ausente.");
     },1L);
    }
    case "descarregar" -> {enabled=false;Process p=process;if(p!=null)p.destroyForcibly();state="Desativada";sender.sendMessage(state);}
    case "perguntar","benchmark" -> {
     String prompt=sub.equals("benchmark")?"Responda em português: o que é Minecraft?":String.join(" ",java.util.Arrays.copyOfRange(args,1,args.length));
     if(prompt.isBlank()||prompt.length()>1000){sender.sendMessage("Pergunta de 1 a 1000 caracteres.");break;}
     String key=Intent.clean(prompt);
     if(!sub.equals("benchmark")&&sender instanceof org.bukkit.entity.Player player&&Intent.rescue(key)){rescue.request(player);break;}
     String user=sender instanceof org.bukkit.entity.Player player?player.getUniqueId().toString():sender.getName();
     boolean bench=sub.equals("benchmark");
     boolean local=sender instanceof org.bukkit.entity.Player lp && localDispatch.contains(lp.getUniqueId());
     String direct=bench?null:Intent.universe(key);
     if(direct==null&&!bench)direct=knowledge.answer(key);
     if(direct==null)direct=facts.get(key);
     if(direct==null&&!bench)direct=Intent.identity(key)?facts.get("quem e voce"):null;
     if(!bench&&direct!=null){rulesHits++;bounded(history,user,prompt+" / "+direct);sender.sendMessage(reply(direct));break;}
     String grounded=bench?null:Narrative.grounded(key,wiki.entries,recall(user));
     if(grounded!=null){rulesHits++;remember(user,prompt+" / "+grounded);sender.sendMessage(reply(grounded));break;}
     Wiki.Entry article=bench?null:findArticle(key);
     if(article!=null){rulesHits++;String answer=narrative(article);remember(user,prompt+" / "+answer);sender.sendMessage(reply(answer));break;}
     if(!bench&&(Narrative.beverage(key)||key.matches("^(como|qual|quais|onde|quanto|quando|o que|me ensina)\\b.*"))){sender.sendMessage(reply("Ainda não encontrei uma orientação confiável sobre isso. Pode explicar melhor?"));break;}
     
     String previous=bench?"":recall(user);
     String cached=previous.isEmpty()?cache.get(prompt):null;
     if(!bench&&cached!=null){cacheHits++;sender.sendMessage(reply(cached));break;}
     if(!enabled||closing){sender.sendMessage(reply("Não consigo conversar agora, aventureiro(a)."));break;}
     if(getServer().getTPS()[0]<19||getServer().getAverageTickTime()>50){sender.sendMessage(reply("Podemos conversar daqui a pouco?"));break;}
     if(!busy.compareAndSet(false,true)){sender.sendMessage(reply("Estou conversando agora. Um instante, por favor!"));break;}
     modelCalls++;
     String context=facts.entrySet().stream().filter(e->java.util.Arrays.stream(e.getKey().split(" ")).anyMatch(w->w.length()>3&&key.contains(w))).limit(3).map(e->e.getKey()+": "+e.getValue()).collect(java.util.stream.Collectors.joining("\n"));
     if(context.length()>900)context=context.substring(0,900);
     String fullPrompt="Você é Zio, uma aventureira de olhos púrpura. EtherCraft é seu mundo real. Minecraft é um RPG de tabuleiro neste mundo. Converse naturalmente em português, em uma ou duas frases curtas. "+" Fale como habitante do mundo, nunca mencione plugins, sistemas ou Wiki. "+" Não invente informações do servidor; se não souber, diga isso. Dados oficiais: "+context+"\nHistórico recente: "+previous+"\nPergunta: "+prompt+"\nZio:";
     if(bench)sender.sendMessage("Inferência iniciada.");
     var thinking=getServer().getScheduler().runTaskTimer(this,()->{if(sender instanceof org.bukkit.entity.Player p && p.isOnline())p.sendActionBar(net.kyori.adventure.text.Component.text("Zio está pensando..."));},0L,20L);
     worker.submit(()->{Path out=null;Path err=null;Process p=null;String result;long start=System.nanoTime();
      try{out=Files.createTempFile(root,"inference-",".txt");err=Files.createTempFile(root,"stderr-",".txt");if(closing||!enabled)throw new IllegalStateException();
       p=new ProcessBuilder(bin.toString(),"-m",model.toString(),"-t","1","-tb","1","-c","2048","-n","64","--temp","0.3","-p",fullPrompt,"-no-cnv","--no-display-prompt").redirectError(err.toFile()).redirectOutput(out.toFile()).start();process=p;
       if(closing||!enabled){p.destroyForcibly();throw new IllegalStateException();}
       if(!p.waitFor(90,TimeUnit.SECONDS)){p.destroyForcibly();result="Tempo limite excedido.";}else if(p.exitValue()!=0){result="Motor retornou código "+p.exitValue();try(var in=Files.newInputStream(err)){getLogger().warning("Motor de inferência retornou erro.");}}else{try(var in=Files.newInputStream(out)){result=new String(in.readNBytes(8192),java.nio.charset.StandardCharsets.UTF_8).trim();}result=result.replace("[end of text]","").replace("<|eot_id|>","").replace("<|end_of_text|>","").trim();if(result.isBlank())result="Resposta vazia.";}
      }catch(Exception e){result="Falha de inferência: "+e;getLogger().warning(result);}finally{if(p!=null&&p.isAlive())p.destroyForcibly();process=null;busy.set(false);if(out!=null)try{Files.deleteIfExists(out);}catch(Exception ignored){}if(err!=null)try{Files.deleteIfExists(err);}catch(Exception ignored){}}
      String answer=bench?result:Narrative.concise(result.split("(?i)\\n|Pergunta:|Jogador:|Zio:",2)[0]);
      String msg=result+" | "+((System.nanoTime()-start)/1000000)+" ms";if(!closing)try{getServer().getScheduler().runTask(this,()->{thinking.cancel();if(local && sender instanceof org.bukkit.entity.Player lp && !nearNpc(lp)){lp.sendActionBar(net.kyori.adventure.text.Component.empty());return;}if(sender instanceof org.bukkit.entity.Player recipient && recipient.isOnline())recipient.sendActionBar(net.kyori.adventure.text.Component.empty());if(!bench&&!answer.startsWith("Falha")&&!answer.startsWith("Motor")&&!answer.startsWith("Tempo")&&!answer.equals("Resposta vazia.")){remember(user,(prompt+" / "+answer).substring(0,Math.min(500,(prompt+" / "+answer).length())));if(previous.isEmpty()&&!contextSensitive(prompt))bounded(cache,prompt,answer);}sender.sendMessage(bench?msg:reply(answer.startsWith("Falha")||answer.startsWith("Motor")||answer.startsWith("Tempo")||answer.equals("Resposta vazia.")?"Não consigo conversar agora, aventureiro.":answer)); });}catch(RuntimeException ignored){}
     });
    }
    default -> sender.sendMessage("/zioai status | diagnostico | permissoes | carregar | descarregar | perguntar | benchmark | conhecimento | esquecer | metricas | wiki | sincronizar | artigos | buscar");
   }return true;
 }
 @Override public void onDisable(){if(eventService!=null)eventService.stop();closing=true;getServer().getServicesManager().unregisterAll(this);enabled=false;Process p=process;if(p!=null)p.destroyForcibly();if(worker!=null)worker.shutdownNow();}
}
