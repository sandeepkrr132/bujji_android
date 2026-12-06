package org.bujji.voice.core;
import java.util.*;import java.util.regex.*;
public final class InboxUnderstanding {
 public enum Kind {PERSONAL,MEDICAL,BILL,FINANCIAL,GOVERNMENT,SERVICE,OTHER,PROMOTION,SECURITY}
 private static boolean has(String s,String p){return Pattern.compile(p,Pattern.CASE_INSENSITIVE).matcher(s).find();}
 private static final Pattern HEADER=Pattern.compile("[A-Z]{2}-[A-Z0-9]{3,12}(?:-([PSTG]))?",Pattern.CASE_INSENSITIVE);
 public static String senderLabel(MessageSession.Item x){
  if(x.known||!"sms".equals(x.source))return x.sender;
  Matcher m=Pattern.compile("[A-Z]{2}-([A-Z0-9]{3,12})(?:-[PSTG])?",Pattern.CASE_INSENSITIVE).matcher(x.sender);
  if(!m.matches())return "తెలియని పంపినవారు";
  switch(m.group(1).toUpperCase(Locale.ROOT)){case "YASODA":return "యశోద హాస్పిటల్";case "HDFCBK":case "HDFCBN":return "హెచ్‌డీఎఫ్‌సీ బ్యాంకు";case "CBSSBI":return "స్టేట్ బ్యాంక్ ఆఫ్ ఇండియా";case "ACTFBN":return "ఏసీటీ ఇంటర్నెట్";case "ITDCPC":return "ఆదాయపు పన్ను విభాగం";default:return "తెలియని సంస్థ";}
 }
 public static Kind kind(MessageSession.Item x){
  String s=x.body==null?"":x.body;
  if(MessageSession.sensitive(s))return Kind.SECURITY;
  if(x.known)return Kind.PERSONAL;
  Matcher h=HEADER.matcher(x.sender==null?"":x.sender);
  if(!"sms".equals(x.source)||!h.matches())return Kind.OTHER;
  String suffix=h.group(1);
  boolean important=has(s,"\\b(cancelled|canceled|rescheduled|failed|overdue|due on|credited|debited|disconnected|suspended|blocked|urgent|emergency|fraud|unauthori[sz]ed)\\b");
  boolean ad=has(s,"\\b(apply now|apply today|pre.approved|exclusive offer|special offer|limited.time offer|book now|shop today|unlimited Wi.Fi|joining fee|discount|coupon|sale ends|avail now|free OTT|cashback on your next)\\b");
  if(!important&&ad&&"P".equalsIgnoreCase(suffix))return Kind.PROMOTION;
  if(senderLabel(x).equals("యశోద హాస్పిటల్")||has(s,"\\b(hospital|clinic|doctor|appointment|medical|prescription|lab report|test report|medicines?)\\b"))return Kind.MEDICAL;
  if(has(s,"\\b(bill|emi|outstanding|due amount)\\b"))return Kind.BILL;
  if(has(s,"\\b(income tax|tax return|itr|aadhaar|passport|government|voter id)\\b")&&!"T".equalsIgnoreCase(suffix))return Kind.GOVERNMENT;
  if(senderLabel(x).contains("బ్యాంకు")||senderLabel(x).contains("బ్యాంక్")||has(s,"\\b(bank|account|a/c|upi|imps|neft|card|refund|pension|balance|transaction|debited|credited)\\b"))return Kind.FINANCIAL;
  if(has(s,"\\b(internet|broadband|electricity|water supply|ticket|parcel|delivery|order|plan|outage|train|flight)\\b"))return Kind.SERVICE;
  if("G".equalsIgnoreCase(suffix))return Kind.GOVERNMENT;
  if("S".equalsIgnoreCase(suffix)||"T".equalsIgnoreCase(suffix))return Kind.SERVICE;
  return Kind.OTHER;
 }
 static int priority(MessageSession.Item x){Kind k=kind(x);return k==Kind.SECURITY?10:k==Kind.PROMOTION?9:k==Kind.PERSONAL?0:k==Kind.MEDICAL?1:k==Kind.BILL?2:k==Kind.FINANCIAL?3:k==Kind.GOVERNMENT?4:k==Kind.SERVICE?5:x.group?7:6;}
 private static final String D="(tomorrow|today|Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday)";
 private static final String T="(1[0-2]|[1-9])(?::([0-5][0-9]))?\\s*(AM|PM)";
 private static final String DATE="((?:January|February|March|April|May|June|July|August|September|October|November|December) [0-9]{1,2}(?:, [0-9]{4})?|[0-9]{1,2}[-/][0-9]{1,2}[-/][0-9]{2,4}|[0-9]{1,2}[- ](?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[- ][0-9]{4})";
 private static final String N="((?:[0-9]+|[0-9]{1,3}(?:,[0-9]{3})+|[0-9]{1,2}(?:,[0-9]{2})*,[0-9]{3})(?:\\.[0-9]{1,2})?)";
 private static String day(String s){String[] e={"tomorrow","today","monday","tuesday","wednesday","thursday","friday","saturday","sunday"},t={"రేపు","ఈరోజు","సోమవారం","మంగళవారం","బుధవారం","గురువారం","శుక్రవారం","శనివారం","ఆదివారం"};for(int i=0;i<e.length;i++)if(e[i].equalsIgnoreCase(s))return t[i];return s;}
 private static String clock(String h,String m,String ap){int i=Integer.parseInt(h);String p=ap.equalsIgnoreCase("AM")?(i==12?"అర్ధరాత్రి":"ఉదయం"):(i==12||i<4?"మధ్యాహ్నం":i<8?"సాయంత్రం":"రాత్రి");return p+" "+h+" గంటల"+(m==null||m.equals("00")?"కు":" "+m+" నిమిషాలకు");}
 private static Matcher match(String p,String s){return Pattern.compile(p,Pattern.CASE_INSENSITIVE).matcher(s);}
 public static String spoken(MessageSession.Item x){
  String raw=x.body==null?"":x.body,s=raw.trim();Kind k=kind(x);
  if(k==Kind.SECURITY)return "రహస్య సమాచారం ఉండవచ్చు. ఈ సందేశం చదవడం లేదు.";
  Matcher m;
  if(k==Kind.PERSONAL||k==Kind.OTHER){
   if(match("I['’]ll call you right back[.!]?",s).matches())return "వెంటనే తిరిగి ఫోన్ చేస్తానని చెప్పారు.";
   if(match("(?:Okay\\s+)?free ayin(?:ka|aka) call me(?: anna)?[.!]?",s).matches()||match("Call me when you are free[.!]?",s).matches())return "ఖాళీ అయిన తర్వాత ఫోన్ చేయమన్నారు.";
   if(match("Don['’]t come today[.!]?",s).matches())return "ఈరోజు రావద్దని చెప్పారు.";
   if(match("I got a job offer today[.!]?",s).matches())return "ఈరోజు ఉద్యోగ అవకాశం వచ్చిందని చెప్పారు.";
   if(match("Please bring medicines for daddy[.!]?",s).matches())return "నాన్నకు మందులు తీసుకురమ్మన్నారు.";
   m=match("I will come home "+D+" at "+T+"[.!]?",s);if(m.matches())return day(m.group(1))+" "+clock(m.group(2),m.group(3),m.group(4))+" ఇంటికి వస్తానని చెప్పారు.";
   m=match("Please send me "+N+" rupees "+D+"[.!]?",s);if(m.matches())return day(m.group(2))+" "+m.group(1)+" రూపాయలు పంపమన్నారు.";
  }
  m=match("Your appointment at the (hospital|clinic) is "+D+" at "+T+"[.!]?",s);if(m.matches())return day(m.group(2))+" "+clock(m.group(3),m.group(4),m.group(5))+" "+(m.group(1).equalsIgnoreCase("hospital")?"హాస్పిటల్‌లో":"క్లినిక్‌లో")+" అపాయింట్‌మెంట్ ఉందని సందేశం వచ్చింది.";
  m=match("Your (electricity bill|water bill|internet bill|EMI) of (?:Rs\\.?|INR|₹)\\s*"+N+" is due on "+DATE+"[.!]?",s);
  if(m.matches()){String a=m.group(1).toLowerCase(Locale.ROOT);return (a.equals("electricity bill")?"కరెంటు బిల్లు":a.equals("water bill")?"నీటి బిల్లు":a.equals("internet bill")?"ఇంటర్నెట్ బిల్లు":"ఈఎంఐ")+" "+m.group(2)+" రూపాయలు. చెల్లించాల్సిన తేదీ "+m.group(3)+".";}
  if(match("Your income tax return has been processed[.!]?",s).matches())return "మీ ఆదాయపు పన్ను రిటర్న్ ప్రాసెస్ అయిందని సందేశం వచ్చింది.";
  m=match("Your (?:internet )?plan has been successfully changed effective "+DATE+"[.!]?",s);if(m.matches())return "మీ ప్లాన్ "+m.group(1)+" నుంచి మారిందని సందేశం వచ్చింది.";
  if(match("Your parcel will be delivered tomorrow[.!]?",s).matches())return "మీ పార్సిల్ రేపు వస్తుందని సందేశం వచ్చింది.";
  m=match("(?:Rs\\.?|INR|₹)\\s*"+N+" (?:has been )?(debited from|credited to) your (?:bank )?account[.!]?",s);
  if(m.matches())return m.group(1)+" రూపాయలు "+(m.group(2).equalsIgnoreCase("debited from")?"మీ ఖాతా నుంచి తీసినట్లు":"మీ ఖాతాలో జమ అయినట్లు")+" సందేశం వచ్చింది.";
  SmartSummary.Result old=SmartSummary.summarize(raw);
  if(!old.mode.equals("original"))return old.text;
  if(!has(raw,"[A-Za-z]"))return raw;
  return "తెలుగులో పూర్తి అర్థం చెప్పలేకపోయాను. అసలు సందేశం. "+raw;
 }
 public static String label(Kind k){switch(k){case PERSONAL:return "వ్యక్తిగత";case MEDICAL:return "వైద్య";case BILL:return "బిల్లుల";case FINANCIAL:return "బ్యాంకు";case GOVERNMENT:return "ప్రభుత్వ";case SERVICE:return "సేవల";case PROMOTION:return "ప్రకటన";case SECURITY:return "భద్రతా";default:return "ఇతర";}}
 private InboxUnderstanding(){}
}