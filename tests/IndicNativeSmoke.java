import java.io.*;import java.nio.file.*;import java.util.*;
import org.bujji.voice.IndicTransEngine;import org.bujji.voice.core.*;
public class IndicNativeSmoke{
 private static boolean includes(String actual,String alternatives){
  return alternatives.isEmpty()||Arrays.stream(alternatives.split("\\|")).anyMatch(actual::contains);
 }
 public static void main(String[] args)throws Exception{
  File dir=new File(args[0]);IndicTokenizer tok=new IndicTokenizer(new FileInputStream(new File(dir,"bujji-tokenizer.bin")));
  int matches=0,total=0;
  for(String line:Files.readAllLines(Path.of("indic-tokenizer-fixtures.tsv"))){
   String[] p=line.split("\t");long[] a=tok.encode(p[0]);StringJoiner j=new StringJoiner(",");for(long x:a)j.add(Long.toString(x));boolean ok=j.toString().equals(p[1]);total++;if(ok)matches++;System.out.println("TOKEN_PARITY "+ok+" "+p[0]+" | "+IndicTokenizer.prep(p[0])+" | "+p[2]);if(!ok)System.out.println("expected "+p[1]+" got "+j);
  }
  System.out.println("TOKEN_PARITY_TOTAL "+matches+"/"+total);
  if(total==0||matches!=total)throw new AssertionError("Tokenizer parity failure");
  try(IndicTransEngine e=new IndicTransEngine(dir)){
   String[][] cases={{"I will call you in 2 minutes.","2","నిమిష"},{"Can't talk now.","మాట్లాడలేను",""},{"Text me.","సందేశ|టెక్స్ట్","నాకు"},{"I am busy now.","బిజీ",""},{"I will call tomorrow.","రేప","కాల్|ఫోన్"},{"Your appointment is tomorrow at 9 AM.","9","రేప"}};
   int pass=0;
   for(String[] c:cases){String t=e.translate(c[0]);boolean ok=(includes(t,c[1])||c[1].equals("2")&&t.contains("రెండు"))&&includes(t,c[2]);if(ok)pass++;System.out.println("NATIVE_INFERENCE "+ok+" | "+c[0]+" | "+t);}
   System.out.println("NATIVE_SMOKE "+pass+"/"+cases.length);
   if(pass<cases.length)throw new AssertionError("Native translation smoke failure");
   String text=HybridMessage.understand(new MessageSession.Item("sms","Contact","2 min i will call u",0,false,true),e::translate);
   if(!text.contains("నిమిష")||text.contains("పూర్తి అర్థం నిర్ధారించలేకపోయాను"))throw new AssertionError(text);
   String bank=HybridMessage.understand(new MessageSession.Item("sms","JX-HDFCBK-S","Rs 32,000 debited. Available balance Rs 2,50,000.",0),e::translate);
   if(!bank.contains("32,000")||!bank.contains("2,50,000"))throw new AssertionError(bank);
   HistoryQuery q=HistoryQuery.parse("ఏమైనా చదవని మెసేజ్‌లు ఉన్నాయా?");
   if(q==null||!q.unread||!q.person.isEmpty())throw new AssertionError("Unread question was not parsed");
   if(!InboxUnderstanding.senderLabel(new MessageSession.Item("sms","CP-YASODA-S","Appointment",0)).equals("యశోద హాస్పిటల్"))throw new AssertionError("sender");
  }
 }
}
