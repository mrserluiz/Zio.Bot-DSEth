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
 static Wiki.Entry recipe(String q,List<Wiki.Entry> entries){
  String n=" "+norm(q)+" ";var matches=entries.stream().filter(Narrative::valid).filter(e->norm(e.body()).contains("barril")||norm(e.body()).contains("destil")).filter(e->n.contains(" "+norm(e.title())+" ")).filter(e->!norm(e.title()).contains("taverna")&&!norm(e.title()).contains("envelhecimento")).toList();
  return matches.size()==1?matches.get(0):null;
 }
 static String grounded(String q,List<Wiki.Entry> entries){return grounded(q,entries,"");}
 static String grounded(String q,List<Wiki.Entry> entries,String previous){
  String n=norm(q);var selected=recipe(q,entries);
  if(selected==null&&n.matches("^(e |ela |ele |quanto |precisa |qual |como ).*")&&!n.matches(".*\\b(cavalo|arvore|mineracao|magia|minecraft)\\b.*")&&n.matches(".*\\b(destil[a-z]*|envelhec[a-z]*|barril|prepar[a-z]*|retir[a-z]*|tempo|madeira|minutos)\\b.*"))selected=recipe(previous,entries);
  if(n.matches(".*\\b(obsidiana)\\b.*")&&beverage(n))return "Não! Use um barril de madeira apropriado à receita.";
  if(n.matches(".*\\b(barril|barris)\\b.*")&&n.matches(".*\\b(constru[a-z]*|mont[a-z]*|cri[a-z]*|fabric[a-z]*|ativ[a-z]*)\\b.*"))return "O barril de envelhecimento é uma estrutura de madeira identificada por uma placa Barrel. Ainda preciso confirmar o formato exato aceito no reino.";
  if(n.matches(".*\\b(retir[a-z]*|tir[a-z]*|peg[a-z]*)\\b.*")&&n.matches(".*\\b(barril|bebida|frascos?)\\b.*"))return "Abra o barril e retire os frascos quando completar o tempo da receita. "+(selected==null?"Qual bebida você preparou?":answer(selected));
  if(selected!=null)return answer(selected);
  if(n.matches(".*\\b(barril|barris|envelhec[a-z]*)\\b.*"))return "Guarde os frascos no barril de madeira indicado na receita. Cada dia do jogo equivale a um ano de envelhecimento; retire no prazo indicado. Qual bebida você está preparando?";
  return null;
 }
 static String concise(String s){String t=s.trim();if(t.isEmpty())return "Não consegui formular uma resposta, aventureiro.";var m=java.util.regex.Pattern.compile("[.!?](?:\\s|$)").matcher(t);int count=0;while(m.find())if(++count==2)return t.substring(0,m.end()).trim();if(t.length()>280){int end=t.lastIndexOf(' ',280);return t.substring(0,end>0?end:280)+"…";}return t;}
 static String answer(Wiki.Entry e){return answers.getOrDefault(norm(e.title()),e.body().split(" \\| ",2)[0].replaceAll("(?i)\\bsistema de\\s+","").replaceAll("(?i)\\bplugin\\b","").trim());}
}
