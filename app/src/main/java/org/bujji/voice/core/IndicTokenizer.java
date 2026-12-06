package org.bujji.voice.core;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Compact BPE tables generated from the pinned IndicTrans2 export. English input only. */
public final class IndicTokenizer {
 private final Map<String,Integer> vocab=new HashMap<>(),ranks=new HashMap<>();
 private final String[] target; private final int srcSize,unk,eng,tel,eos,start;
 private final Map<Integer,String> letters=new HashMap<>();
 private static String str(DataInputStream in)throws IOException {
  int n=in.readInt();if(n<0||n>1048576)throw new IOException("Invalid token");
  byte[] data=new byte[n];in.readFully(data);return new String(data,StandardCharsets.UTF_8);
 }
 public IndicTokenizer(InputStream input)throws IOException {
  try(DataInputStream in=new DataInputStream(new BufferedInputStream(input))){
   if(in.readInt()!=0x49543231)throw new IOException("Bad IndicTrans table");
   srcSize=in.readInt();unk=in.readInt();eng=in.readInt();tel=in.readInt();eos=in.readInt();start=in.readInt();
   int n=in.readInt();for(int i=0;i<n;i++)vocab.put(str(in),in.readInt());
   n=in.readInt();for(int i=0;i<n;i++)ranks.put(str(in)+"\u0000"+str(in),i);
   n=in.readInt();target=new String[n];for(int i=0;i<n;i++)target[i]=str(in);
   n=in.readInt();for(int i=0;i<n;i++)letters.put(in.readInt(),str(in));
  }
 }
 public int eos(){return eos;}public int start(){return start;}
 /** Common English SMS Moses-style punctuation normalization; complex entities are excluded upstream. */
 public static String prep(String s){
  s=Normalizer.normalize(s,Normalizer.Form.NFKC).replace('’','\'').replace('‘','\'').replace('“','"').replace('”','"').replace('–','-').replace('—','-');
  s=s.replaceAll("(?<=[A-Za-z])'(?=[A-Za-z])"," '");
  s=s.replaceAll("([!?;()\\[\\]\"%])"," $1 ");
  s=s.replaceAll("(?<!\\d)([.,:])|([.,:])(?!\\d)"," $1$2 ");
  return s.trim().replaceAll("\\s+"," ");
 }
 public long[] encode(String message){
  ArrayList<Long> ids=new ArrayList<>();ids.add((long)eng);ids.add((long)tel);
  for(String word:prep(message).split(" ")){
   if(word.isEmpty())continue;
   ArrayList<String> pieces=new ArrayList<>();
   ("\u2581"+word).codePoints().forEach(c->pieces.add(new String(Character.toChars(c))));
   while(pieces.size()>1){
    int rank=Integer.MAX_VALUE,at=-1;
    for(int i=0;i<pieces.size()-1;i++){
     Integer v=ranks.get(pieces.get(i)+"\u0000"+pieces.get(i+1));if(v!=null&&v<rank){rank=v;at=i;}
    }
    if(at<0)break;
    String a=pieces.get(at),b=pieces.get(at+1);
    for(int i=0;i<pieces.size()-1;){if(pieces.get(i).equals(a)&&pieces.get(i+1).equals(b)){pieces.set(i,a+b);pieces.remove(i+1);}else i++;}
   }
   for(String t:pieces){int id=vocab.getOrDefault(t,unk);ids.add((long)(id<srcSize?id:unk));}
  }
  ids.add((long)eos);long[] a=new long[ids.size()];for(int i=0;i<a.length;i++)a[i]=ids.get(i);return a;
 }
 public String decode(List<Integer> tokens){
  StringBuilder raw=new StringBuilder();
  for(int id:tokens){if(id==eos||id==start||id==1||id==0)continue;if(id==unk||id<0||id>=target.length||target[id].isEmpty())return "";raw.append(target[id]);}
  String text=raw.toString().replace('\u2581',' ').trim();
  StringBuilder out=new StringBuilder();text.codePoints().forEach(c->out.append(letters.getOrDefault(c,new String(Character.toChars(c)))));
  return out.toString().replaceAll("\\s+([.,!?;:])","$1").replaceAll("([({\\[])\\s+","$1").replaceAll("\\s+([)\\]}])","$1").trim();
 }
}
