package br.ethercraft.zio;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import net.dv8tion.jda.api.*;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.guild.member.GuildMemberJoinEvent;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.requests.GatewayIntent;
import java.util.Properties;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
public final class ZioPlugin extends JavaPlugin {
 private volatile JDA discord;
 private BukkitTask sampler;
 private volatile String status="Inicializando";
 private volatile int online,max;
 private volatile Properties config=new Properties();
 private long nextCounter;
 private volatile boolean stopping;
 private String prop(String key,String fallback){return config.getProperty(key,fallback).trim();}
 private boolean guildAllowed(String id){return prop("guild-id","").isEmpty()||prop("guild-id","").equals(id);}
 private void send(JDA j,String id,String msg){
  if(j==null||id.isBlank())return;
  try{var c=j.getTextChannelById(id);if(c!=null&&guildAllowed(c.getGuild().getId()))c.sendMessage(msg).setAllowedMentions(java.util.Collections.emptyList()).queue(null,e->getLogger().warning("Falha no envio Discord: "+e.getClass().getSimpleName()));}catch(RuntimeException e){getLogger().warning("Canal Discord inválido ou indisponível");}
 }
 private volatile boolean maintenance;
 private volatile String panelState="";
 private final java.util.concurrent.atomic.AtomicBoolean panelBusy=new java.util.concurrent.atomic.AtomicBoolean();
 private void panelError(Throwable e){panelBusy.set(false);getLogger().warning("Painel Discord: "+e.getMessage());}
 private void savePanel(String channel,String thread,String message){try{Files.writeString(getDataFolder().toPath().resolve("status-panel.properties"),channel+"\n"+thread+"\n"+message+"\n");}catch(Exception e){getLogger().warning("Painel: falha ao persistir ID; configure o arquivo antes de reiniciar.");}}
 private void announceStatus(JDA j,boolean offline){
  if(j==null)return;
  String activity=offline?"Aguardando EtherCraft":maintenance?"Cuidando de Armênia":prop("activity-name","EtherCraft");
  var current=j.getPresence().getActivity();if(current==null||!current.getName().equals(activity))j.getPresence().setActivity(net.dv8tion.jda.api.entities.Activity.playing(activity));
  String id=prop("status-channel-id","");if(id.isBlank()||!Boolean.parseBoolean(prop("status-enabled","true")))return;
  String body="**👑 EtherCraft — Status**\n"+(offline?"🔴 Servidor offline":maintenance?"🟡 Em manutenção":"🟢 Servidor online")+"\nJogadores: "+(offline?0:online)+"/"+max+"\nMonitoramento automático • Zio";
  if(body.equals(panelState)||!panelBusy.compareAndSet(false,true))return;
  try{
   var forum=j.getForumChannelById(id);var text=j.getTextChannelById(id);
   if((forum==null&&text==null)||(forum!=null&&!guildAllowed(forum.getGuild().getId()))||(text!=null&&!guildAllowed(text.getGuild().getId()))){panelError(new IllegalStateException("Canal inválido ou sem acesso"));return;}
   Path p=getDataFolder().toPath().resolve("status-panel.properties");
   if(Files.exists(p)){
    var lines=Files.readAllLines(p);
    if(lines.size()!=3||!lines.get(0).equals(id)){panelError(new IllegalStateException("ID do painel incompatível; revise status-panel.properties"));return;}
    if(forum!=null){var thread=j.getThreadChannelById(lines.get(1));if(thread==null){panelError(new IllegalStateException("Postagem indisponível; verifique se está arquivada"));return;}thread.editMessageById(lines.get(2),body).queue(m->{panelState=body;panelBusy.set(false);},this::panelError);}
    else text.editMessageById(lines.get(2),body).queue(m->{panelState=body;panelBusy.set(false);},this::panelError);
   }else if(!offline){
    if(forum!=null)forum.createForumPost("📡 Status do EtherCraft",net.dv8tion.jda.api.utils.messages.MessageCreateData.fromContent(body)).queue(post->{savePanel(id,post.getThreadChannel().getId(),post.getMessage().getId());panelState=body;panelBusy.set(false);},this::panelError);
    else text.sendMessage(body).queue(m->{savePanel(id,id,m.getId());panelState=body;panelBusy.set(false);},this::panelError);
   }else panelBusy.set(false);
  }catch(Exception e){panelError(e);}
 }
 private void counter(JDA j,boolean offline){
  String id=prop("counter-channel-id","");if(j==null||id.isBlank())return;
  try{var c=j.getTextChannelById(id);if(c==null||!guildAllowed(c.getGuild().getId()))return;
   String name=prop(offline?"counter-offline-format":"counter-format",offline?"🔴 Players_OFFLINE":"🟢 Players_ONLINE {online}/{max}").replace("{online}",Integer.toString(online)).replace("{max}",Integer.toString(max)).replace("/","／").replace(' ','-').toLowerCase(java.util.Locale.ROOT);
   if(!name.equals(c.getName())&&name.length()<=100)c.getManager().setName(name).queue(null,e->getLogger().warning("Contador Discord: "+e.getClass().getSimpleName()));
  }catch(RuntimeException e){getLogger().warning("Configuração do contador inválida");}
 }
 private void startDiscord(){
  Properties p=new Properties();Path file=getDataFolder().toPath().resolve("discord.properties");
  try{Files.createDirectories(file.getParent());if(Files.notExists(file))Files.writeString(file,"# Token privado\ntoken=\nchannel-id=\ncounter-channel-id=\nwelcome-channel-id=\nwelcome-enabled=true\nstatus-channel-id=\nstatus-enabled=true\nactivity-name=EtherCraft\nguild-id=\ncounter-update-seconds=60\n",StandardCharsets.UTF_8,StandardOpenOption.CREATE_NEW);
   try(var reader=Files.newBufferedReader(file,StandardCharsets.UTF_8)){p.load(reader);}
  }catch(Exception e){getLogger().warning("Falha na leitura de discord.properties");return;}
  config=p;String token=System.getenv("ZIO_DISCORD_TOKEN");if(token==null||token.isBlank())token=prop("token","");
  if(token.isBlank()){getLogger().warning("Discord desativado: token ausente");return;}
  stopping=false;nextCounter=0;panelState="";
  try{discord=JDABuilder.createDefault(token).setActivity(net.dv8tion.jda.api.entities.Activity.playing(prop("activity-name","EtherCraft").isBlank()?"EtherCraft":prop("activity-name","EtherCraft"))).enableIntents(GatewayIntent.GUILD_MEMBERS).addEventListeners(new ListenerAdapter(){
   @Override public void onReady(ReadyEvent e){if(stopping)return;var j=e.getJDA();j.upsertCommand(Commands.slash("zio","Assistente EtherCraft").addSubcommands(new net.dv8tion.jda.api.interactions.commands.build.SubcommandData("ping","Latência"),new net.dv8tion.jda.api.interactions.commands.build.SubcommandData("status","Estado"),new net.dv8tion.jda.api.interactions.commands.build.SubcommandData("online","Jogadores"),new net.dv8tion.jda.api.interactions.commands.build.SubcommandData("cadastro","Cadastro individual"))).queue();j.upsertCommand(Commands.slash("status","Estado do EtherCraft")).queue();j.upsertCommand(Commands.slash("online","Jogadores online")).queue();j.upsertCommand(Commands.slash("ping","Latência da Zio")).queue();announceStatus(j,false);}
   @Override public void onGuildMemberJoin(GuildMemberJoinEvent e){if(!stopping&&guildAllowed(e.getGuild().getId())&&Boolean.parseBoolean(prop("welcome-enabled","true"))&&!e.getUser().isBot())send(e.getJDA(),prop("welcome-channel-id",""),"Bem-vindo ao EtherCraft, "+e.getUser().getEffectiveName()+"!");}
   @Override public void onModalInteraction(net.dv8tion.jda.api.events.interaction.ModalInteractionEvent e){if(stopping||!e.getModalId().equals("zio-registration")||e.getGuild()==null||!guildAllowed(e.getGuild().getId()))return;String nick=e.getValue("nick").getAsString().trim();String platform=e.getValue("platform").getAsString().trim().toLowerCase(java.util.Locale.ROOT);if(nick.isBlank()||!(platform.equals("java")||platform.equals("bedrock"))){e.reply("Informe um nome válido e Java ou Bedrock.").setEphemeral(true).queue();return;}e.deferReply(true).queue(h->{try(var c=java.sql.DriverManager.getConnection("jdbc:sqlite:"+getDataFolder().toPath().resolve("registrations.db"))){try(var st=c.createStatement()){st.executeUpdate("CREATE TABLE IF NOT EXISTS registrations (guild TEXT, discord TEXT, nick TEXT, platform TEXT, PRIMARY KEY(guild,discord))");}try(var st=c.prepareStatement("INSERT INTO registrations VALUES (?,?,?,?) ON CONFLICT(guild,discord) DO UPDATE SET nick=excluded.nick, platform=excluded.platform")){st.setString(1,e.getGuild().getId());st.setString(2,e.getUser().getId());st.setString(3,nick);st.setString(4,platform);st.executeUpdate();}h.editOriginal("Cadastro local salvo. Vinculação com o site ainda indisponível.").queue();}catch(Exception ex){getLogger().warning("Falha no cadastro: "+ex.getClass().getSimpleName());h.editOriginal("Não foi possível salvar o cadastro.").queue();}});}
   @Override public void onSlashCommandInteraction(SlashCommandInteractionEvent e){if(stopping||e.getGuild()==null||!guildAllowed(e.getGuild().getId()))return;switch(e.getName().equals("zio")?java.util.Objects.toString(e.getSubcommandName(),""):e.getName()){case "cadastro"->e.replyModal(net.dv8tion.jda.api.interactions.modals.Modal.create("zio-registration","Cadastro EtherCraft").addActionRow(net.dv8tion.jda.api.interactions.components.text.TextInput.create("nick","Nome no Minecraft",net.dv8tion.jda.api.interactions.components.text.TextInputStyle.SHORT).setMaxLength(32).build()).addActionRow(net.dv8tion.jda.api.interactions.components.text.TextInput.create("platform","Java ou Bedrock?",net.dv8tion.jda.api.interactions.components.text.TextInputStyle.SHORT).setMaxLength(16).build()).build()).queue();case "status","online"->e.reply(status).setEphemeral(true).queue();case "ping"->e.reply("Gateway: "+e.getJDA().getGatewayPing()+" ms").setEphemeral(true).queue();}}
  }).build();}catch(RuntimeException e){getLogger().warning("Falha Discord: "+e.getClass().getSimpleName());}
 }
 @Override public void onEnable(){
  startDiscord();
  sampler=getServer().getScheduler().runTaskTimer(this,()->{online=getServer().getOnlinePlayers().size();max=getServer().getMaxPlayers();status="Jogadores: "+online+"/"+max;long now=System.currentTimeMillis();JDA j=discord;if(j!=null&&j.getStatus()==JDA.Status.CONNECTED&&now>=nextCounter){long seconds=60;try{seconds=Math.max(60,Math.min(86400,Long.parseLong(prop("counter-update-seconds","60"))));}catch(NumberFormatException ignored){}nextCounter=now+seconds*1000;counter(j,false);}if(j!=null&&j.getStatus()==JDA.Status.CONNECTED)announceStatus(j,false);},0L,100L);
  getCommand("ziobot").setExecutor((sender,cmd,label,args)->{String sub=args.length==0?"status":args[0].toLowerCase(java.util.Locale.ROOT);switch(sub){
   case "status","online"->sender.sendMessage("Zio: "+status+" | Discord: "+(discord==null?"desativado":discord.getStatus()));
   case "ping"->sender.sendMessage(discord==null?"Discord desativado":"Gateway: "+discord.getGatewayPing()+" ms");
   case "reload"->{if(!sender.hasPermission("ziobot.admin")){sender.sendMessage("Sem permissão");break;}stopDiscord(false);startDiscord();sender.sendMessage("Configuração recarregada; aguarde conexão.");}
   case "manutencao"->{if(!sender.hasPermission("ziobot.admin"))break;if(args.length!=2||!(args[1].equals("on")||args[1].equals("off"))){sender.sendMessage("/ziobot manutencao on|off");break;}maintenance=args[1].equals("on");announceStatus(discord,false);sender.sendMessage("Manutenção: "+maintenance);}
   case "painel"->{if(!sender.hasPermission("ziobot.admin"))break;if(args.length>1&&args[1].equals("atualizar")){panelState="";announceStatus(discord,false);}sender.sendMessage("Painel: "+prop("status-channel-id","")+" | "+(panelBusy.get()?"Atualizando":panelState.isEmpty()?"Pendente":panelState));}
   case "falar"->{if(!sender.hasPermission("ziobot.admin")){sender.sendMessage("Sem permissão");break;}if(args.length<2){sender.sendMessage("/ziobot falar <mensagem>");break;}send(discord,prop("channel-id",""),String.join(" ",java.util.Arrays.copyOfRange(args,1,args.length)));sender.sendMessage("Envio solicitado.");}
   default->sender.sendMessage("/ziobot status | online | ping | reload | falar | manutencao | painel");
  }return true;});
 }
 private void stopDiscord(boolean offline){stopping=true;JDA j=discord;discord=null;if(j!=null){if(offline){announceStatus(j,true);counter(j,true);}j.shutdown();}}
 @Override public void onDisable(){if(sampler!=null)sampler.cancel();stopDiscord(true);}
}
