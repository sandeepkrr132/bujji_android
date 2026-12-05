package org.bujji.voice.core;
import java.util.*;
public final class MessageSession {
 public static final class Item{
  public final String source,sender,body;public final long time;public final boolean group;
  public Item(String source,String sender,String body,long time){this(source,sender,body,time,false);}
  public Item(String source,String sender,String body,long time,boolean group){this.source=source;this.sender=sender;this.body=body;this.time=time;this.group=group;}
 }
 private List<Item> items=new ArrayList<>();private int index=-1;private boolean smartSummary=false;public void smartSummary(boolean enabled){smartSummary=enabled;}private boolean includePromo=true;public void includePromotional(boolean enabled){includePromo=enabled;}
 public boolean active(){return !items.isEmpty();}
 public void clear(){items.clear();index=-1;}
 public static boolean sensitive(String s){return s!=null&&s.toLowerCase(Locale.ROOT).matches("(?s).*(\\botp\\b|one[ -]?time|verification|authentication|security code|login code|passcode|password|pin code|\\bpin\\b|cvv|ఓటీపీ|పాస్వర్డ్).*");}
 public int load(List<Item> input,String filter){
  clear();Set<String> seen=new HashSet<>();
  List<Item> sorted=new ArrayList<>(input);sorted.sort(Comparator.comparingInt((Item x)->priority(x)).thenComparing(Comparator.comparingLong((Item x)->x.time).reversed()));
  for(Item x:sorted){if(items.size()>=20)break;if(!filter.isEmpty()&&!filter.equals(x.source))continue;if(x.body==null||x.body.trim().isEmpty())continue;if(!includePromo&&promotional(x))continue;String key=x.source+"\n"+x.sender+"\n"+x.body;if(seen.add(key))items.add(x);}
  return items.size();
 }
 static int priority(Item x){return sensitive(x.sender+" "+x.body)?3:promotional(x)?2:x.group?1:0;}
 static boolean promotional(Item x){return x.body.toLowerCase(Locale.ROOT).matches("(?s).*(discount|coupon|special offer|unsubscribe|promo code|sale ends|డిస్కౌంట్).*");}
 public int loadSender(List<Item> input,String sender){List<Item> selected=new ArrayList<>();for(Item x:input)if(!x.group&&ContactMatcher.score(sender,x.sender)>=85)selected.add(x);return load(selected,"");}
 public String overview(){int personal=0,group=0,sms=0,promo=0,hidden=0;for(Item x:items){if(sensitive(x.sender+" "+x.body)){hidden++;continue;}if(promotional(x)){promo++;continue;}if(x.source.equals("sms"))sms++;else if(x.group)group++;else personal++;}return "అందుబాటులో ఉన్న "+items.size()+" నోటిఫికేషన్లలో "+personal+" వ్యక్తిగత వాట్సాప్, "+group+" గ్రూప్ వాట్సాప్, "+sms+" ఎస్ ఎం ఎస్, "+promo+" ప్రచార మెసేజ్‌లు, "+hidden+" సున్నితమైన మెసేజ్‌లు ఉన్నాయి.";}
 public String resumePrompt(){return index<0?"మెసేజ్‌లు చదవనా?":index+1<items.size()?"తర్వాతి మెసేజ్ చదవనా? మళ్ళీ చదవాలన్నా చెప్పండి.":"మళ్ళీ చదవాలా?";}
 public String next(){if(index+1>=items.size())return "ఇంకా మెసేజ్‌లు లేవు.";index++;return current();}
 public String previous(){if(index<=0)return "ఇదే మొదటి మెసేజ్.";index--;return current();}
 public String current(){
  if(index<0||index>=items.size())return "చదవడానికి మెసేజ్ లేదు.";
  Item x=items.get(index);
  String text=sensitive(x.sender+" "+x.body)?"సున్నితమైన సమాచారం ఉండవచ్చు. ఈ మెసేజ్ చదవడం లేదు.":(x.source.equals("whatsapp")?"వాట్సాప్. ":x.source.equals("sms")?"ఎస్ ఎం ఎస్. ":"")+x.sender+" నుంచి. "+(smartSummary?SmartSummary.summarize(x.body).text:x.body.substring(0,Math.min(1200,x.body.length())));
  return text+(index+1<items.size()?" తర్వాతి మెసేజ్ చదవనా?":" ఇంకా మెసేజ్‌లు లేవు. మళ్ళీ చదవాలంటే చెప్పండి.");
 }
}