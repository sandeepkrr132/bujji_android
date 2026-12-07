package org.bujji.voice.core;
import java.util.*;
public final class MessageSession {
 public static final class Item{
  public final String source,sender,body;public final long time;public final boolean group,known;
  public Item(String source,String sender,String body,long time){this(source,sender,body,time,false);}
  public Item(String source,String sender,String body,long time,boolean group){this(source,sender,body,time,group,false);}
  public Item(String source,String sender,String body,long time,boolean group,boolean known){this.source=source;this.sender=sender==null?"":sender;this.body=body;this.time=time;this.group=group;this.known=known;}
 }
 public static final class Callback {
  public final String name,number;
  Callback(String name,String number){this.name=name;this.number=number;}
 }
 private Callback namedSmsSender;
 public void bindNamedSmsSender(String name,String number){
  namedSmsSender=active()&&name!=null&&!name.trim().isEmpty()&&number!=null&&number.matches("\\+?[0-9]{7,15}")?new Callback(name,number):null;
 }
 public Callback callbackFor(IntentParser.Intent intent){
  Item item=selected();
  return intent.kind==IntentParser.Kind.CALL&&intent.query.isEmpty()&&item!=null&&"sms".equals(item.source)&&!item.group?namedSmsSender:null;
 }
 private List<Item> items=new ArrayList<>();private final EnumMap<InboxUnderstanding.Kind,Integer> counts=new EnumMap<>(InboxUnderstanding.Kind.class);private int total=0;private int index=-1;private boolean smartSummary=false;public void smartSummary(boolean enabled){smartSummary=enabled;}private boolean includePromo=true;public void includePromotional(boolean enabled){includePromo=enabled;}
 public boolean active(){return !items.isEmpty();}
 public void clear(){namedSmsSender=null;items.clear();counts.clear();total=0;index=-1;}
 public static boolean sensitive(String s){return s!=null&&s.toLowerCase(Locale.ROOT).matches("(?s).*(\\botp\\b|one[ -]?time|verification|authentication|security code|login code|passcode|password|pin code|\\bpin\\b|cvv|ఓటీపీ|పాస్వర్డ్).*");}
 public int load(List<Item> input,String filter){
  clear();Set<String> seen=new HashSet<>();
  List<Item> sorted=new ArrayList<>(input);sorted.sort(Comparator.comparingInt((Item x)->priority(x)).thenComparing(Comparator.comparingLong((Item x)->x.time).reversed()));
  for(Item x:sorted){if(!filter.isEmpty()&&!filter.equals(x.source))continue;if(x.body==null||x.body.trim().isEmpty())continue;String key=x.source+"\n"+x.sender+"\n"+x.body+"\n"+x.time;if(!seen.add(key))continue;InboxUnderstanding.Kind k=InboxUnderstanding.kind(x);counts.merge(k,1,Integer::sum);total++;if(!includePromo&&k==InboxUnderstanding.Kind.PROMOTION)continue;items.add(x);}
  return items.size();
 }
 static int priority(Item x){return InboxUnderstanding.priority(x);}
 static boolean promotional(Item x){return InboxUnderstanding.kind(x)==InboxUnderstanding.Kind.PROMOTION;}
 public int loadSender(List<Item> input,String sender){List<Item> selected=new ArrayList<>();for(Item x:input)if(!x.group&&ContactMatcher.score(sender,x.sender)>=85)selected.add(x);return load(selected,"");}
 public String overview(){StringBuilder s=new StringBuilder("అందుబాటులో ఉన్న "+total+" సందేశాలు. ");for(InboxUnderstanding.Kind k:InboxUnderstanding.Kind.values()){int n=counts.getOrDefault(k,0);if(n>0)s.append(n).append(" ").append(InboxUnderstanding.label(k)).append(" సందేశాలు. ");}if(!includePromo&&counts.getOrDefault(InboxUnderstanding.Kind.PROMOTION,0)>0)s.append("ప్రకటనలు చదవడం లేదు. ");return s.toString();}
 public String resumePrompt(){return index<0?"మెసేజ్‌లు చదవనా?":index+1<items.size()?"తర్వాతి మెసేజ్ చదవనా? మళ్ళీ చదవాలన్నా చెప్పండి.":"మళ్ళీ చదవాలా?";}
 public String next(){if(index+1>=items.size())return "ఇంకా మెసేజ్‌లు లేవు.";index++;return current();}
 public String previous(){if(index<=0)return "ఇదే మొదటి మెసేజ్.";index--;return current();}
 public Item selected(){return index>=0&&index<items.size()?items.get(index):null;}
 public boolean usesSmartSummary(){return smartSummary;}
 public String current(){return current(null);}
 public String current(HybridMessage.Translator translator){
  if(index<0||index>=items.size())return "చదవడానికి మెసేజ్ లేదు.";
  Item x=items.get(index);
  String text=sensitive(x.sender+" "+x.body)?"సున్నితమైన సమాచారం ఉండవచ్చు. ఈ మెసేజ్ చదవడం లేదు.":(x.source.equals("whatsapp")?"వాట్సాప్. ":x.source.equals("sms")?"ఎస్ ఎం ఎస్. ":"")+InboxUnderstanding.senderLabel(x)+" నుంచి. "+(x.time>0?new java.text.SimpleDateFormat("dd-MM-yyyy",Locale.ROOT).format(new Date(x.time))+". ":"")+(smartSummary?(translator==null?InboxUnderstanding.spoken(x):HybridMessage.understand(x,translator)):x.body.substring(0,Math.min(1200,x.body.length())));
  return text+(index+1<items.size()?" తర్వాతి మెసేజ్ చదవనా?":" ఇంకా మెసేజ్‌లు లేవు. మళ్ళీ చదవాలంటే చెప్పండి.");
 }
}