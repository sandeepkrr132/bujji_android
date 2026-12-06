package org.bujji.voice;
import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import org.bujji.voice.core.MiniAi;
final class ModelInstall {
 private static final String[] NAMES={"command.bma","sms.bma"};
 private static final String[] HASH={"eed3427b95d177628597473b79ab023357d01f93e639f7ab3b9f5bd4971fdfce","bd4a1475e1b3fc329c4537efaed6ab1043cae8a8eb5cd03d2002417f5853f767"};
 private static final int[] SIZES={633521,1366198};
 static MiniAi[] read(Context c)throws Exception{
 // The shipped APK is the canonical model source. A stale imported file must not override it.
 Exception bundledError;
 try(InputStream in=c.getAssets().open("mini-ai-v02.zip")){return parse(in);}
 catch(Exception e){bundledError=e;}
 try(InputStream a=c.getAssets().open(NAMES[0]);InputStream b=c.getAssets().open(NAMES[1])){
  return new MiniAi[]{new MiniAi(a),new MiniAi(b)};
 }catch(Exception e){android.util.Log.w("BujjiAI","Separate bundled model read failed",e);}
 File f=new File(c.getFilesDir(),"mini-ai-v02.zip");
 if(f.exists()){try(InputStream in=new FileInputStream(f)){return parse(in);}}
 throw new IOException("Bundled model: "+bundledError.getClass().getSimpleName()+": "+bundledError.getMessage(),bundledError);
 }
 private static MiniAi[] parse(InputStream stream)throws Exception{
 byte[][] data=new byte[2][];int entries=0;
 try(ZipInputStream z=new ZipInputStream(stream)){ZipEntry e;while((e=z.getNextEntry())!=null){
 if(++entries>16)throw new IOException("Too many entries");
 int i=Arrays.asList(NAMES).indexOf(e.getName());
 if(i<0||e.isDirectory()||data[i]!=null)throw new IOException("Unexpected entry");
 ByteArrayOutputStream out=new ByteArrayOutputStream(SIZES[i]);byte[] b=new byte[8192];int n;
 while((n=z.read(b))!=-1){if(out.size()+n>SIZES[i])throw new IOException("Invalid size");out.write(b,0,n);}
 data[i]=out.toByteArray();if(data[i].length!=SIZES[i])throw new IOException("Invalid size");
 byte[] digest=MessageDigest.getInstance("SHA-256").digest(data[i]);StringBuilder hex=new StringBuilder();for(byte v:digest)hex.append(String.format(Locale.ROOT,"%02x",v&255));if(!HASH[i].equals(hex.toString()))throw new IOException("Model hash mismatch");
 }}
 if(data[0]==null||data[1]==null)throw new IOException("Both models required");
 return new MiniAi[]{new MiniAi(new ByteArrayInputStream(data[0])),new MiniAi(new ByteArrayInputStream(data[1]))};
 }
 static synchronized MiniAi[] download(Context c)throws Exception{
 java.net.URL url=new java.net.URL("https://raw.githubusercontent.com/sandeepkrr132/bujji_android/local-ai/models/Bujji_Mini_AI_Model_Assets.zip");
 javax.net.ssl.HttpsURLConnection connection=(javax.net.ssl.HttpsURLConnection)url.openConnection();
 connection.setConnectTimeout(10000);connection.setReadTimeout(15000);connection.setInstanceFollowRedirects(false);
 try{if(connection.getResponseCode()!=200)throw new IOException("Model download unavailable ("+connection.getResponseCode()+")");try(InputStream in=connection.getInputStream()){return installStream(c,in);}}finally{connection.disconnect();}
 }
 static synchronized MiniAi[] install(Context c,Uri uri)throws Exception{
 try(InputStream in=c.getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("File unavailable");return installStream(c,in);}
 }
 private static MiniAi[] installStream(Context c,InputStream in)throws Exception{
 File tmp=File.createTempFile("mini-ai-",".zip",c.getFilesDir());
 try{
 try(FileOutputStream out=new FileOutputStream(tmp)){byte[] b=new byte[8192];int n,total=0;while((n=in.read(b))!=-1){total+=n;if(total>2100000)throw new IOException("Invalid ZIP size");out.write(b,0,n);}out.getFD().sync();}
 MiniAi[] loaded;try(InputStream verified=new FileInputStream(tmp)){loaded=parse(verified);}
 File dest=new File(c.getFilesDir(),"mini-ai-v02.zip");if(!tmp.renameTo(dest))throw new IOException("Cannot save model");
 return loaded;
 }finally{tmp.delete();}
 }
}