package org.bujji.voice.core;

import java.util.*;
import java.util.regex.*;

/** Guarded SMS reader. Never sends the text off device. */
public final class HybridMessage {
 public interface Translator {String translate(String text)throws Exception;}
 private static final String MONEY="(?:\\d+|\\d{1,3}(?:,\\d{3})+|\\d{1,2}(?:,\\d{2})*,\\d{3})(?:\\.\\d{1,2})?";
 private static final Pattern AMOUNT=Pattern.compile("(?i)(?:\\bRs\\.?|\\bINR|₹)\\s*(\\d+(?:,\\d+)*(?:\\.\\d+)?)");
 private static final Pattern BANK=Pattern.compile("(?i)(?:Rs\\.?|INR|₹)\\s*("+MONEY+")\\s+(debited|credited)(?:\\s+(?:from|to) your (?:bank )?account)?[.!]?(?:\\s+(?:Available balance|Balance|Avl Bal)\\s*(?:Rs\\.?|INR|₹)\\s*("+MONEY+")[.!]?)?");
 private static final String MIXED="\\b(ayinka|ayinaka|nenu|vastanu|vastunna|vellava|cheppu|chey|chesta|chestha|ippudu|tarvata|taruvata|kadha|ledu|raanu|anna|ki|ga|repu|intiki|vachaka|cheyi)\\b";
 private static boolean has(String s,String re){return Pattern.compile(re,Pattern.CASE_INSENSITIVE).matcher(s).find();}
 private static String fallback(String s){return "తెలుగులో పూర్తి అర్థం నిర్ధారించలేకపోయాను. అసలు సందేశం. "+s;}
 public static String normalize(String s){
  s=s.replace('’','\'').replaceAll("(?i)\\b(\\d+)\\s*mins?\\b","$1 minutes").replaceAll("(?i)\\bu\\b","you").replaceAll("(?i)\\bur\\b","your").replaceAll("(?i)\\bpls\\b","please").replaceAll("(?i)\\btmrw\\b","tomorrow").replaceAll("(?i)\\bmsg\\b","message").replaceAll("(?i)\\b(\\d+) minutes i will call you\\b","I will call you in $1 minutes");
  s=s.replaceAll("(?i)\\b(?:please )?drop me (?:a )?message\\s+(?=I['’]ll\\b|I will\\b)","Please send me a message. ").replaceAll("(?i)\\b(?:pick you up at|pick you up from)\\b","come to pick you up at");
  return s;
 }
 private static String mixed(String s){
  String[][] rules={{"(?:Okay\\s+)?free ayin(?:ka|aka) call me(?: anna)?[.!]?","Call me when you are free."},{"Amma,?\\s+nenu late ga vastanu[.!]?","Mom, I will come late."},{"Nanna hospital ki vellava\\?","Dad, did you go to the hospital?"},{"Nenu ippudu busy ga unna\\. Later call chestha[.!]?","I am busy now. I will call later."},{"Nenu ippudu busy ga unna[.!]?","I am busy now."},{"Repu call chestha[.!]?","I will call tomorrow."},{"Intiki vachaka call chey[i]?[.!]?","Call me after you get home."}};
  for(String[] r:rules)if(s.matches("(?i)"+r[0]))return r[1];return null;
 }
 private static List<String> nums(String s){ArrayList<String> a=new ArrayList<>();Matcher m=Pattern.compile("\\d+(?:[.:/-]\\d+)*").matcher(s.replaceAll("(?<=\\d),(?=\\s*\\d)",""));while(m.find())a.add(m.group());Collections.sort(a);return a;}
 private static boolean sameNumbers(String s,String t,boolean banking){
  List<String> a=nums(s);if(a.equals(nums(t)))return true;
  // For nonfinancial short numeric durations only, accept isolated Telugu number words.
  // Never accept missing or substituted financial amounts through this relaxation.
  if(banking||a.isEmpty()||!has(s,"\\b\\d+\\s+(?:minutes?|hours?|days?|seconds?)\\b"))return false;
  String[] w={"సున్నా","ఒకటి","రెండు","మూడు","నాలుగు","ఐదు","ఆరు","ఏడు","ఎనిమిది","తొమ్మిది","పది"};
  for(int i=0;i<w.length;i++)t=t.replaceAll("(?<![\\p{L}\\p{M}])"+w[i]+"(?=\\s+(?:నిమిష|గంట|రోజు|రోజుల|సెకను|సెకన్ల))",Integer.toString(i));
  return a.equals(nums(t));
 }
 public static boolean validate(String s,String t,boolean banking){
  if(t==null||!has(t,"[ఀ-౿]")||!sameNumbers(s,t,banking)||has(t,"<unk>|<\\s*(?:ID|NUM|URL|EMAIL)"))return false;
  if(has(s,"\\b(?:not|no|never|cannot|can't|don't|won't|haven't|hasn't|isn't|wasn't|cancelled|canceled|failed|declined)\\b")&&!has(t,"లేదు|లేను|లేరు|రాను|రాలే|కాదు|కాలేదు|వద్దు|వద్దని|కండి|కూడదు|విఫల|రద్దు|బడలేదు|తీసుకోక|చేయను|పంపను|పంపలేను|ఇవ్వను|చేయకపోతే|చేయనట్లయితే|పంపబోను"))return false;
  if(has(s,"\\btomorrow\\b")&&!has(t,"రేప"))return false;
  if(has(s,"\\btoday\\b")&&!has(t,"ఈ రోజు|ఈరోజు|నేడు"))return false;
  if(has(s,"\\byesterday\\b")&&!has(t,"నిన్న"))return false;
  if(has(s,"\\b\\d{1,2}(?::\\d{2})?\\s*a\\.?m\\.?\\b")&&!has(t,"ఉదయం|అర్ధరాత్రి|\\bAM\\b"))return false;
  if(has(s,"\\b\\d{1,2}(?::\\d{2})?\\s*p\\.?m\\.?\\b")&&!has(t,"మధ్యాహ్నం|సాయంత్రం|రాత్రి|\\bPM\\b"))return false;
  if(banking){
   boolean d=has(s,"\\bdebit(?:ed)?\\b"),c=has(s,"\\bcredit(?:ed)?\\b"),td=has(t,"డెబిట్|తీసివే|తీసిన|తీసారు|తగ్గించ|మినహాయిం|కట్"),tc=has(t,"జమ|క్రెడిట్");
   if(d&&!c&&(!td||tc)||c&&!d&&(!tc||td))return false;
  }
  return true;
 }
 public static String understand(MessageSession.Item x,Translator translator){
  String raw=x.body==null?"":x.body,s=raw.trim();if(MessageSession.sensitive(s))return "రహస్య సమాచారం ఉండవచ్చు. ఈ సందేశం చదవడం లేదు.";
  boolean financial=InboxUnderstanding.kind(x)==InboxUnderstanding.Kind.FINANCIAL;
  if(!has(s,"[A-Za-z]"))return s;
  if(financial){
   if(has(s,"\\bdebited\\s+to\\b|\\bcredited\\s+from\\b"))return fallback(raw);
   Matcher m=AMOUNT.matcher(s);while(m.find())if(!m.group(1).matches(MONEY))return fallback(raw);
   m=BANK.matcher(s);if(m.matches()){
    String t=m.group(1)+" రూపాయలు "+(m.group(2).equalsIgnoreCase("debited")?"ఖాతా నుంచి తీసినట్లు":"ఖాతాలో జమ అయినట్లు")+" సందేశం వచ్చింది.";
    if(m.group(3)!=null)t+=" సందేశంలో తెలిపిన ఖాతా బ్యాలెన్స్ "+m.group(3)+" రూపాయలు.";return t;
   }
  }
  // Existing exact summaries remain available, but unsupported texts use actual offline inference.
  String exact=InboxUnderstanding.spoken(x);
  if(!exact.startsWith("తెలుగులో పూర్తి అర్థం చెప్పలేకపోయాను.")&&!has(exact,"[A-Za-z]{3,}"))return exact;
  if(has(s,MIXED)){String n=mixed(s);if(n==null)return fallback(raw);s=n;}
  // Entity-rich messages need the complete IndicProcessor port, so fail safely for now.
  if(has(s,"https?://|www\\.|\\b\\S+@\\S+\\b|\\d{7,}|\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4}|\\d+[,-]\\d+"))return fallback(raw);
  if(s.length()>600||translator==null)return fallback(raw);
  s=normalize(s);
  StringBuilder result=new StringBuilder();
  try{
   for(String part:s.split("(?<=[!?])\\s+|(?<!\\bDr)(?<!\\bRs)(?<!\\bMr)(?<=\\.)\\s+(?=[A-Z])")){
    if(part.trim().isEmpty())continue;String t=translator.translate(part);
    if(!validate(part,t,financial))return fallback(raw);
    if(result.length()>0)result.append(" ");result.append(t);
   }
  }catch(Exception|LinkageError e){return fallback(raw);}
  return result.length()==0?fallback(raw):"అనువాదం. "+result;
 }
 private HybridMessage(){}
}
