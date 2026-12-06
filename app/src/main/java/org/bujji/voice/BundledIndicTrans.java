package org.bujji.voice;

import android.content.Context;
import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

/** Copies the embedded, pinned model into private no-backup storage for ONNX external tensors. */
final class BundledIndicTrans implements AutoCloseable {
 private final Context context;private IndicTransEngine engine;
 BundledIndicTrans(Context c){context=c.getApplicationContext();}
 synchronized String translate(String s)throws Exception {
  if(engine==null)engine=new IndicTransEngine(prepare());
  return engine.translate(s);
 }
 private File prepare()throws Exception{
  File dir=new File(context.getNoBackupFilesDir(),"indictrans-alpha10");
  if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Model directory");
  String[] files=context.getAssets().list("indictrans");
  if(files==null||files.length==0)throw new IOException("Bundled model absent");
  Properties manifest=new Properties();
  try(InputStream in=context.getAssets().open("indictrans/assets.properties")){manifest.load(in);}
  for(String file:files){
   if(file.equals("assets.properties"))continue;
   String[] info=manifest.getProperty(file,"").split(":");
   if(info.length!=2)throw new IOException("Unlisted model file");
   long expected=Long.parseLong(info[0]);File out=new File(dir,file);
   if(out.isFile()&&out.length()==expected)continue;
   File tmp=new File(dir,file+".tmp");MessageDigest digest=MessageDigest.getInstance("SHA-256");
   try(InputStream in=context.getAssets().open("indictrans/"+file);OutputStream os=new BufferedOutputStream(new FileOutputStream(tmp))){
    byte[] buf=new byte[131072];for(int n;(n=in.read(buf))!=-1;){os.write(buf,0,n);digest.update(buf,0,n);}
   }
   StringBuilder hex=new StringBuilder();for(byte x:digest.digest())hex.append(String.format(Locale.ROOT,"%02x",x&255));
   if(tmp.length()!=expected||!hex.toString().equals(info[1])){tmp.delete();throw new IOException("Model integrity");}
   Files.move(tmp.toPath(),out.toPath(),StandardCopyOption.REPLACE_EXISTING);
  }
  return dir;
 }
 public synchronized void close()throws Exception{if(engine!=null){engine.close();engine=null;}}
}
