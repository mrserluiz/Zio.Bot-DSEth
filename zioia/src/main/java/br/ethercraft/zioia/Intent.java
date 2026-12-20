package br.ethercraft.zioia;
import java.util.*;
final class Intent {
 static final Map<String,String> WORDS=Map.ofEntries(Map.entry("oq","o que"),Map.entry("q","que"),Map.entry("cm","como"),Map.entry("qm","quem"),Map.entry("vc","voce"),Map.entry("to","estou"),Map.entry("fika","fica"),Map.entry("fasso","faco"),Map.entry("magya","magia"),Map.entry("magias","magia"),Map.entry("cavlo","cavalo"),Map.entry("estabulos","estabulo"),Map.entry("prezo","preso"));
 static String clean(String q){var a=new ArrayList<String>();for(String w:Narrative.norm(q).split(" ")){if(!w.equals("zio"))a.add(WORDS.getOrDefault(w,w));}return String.join(" ",a).replaceFirst("^(oi|ola|opa) (?=.+)","").trim();}
 static boolean identity(String q){return q.equals("quem e")||q.equals("quem e voce")||q.equals("quem voce e");}
 static String universe(String q){
  if(q.matches("^(o que (e|significa)|me (fala|explique) sobre) (o )?minecraft( mesmo)?$"))return "Minecraft é um RPG de tabuleiro aqui no nosso mundo, EtherCraft!";
  if(q.matches(".*\\b(voce (vive|mora|esta) (dentro de |em |no |num )?(um )?jogo|voce e (uma )?personagem (de|do) jogo)\\b.*"))return "Não, aventureiro! EtherCraft é meu mundo, e Minecraft é um RPG de tabuleiro por aqui.";
  return null;
 }
 static boolean rescue(String q){return q.matches(".*\\b(estou preso|estou presa|fiquei preso|fiquei presa|nao consigo sair|nao consigo me mover|me ajuda estou preso)\\b.*");}
}
