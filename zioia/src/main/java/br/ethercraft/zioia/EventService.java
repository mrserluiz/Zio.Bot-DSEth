package br.ethercraft.zioia;

import java.time.Instant;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerQuitEvent;
import static br.ethercraft.zioia.GiftRecord.State.*;

/** Network I/O is serialized off the Paper thread. No inventory or entity access on the worker. */
final class EventService implements Listener {
    private static final String LAB="zio_gift_debug/v56";
    private final Engine plugin;
    private final EventEngine events;
    private final Portal db;
    private final GuardianBook book;
    final EventDelivery delivery;
    private final ExecutorService io=Executors.newSingleThreadExecutor(r->{
        var t=new Thread(r,"EtherCraft-portal");t.setDaemon(true);return t;
    });
    private final AtomicBoolean polling=new AtomicBoolean();
    private final Set<UUID> retrying=new HashSet<>(),activating=new HashSet<>();
    private final Set<String> admitted=new HashSet<>();
    private final Map<String,Long> nextImport=new HashMap<>();
    private final Map<String,String> sent=new HashMap<>();
    private final String installation;
    private String activeRun="",labPhase="";
    private volatile boolean stopped;
    private String health="Aguardando portal";
    private int turn;
    @FunctionalInterface interface Work {String run()throws Exception;}
    EventService(Engine p,EventEngine events)throws Exception {
        this.events=events;plugin=p;
        var folder=p.getDataFolder().toPath();
        db=new Portal(folder);book=new GuardianBook(p);
        delivery=new EventDelivery(p,events);
        var file=folder.resolve("event-installation.properties");
        var data=EventFiles.read(file);
        if(!data.containsKey("id")){data.setProperty("id",UUID.randomUUID().toString());EventFiles.save(file,data);}
        installation=data.getProperty("id");
        Bukkit.getPluginManager().registerEvents(this,p);
        Bukkit.getScheduler().runTaskTimer(p,()->{
            try{book.scan(player->later(player,false));}catch(Exception e){warn("Livro",e);}
        },30,40);
        Bukkit.getScheduler().runTaskTimer(p,this::poll,50,600);
        Bukkit.getScheduler().runTaskTimer(p,this::tick,60,5);
        p.getCommand("ativar").setExecutor((sender,cmd,label,args)->{
            if(!(sender instanceof Player player))return true;
            if(args.length!=1){sender.sendMessage("Use /ativar <código do seu próprio perfil>.");return true;}
            var id=player.getUniqueId();
            if(!book.allow(player)||!activating.add(id)){sender.sendMessage("Confirme o login e aguarde alguns segundos.");return true;}
            String nick=player.getName(),code=args[0].toUpperCase(Locale.ROOT);
            boolean lab=debug();
            submit(player,()->{
                if(!book.activate(db,player,id.toString(),nick,code,lab))return "Código inválido para esta conta ou já utilizado.";
                nextImport.clear();
                main(()->{poll();return true;});
                return "Identidade verificada ✓";
            },()->activating.remove(id));
            return true;
        });
        p.getCommand("ativar").setTabCompleter((s,c,l,a)->List.of());
    }
    void stop(){stopped=true;clearBatch();io.shutdownNow();delivery.shutdown();}
    private boolean debug(){return plugin.getConfig().getBoolean("events.debug-enabled",false);}
    private <T> T main(Callable<T> op)throws Exception{
        if(stopped)throw new InterruptedException();
        Future<T> result=Bukkit.getScheduler().callSyncMethod(plugin,op);
        try{return result.get(12,TimeUnit.SECONDS);}
        catch(Exception e){result.cancel(false);throw e;}
    }
    private void warn(String where,Exception e){
        String reason=e instanceof java.io.IOException&&String.valueOf(e.getMessage()).matches("HTTP [0-9]+")?e.getMessage():e.getClass().getSimpleName();
        plugin.getLogger().warning(where+" — "+reason);
    }
    private void submit(CommandSender sender,Work work,Runnable done){
        io.submit(()->{
            String msg;
            try{msg=db.login()?work.run():"Portal desativado. Confira firebase.properties.";}
            catch(Exception e){warn("Portal",e);msg="Consulta indisponível. Verifique o portal antes de repetir.";}
            String response=msg;
            if(!stopped)Bukkit.getScheduler().runTask(plugin,()->{
                done.run();
                if(!(sender instanceof Player p)||p.isOnline())sender.sendMessage(response);
            });
        });
    }
    private void later(Player player,boolean chest){
        UUID id=player.getUniqueId();
        if(!retrying.add(id))return;
        Bukkit.getScheduler().runTaskLater(plugin,()->{
            retrying.remove(id);
            if(player.isOnline())delivery.retry(player,chest);
        },chest?2:30);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void opened(InventoryOpenEvent event){
        if(event.getInventory().getType()==InventoryType.CHEST&&event.getPlayer() instanceof Player p)later(p,true);
    }
    @EventHandler public void quit(PlayerQuitEvent e){retrying.remove(e.getPlayer().getUniqueId());}

    // Independent, ephemeral visual rehearsal. Never creates GiftRecords or inventory items.
    private record MockBox(UUID owner, int slot, LabBatch.Parcel parcel, org.bukkit.entity.ItemDisplay model,
                           org.bukkit.entity.Interaction hit) {
        void remove(){hit.remove();model.remove();}
    }
    private final Map<UUID,MockBox> mockBoxes=new LinkedHashMap<>();
    private UUID batchOwner;
    private int totalBoxes;
    private org.bukkit.scheduler.BukkitTask expiry;
    private boolean loadingBatch;

    private void clearBatch(){
        if(expiry!=null)expiry.cancel();
        expiry=null;
        mockBoxes.values().forEach(MockBox::remove);
        mockBoxes.clear();
        batchOwner=null;
        totalBoxes=0;
    }
    private boolean allowed(Player p,EventEngine.Event e){
        return !stopped && debug() && e!=null && e.simulate() && events.all().get("natal_2026")==e
            && !e.phase(Instant.now()).equals("delivery") && p.isOnline()
            && p.hasPermission("zioia.admin") && GuardianBook.authenticated(p);
    }
    private String startBatch(Player p,EventEngine.Event e,List<LabBatch.Parcel> plan,List<GuardianBook.Identity> recipients) throws Exception{
        if(!allowed(p,e)||batchOwner!=null)return "Simulação indisponível.";
        batchOwner=p.getUniqueId();
        totalBoxes=plan.size();
        try {
            var boxes=new ArrayList<org.bukkit.inventory.ItemStack>();
            for(int i=0;i<3;i++)boxes.add(ZioEvents.build(p,e.box(i)));
            int pending=0;
            for(var parcel:plan){
                var recipient=recipients.get(parcel.player()-1);
                int slot=mockBoxes.size()%3;
                if(slot==0 && recipient.uuid()==null)pending++;
                var loc=delivery.free(e);
                if(loc==null){
                    int count=mockBoxes.size();
                    clearBatch();
                    return "Só encontrei "+count+" de "+plan.size()+" posições livres. Lote revertido.";
                }
                var model=loc.getWorld().spawn(loc.clone().add(0,.45,0),org.bukkit.entity.ItemDisplay.class,d->{
                    d.setPersistent(false);
                    d.setInvulnerable(true);
                    d.setItemStack(boxes.get(slot).clone());
                    d.setCustomName("§b[LAB] Presente para "+recipient.nick()+" · "+(slot+1)+"/3");
                    d.setCustomNameVisible(true);
                });
                try {
                    var hit=loc.getWorld().spawn(loc,org.bukkit.entity.Interaction.class,h->{
                        h.setPersistent(false);
                        h.setInteractionWidth(.85f);
                        h.setInteractionHeight(.9f);
                    });
                    mockBoxes.put(hit.getUniqueId(),new MockBox(recipient.uuid(),slot,parcel,model,hit));
                } catch(RuntimeException ex){model.remove();throw ex;}
            }
            long end=System.currentTimeMillis()+600000;
            expiry=Bukkit.getScheduler().runTaskTimer(plugin,()->{
                if(System.currentTimeMillis()>=end||!allowed(p,e)||
                    mockBoxes.values().stream().anyMatch(b->!b.model().isValid()||!b.hit().isValid())){
                    clearBatch();
                    if(p.isOnline())p.sendMessage("Zio Labs: simulação encerrada e caixas removidas.");
                }
            },20L,20L);
            return "Zio Labs: "+totalBoxes+" caixas por até 10 min. Apenas o destinatário pode retirar. Sem vínculo: "+pending+".";
        } catch(RuntimeException ex){clearBatch();throw ex;}
    }
    @EventHandler public void collectMock(org.bukkit.event.player.PlayerInteractEntityEvent ev){
        UUID key=ev.getRightClicked().getUniqueId();
        MockBox b=mockBoxes.get(key);
        if(b==null)return;
        ev.setCancelled(true);
        Player p=ev.getPlayer();
        var admin=Bukkit.getPlayer(batchOwner);
        if(admin==null||!allowed(admin,events.all().get("natal_2026")))return;
        if(!GuardianBook.authenticated(p)||!p.getUniqueId().equals(b.owner())){
            p.sendMessage("Zio Labs: retirada exclusiva do destinatário verificado.");
            return;
        }
        mockBoxes.remove(key);
        b.remove();
        p.sendMessage("LAB "+(b.slot()+1)+"/3 · "+b.parcel().item()+" · retirada simulada "+
            (totalBoxes-mockBoxes.size())+"/"+totalBoxes);
        if(mockBoxes.isEmpty())clearBatch();
    }
    private boolean batchCommand(CommandSender sender,String[] args){
        if(!(sender instanceof Player p)||!sender.hasPermission("zioia.admin")||!GuardianBook.authenticated(p))return true;
        String action=args.length==3?args[2]:"status";
        if(action.equals("limpar")){
            if(loadingBatch){p.sendMessage("Aguarde a leitura dos inscritos.");return true;}
            clearBatch();p.sendMessage("Simulação coletiva limpa.");return true;
        }
        if(!action.equals("iniciar")){
            p.sendMessage(loadingBatch?"Consultando inscritos…":"Zio Labs: "+mockBoxes.size()+"/"+totalBoxes+" na árvore. lote iniciar | limpar");
            return true;
        }
        var e=events.all().get("natal_2026");
        if(!allowed(p,e)||loadingBatch||batchOwner!=null||!"amigo-secreto-2026".equals(e.source())){
            p.sendMessage("Confira o modo de teste, a janela oficial e se já existe lote ativo.");return true;
        }
        loadingBatch=true;
        submit(p,()->{
            var pairs=new HashMap<String,String>();
            var names=new TreeMap<String,String>();
            for(var row:db.list("eventos/"+e.source()+"/participantes")){
                String target=row.text("sorteadoUid");
                names.put(row.id(),row.text("nick").strip());
                pairs.put(row.id(),row.id().equals(target)&&"zio".equals(row.text("parNatal"))?"@zio":target);
            }
            List<LabBatch.Parcel> plan;
            try{plan=LabBatch.plan(pairs);}catch(IllegalArgumentException ex){return ex.getMessage();}
            var recipients=new ArrayList<GuardianBook.Identity>();
            var owners=new HashSet<UUID>();
            for(var entry:names.entrySet()){
                var identity=book.verified(db,entry.getKey(),false);
                if(identity==null)identity=new GuardianBook.Identity(null,entry.getValue());
                else if(!owners.add(identity.uuid()))return "UUID repetida. Confira os vínculos.";
                if(identity.nick().isBlank()||identity.nick().matches("(?s).*[§\\p{Cntrl}].*"))return "Nick inválido.";
                recipients.add(identity);
            }
            return main(()->startBatch(p,e,plan,recipients));
        },()->loadingBatch=false);
        return true;
    }

    boolean command(CommandSender sender,String[] args){
        if(args.length>=2 && "lote".equals(args[1]))return batchCommand(sender,args);
        if(args.length!=2)return false;
        String action=args[1];
        if(action.equals("portal")){
            sender.sendMessage(health+" | lab "+labPhase+" | registros "+delivery.records.size());
            var totals=new TreeMap<String,Integer>();
            for(var r:delivery.records.values())totals.merge((r.order.lab()?"lab ":"oficial ")+r.state,1,Integer::sum);
            sender.sendMessage(totals.toString());return true;
        }
        if(!Set.of("sortear","encerrar","limpar").contains(action))return false;
        if(!debug()||!sender.hasPermission("zioia.admin")||sender instanceof Player p&&!GuardianBook.authenticated(p)){
            sender.sendMessage("Laboratório indisponível.");return true;
        }
        var event=events.all().get("natal_2026");
        if(event==null||!event.simulate()){sender.sendMessage("Simulação indisponível.");return true;}
        submit(sender,()->{
            var lab=db.get(LAB);
            String state=lab.text("state");
            String target=switch(action){
                case "sortear" -> state.equals("registered")?"drawn":null;
                case "encerrar" -> state.equals("pending")?"closed":null;
                default -> Set.of("registered","drawn","pending","closed").contains(state)?"cleaning":null;
            };
            if(target==null)return "Etapa inválida. Estado atual "+state;
            db.commit(lab.put("state",target));
            if(target.equals("drawn"))return "Sorteio de teste concluído. Volte ao site e escolha os três presentes.";
            return "Laboratório em "+target+". Confira /zioia evento portal.";
        },this::poll);
        return true;
    }
    private void poll(){
        boolean lab=debug();
        if(!polling.compareAndSet(false,true))return;
        io.submit(()->{
            String status="Portal desativado";
            try{
                if(!db.login())return;
                status="Portal conectado";
                try{book.sync(db,false);}catch(Exception e){warn("Vínculos",e);status="Falha nos vínculos";}
                if(lab){
                    try{book.sync(db,true);laboratory();}catch(Exception e){warn("Laboratório",e);status="Falha no laboratório";}
                }
                for(var e:events.all().values())if(e.enabled()){
                    try{official(e);}catch(Exception ex){warn(e.id(),ex);status="Falha em "+e.id();}
                }
                publish();
            }catch(Exception e){warn("Portal",e);status="Falha no portal";}
            finally{
                String report=status;
                if(!stopped)Bukkit.getScheduler().runTask(plugin,()->health=report);
                polling.set(false);
            }
        });
    }
    private void laboratory()throws Exception{
        var event=events.all().get("natal_2026");
        if(event==null||!event.simulate())return;
        var lab=db.get(LAB);
        if(!lab.exists())return;
        String uid=Portal.key(lab.text("uid")),run=Portal.key(lab.text("run")),state=lab.text("state");
        var identity=book.verified(db,uid,true);
        List<GiftRecord.Order> orders=new ArrayList<>();
        if(Set.of("pending","closed").contains(state)){
            var list=lab.fields().getAsJsonObject("gifts").getAsJsonObject("arrayValue").getAsJsonArray("values");
            if(list.size()!=3)throw new IllegalArgumentException();
            for(int i=0;i<3;i++){
                var fields=list.get(i).getAsJsonObject().getAsJsonObject("mapValue").getAsJsonObject("fields");
                for(boolean npc:List.of(false,true)){
                    var o=new GiftRecord.Order(event.id(),run,uid,i,npc,event.item(Portal.string(fields,"choice")),
                        Portal.string(fields,"title"),Portal.string(fields,"message"),event.box(i));
                    if(reserve(o))orders.add(o);
                }
            }
        }
        String summary=main(()->{
            activeRun=run;labPhase=state;
            for(var r:delivery.records.values())if(r.order.lab())r.authorized=false;
            for(var o:orders)delivery.accept(o,identity);
            var mine=new ArrayList<String>();var npc=new ArrayList<String>();
            for(var r:delivery.records.values())if(r.order.run().equals(run)){
                if(state.equals("cleaning")&&r.state!=CLEANED&&r.state!=DELIVERED)return r.state==REVIEW?"revisão":"limpando";
                (r.order.npc()?npc:mine).add(r.state.name());
            }
            if(state.equals("cleaning"))return "cleaned";
            if(orders.isEmpty())return "";
            return (identity==null?"Aguardando ativação. ":"")+"Você — "+String.join(", ",mine)+" · Zio — "+String.join(", ",npc);
        });
        if(summary.equals("cleaned"))db.commit(lab.put("state","cleaned","summary","Área de teste limpa."));
        else if(!summary.equals(lab.text("summary")))db.commit(lab.put("summary",summary));
    }
    /** A durable writer claim prevents a different installation from replaying a draw. */
    private boolean reserve(GiftRecord.Order o)throws Exception {
        if(admitted.contains(o.id()))return true;
        var receipt=db.get("eventClaims/"+o.id());
        boolean local=main(()->delivery.records.containsKey(o.id()));
        if(!receipt.exists()){
            db.commit(receipt.put("writer",installation,"uid",o.uid(),"event",o.event(),"run",o.run()));
        }else if(!local||!receipt.text("writer").equals(installation)){
            plugin.getLogger().warning("Reserva sem registro correspondente, revisar "+o.id());
            return false;
        }
        admitted.add(o.id());return true;
    }
    private void official(EventEngine.Event e)throws Exception{
        long now=System.currentTimeMillis();
        if(nextImport.getOrDefault(e.id(),0L)>now)return;
        String root="eventos/"+e.source();
        var event=db.get(root);
        if(!event.yes("sorteado")||Instant.now().isBefore(e.start()))return;
        var rows=db.list(root+"/participantes");
        var enrolled=new HashSet<String>();var targets=new HashSet<String>();
        for(var row:rows){
            enrolled.add(row.id());
            if(!targets.add(Portal.key(row.text("sorteadoUid")))||row.id().equals(row.text("sorteadoUid"))!="zio".equals(row.text("parNatal")))throw new IllegalArgumentException();
        }
        if(!targets.equals(enrolled))throw new IllegalArgumentException();
        for(var row:rows){
            String uid=row.text("sorteadoUid");
            String path="eventRewards/"+uid+"/entries/"+e.id();
            if(!sent.containsKey(path)){
                var badge=db.get(path);
                if(!badge.exists())db.commit(badge.put("event",e.name(),"state","RESERVED"));
                sent.put(path,badge.exists()?badge.text("state"):"RESERVED");
            }
            var verified=book.verified(db,uid,false);
            for(int i=0;i<3;i++){
                String suffix=i==0?"":String.valueOf(i+1);
                String choice=row.text("escolha"+suffix);
                boolean fallback=choice.isBlank()||"zio".equals(row.text("parNatal"));
                if(fallback)choice=row.text("reservaNatal"+suffix);
                String title=fallback?"":row.text("item"+suffix).strip();
                String lore=fallback?"":row.text("mensagem"+suffix).strip();
                var order=new GiftRecord.Order(e.id(),"",uid,i,false,e.item(choice),
                    title.isEmpty()?"Natal 2026 · "+choice:title,
                    lore.isEmpty()?"Feliz Natal! Com carinho, EtherCraft.":lore,e.box(i));
                if(!reserve(order))continue;
                main(()->{if(events.all().get(e.id())==e)delivery.accept(order,verified);return true;});
            }
        }
        nextImport.put(e.id(),now+300000);
    }
    private void publish()throws Exception{
        var updates=main(()->{
            var result=new HashMap<String,String>();
            for(var r:delivery.records.values())if(!r.order.lab()&&admitted.contains(r.order.id()))
                {
                    String path="eventRewards/"+r.order.uid()+"/entries/"+r.order.event();
                    result.put(path,"RESERVED");
                    var group=delivery.records.values().stream().filter(g->!g.order.lab()&&g.order.uid().equals(r.order.uid())
                        &&g.order.event().equals(r.order.event())&&admitted.contains(g.order.id())).toList();
                    if(group.size()==3 && group.stream().allMatch(g->g.state==r.state))result.put(path,r.state.name());
                }
            return result;
        });
        for(var entry:updates.entrySet()){
            String key=entry.getKey(),value=entry.getValue();
            if(value.equals(sent.get(key)))continue;
            var badge=db.get(key);
            if(!badge.text("state").equals("DELIVERED"))db.commit(badge.put("state",value));
            sent.put(key,value);
        }
    }
    private void tick(){
        var list=new ArrayList<>(delivery.records.values());
        if(list.isEmpty())return;
        for(int i=0;i<list.size();i++){
            var r=list.get(Math.floorMod(turn++,list.size()));
            if(r.terminal())continue;
            var e=events.all().get(r.order.event());
            if(e==null)continue;
            boolean lab=r.order.lab();
            if(lab&&(!debug()||!activeRun.equals(r.order.run())))continue;
            String phase=lab?labPhase:e.phase(Instant.now());
            boolean clean=lab&&phase.equals("cleaning"),closed=lab?phase.equals("closed"):phase.equals("fallback");
            if(!clean&&!closed&&(!phase.equals(lab?"pending":"delivery")||r.state!=RESERVED||!r.authorized))continue;
            if(closed&&r.state!=TREE&&r.state!=RESERVED)continue;
            try{delivery.advance(r,closed,clean);}catch(Exception ex){delivery.warn(r,ex);}
            return;
        }
    }
}
