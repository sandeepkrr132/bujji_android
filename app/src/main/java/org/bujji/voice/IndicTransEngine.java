package org.bujji.voice;

import ai.onnxruntime.*;
import org.bujji.voice.core.IndicTokenizer;
import java.io.*;
import java.util.*;

/** Native CPU ONNX runtime; no network, no logging private text. */
public final class IndicTransEngine implements AutoCloseable {
 private final OrtEnvironment env=OrtEnvironment.getEnvironment();
 private final OrtSession encoder,decoder,past;
 private final IndicTokenizer tokenizer;
 private final int layers;
 public IndicTransEngine(File dir)throws Exception {
  tokenizer=new IndicTokenizer(new FileInputStream(new File(dir,"bujji-tokenizer.bin")));
  OrtSession e=null,d=null,p=null;
  try(OrtSession.SessionOptions opts=new OrtSession.SessionOptions()){
   opts.setIntraOpNumThreads(2);opts.setInterOpNumThreads(1);
   e=env.createSession(new File(dir,"encoder_model.onnx").getPath(),opts);
   d=env.createSession(new File(dir,"decoder_model.onnx").getPath(),opts);
   p=env.createSession(new File(dir,"decoder_with_past_model.onnx").getPath(),opts);
   layers=(d.getOutputNames().size()-1)/4;
   if(layers<1||d.getOutputNames().size()!=1+layers*4||p.getOutputNames().size()!=1+layers*4)throw new IOException("Unsupported cache layout");
  }catch(Exception ex){if(p!=null)p.close();if(d!=null)d.close();if(e!=null)e.close();throw ex;}
  encoder=e;decoder=d;past=p;
 }
 private static int argmax(float[] a){int best=0;for(int i=1;i<a.length;i++)if(a[i]>a[best])best=i;return best;}
 public synchronized String translate(String text)throws Exception {
  long[] ids=tokenizer.encode(text);if(ids.length>192)throw new IOException("Input too long");
  long[] mask=new long[ids.length];Arrays.fill(mask,1L);
  try(OnnxTensor input=OnnxTensor.createTensor(env,new long[][]{ids});
      OnnxTensor attention=OnnxTensor.createTensor(env,new long[][]{mask});
      OrtSession.Result enc=encoder.run(Map.of("input_ids",input,"attention_mask",attention))){
   ArrayList<Integer> seq=new ArrayList<>();int token=tokenizer.start();OrtSession.Result previous=null;
   try{
    for(int step=0;step<128;step++){
     if(Thread.currentThread().isInterrupted())throw new IOException("Cancelled");
     Map<String,OnnxTensor> feed=new HashMap<>();feed.put("encoder_attention_mask",attention);
     try(OnnxTensor t=OnnxTensor.createTensor(env,new long[][]{{token}})){
      feed.put("input_ids",t);
      OrtSession.Result next;
      if(step==0){
       feed.put("encoder_hidden_states",(OnnxTensor)enc.get("last_hidden_state").orElseThrow());next=decoder.run(feed);
      }else{
       String[] keys={"decoder.key","decoder.value","encoder.key","encoder.value"};
       for(int i=0;i<layers;i++)for(int k=0;k<4;k++)feed.put("past_key_values."+i+"."+keys[k],(OnnxTensor)previous.get(1+i*4+k));
       next=past.run(feed);
      }
      if(previous!=null)previous.close();
      previous=next;
      float[][][] logits=(float[][][])next.get(0).getValue();
      token=argmax(logits[0][logits[0].length-1]);
      if(token==tokenizer.eos())return tokenizer.decode(seq);
      seq.add(token);
     }
    }
    throw new IOException("Decoder did not finish");
   }finally{if(previous!=null)previous.close();}
  }
 }
 public synchronized void close()throws OrtException{past.close();decoder.close();encoder.close();}
}
