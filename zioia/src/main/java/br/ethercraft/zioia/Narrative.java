package br.ethercraft.zioia;
import java.util.*;
final class Narrative {
 static String norm(String s){return java.text.Normalizer.normalize(s,java.text.Normalizer.Form.NFD).replaceAll("\\p{M}","").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]"," ").replaceAll(" +"," ").trim();}
 static boolean valid(Wiki.Entry e){String t=norm(e.title()),b=norm(e.body());return !t.isBlank()&&!t.equals("teste")&&!t.contains("exemplo")&&!b.startsWith("area para")&&!b.startsWith("area destinada")&&!b.startsWith("area dedicada")&&!b.startsWith("modelo inicial");}
 static final Map<String,String> answers=Map.of(
 "derrubada de arvores","Com um machado, você pode derrubar uma árvore inteira de uma só vez, aventureiro(a)!",
 "mineracao em veia","Há um encantamento que permite minerar veios de blocos conectados de uma só vez!",
 "cavalo companheiro","Seu cavalo pode evoluir e receber melhorias. Para chamá-lo, toque seu berrante!",
 "estacoes do ano","Nossas terras passam pela primavera, verão, outono e inverno. O clima, o céu e as cores da paisagem mudam com as estações.",
 "elevadores magicos","Os blocos mágicos de elevador permitem viajar entre diferentes alturas.",
 "rituais de criacao","Alguns itens podem ser criados por meio de rituais de magia e runas antigas.",
 "sono comunitario","Uma pessoa pode alterar a passagem entre o dia e a noite.",
 "acessorios","Você pode usar acessórios sem ocupar o espaço de sua armadura. Alguns concedem atributos ou efeitos.",
 "comidas e bebidas especiais","Há mais de 80 comidas e bebidas especiais que podem ser preparadas, algumas com efeitos próprios.",
 "reposicao automatica de inventario","Os itens de sua mochila podem voltar automaticamente para sua mão.");
 static Set<String> words(String s){var a=new HashSet<>(Arrays.asList(norm(s).split(" ")));a.removeAll(Set.of("","como","que","qual","para","uma","um","de","do","da","das","dos","o","a","e","no","na","em","me","meu","funciona","posso","tem","existe","servidor","ethercraft"));return a;}
 static Wiki.Entry find(String q,List<Wiki.Entry> entries){String n=" "+norm(q)+" ";Set<String> w=words(q);Wiki.Entry best=null;int max=0,second=0;
 for(var e:entries){if(!valid(e))continue;String title=norm(e.title());int score=n.contains(" "+title+" ")?100:0;var tw=words(e.title());var bw=words(e.body());for(String x:w){if(tw.contains(x))score+=4;else if(bw.contains(x))score+=2;}if(title.equals("derrubada de arvores")&&w.contains("arvore")&&(w.contains("derrubar")||w.contains("inteira")))score+=12;if(title.equals("cavalo companheiro")&&w.contains("cavalo"))score+=5;if(title.equals("mineracao em veia")&&(w.contains("veinminer")||w.contains("veio")))score+=8;if(score>max){second=max;max=score;best=e;}else second=Math.max(second,score);}
 return max>=8&&max>second?best:null;}
 static boolean beverage(String q){return norm(q).matches(".*\\b(bebidas?|barris|barril|envelhec[a-z]*|cervejas?|vinhos?|destil[a-z]*|ferment[a-z]*)\\b.*");}
 static String grounded(String q,List<Wiki.Entry> entries){
  if(beverage(q)){
   String n=norm(q);var matches=entries.stream().filter(Narrative::valid).filter(e->norm(e.title()).length()>5&&n.contains(norm(e.title()))&&norm(e.body()).contains("barril")).toList();
   if(matches.size()==1)return matches.get(0).body().split(" \\| ",2)[0];
   if(n.matches(".*\\b(envelhec[a-z]*|barril|barris)\\b.*")&&entries.stream().anyMatch(e->norm(e.body()).contains("envelheca")&&norm(e.body()).contains("barril")))return "O envelhecimento é feito em barris de madeira. Qual bebida você está preparando?";
   if(matches.size()>1)return "Qual variante da bebida você está preparando?";
  }
  return null;
 }
 static String answer(Wiki.Entry e){return answers.getOrDefault(norm(e.title()),e.body().split(" \\| ",2)[0].replaceAll("(?i)\\bsistema de\\s+","").replaceAll("(?i)\\bplugin\\b","").trim());}
}
