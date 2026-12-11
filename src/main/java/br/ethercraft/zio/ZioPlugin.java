package br.ethercraft.zio;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import net.dv8tion.jda.api.*;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
public final class ZioPlugin extends JavaPlugin {
 private JDA discord;
 private BukkitTask sampler;
 private volatile String status="Inicializando";
 @Override public void onEnable(){
  sampler=getServer().getScheduler().runTaskTimer(this,()->status="Jogadores: "+getServer().getOnlinePlayers().size()+"/"+getServer().getMaxPlayers(),0L,100L);
  getCommand("zio").setExecutor((sender,cmd,label,args)->{sender.sendMessage("Zio: "+status+" | Discord: "+(discord==null?"desativado":discord.getStatus()));return true;});
  String token=System.getenv("ZIO_DISCORD_TOKEN");
  java.util.Properties properties=new java.util.Properties();
  java.io.File file=new java.io.File(getDataFolder(),"discord.properties");
  if(file.isFile()){
   try(var reader=java.nio.file.Files.newBufferedReader(file.toPath(),java.nio.charset.StandardCharsets.UTF_8)){
    properties.load(reader);
    if(token==null||token.isBlank()) token=properties.getProperty("token","").trim();
   }catch(java.io.IOException|IllegalArgumentException e){getLogger().warning("Não foi possível ler discord.properties: "+e.getClass().getSimpleName());}
  }
  if(token==null||token.isBlank()){getLogger().warning("Discord desativado: configure discord.properties ou ZIO_DISCORD_TOKEN.");return;}
  try{
   discord=JDABuilder.createDefault(token).addEventListeners(new ListenerAdapter(){
    @Override public void onSlashCommandInteraction(SlashCommandInteractionEvent event){
     switch(event.getName()){
      case "status","online" -> event.reply(status).setEphemeral(true).queue();
      case "ping" -> event.reply("Gateway: "+event.getJDA().getGatewayPing()+" ms").setEphemeral(true).queue();
     }
    }
   }).build();
   discord.upsertCommand(Commands.slash("status","Estado do EtherCraft")).queue();
   discord.upsertCommand(Commands.slash("online","Jogadores online")).queue();
   discord.upsertCommand(Commands.slash("ping","Latência da Zio")).queue();
  }catch(RuntimeException e){getLogger().warning("Falha ao iniciar Discord: "+e.getClass().getSimpleName());}
 }
 @Override public void onDisable(){if(sampler!=null)sampler.cancel();if(discord!=null){discord.shutdownNow();discord=null;}}
}
