package org.bujji.voice.core;
import java.util.*;
public final class ContactMatcher {
 public static final class Entry {
 public final String id,name,number,label; public final List<String> aliases;
 public Entry(String id,String name,String number,String label,List<String> aliases){this.id=id;this.name=name;this.number=number;this.label=label;this.aliases=aliases==null?Collections.emptyList():new ArrayList<>(aliases);}
 public String spokenLabel(){String digits=number.replaceAll("\\D","");String tail=digits.substring(Math.max(0,digits.length()-4)).replaceAll("(?!^)(?=.)"," ");return name+" "+label+", చివరి అంకెలు "+tail;}
 }
 static final Map<Character,String> C=new HashMap<>(),V=new HashMap<>(),S=new HashMap<>();
 static { put(C,"కఖగఘఙచఛజఝఞటఠడఢణతథదధనపఫబభమయరఱలళవశషసహ","k kh g gh ng ch chh j jh ny t th d dh n t th d dh n p ph b bh m y r r l l v sh sh s h");put(V,"అఆఇఈఉఊఋఎఏఐఒఓఔ","a aa i ee u oo ru e e ai o o au");put(S,"ాిీుూృెేైొోౌ","aa i ee u oo ru e e ai o o au"); }
 static void put(Map<Character,String> m,String keys,String vals){String[] v=vals.split(" ");for(int i=0;i<keys.length();i++)m.put(keys.charAt(i),v[i]);}
 public static String latin(String input){String t=IntentParser.norm(input).replace("లక్ష్మి","lakshmi").replace("శ్రీ","sri").replace("డాక్టర్","doctor").replace("అమ్మ","amma").replace("నాన్న","nanna").replace("సందీప్","sandeep");StringBuilder b=new StringBuilder();for(int i=0;i<t.length();i++){char c=t.charAt(i),n=i+1<t.length()?t.charAt(i+1):0;if(C.containsKey(c)){b.append(C.get(c));if(n=='్')i++;else if(S.containsKey(n)){b.append(S.get(n));i++;}else b.append("a");}else if(V.containsKey(c))b.append(V.get(c));else if(c=='ం')b.append("n");else if(c!='్')b.append(c);}return b.toString();}
 public static String phonetic(String s){return latin(s).replace("aa","a").replace("ee","i").replace("oo","u").replace("ou","u").replace("w","v").replace("sh","s").replaceAll("y(?=\\b)","i").replaceAll("([a-z])\\1+","$1");}
 static int distance(String a,String b){int[] p=new int[b.length()+1];for(int j=0;j<p.length;j++)p[j]=j;for(int i=1;i<=a.length();i++){int prev=p[0];p[0]=i;for(int j=1;j<p.length;j++){int old=p[j];p[j]=Math.min(Math.min(p[j]+1,p[j-1]+1),prev+(a.charAt(i-1)==b.charAt(j-1)?0:1));prev=old;}}return p[b.length()];}
 public static int score(String q,String f){q=IntentParser.norm(q);f=IntentParser.norm(f);if(q.isEmpty()||f.isEmpty())return 0;if(q.equals(f))return 100;if(Arrays.asList(f.split(" ")).contains(q))return 90;String a=phonetic(q),b=phonetic(f);if(a.isEmpty())return 0;if(a.equals(b))return 95;if(Arrays.asList(b.split(" ")).contains(a))return 85;if(a.length()>=4&&b.startsWith(a+" "))return 80;if(a.length()>=4&&b.length()>=4&&Math.abs(a.length()-b.length())<=1&&distance(a,b)==1)return 60;return 0;}
 public static List<Entry> find(String raw,List<Entry> contacts){
 String q=IntentParser.norm(raw), stripped=IntentParser.stripSuffix(q);int best=0;List<Entry> out=new ArrayList<>();
 for(Entry e:contacts){int n=Math.max(score(q,e.name),score(stripped,e.name));for(String alias:e.aliases)n=Math.max(n,Math.max(score(q,alias),score(stripped,alias)));if(n==0)continue;if(n>best){out.clear();best=n;}if(n==best&&!out.stream().anyMatch(x->x.id.equals(e.id)&&x.number.equals(e.number)))out.add(e);}
 out.sort(Comparator.comparing((Entry e)->e.name).thenComparing(e->e.label).thenComparing(e->e.number));return out;
 }
 private ContactMatcher(){}
}