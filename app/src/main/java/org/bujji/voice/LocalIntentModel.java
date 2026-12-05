package org.bujji.voice;
import android.content.Context;
import org.json.*;
import java.io.*;
import java.util.*;
public final class LocalIntentModel {
 private final JSONObject counts,totals;
 private final Set<String> vocab=new HashSet<>();
 private final int size;
 LocalIntentModel(Context context)throws Exception{
  ByteArrayOutputStream out=new ByteArrayOutputStream();
  try(InputStream in=context.getAssets().open("intent-model.json")){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}
  JSONObject m=new JSONObject(out.toString("UTF-8"));counts=m.getJSONObject("counts");totals=m.getJSONObject("totals");size=m.getInt("vocabSize");
  Iterator<String> labels=counts.keys();while(labels.hasNext()){Iterator<String> k=counts.getJSONObject(labels.next()).keys();while(k.hasNext())vocab.add(k.next());}
 }
 String predict(String raw){
 try{
 String s=java.text.Normalizer.normalize(raw,java.text.Normalizer.Form.NFC).toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N}\\s]"," ").trim().replaceAll("\\s+"," ");
 int[] a=("^"+s+"$").codePoints().toArray();Set<String> features=new HashSet<>();
 for(int n=2;n<=4;n++)for(int i=0;i+n<=a.length;i++){String x=new String(a,i,n);if(vocab.contains(x))features.add(x);}
 if(features.size()<3)return "UNKNOWN";
 double best=Double.NEGATIVE_INFINITY,second=best;String label="UNKNOWN";Iterator<String> labels=counts.keys();
 while(labels.hasNext()){String k=labels.next();JSONObject c=counts.getJSONObject(k);double score=0;for(String x:features)score+=Math.log((c.optInt(x,0)+1.0)/(totals.getInt(k)+size));if(score>best){second=best;best=score;label=k;}else if(score>second)second=score;}
 return best-second>=4?label:"UNKNOWN";
 }catch(Exception e){return "UNKNOWN";}
 }
}