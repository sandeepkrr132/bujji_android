package org.bujji.voice.core;
import java.util.regex.*;
public final class HistoryQuery{
 public final boolean call,missed,unread,whatsapp;public final String person,day;
 private HistoryQuery(boolean c,boolean m,boolean u,boolean w,String p,String d){call=c;missed=m;unread=u;whatsapp=w;person=p;day=d;}
 public static HistoryQuery namedRead(String name,boolean whatsapp){return new HistoryQuery(false,false,false,whatsapp,name,"recent");}
 public static HistoryQuery parse(String raw){String q=IntentParser.norm(raw).replaceFirst("^(బుజ్జి|bujji)\\s+","");boolean msg=q.matches(".*(మెసేజ్|మెసేజ|సందేశ|\\bmessages?\\b|\\bsms\\b|వాట్సాప్|whatsapp).*"),call=q.matches(".*(ఫోన్|కాల్|\\bcalls?\\b|\\bcalled\\b).*");if(!msg&&!call)return null;
 boolean ask=q.matches(".*(చేశారా|చేసారా|చేసిందా|చేశాడా|చేసాడా|చేసింది|పంపారా|పంపాడా|పంపిందా|వచ్చిందా|వచ్చాయా|ఉన్నాయా|ఉందా|ఎవరు|ఎవరైనా|\\bany\\b|\\bdid\\b|\\bhas\\b|\\bfrom\\b|\\bunread\\b|చదవని|చదవలేదు|చదవకుండా|చదవలేని|చదవబడని|మిస్డ్|మిస్స్డ్|\\bmissed\\b|\\bhistory\\b).*");if(!ask)return null;
 if(call&&!msg&&q.matches(".*(చెయ్|చేయి|చెయ్యి|చేయండి|chey|dial|call back).*"))return null;
 String day=q.matches(".*(నిన్న|\\byesterday\\b).*")?"yesterday":q.matches(".*(ఈరోజు|ఈ రోజు|\\btoday\\b).*")?"today":"recent";
 boolean unread=q.matches(".*(చదవని|చదవలేదు|చదవకుండా|చదవలేని|చదవబడని|\\bunread\\b|\\bnew\\b).*"),missed=q.matches(".*(మిస్డ్|మిస్స్డ్|\\bmissed\\b).*"),wa=q.matches(".*(వాట్సాప్|whatsapp).*");
 if(call&&!msg&&missed)q=q.replaceAll("^(?:tell me|show me)\\s+|\\s+(?:cheppu|cheppandi)$","");
 String p=q.replaceAll("(?:\\bdid\\b|\\bhas\\b|\\bany\\b|\\bsent\\b|\\bsend\\b|\\bme\\b|\\bfrom\\b|\\bcheck\\b|\\bmy\\b|\\bthe\\b|\\bnew\\b|\\bunread\\b|\\bmissed\\b|\\bhistory\\b|\\btoday\\b|\\byesterday\\b|\\bmessages?\\b|\\bsms\\b|\\bwhatsapp\\b|\\bcalls?\\b|\\bcalled\\b|చదవని|చదవలేదు|చదవకుండా|చదవలేని|చదవబడని|మిస్స్డ్|మిస్డ్|ఈరోజు|ఈ రోజు|నిన్న|ఏమైనా|ఏమన్నా|ఎవరైనా|ఎవరు|మెసేజులు|మెసేజ్(?:\\s*లు)?|సందేశ(?:ాలు|ములు|ం)?|వాట్సాప్|ఫోన్|కాల్(?:స్)?|చేశారా|చేసారా|చేసిందా|చేశాడా|చేసాడా|చేసింది|పంపారా|పంపాడా|పంపిందా|వచ్చిందా|వచ్చాయా|ఉన్నాయా|ఉందా|నుంచి|నుండి|చదువు|చెప్పు)"," ").trim().replaceAll("\\s+"," ");return new HistoryQuery(call&&!msg,missed,unread,wa,IntentParser.stripSuffix(p),day);}
}