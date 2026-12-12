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
            onUi(() -> exerciseActivity(target));
            onUi(() -> exercisePermissionAndSms(target));
            exerciseWelcome(target);
            exerciseOnlineCue(target);
            exerciseCueAdjacentFailure(target);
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
            if(app!=null) { MainActivity target=app; onUi(target::finish); }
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

    private void exercisePermissionAndSms(MainActivity app) {
        TextToSpeech original=(TextToSpeech)get(app,"tts");
        FakeSpeech speech=new FakeSpeech();
        try {
            put(app,"tts",speech);put(app,"ready",true);put(app,"initFailed",false);
            put(app,"useOfflineSpeech",true);put(app,"welcomeDue",true);
            check(!app.granted(android.Manifest.permission.CALL_PHONE)
                    && !app.granted(android.Manifest.permission.READ_CONTACTS),"Phone and Contacts deliberately denied");
            app.start();
            check(MainActivity.VOICE_WELCOME.equals(speech.last)
                    && !(Boolean)get(app,"permissionInFlight"),"mic-only startup reaches welcome");
            put(app,"useOfflineSpeech",false);
            app.onlineUnavailable(android.speech.SpeechRecognizer.ERROR_NETWORK);
            check(MainActivity.MIC_SERVICE_FAILURE.equals(speech.last) && get(app,"sr")==null,
                    "speech service error is spoken in Telugu and mic closes");
            speech.listener.onError(speech.lastId);
            // The callback is posted to the UI; stop invalidates it before the next fixture.
            app.stop();put(app,"active",true);
            check(app.granted(android.Manifest.permission.READ_SMS) && !app.messageAccess(),
                    "direct SMS fixture has no notification access");
            app.handle("messages chaduvu");
            check(speech.last.contains("గత 30 రోజుల్లో") || speech.last.contains("చదవనా?"),
                    "plain read command reaches SMS history without notification access");
            check(app.inboxSessionPermitted(),"SMS-only inbox can resume with SMS permission alone");
            put(app,"inboxSessionNotifications",true);
            check(!app.inboxSessionPermitted(),"SMS permission cannot resume a notification-backed inbox");
            put(app,"active",true);
            app.handle("send SMS");
            check(speech.last.startsWith("మెసేజ్ పంపడం అందుబాటులో లేదు."),"outgoing command does not open or advance the inbox");
            app.handle("ఆ మెసేజ్ నంబర్ కి కాల్ చేయి");
            check(speech.last.contains("ఎవరికి కాల్ చేయాలి?") && get(app,"callbackNumber")==null,
                    "SMS callback requires an explicit name and never dials the message number");
            app.handle("phone chei");
            check("ఎవరికి కాల్ చేయాలి?".equals(speech.last),"bare call asks whom before Phone permission");
        } finally {
            app.stop();put(app,"tts",original);speech.shutdown();
        }
    }

    private void exerciseWelcome(MainActivity app) throws InterruptedException {
        TextToSpeech original=(TextToSpeech)get(app,"tts");
        FakeSpeech speech=new FakeSpeech();
        java.util.concurrent.CountDownLatch began=new java.util.concurrent.CountDownLatch(1);
        try {
            onUi(()->{
                put(app,"tts",speech);put(app,"useOfflineSpeech",false);put(app,"active",true);put(app,"welcomeDue",true);
                app.startVoiceWelcome(began::countDown);
                check(MainActivity.VOICE_WELCOME.equals(speech.last)&&began.getCount()==1,"intro spoken before the mic starts");
                check((Boolean)get(app,"welcomeDue"),"cancelled TTS would still require intro");
                speech.listener.onDone(speech.lastId);
            });
            check(began.await(5,java.util.concurrent.TimeUnit.SECONDS),"mic opens after intro and guard delay");
            onUi(()->{
                check(!((Boolean)get(app,"welcomeDue")),"intro completed for this visit");
                speech.last="";
                boolean[] direct={false};
                app.startVoiceWelcome(()->direct[0]=true);
                check(direct[0]&&speech.last.isEmpty(),"same visit skips greeting");
                app.onStop();
                app.startVoiceWelcome(()->{throw new AssertionError("reopen must speak before listening");});
                check(MainActivity.VOICE_WELCOME.equals(speech.last),"next app visit repeats intro once");
            });
        } finally {
            onUi(()->{app.stop();put(app,"tts",original);speech.shutdown();});
        }
    }

    private void exerciseOnlineCue(MainActivity app) throws InterruptedException {
        TextToSpeech original=(TextToSpeech)get(app,"tts");
        FakeSpeech speech=new FakeSpeech();
        java.util.concurrent.CountDownLatch recovered=new java.util.concurrent.CountDownLatch(1);
        final int[] dropped={-1};
        try {
            onUi(()->{
                put(app,"tts",speech);put(app,"useOfflineSpeech",false);put(app,"active",true);
                put(app,"firstListen",true);put(app,"firstOnlineRecoveryUsed",false);
                int token=(Integer)get(app,"generation");dropped[0]=token;
                MainActivity.OnlineTurn turn=new MainActivity.OnlineTurn(SystemClock.elapsedRealtime());
                app.onlineReady(token,turn);
                check(turn.cue<0,"no beep at ready until stabilised");
                app.onlineDrop(token,turn,recovered::countDown);
                check(speech.last.isEmpty(),"early drop doesn't interpret silence or speak a failure");
            });
            check(recovered.await(5,java.util.concurrent.TimeUnit.SECONDS),"early drop re-arms once");
            SystemClock.sleep(MainActivity.ONLINE_CUE_GUARD_MS+100);
            final MainActivity.OnlineTurn[] stable={null};
            onUi(()->{
                check(!get(app,"readyCueGeneration").equals(dropped[0]),"dead ready callback cannot emit its delayed beep");
                stable[0]=new MainActivity.OnlineTurn(SystemClock.elapsedRealtime());
                int token=(Integer)get(app,"generation");
                app.onlineReady(token,stable[0]);app.onlineReady(token,stable[0]);
            });
            SystemClock.sleep(MainActivity.ONLINE_CUE_GUARD_MS+150);
            onUi(()->{
                check(stable[0].cue>=0,"stable ready listener emits a cue");
                int token=(Integer)get(app,"generation");
                check(!app.signalMicReady(token),"cannot emit a duplicate cue");
                app.onlineDrop(token,stable[0],()->{throw new AssertionError("unbounded rearm");});
                check(speech.last.contains("మళ్ళీ నొక్కి"),"second drop explains explicit retry");
                MainActivity.OnlineTurn genuine=new MainActivity.OnlineTurn(0);
                genuine.ready=10;genuine.cue=360;genuine.speech=700;
                check(!genuine.earlyDrop(950),"failure after started user speech is not hidden");
                MainActivity.OnlineTurn echo=new MainActivity.OnlineTurn(0);
                echo.ready=10;echo.cue=360;echo.speech=410;
                check(echo.earlyDrop(550)&&!echo.earlyDrop(900),"short cue-overlap blip is bounded");
                app.stop();check(!app.signalMicReady(token),"stopped session cannot emit a ready cue");
            });
        } finally {
            onUi(()->{app.stop();put(app,"tts",original);speech.shutdown();});
        }
    }

    private void exerciseCueAdjacentFailure(MainActivity app) throws InterruptedException {
        TextToSpeech original=(TextToSpeech)get(app,"tts");
        FakeSpeech speech=new FakeSpeech();
        java.util.concurrent.CountDownLatch recovered=new java.util.concurrent.CountDownLatch(1);
        MainActivity.OnlineTurn[] first={null};
        try {
            onUi(()->{
                put(app,"tts",speech);put(app,"active",true);put(app,"useOfflineSpeech",false);
                put(app,"firstListen",true);put(app,"firstOnlineRecoveryUsed",false);
                int token=(Integer)get(app,"generation");
                long now=SystemClock.elapsedRealtime();
                // Preserve the handset's 95 ms onset and result delays; synthesize the unknown duration.
                MainActivity.OnlineTurn turn=new MainActivity.OnlineTurn(now-1248);
                turn.ready=turn.start+112;turn.cue=turn.ready+461;turn.speech=turn.cue+95;
                turn.end=now-95;turn.result=now;turn.outcome="error 7";
                first[0]=turn;
                check(turn.result-turn.cue>450 && turn.earlyDrop(now),"cue-adjacent short audio with delayed NO_MATCH");
                long shortEnd=turn.end;
                turn.end=turn.speech+1201;
                check(!turn.earlyDrop(turn.end+95),"long speech is not treated as a cue blip");
                turn.end=shortEnd;
                check(!turn.earlyDrop(turn.cue+2401),"late provider failure does not rearm");
                app.onlineDrop(token,turn,recovered::countDown);
                check(speech.last.isEmpty(),"no spoken error before recovery");
                check(get(app,"rearmedOnlineTurn")==turn && turn.timing().contains("cue to result 675 ms")
                      && turn.timing().contains("retry: brief cue-adjacent audio"),"preserve first timing and retry decision");
            });
            check(recovered.await(5,java.util.concurrent.TimeUnit.SECONDS),"early audio failure reacquires once");
            onUi(()->{
                int token=(Integer)get(app,"generation");
                MainActivity.OnlineTurn second=new MainActivity.OnlineTurn(SystemClock.elapsedRealtime());
                put(app,"onlineTurn",second);
                app.onlineDrop(token,second,()->{throw new AssertionError("must not rearm twice");});
                check(get(app,"rearmedOnlineTurn")==first[0] && get(app,"onlineTurn")==second,
                      "retain both independent attempts");
                check(speech.last.contains("మళ్ళీ నొక్కి"),"bounded failure asks user to retry");
            });
        } finally {
            onUi(()->{app.stop();put(app,"tts",original);speech.shutdown();});
        }
    }

    // Preserve UI-thread assertion details instead of crashing the instrumentation process.
    private void onUi(Runnable work) {
        java.util.concurrent.atomic.AtomicReference<Throwable> failure=new java.util.concurrent.atomic.AtomicReference<>();
        runOnMainSync(()->{try{work.run();}catch(Throwable t){failure.set(t);}});
        if(failure.get()!=null)throw new AssertionError("Android UI test failed",failure.get());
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
