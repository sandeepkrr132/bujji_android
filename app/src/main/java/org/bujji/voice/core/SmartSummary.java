package org.bujji.voice.core;
import java.util.*;
import java.util.regex.*;
public final class SmartSummary {
 public static final class Result {public final String mode,text;Result(String m,String t){mode=m;text=t;}}
 private static final String D="(Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday|tomorrow|(?:January|February|March|April|May|June|July|August|September|October|November|December) (?:[1-9]|[12][0-9]|3[01]))";
 private static final String T="((?:0?[1-9]|1[0-2])(?::[0-5][0-9])? (?:AM|PM))";
 private static final String N="((?:[0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?:\\.[0-9]{1,2})?)";
 private static final Pattern NUMBER=Pattern.compile("\\d+(?:[,:.]\\d+)*");
 private static final Pattern SECRET=Pattern.compile("\\b(?:otp|verification code|security code|login code|passcode|password|cvv|pin|one.time password)\\b|ఓటీపీ|రహస్య కోడ్",Pattern.CASE_INSENSITIVE);
 private static String day(String s){String[] en={"monday","tuesday","wednesday","thursday","friday","saturday","sunday","tomorrow"};String[] te={"సోమవారం","మంగళవారం","బుధవారం","గురువారం","శుక్రవారం","శనివారం","ఆదివారం","రేపు"};for(int i=0;i<en.length;i++)if(en[i].equalsIgnoreCase(s))return te[i];return s;}
 private static String clock(String s){String[] p=s.toUpperCase(Locale.ROOT).split(" ");int n=Integer.parseInt(p[0].split(":")[0]);String part=p[1].equals("AM")?(n==12?"అర్ధరాత్రి":"ఉదయం"):(n==12||n<4?"మధ్యాహ్నం":n<8?"సాయంత్రం":"రాత్రి");return part+" "+p[0]+" గంటలకు";}
 private static List<String> nums(String s){List<String> a=new ArrayList<>();Matcher m=NUMBER.matcher(s);while(m.find())a.add(m.group());Collections.sort(a);return a;}
 private static Result checked(String input,String output,String original){return nums(input).equals(nums(output))?new Result("restricted_template",output):new Result("original",original);}
 private static Matcher match(String regex,String text){return Pattern.compile(regex,Pattern.CASE_INSENSITIVE).matcher(text);}
 public static Result summarize(String raw){
 if(raw==null)return new Result("original","");
 if(SECRET.matcher(raw).find()||MessageSession.sensitive(raw))return new Result("sensitive_skip","రహస్య సమాచారం ఉండవచ్చు. ఈ సందేశాన్ని చదవడం లేదు.");
 String t=raw.trim().replaceFirst("(?i)^(?:Dear customer|Dear patient),\\s*","").replaceFirst("(?i)\\s+Thank you\\.$","");
 Matcher m;
 m=match("I will come home (?:on )?"+D+" at "+T+"\\. Please have dinner ready\\.",t);if(m.matches())return checked(t,day(m.group(1))+" "+clock(m.group(2))+" ఇంటికి వస్తాను. భోజనం సిద్ధంగా ఉంచండి.",raw);
 m=match("Your appointment on "+D+" at "+T+" has been cancelled\\. Do not visit the clinic\\. We will contact you with a new date\\.",t);if(m.matches())return checked(t,day(m.group(1))+" "+clock(m.group(2))+" అపాయింట్‌మెంట్ రద్దయింది. క్లినిక్‌కు వెళ్లవద్దు. కొత్త తేదీని మీకు తెలియజేస్తారు.",raw);
 m=match("Your appointment with Dr\\. ([A-Za-z]+) at ([A-Za-z ]+) is (?:on )?"+D+" at "+T+"\\. Please arrive ([0-9]+) minutes early and bring previous medical reports\\.",t);if(m.matches())return checked(t,day(m.group(3))+" "+clock(m.group(4))+" "+m.group(2)+" లో డాక్టర్ "+m.group(1)+" తో అపాయింట్‌మెంట్ ఉంది. "+m.group(5)+" నిమిషాలు ముందుగా వెళ్లి పాత వైద్య నివేదికలు తీసుకెళ్లండి.",raw);
 m=match("Your (electricity|water|gas) bill of Rs\\. "+N+" is due on "+D+"\\. Please pay before the due date to avoid a late fee of Rs\\. "+N+"\\. If you have already paid, ignore this message\\.",t);if(m.matches()){String k=m.group(1).toLowerCase(Locale.ROOT);return checked(t,(k.equals("electricity")?"విద్యుత్":k.equals("water")?"నీటి":"గ్యాస్")+" బిల్లు "+m.group(2)+" రూపాయలు. "+day(m.group(3))+" లోపు చెల్లించాలి. ఆలస్యమైతే "+m.group(4)+" రూపాయల జరిమానా. ఇప్పటికే చెల్లించి ఉంటే ఈ సందేశాన్ని పట్టించుకోవద్దు.",raw);}
 m=match("Rs\\. "+N+" has been credited to your account\\.",t);if(m.matches())return checked(t,"మీ ఖాతాలో "+m.group(1)+" రూపాయలు జమ అయ్యాయని మెసేజ్ వచ్చింది.",raw);
 m=match("Your account was debited by INR "+N+" on "+D+"\\.",t);if(m.matches())return checked(t,day(m.group(2))+" మీ ఖాతా నుంచి "+m.group(1)+" రూపాయలు డెబిట్ అయ్యాయని మెసేజ్ వచ్చింది.",raw);
 m=match("Your monthly pension of Rs\\. "+N+" is credited\\.",t);if(m.matches())return checked(t,"మీ నెలవారీ పింఛను "+m.group(1)+" రూపాయలు జమ అయ్యాయని మెసేజ్ వచ్చింది.",raw);
 m=match("Your package will arrive on "+D+"\\.",t);if(m.matches())return checked(t,"మీ పార్సిల్ "+day(m.group(1))+" వస్తుందని మెసేజ్ వచ్చింది.",raw);
 m=match("Your appointment has moved from "+D+" to "+D+" at "+T+"\\.",t);if(m.matches())return checked(t,day(m.group(1))+" అపాయింట్‌మెంట్ "+day(m.group(2))+" "+clock(m.group(3))+" కి మారిందని మెసేజ్ వచ్చింది.",raw);
 return new Result("original",raw);
 }
 private SmartSummary(){}
}