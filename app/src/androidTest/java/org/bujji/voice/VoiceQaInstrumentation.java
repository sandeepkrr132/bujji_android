package org.bujji.voice;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import org.bujji.voice.core.ConversationEngine;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/** Synthetic fixtures only. Exercises the debug app on an Android test device without placing calls. */
public final class VoiceQaInstrumentation extends Instrumentation {
    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }

    @Override public void onStart() {
        Bundle result = new Bundle();
        MainActivity app = null;
        int outcome = Activity.RESULT_CANCELED;
        try {
            app = (MainActivity) startActivitySync(new Intent(getTargetContext(),MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            MainActivity target = app;
            runOnMainSync(() -> exerciseActivity(target));
            exerciseWelcome(target);
            OfflineTeluguSpeech local = new OfflineTeluguSpeech(getTargetContext().getAssets());
            try {
                local.prewarm();
                long limit = SystemClock.elapsedRealtime()+20000;
                while(!local.isFirstDecodePrimed() && SystemClock.elapsedRealtime()<limit)
                    SystemClock.sleep(50);
                check(local.isFirstDecodePrimed(),"Packaged Telugu native model initializes and decodes synthetic silence");
            } finally { local.close(); }
            result.putString("stream","\nBUJJI_ANDROID_QA_PASS\n");
            outcome = Activity.RESULT_OK;
        } catch(Throwable error) {
            result.putString("stream","\nBUJJI_ANDROID_QA_FAIL: "+android.util.Log.getStackTraceString(error));
        } finally {
            if(app!=null) { MainActivity target=app; runOnMainSync(target::finish); }
        }
        finish(outcome,result);
    }

    private void exerciseActivity(MainActivity app) {
        TextToSpeech original = (TextToSpeech) get(app,"tts");
        FakeSpeech speech = new FakeSpeech();
        try {
            put(app,"tts",speech); put(app,"active",true);
            ConversationEngine engine=(ConversationEngine)get(app,"engine");
            for(boolean offline:new boolean[]{false,true}) {
                put(app,"useOfflineSpeech",offline); engine.reset();
                app.handle("phone chay");
                check(engine.state==ConversationEngine.State.CONTACT
                      &&"ఎవరికి కాల్ చేయాలి?".equals(speech.last),"unmatched call requests a name");
                app.handle("yes");
                check(engine.state==ConversationEngine.State.CONTACT
                      &&!speech.last.contains("చేస్తున్నాను"),"yes never dials without a name");
            }
            for(boolean offline:new boolean[]{false,true}) {
                put(app,"useOfflineSpeech",offline);
                engine.reset();
                ConversationEngine.Reply confirmation=engine.accept("call Demo Alpha",Collections.singletonList(
                    new org.bujji.voice.core.ContactMatcher.Entry("qa","Demo Alpha","7000003001","",null)),null);
                check(engine.state==ConversationEngine.State.CONFIRM && confirmation.number==null,"fake callee awaits confirmation");
                app.handle("vaddu");
                check(engine.state==ConversationEngine.State.COMMAND && engine.awaitingCallFollowUp()
                    && ConversationEngine.CALL_CANCELLED.equals(speech.last),"call cancellation asks what else");
                app.handle("yes");
                check(!speech.last.contains("చేస్తున్నాను"),"follow-up yes cannot dial cancelled callee");
                app.handle("inkem vaddu");
                check(!engine.awaitingCallFollowUp() && "సరే.".equals(speech.last),"explicit finish ends follow-up");
                put(app,"callbackNumber","7000003002");
                app.handle("వద్దు");
                check(get(app,"callbackNumber")==null && ConversationEngine.CALL_CANCELLED.equals(speech.last),"dismiss callback and clear number");
                app.handle("phone chei");
                check(engine.state==ConversationEngine.State.CONTACT && "ఎవరికి కాల్ చేయాలి?".equals(speech.last),"accept fresh command without tap");
                app.handle("stop");
                check(engine.state==ConversationEngine.State.COMMAND && !engine.awaitingCallFollowUp(),"stop ends pending call");
            }
            engine.reset();
            put(app,"alternatives",Arrays.asList("phone Anu","phone chei"));
            app.handle("phone Anu");
            check(engine.state==ConversationEngine.State.CONTACT
                   &&"ఎవరికి కాల్ చేయాలి?".equals(speech.last),"ambiguous online transcript asks whom");
            app.messageSpeakOriginal("కృత్రిమ పరీక్ష");
            check(FakeSpeech.INSTALLED.equals(speech.voice) && "కృత్రిమ పరీక్ష".equals(speech.last),
                    "message playback skips missing and network Telugu voices");
            engine.reset();put(app,"useOfflineSpeech",false);
            app.handle("wifey message chadivu");
            check("wifey message chadivu".equals(get(app,"traceHeard"))
                  &&"SMS · పేరు: wifey".equals(get(app,"traceAction")),"trace separates heard words from named SMS route");
            app.onlineMiss(true,true);
            check(get(app,"sr")==null && speech.last.contains("మళ్ళీ నొక్కి")
                    &&!((String)get(app,"traceMiss")).isEmpty(),"initial provider miss requires an explicit retry");
            check("wifey message chadivu".equals(get(app,"traceHeard")),"no-speech retry doesn't erase last transcript");
            check(PhoneHistory.same("+91 7000003001","7000003001")
                    &&!PhoneHistory.same("FLOWERS","3569377")
                    &&!PhoneHistory.same("7000003001","7000003002"),"SMS identity is an actual matching number");
        } finally {
            app.stop(); put(app,"tts",original); speech.shutdown();
        }
    }

    private void exerciseWelcome(MainActivity app) throws InterruptedException {
        TextToSpeech original=(TextToSpeech)get(app,"tts");
        FakeSpeech speech=new FakeSpeech();
        java.util.concurrent.CountDownLatch began=new java.util.concurrent.CountDownLatch(1);
        android.content.SharedPreferences prefs=app.getPreferences(0);
        boolean hadPreference=prefs.contains(MainActivity.WELCOME_DONE);
        boolean prior=prefs.getBoolean(MainActivity.WELCOME_DONE,false);
        try {
            runOnMainSync(()->{
                put(app,"tts",speech);put(app,"useOfflineSpeech",false);put(app,"active",true);
                prefs.edit().remove(MainActivity.WELCOME_DONE).commit();
                app.startVoiceWelcome(began::countDown);
                check(MainActivity.VOICE_WELCOME.equals(speech.last)&&began.getCount()==1,"intro spoken before starting the mic");
                check(!prefs.getBoolean(MainActivity.WELCOME_DONE,false),"no persistence until intro completed");
                speech.listener.onDone(speech.lastId);
            });
            check(began.await(5,java.util.concurrent.TimeUnit.SECONDS),"mic opens after intro and guard delay");
            runOnMainSync(()->{
                check(prefs.getBoolean(MainActivity.WELCOME_DONE,false),"intro completed and recorded");
                speech.last="";
                boolean[] direct={false};
                app.startVoiceWelcome(()->direct[0]=true);
                check(direct[0]&&speech.last.isEmpty(),"subsequent session goes directly to mic without greeting");
                int token=(Integer)get(app,"generation");
                check(app.signalMicReady(token),"current ready callback emits cue");
                check(!app.signalMicReady(token)&&!app.signalMicReady(token-1),"no duplicate or stale readiness cue");
                app.stop();
                check(!app.signalMicReady((Integer)get(app,"generation")),"no cue while stopped");
            });
        } finally {
            runOnMainSync(()->{
                app.stop();put(app,"tts",original);
                android.content.SharedPreferences.Editor e=prefs.edit();
                if(hadPreference)e.putBoolean(MainActivity.WELCOME_DONE,prior);else e.remove(MainActivity.WELCOME_DONE);
                e.commit();speech.shutdown();
            });
        }
    }

    private static void check(boolean value,String what) { if(!value)throw new AssertionError(what); }
    private static Object get(MainActivity app,String name) {
        try {Field f=MainActivity.class.getDeclaredField(name);f.setAccessible(true);return f.get(app);}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void put(MainActivity app,String name,Object value) {
        try {Field f=MainActivity.class.getDeclaredField(name);f.setAccessible(true);f.set(app,value);}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }

    private final class FakeSpeech extends TextToSpeech {
        static final Locale TE = new Locale("te","IN");
        static final Voice MISSING = new Voice("missing",TE,300,300,false,
                Collections.singleton(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED));
        static final Voice NETWORK = new Voice("network",TE,300,300,true,Collections.emptySet());
        static final Voice INSTALLED = new Voice("installed",TE,300,300,false,Collections.emptySet());
        Voice voice=NETWORK;
        String last="",lastId="";
        android.speech.tts.UtteranceProgressListener listener;
        FakeSpeech() {super(VoiceQaInstrumentation.this.getTargetContext(),status -> {});}
        @Override public Set<Voice> getVoices(){return new LinkedHashSet<>(Arrays.asList(MISSING,NETWORK,INSTALLED));}
        @Override public Voice getVoice(){return voice;}
        @Override public int setVoice(Voice v){if(MISSING.equals(v))return ERROR;voice=v;return SUCCESS;}
        @Override public int setOnUtteranceProgressListener(android.speech.tts.UtteranceProgressListener l){listener=l;return SUCCESS;}
        @Override public int speak(CharSequence text,int mode,Bundle params,String id){last=text.toString();lastId=id;return SUCCESS;}
    }
}
