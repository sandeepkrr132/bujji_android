package org.bujji.voice.core;
import java.util.*;
public final class IntentParser {
 public enum Kind {CALL, READ, READ_SENDER, CHECK_MESSAGES, NEXT_MESSAGE, PREVIOUS_MESSAGE, REPEAT, SEND_UNSUPPORTED, MESSAGE_CALLBACK_UNSUPPORTED, STOP, YES, NO, UNKNOWN}
 public static final class Intent {public final Kind kind; public final String query; Intent(Kind k,String q){kind=k;query=q;}}
 public static String norm(String s){return java.text.Normalizer.normalize(s==null?"":s,java.text.Normalizer.Form.NFC).toLowerCase(Locale.ROOT).replaceAll("[\u200B-\u200D\uFEFF]","").replaceAll("[\\p{Punct}।॥“”‘’–—]"," ").trim().replaceAll("\\s+"," ");}
 private static final java.util.regex.Pattern SPOKEN_MESSAGE_VARIANT=java.util.regex.Pattern.compile(
  "(?<![\\p{L}\\p{M}])మిసేజ్(లు)?(?=\\s+(?:చదువు|చదవండి|చెప్పు)(?:\\s|$))");
 // Whole-utterance aliases only: never strip a guessed verb from a recipient's name.
 private static final java.util.regex.Pattern BARE_SPOKEN_CALL=java.util.regex.Pattern.compile(
  "(?:call|phone|fone|కాల్|కాలు|ఫోన్|ఫోను|పోన్|పోను)\\s*(?:chei|chay|chayi|chey|chey(?:y)?i|cheyandi|cheyyali|చేయి|చేయ్|చేయీ|చెయి|చెయ్|చెయ్యి|చెయ్య్|చేయండి|చెయ్యండి|చేయాలి|చెయ్యాలి|చేయ|చెయ|చే|చె)");
 static String normalizeCommand(String raw){return SPOKEN_MESSAGE_VARIANT.matcher(norm(raw)).replaceAll("మెసేజ్$1");}
 static boolean one(String s,String... choices){return Arrays.asList(choices).contains(s);}
 public static String stripSuffix(String s){return norm(s).replaceFirst("(గారికి|గారిని|గారు|కి|కు|gariki|garu|\\s+ki|\\s+ku)$","").trim();}
 public static Intent parse(String raw){
 String s=normalizeCommand(raw).replaceFirst("^(hey bujji|hi bujji|బుజ్జి|bujji|హే బుజ్జి)\\s*","").trim();
 if(one(s,"ఆపు","ఆపండి","stop","cancel","క్యాన్సిల్","చాలు","ఇంకేం వద్దు","ఇంకేం కావద్దు","ఇంకేమీ వద్దు","ఇంకా వద్దు","ఇంకేమైనా వద్దు","inkem vaddu","inka vaddu","inkemi vaddu","nothing else","no thanks","that is all"))return new Intent(Kind.STOP,"");
 if(one(s,"వద్దు","వద్దండి","కాదు","no","vaddu","ledu","లేదు"))return new Intent(Kind.NO,"");
 if(one(s,"అవును","ఔను","అవునండి","yes","avunu","సరే","sare"))return new Intent(Kind.YES,"");
 if(one(s,"మళ్ళీ","మళ్లీ","మళ్ళీ చదువు","మళ్లీ చదువు","మళ్ళీ చెప్పు","repeat","read again","malli chaduvu"))return new Intent(Kind.REPEAT,"");
 if(one(s,"తర్వాతది","తరువాతది","తర్వాతది చదువు","తర్వాత మెసేజ్","నెక్స్ట్","next","next message","next one","tarvatadi"))return new Intent(Kind.NEXT_MESSAGE,"");
 if(one(s,"ముందుది","ముందుది చదువు","ముందు మెసేజ్","previous","previous message","prev"))return new Intent(Kind.PREVIOUS_MESSAGE,"");
 boolean mentionsMessage=s.matches(".*(మెసేజ్|మిసేజ్|సందేశ|మెసేజ|\\bmessages?\\b|\\bsms\\b|ఎస్ ఎం ఎస్|whatsapp|వాట్సాప్).*");
 if(mentionsMessage){
  if(s.matches("(?:please )?(?:send|reply to|text me|text them|text him|text her)\\b.*")||s.matches(".*(?:^|\\s)(?:పంపు|పంపండి|పంపించు|పంపించండి|pampu|pampandi|pampinchu)(?:\\s|$).*"))
   return new Intent(Kind.SEND_UNSUPPORTED,"");
  if(s.matches(".*(?:\\b(?:call|phone|dial|ring)\\b|కాల్|ఫోన్).*")
     &&s.matches(".*(?:\\b(?:number|sender)\\b|\\b(?:that|this|aa|aah|ee|last) message\\b|ఆ మెసేజ్|ఈ మెసేజ్|నంబర్|పంపిన వ్యక్తి).*"))
   return new Intent(Kind.MESSAGE_CALLBACK_UNSUPPORTED,"");
 }
 java.util.regex.Matcher sender=java.util.regex.Pattern.compile("^(?:read\\s+(?:the\\s+)?messages?\\s+from\\s+(.+)|(.+?)\\s*(?:నుంచి|నుండి|యొక్క)?\\s*(?:మెసేజ్(?:లు)?|మిసేజ్(?:లు)?|సందేశం|\\bmessages?\\b)\\s*(?:చదువు|చదవండి|చదివి|చెప్పు|chaduvu|chadivu|chadivi|chadhuvu|cheppu|read))$").matcher(s);
 if(sender.matches()){String name=sender.group(1)!=null?sender.group(1):sender.group(2);name=norm(name);if(!name.matches(".*(వాట్సాప్|వాట్సప్|whatsapp|sms|ఎస్ ఎం ఎస్|తర్వాత|ముందు|మళ్ళీ).*")&&!name.isEmpty())return new Intent(Kind.READ_SENDER,name);}
 String source=s.matches(".*(వాట్సాప్|వాట్సప్|వాట్సాపు|whatsapp|whats app).*")?"whatsapp":s.matches(".*(ఎస్ ఎం ఎస్|ఎస్ఎంఎస్|\\bsms\\b).*")?"sms":"";
 if(s.matches(".*(మెసేజ్|మెసేజ|సందేశ|\\bmessages?\\b|\\bsms\\b|వాట్సాప్|వాట్సప్|whatsapp).*")&&s.matches(".*(ఉందా|ఉన్నాయా|వచ్చిందా|వచ్చాయా|check|any|how many).*"))return new Intent(Kind.CHECK_MESSAGES,source);
 if(!source.isEmpty()||one(s,"చదువు","చదవండి","read","chaduvu"))return new Intent(Kind.READ,source);
 if(s.matches(".*(మెసేజ్|మెసేజ|సందేశ|\\bmessages?\\b|\\bsms\\b).*"))return new Intent(Kind.READ,source);
 // Short end-clipped spellings are only aliases for the whole bare command.
 if(BARE_SPOKEN_CALL.matcher(s).matches())return new Intent(Kind.CALL,"");
 String command="(ఫోన్|కాల్|\\bcall\\b|\\bphone\\b|\\bdial\\b|\\bring\\b)";
 if(s.matches(".*"+command+".*")){
 // Strip a transliterated suffix only when it immediately follows the call verb.
 // This preserves a similarly spelled name inside a longer recipient.
 s=s.replaceFirst("("+command+"\\s+)(?:chei|chay|chayi)$","$1");
 String q=s.replaceAll(command," ").replaceAll("(చేయండి|చేయాలి|చెయ్యాలి|చెయ్యండి|చెయ్యి|చేయి|చెయ్|చెయ్య్|\\bchey(?:y)?i\\b|\\bcheyandi\\b|\\bcheyyali\\b|\\bchey\\b|\\bplease\\b|\\bmake a\\b|\\bto\\b)"," ").replaceAll("\\s+"," ").trim();
 return new Intent(Kind.CALL,stripSuffix(q));}
 return new Intent(Kind.UNKNOWN,s);
 }
 /** If the provider disagrees about whether a call had a recipient, ask. */
 public static boolean callNeedsName(Intent primary,List<String> alternatives){
  if(primary.kind!=Kind.CALL)return false;
  if(primary.query.isEmpty())return true;
  for(String candidate:alternatives){
   Intent alt=parse(candidate);
   if(alt.kind==Kind.CALL&&alt.query.isEmpty())return true;
  }
  return false;
 }
 private IntentParser(){}
}