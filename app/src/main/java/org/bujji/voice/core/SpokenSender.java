package org.bujji.voice.core;

import java.util.*;
import java.util.regex.*;

/** Resolve only named message requests. Never turn an unresolved name into an inbox query. */
public final class SpokenSender {
 public static final class Request {
  public final HistoryQuery query;
  public final boolean readNow;
  Request(HistoryQuery q,boolean readNow){this.query=q;this.readNow=readNow;}
 }
 private static final Pattern EXPLICIT=Pattern.compile(
  "^(?:read\\s+(?:the\\s+)?(?:sms|messages?|whatsapp messages?)\\s+from\\s+(.+)|(.+?)\\s+(?:నుంచి\\s+|నుండి\\s+)?(?:sms|ఎస్ ఎం ఎస్|ఎస్ఎంఎస్|వాట్సాప్ మెసేజ్(?:లు)?|whatsapp messages?)\\s+(?:చదువు|చదవండి|చదివి|చెప్పు|chaduvu|chadivu|chadivi|chadhuvu|cheppu|read))$");
 private static Request parse(String raw){
  String s=IntentParser.normalizeCommand(raw).replaceFirst("^(?:బుజ్జి|bujji)\\s+","");
  Matcher m=EXPLICIT.matcher(s);
  if(m.matches()){
   String name=IntentParser.stripSuffix(m.group(1)!=null?m.group(1):m.group(2));
   if(!name.isEmpty())return new Request(HistoryQuery.namedRead(name,s.contains("వాట్సాప్")||s.contains("whatsapp")),true);
  }
  IntentParser.Intent in=IntentParser.parse(raw);
  if(in.kind==IntentParser.Kind.READ_SENDER)return new Request(HistoryQuery.namedRead(in.query,false),true);
  HistoryQuery h=HistoryQuery.parse(raw);
  return h!=null&&!h.call&&!h.person.isEmpty()?new Request(h,false):null;
 }
 public static List<Request> requests(String top,List<String> alternatives){
  List<Request> out=new ArrayList<>();
  Request first=parse(top);
  IntentParser.Intent in=IntentParser.parse(top);
  if(first==null&&in.kind!=IntentParser.Kind.READ&&in.kind!=IntentParser.Kind.CHECK_MESSAGES)return out;
  if(first!=null)out.add(first);
  HistoryQuery topHistory=HistoryQuery.parse(top);
  for(String alt:alternatives){
   Request q=parse(alt);
   if(q==null)continue;
   if(first!=null&&RelationshipMeaning.wifeNickname(first.query.person)&&!RelationshipMeaning.wifeNickname(q.query.person))continue;
   if(first!=null&&(q.query.whatsapp!=first.query.whatsapp||q.query.unread!=first.query.unread||!q.query.day.equals(first.query.day)))continue;
   if(first==null&&(in.query.equals("whatsapp")!=q.query.whatsapp||
       (topHistory!=null&&(q.query.unread!=topHistory.unread||!q.query.day.equals(topHistory.day)))))continue;
   out.add(q);
  }
  return out;
 }
 public static String identity(String number){
  String n=number==null?"":number.replaceAll("[^0-9]","");
  return n.length()==12&&n.startsWith("91")?n.substring(2):n;
 }
 public static boolean sameName(String a,String b){
  String x=ContactMatcher.phonetic(a),y=ContactMatcher.phonetic(b);
  return !x.isEmpty()&&x.equals(y);
 }
 public static final class Match {
  public final ContactMatcher.Entry contact;
  public final boolean needsConfirmation;
  final int rank;
  Match(ContactMatcher.Entry c,boolean confirm,int rank){contact=c;needsConfirmation=confirm;this.rank=rank;}
 }
 public static String recognitionLocale(boolean englishNameOnly){return englishNameOnly?"en-IN":"te-IN";}
 public static boolean englishNameRequest(String raw){
  return Arrays.asList("english","english name","in english","ఇంగ్లీష్","ఇంగ్లీషు","ఇంగ్లీషులో","ఇంగ్లీష్ పేరు","ఇంగ్లీషులో పేరు").contains(IntentParser.norm(raw));
 }
 public static boolean isNamedRequest(String raw){return parse(raw)!=null;}
 public static final int MAX_CHOICES=3;
 public static int ordinal(String raw){
  String s=IntentParser.norm(raw);
  if(Arrays.asList("1","one","first","first one","option one","option 1","ఒకటి","మొదటి","మొదటిది","మొదటి పేరు","modatidi").contains(s))return 1;
  if(Arrays.asList("2","two","second","second one","option two","option 2","రెండు","రెండోది","రెండవది","రెండో పేరు","rendodi").contains(s))return 2;
  if(Arrays.asList("3","three","third","third one","option three","option 3","మూడు","మూడోది","మూడవది","మూడో పేరు","moododi").contains(s))return 3;
  return 0;
 }
 public static List<Match> find(List<String> names,List<ContactMatcher.Entry> contacts){return find(names,contacts,true);}
 public static List<Match> find(List<String> names,List<ContactMatcher.Entry> contacts,boolean primaryIsNamed){
  if(primaryIsNamed&&!names.isEmpty()){
   String q=IntentParser.stripSuffix(names.get(0));
   if(q.contains(" ")){
    Map<String,Match> exact=new LinkedHashMap<>();
    for(ContactMatcher.Entry contact:contacts)if(q.equals(IntentParser.norm(contact.name)))add(exact,contact,false,3);
    if(!exact.isEmpty())return new ArrayList<>(exact.values());
   }
  }
  Map<String,Match> hits=new LinkedHashMap<>();
  for(String raw:names){
   String name=IntentParser.stripSuffix(raw);
   if(name.isEmpty())continue;
   // Relationship nicknames never guess a person's identity from similar letters.
   // Saved/assigned variants are suggestions and require confirmation.
   if(RelationshipMeaning.wifeNickname(name)){
    for(ContactMatcher.Entry c:contacts){
     boolean exact=name.equals(IntentParser.norm(c.name))||c.aliases.stream().anyMatch(a->name.equals(IntentParser.norm(a)));
     if(exact)add(hits,c,!primaryIsNamed,3);
     else if(RelationshipMeaning.wifeNickname(c.name)||c.aliases.stream().anyMatch(RelationshipMeaning::wifeNickname))add(hits,c,true,1);
    }
    continue;
   }
   boolean strong=false;
   for(ContactMatcher.Entry c:contacts){
    int confidence=score(name,c);
    if(confidence>=85){
     int rank=name.contains(" ")&&name.equals(IntentParser.norm(c.name))?3:
      name.contains(" ")&&sameName(name,c.name)?2:1;
     add(hits,c,false,rank);strong=true;
    }
   }
   // A joined or misspelled transcript is a suggestion, never permission
   // to read an SMS. Keep close competitors even alongside a phonetic hit.
   String compact=compactName(name);
   boolean telugu=TELUGU.matcher(name).find();
   boolean nearby=false;
   if(compact.length()>=6){
    for(ContactMatcher.Entry c:contacts){
     int rank=nearNameRank(compact,telugu,c.name);
     for(String alias:c.aliases)rank=Math.max(rank,nearNameRank(compact,telugu,alias));
     if(rank>=0){add(hits,c,true,rank);nearby=true;}
    }
   }
   // Extra phonetic words may differ across scripts. A first-name-only match
   // is a suggestion, never permission to read a private message.
   if(!strong&&!nearby&&name.contains(" ")&&telugu){
    String first=name.split(" ",2)[0];
    for(ContactMatcher.Entry c:contacts)if(score(first,c)>=85)add(hits,c,true,0);
   }
  }
  List<Match> sorted=new ArrayList<>(hits.values());
  sorted.sort(Comparator.comparingInt((Match m)->-m.rank).thenComparing(m->IntentParser.norm(m.contact.name)).thenComparing(m->identity(m.contact.number)));
  return sorted;
 }
 private static final Pattern TELUGU=Pattern.compile("[\u0C00-\u0C7F]");
 private static String compactName(String name){
  return ContactMatcher.phonetic(name).replace("x","ks").replace("z","j").replaceAll("[^a-z]","");
 }
 // A Latin spelling may sound unlike its letters. These patterns are
 // only used to generate suggestions, never to authorize SMS playback.
 private static final Pattern LATIN_NAME=Pattern.compile("[a-z ]+");
 private static final Pattern SOFT_C=Pattern.compile("c(?=[eiy])");
 private static final Pattern FINAL_E=Pattern.compile("([aeiou][b-df-hj-np-tv-z])e\\b");
 private static final Pattern FINAL_EW=Pattern.compile("([a-z])ew\\b");
 private static int nearNameRank(String heard,boolean telugu,String saved){
  // Only compare entire names. The looser comparison is limited to
  // cross-script recognition and saved multi-part names.
  String normalized=IntentParser.norm(saved);
  if(!normalized.contains(" "))return -1;
  if(telugu&&LATIN_NAME.matcher(normalized).matches()){
   String sounded=SOFT_C.matcher(normalized).replaceAll("s");
   sounded=FINAL_E.matcher(sounded).replaceAll("$1");
   sounded=FINAL_EW.matcher(sounded).replaceAll("$1yu");
   String soundKey=compactName(sounded);
   if(soundKey.length()>=8&&heard.length()>=8&&heard.charAt(0)==soundKey.charAt(0)&&
      Math.abs(heard.length()-soundKey.length())<=1&&ContactMatcher.distance(heard,soundKey)<=1)return 1;
  }
  String key=compactName(saved);
  if(key.length()<6||Math.abs(heard.length()-key.length())>3)return -1;
  if(heard.equals(key))return 0;
  if(!telugu)return -1;
  String a=heard.replaceAll("[aeiou]",""),b=key.replaceAll("[aeiou]","");
  int edits=ContactMatcher.distance(heard,key);
  if(edits==1&&heard.charAt(0)==key.charAt(0))return 0;
  return edits<=4&&((a.length()>=5&&a.equals(b))||
    (heard.length()>=7&&key.length()>=7&&heard.charAt(0)==key.charAt(0)&&a.length()>=3&&b.length()>=3&&
     a.substring(0,3).equals(b.substring(0,3))&&ContactMatcher.distance(a,b)<=1)) ? 0 : -1;
 }
 private static int score(String q,ContactMatcher.Entry c){
  int score=ContactMatcher.score(q,c.name);
  for(String a:c.aliases)score=Math.max(score,ContactMatcher.score(q,a));
  return score;
 }
 private static void add(Map<String,Match> hits,ContactMatcher.Entry c,boolean weak,int rank){
  String key=identity(c.number);
  if(key.isEmpty())return;
  Match old=hits.get(key);
  if(old==null||rank>old.rank)hits.put(key,new Match(c,weak,rank));
 }
 private SpokenSender(){}
}
