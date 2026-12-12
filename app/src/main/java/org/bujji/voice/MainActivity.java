package org.bujji.voice;
import android.Manifest;import android.app.*;import android.os.*;import android.content.*;import android.content.pm.PackageManager;import android.net.Uri;import android.speech.*;import android.speech.tts.*;import android.view.*;import android.widget.*;import java.util.*;import org.bujji.voice.core.*;
public class MainActivity extends Activity {
 private OfflineTeluguSpeech offlineSpeech;
 private boolean useOfflineSpeech;
 private OfflineTurn offlineTurn,lastRecognizedOfflineTurn;
 // Only the latest completed voice attempt, in memory. Never contains SMS bodies.
 private String traceMode="",traceHeard="",traceAction="",traceDetail="",traceMiss="";
 static final String VOICE_WELCOME="నమస్కారం, నేను బుజ్జిని. బీప్ వినగానే మాట్లాడండి. నేను కాల్ చేయగలను, మెసేజ్ చదవగలను.";
 private boolean welcomeDue=true,firstOnlineRecoveryUsed;
 private String permissionNotice;
 private boolean inboxSessionHistory,inboxSessionNotifications;
 private OnlineTurn onlineTurn, rearmedOnlineTurn;
 static final String VOICE_FAILURE="బుజ్జి గొంతు వినిపించలేదు. ఫోన్‌లో తెలుగు వాయిస్ సెట్టింగ్స్ చూడండి.";
 static final String MIC_SERVICE_FAILURE="వాయిస్ సేవ ప్రస్తుతం పనిచేయడం లేదు. మళ్ళీ నొక్కి ప్రయత్నించండి.";
 static final long ONLINE_CUE_GUARD_MS=350, ONLINE_REARM_MS=150;
 static final class OnlineTurn {
  final long start;
  long ready=-1, speech=-1, cue=-1, end=-1, result=-1;
  String outcome="preparing", rearmReason="";
  String timing(){
   return outcome+" · ready "+since(ready,start)+" · cue "+since(cue,ready)
     +" · speech "+since(speech,cue)+" · detected audio "+since(end,speech)
     +" · result "+since(result,end)+" · cue to result "+since(result,cue)
     +(rearmReason.isEmpty()?"":" · retry: "+rearmReason);
  }
  private static String since(long a,long b){return a<0||b<0? "—":(a-b)+" ms";}
  OnlineTurn(long start){this.start=start;}
  boolean shouldWaitForCue(){return ready>=0&&speech<0&&cue<0;}
  String recoveryReason(long now){
   long base=ready<0?start:ready;
   if(speech<0)return now>=base&&now-base<=1300?"early close":"";
   // Only a failed result reaches this policy. Never discard recognized words.
   // Cue-adjacent audio can be environmental or from the device; timing cannot identify it.
   if(cue<0||speech<cue||speech-cue>180||now<speech||now-cue>2400)return "";
   if(end<0)return now-cue<=450?"cue-adjacent audio without end":"";
   // The recognizer may report NO_MATCH well after a short burst has ended.
   return end>=speech&&now>=end&&end-speech<=1200&&now-end<=1400?"brief cue-adjacent audio":"";
  }
  boolean earlyDrop(long now){return !recoveryReason(now).isEmpty();}
 }
 private int readyCueGeneration=-1;
 static final String HEARD_BUTTON="బుజ్జి ఏం విన్నది?";
 private static final class OfflineTurn {
  final long started=SystemClock.elapsedRealtime();
  long ready=-1,captureStart=-1,captureEnd=-1,decodeEnd=-1,dispatch=-1,feedback=-1;
  String state="Preparing";
  boolean terminal,primed;
  String numeric(){
   return "Offline: "+state+"\nReady "+ms(ready,started)+" · capture "+ms(captureEnd,captureStart)
    +" · decode "+ms(decodeEnd,captureEnd)+" · reply "+ms(feedback,started)
    +" · elapsed "+ms(dispatch,started)+"\nModel prewarmed: "+(primed?"yes":"no");
  }
  private static String ms(long end,long begin){return end<0||begin<0?"—":(end-begin)+" ms";}
 }


 private final java.util.concurrent.ExecutorService messageWorker=java.util.concurrent.Executors.newSingleThreadExecutor();private BundledIndicTrans indicTrans;private FamilyStore family;private ReminderBook reminders;private String callbackNumber;private String callbackName;private final CaregiverLock caregiverLock=new CaregiverLock();private FamilyStore.Member familyPending;private com.google.mlkit.nl.translate.Translator translator;private boolean translationReady;private volatile MiniAi commandMini,smsMini;private volatile String modelSetupState="Checking offline models";private final java.util.concurrent.atomic.AtomicBoolean modelBusy=new java.util.concurrent.atomic.AtomicBoolean(false);private LocalIntentModel localAi;private String aiSuggestion;private String aiDiagnostic="No model prediction yet.";private final MessageSession messages=new MessageSession();private SpokenSender.Request pendingSender;private SpokenSender.Match pendingSenderConfirmation;private List<SpokenSender.Match> pendingSenderChoices=Collections.emptyList();private int senderRetries;private boolean englishNameListen;private int messageRetries;private boolean resumeMessages;private boolean firstListen;private boolean readingMessage;private android.speech.tts.Voice offlineMessageVoice;private android.media.ToneGenerator readyTone;private TextToSpeech tts;private SpeechRecognizer sr;private TextView status;private Button surface;private BujjiMascot mascot;private android.animation.ValueAnimator mascotMotion;private ImageView mascotView;private TextView stateLabel;private boolean ready,initFailed,active,foreground,queued,permissionInFlight;private int generation;private String sharedMessage,pendingTranscript;private List<String> alternatives=Collections.emptyList();private String diagnostic="No contact lookup yet.";private final Handler main=new Handler(Looper.getMainLooper());private final ConversationEngine engine=new ConversationEngine();private final Locale telugu=new Locale("te","IN");
 @Override public void onCreate(Bundle b){super.onCreate(b);offlineSpeech=new OfflineTeluguSpeech(getAssets());useOfflineSpeech=getPreferences(0).getBoolean("offlineSpeechTest",false);indicTrans=new BundledIndicTrans(this);family=new FamilyStore(this);initializeMiniAi();reminders=new ReminderBook(this);reminders.scheduleAll();try{localAi=new LocalIntentModel(this);}catch(Exception ignored){}LinearLayout layout=new LinearLayout(this);layout.setOrientation(1);layout.setBackgroundColor(0xfffff9ec);layout.setPadding(dp(18),dp(12),dp(18),dp(20));layout.setOnClickListener(v->homeTap());
 LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);TextView brand=new TextView(this);brand.setText("బుజ్జి");brand.setTextColor(0xff285d49);brand.setTextSize(27);brand.setTypeface(null,android.graphics.Typeface.BOLD);header.addView(brand,new LinearLayout.LayoutParams(0,dp(56),1));brand.setGravity(Gravity.CENTER_VERTICAL);Button lamp=new Button(this);lamp.setText("🪔");lamp.setTextSize(26);lamp.setContentDescription("Caregiver settings");lamp.setBackground(round(0xffe4efe0,24));lamp.setOnClickListener(v->setup());header.addView(lamp,new LinearLayout.LayoutParams(dp(56),dp(56)));layout.addView(header);
 Switch offlineSwitch=new Switch(this);offlineSwitch.setText("Offline Telugu (test)");offlineSwitch.setChecked(useOfflineSpeech);
 offlineSwitch.setOnCheckedChangeListener((button,enabled)->{stop();useOfflineSpeech=enabled;getPreferences(0).edit().putBoolean("offlineSpeechTest",enabled).apply();if(enabled)offlineSpeech.prewarm();if(!enabled&&ready)tts.setLanguage(telugu);status.setText(enabled?"Offline Telugu ready. Tap and speak after the beep.":"Android speech recognition selected.");});
 layout.addView(offlineSwitch,new LinearLayout.LayoutParams(-1,dp(45)));
 Button heard=new Button(this);heard.setAllCaps(false);heard.setText(HEARD_BUTTON);
 heard.setTextColor(0xff285d49);heard.setTextSize(16);heard.setMinHeight(dp(48));heard.setBackground(round(0xffe4efe0,18));
 heard.setOnClickListener(v->showVoiceTrace());layout.addView(heard,new LinearLayout.LayoutParams(-1,-2));
 LinearLayout panel=new LinearLayout(this);panel.setOrientation(1);panel.setGravity(Gravity.CENTER);panel.setPadding(dp(12),dp(8),dp(12),dp(12));panel.setBackground(round(0xfff2f5e8,28));panel.setOnClickListener(v->homeTap());mascot=new BujjiMascot();mascotView=new ImageView(this);mascotView.setImageDrawable(mascot);mascotView.setScaleType(ImageView.ScaleType.FIT_CENTER);mascotView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);mascotView.setOnClickListener(v->homeTap());panel.addView(mascotView,new LinearLayout.LayoutParams(-1,0,1));stateLabel=new TextView(this);stateLabel.setText("మీకు ఏం సహాయం చేయాలి?");stateLabel.setGravity(Gravity.CENTER);stateLabel.setTextColor(0xff285d49);stateLabel.setTextSize(19);stateLabel.setOnClickListener(v->homeTap());panel.addView(stateLabel,new LinearLayout.LayoutParams(-1,-2));surface=new Button(this);surface.setAllCaps(false);surface.setText("మాట్లాడటానికి నొక్కండి");surface.setTextSize(25);surface.setGravity(Gravity.CENTER);surface.setPadding(dp(12),dp(12),dp(12),dp(12));android.graphics.drawable.Drawable mic=new MicIcon();mic.setBounds(0,0,dp(48),dp(48));surface.setCompoundDrawables(null,mic,null,null);surface.setCompoundDrawablePadding(dp(6));surface.setTextColor(0xffffffff);surface.setBackground(round(0xff285d49,24));surface.setOnClickListener(v->{if(readingMessage){interruptMessage();}else if(active||queued){stop();}else start();});LinearLayout.LayoutParams hero=new LinearLayout.LayoutParams(-1,0,1);hero.topMargin=dp(18);hero.bottomMargin=dp(12);LinearLayout.LayoutParams action=new LinearLayout.LayoutParams(-1,-2);action.topMargin=dp(12);panel.addView(surface,action);layout.addView(panel,hero);
 status=new TextView(this);status.setTextSize(20);status.setTextColor(0xff285d49);status.setPadding(dp(14),dp(18),dp(14),dp(18));status.setBackground(round(0xffe4efe0,20));status.setMinHeight(dp(64));status.setMaxLines(8);status.setEllipsize(android.text.TextUtils.TruncateAt.END);status.setGravity(Gravity.CENTER);status.setText("కాల్ · మెసేజ్ · సహాయం");status.setOnClickListener(v->{if(readingMessage)interruptMessage();else if(active||queued)stop();else start();});layout.addView(status,new LinearLayout.LayoutParams(-1,-2));setContentView(layout);setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);receiveShared(getIntent());restoreTranslation();try{readyTone=new android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC,100);}catch(RuntimeException ignored){}
 tts=new TextToSpeech(this,result->main.post(()->{if(isFinishing()||isDestroyed())return;if(result==TextToSpeech.SUCCESS){ready=tts.setLanguage(telugu)>=TextToSpeech.LANG_AVAILABLE;}initFailed=!ready;if(initFailed&&queued)voicePlaybackFailed();else resumePending();}));}
 boolean granted(String p){return checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED;}
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 android.graphics.drawable.GradientDrawable round(int color,int radius){android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
 void homeTap(){if(readingMessage)interruptMessage();else if(active||queued)stop();else start();}
 void mascotState(String state){if(mascot==null)return;if(mascotMotion!=null)mascotMotion.cancel();mascot.state(state);mascot.phase(0);if(stateLabel!=null)stateLabel.setText(state.equals("listening")?"వింటున్నాను…":state.equals("speaking")?"చెబుతున్నాను…":state.equals("preparing")?"సిద్ధమవుతున్నాను…":"మీకు ఏం సహాయం చేయాలి?");if(!state.equals("idle")){mascotMotion=android.animation.ValueAnimator.ofFloat(0f,1f);mascotMotion.setDuration(state.equals("speaking")?750:1300);mascotMotion.setRepeatCount(android.animation.ValueAnimator.INFINITE);mascotMotion.setRepeatMode(android.animation.ValueAnimator.REVERSE);mascotMotion.addUpdateListener(v->mascot.phase((Float)v.getAnimatedValue()));mascotMotion.start();}}
 void start(){onlineTurn=null;rearmedOnlineTurn=null;mascotState("preparing");queued=true;surface.setText("సిద్ధమవుతున్నాను");status.setText("మైక్ సిద్ధమవుతోంది...");resumePending();}
 void resumePending(){if(!foreground||permissionInFlight)return;
 if(permissionNotice!=null&&(ready||initFailed)){String notice=permissionNotice;permissionNotice=null;if(ready){active=true;sayAndEnd(notice);}else fallbackCue(notice);return;}
 if(pendingTranscript!=null){String raw=pendingTranscript;pendingTranscript=null;if(granted(Manifest.permission.READ_CONTACTS)){active=true;handle(raw);}else{stop();status.setText("Contacts permission required.");}return;}if(!queued)return;if(!granted(Manifest.permission.RECORD_AUDIO)){permissionInFlight=true;requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},1);return;}if(initFailed){voicePlaybackFailed();return;}if(!ready)return;if(useOfflineSpeech&&!selectInstalledTeluguVoice()){voicePlaybackFailed();return;}if(!useOfflineSpeech&&!SpeechRecognizer.isRecognitionAvailable(this)){queued=false;active=true;onlineUnavailable(-1);return;}queued=false;active=true;surface.setText("ఆపడానికి నొక్కండి");if(resumeMessages&&messages.active()){resumeMessages=false;messageRetries=0;if(inboxSessionPermitted())promptMessage(messages.resumePrompt());else{messages.clear();sayAndEnd("మెసేజ్ అనుమతి అందుబాటులో లేదు.");}}else{messages.clear();resumeMessages=false;firstListen=true;firstOnlineRecoveryUsed=false;engine.reset();startVoiceWelcome(this::listen);}}
 void startVoiceWelcome(Runnable beginListening){
  if(!welcomeDue){beginListening.run();return;}
  speak(VOICE_WELCOME,()->{
   // A cancelled or failed intro does not count. Only TTS completion reaches here.
   welcomeDue=false;
   afterVoiceSpeech(beginListening);
  });
 }
 void afterVoiceSpeech(Runnable action){
  int token=generation;
  main.postDelayed(()->{if(active&&foreground&&generation==token)action.run();},useOfflineSpeech?185:450);
 }
 void clearRecognizer(){if(offlineTurn!=null&&!offlineTurn.terminal){offlineTurn.state="Cancelled";offlineTurn.terminal=true;offlineTurn.dispatch=SystemClock.elapsedRealtime();}if(offlineSpeech!=null)offlineSpeech.cancel();if(readyTone!=null)readyTone.stopTone();if(sr!=null){sr.cancel();sr.destroy();sr=null;}}
 void stop(){aiSuggestion=null;resumeMessages=false;messageRetries=0;messages.clear();halt();}
 void halt(){clearSenderLookup();callbackNumber=null;callbackName=null;familyPending=null;mascotState("idle");readingMessage=false;aiSuggestion=null;generation++;active=false;queued=false;pendingTranscript=null;clearRecognizer();engine.reset();if(tts!=null)tts.stop();restoreVoice();surface.setText("మాట్లాడటానికి నొక్కండి");status.setText("నొక్కి మాట్లాడండి");}
 void sayAndEnd(String notice){speak(notice,()->{stop();status.setText(notice);});}
 void fallbackCue(String notice){
  status.setText(notice);
  if(readyTone!=null)readyTone.startTone(android.media.ToneGenerator.TONE_PROP_NACK,300);
  surface.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
 }
 void voicePlaybackFailed(){stop();fallbackCue(VOICE_FAILURE);}
 void onlineUnavailable(int code){
  failedTrace(MIC_SERVICE_FAILURE+(code<0?"":" ("+code+")"));
  if(messages.active())speak(MIC_SERVICE_FAILURE,this::pauseMessages);
  else sayAndEnd(MIC_SERVICE_FAILURE);
 }
 void requestFeaturePermission(String rationale,String permission,int code){
  speak(rationale,()->{stop();permissionInFlight=true;requestPermissions(new String[]{permission},code);});
 }
 void speak(String text,Runnable after){if(!active||!foreground)return;mascotState("speaking");int token=++generation;clearRecognizer();status.setText(text);String id="b"+token;tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){public void onStart(String x){long t=SystemClock.elapsedRealtime();main.post(()->{if(generation==token&&id.equals(x)&&offlineTurn!=null&&offlineTurn.decodeEnd>=0&&offlineTurn.feedback<0)offlineTurn.feedback=t;});}public void onDone(String x){main.post(()->{if(active&&foreground&&generation==token&&id.equals(x)){generation++;after.run();}});}public void onError(String x){main.post(()->{if(generation==token&&active)voicePlaybackFailed();});}});if(tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,id)==TextToSpeech.ERROR){voicePlaybackFailed();return;}main.postDelayed(()->{if(active&&generation==token)voicePlaybackFailed();},Math.max(15000,Math.min(180000,text.length()*200L)));}
 void respond(ConversationEngine.Reply reply){switch(reply.effect){case CALL:if(!granted(Manifest.permission.CALL_PHONE)){requestFeaturePermission("కాల్ చేయడానికి ఫోన్ అనుమతి ఇవ్వండి. ఇచ్చిన తర్వాత ఎవరికి కాల్ చేయాలో మళ్ళీ చెప్పండి.",Manifest.permission.CALL_PHONE,3);break;}speak(reply.text,()->placeCall(reply.number));break;case END:speak(reply.text,this::stop);break;default:promptMessage(reply.text);}}
 void placeCall(String number){
 if(!active||!foreground)return;
 if(number==null||!number.matches("\\+?[0-9]{3,15}")){speak("ఫోన్ చేయలేకపోయాను.",this::stop);return;}
 if(android.telephony.PhoneNumberUtils.isEmergencyNumber(number)){speak("అత్యవసర నంబర్ కోసం ఫోన్ యాప్ ఉపయోగించండి.",this::stop);return;}
  if(!granted(Manifest.permission.CALL_PHONE)){requestFeaturePermission("కాల్ చేయడానికి ఫోన్ అనుమతి ఇవ్వండి. ఇచ్చిన తర్వాత ఎవరికి కాల్ చేయాలో మళ్ళీ చెప్పండి.",Manifest.permission.CALL_PHONE,3);return;}
 stop();
 try{startActivity(new Intent(Intent.ACTION_CALL,Uri.fromParts("tel",number,null)));}
 catch(Exception e){active=true;speak("ఫోన్ చేయలేకపోయాను. ఫోన్ సేవలు, అనుమతులు తనిఖీ చేయండి.",this::stop);}
 }
 boolean selectInstalledTeluguVoice(){
  Set<android.speech.tts.Voice> voices=tts.getVoices();
  if(voices!=null)for(android.speech.tts.Voice voice:voices)if("te".equals(voice.getLocale().getLanguage())&&!voice.isNetworkConnectionRequired()&&(voice.getFeatures()==null||!voice.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))&&tts.setVoice(voice)==TextToSpeech.SUCCESS)return true;
  return false;
 }
 boolean currentOfflineTurn(int token){return useOfflineSpeech&&active&&foreground&&generation==token;}
 void listenOffline(){
  int token=++generation;clearRecognizer();mascotState("preparing");status.setText("Offline Telugu సిద్ధమవుతోంది...");
  OfflineTurn turn=new OfflineTurn();offlineTurn=turn;
  offlineSpeech.listen(new OfflineTeluguSpeech.Listener(){
   public void ready(){long t=SystemClock.elapsedRealtime();boolean primed=offlineSpeech.isFirstDecodePrimed();main.post(()->{if(!currentOfflineTurn(token)||turn.ready>=0)return;turn.ready=t;turn.primed=primed;turn.state="Ready";signalMicReady(token);});}
   public void capturing(){long t=SystemClock.elapsedRealtime();main.post(()->{if(currentOfflineTurn(token)){turn.captureStart=t;turn.state="Listening";}});}
   public void captureEnded(){long t=SystemClock.elapsedRealtime();main.post(()->{if(currentOfflineTurn(token)){turn.captureEnd=t;turn.state="Capture ended";}});}
   public void decoding(){main.post(()->{if(currentOfflineTurn(token)){turn.state="Decoding";mascotState("preparing");status.setText("అర్థం చేసుకుంటున్నాను...");}});}
   public void result(String text){long t=SystemClock.elapsedRealtime();main.post(()->{if(!currentOfflineTurn(token))return;turn.state=text.isEmpty()?"No speech":"Recognized";turn.terminal=true;turn.dispatch=SystemClock.elapsedRealtime();if(!text.isEmpty()){turn.decodeEnd=t;lastRecognizedOfflineTurn=turn;}alternatives=Collections.emptyList();if(text.isEmpty()){failedTrace("మాట స్పష్టంగా వినిపించలేదు.");if(engine.awaitingCallFollowUp()){retryVoice();return;}sayAndEnd("స్పష్టంగా వినిపించలేదు. మళ్ళీ నొక్కి బీప్ తర్వాత మాట్లాడండి.");return;}firstListen=false;handle(text);});}
   public void busy(){main.post(()->endOfflineTurn(token,turn,"Previous decode busy","Previous offline recognition is still finishing. Try again shortly."));}
   public void failure(){main.post(()->endOfflineTurn(token,turn,"Failed","Offline speech unavailable. Check microphone permission or switch off Offline Telugu."));}
  });
  main.postDelayed(()->endOfflineTurn(token,turn,"Timed out during "+turn.state,"Offline recognition timed out. Try a shorter command or switch off Offline Telugu."),12000);
 }
 void endOfflineTurn(int token,OfflineTurn turn,String reason,String message){
  if(!currentOfflineTurn(token)||turn.terminal)return;
  turn.state=reason;turn.terminal=true;turn.dispatch=SystemClock.elapsedRealtime();
  failedTrace(message);stop();status.setText(message);
 }
 // Run only from recognizer readiness callbacks, never from tap or TTS start.
 // Some online providers emit their own sound; this app emits only one cue per listen.
 boolean signalMicReady(int token){
  if(!active||!foreground||generation!=token||readyCueGeneration==token)return false;
  readyCueGeneration=token;
  mascotState("listening");
  status.setText("నేను వింటున్నాను. ఇప్పుడు మాట్లాడండి.");
  if(readyTone!=null)readyTone.startTone(android.media.ToneGenerator.TONE_PROP_ACK,useOfflineSpeech?140:80);
  surface.performHapticFeedback(Build.VERSION.SDK_INT>=30?HapticFeedbackConstants.CONFIRM:HapticFeedbackConstants.LONG_PRESS);
  return true;
 }
 void failedTrace(String detail){traceMiss=(useOfflineSpeech?"Offline Telugu":"Online · "+SpokenSender.recognitionLocale(englishNameListen))+"\n"+detail;}
 void recordTrace(String raw,IntentParser.Intent in){
  traceMode=useOfflineSpeech?"Offline Telugu":"Online · "+SpokenSender.recognitionLocale(englishNameListen);
  traceHeard=raw==null?"":raw.trim();if(traceHeard.length()>240)traceHeard=traceHeard.substring(0,240);
  traceDetail="";traceMiss="";
  switch(in.kind){
   case CALL:traceAction=in.query.isEmpty()?"కాల్ · పేరు అడగాలి":"కాల్ · పేరు: "+in.query;break;
   case READ_SENDER:traceAction="పేరు ఆధారంగా మెసేజ్";break;
   case READ:case CHECK_MESSAGES:traceAction="మెసేజ్‌లు";break;
   case NO:case STOP:traceAction="వద్దు / ఆపు";break;
   case YES:traceAction="అవును";break;
   case REPEAT:traceAction="మళ్ళీ చెప్పాలి";break;
   case NEXT_MESSAGE:case PREVIOUS_MESSAGE:traceAction="మరో మెసేజ్";break;
   default:traceAction="స్పష్టమైన కమాండ్ దొరకలేదు";
  }
 }
 void showVoiceTrace(){
  // Do not leave the mic active while TalkBack is reading this screen.
  if(active||queued)stop();
  ScrollView scroll=new ScrollView(this);LinearLayout rows=new LinearLayout(this);
  rows.setOrientation(LinearLayout.VERTICAL);rows.setPadding(dp(22),dp(6),dp(22),dp(8));scroll.addView(rows);
  if(!traceMiss.isEmpty())traceRow(rows,"చివరి ప్రయత్నం",traceMiss);
  else traceRow(rows,"చివరి ప్రయత్నం",traceMode.isEmpty()?"ఇంకా ఏమీ వినలేదు.":traceMode);
  if(!traceHeard.isEmpty()){
   traceRow(rows,traceMiss.isEmpty()?"విన్న మాట":"అంతకు ముందు విన్న మాట",traceHeard);
   traceRow(rows,"అర్థం చేసుకున్నది",traceAction);
   if(!traceDetail.isEmpty())traceRow(rows,"ఫలితం",traceDetail);
  }
  traceRow(rows,"గోప్యత","మైక్ సమయాలు ఈసారి ప్రయత్నానికి మాత్రమే. మెసేజ్ టెక్స్ట్ చూపించదు.");
  AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle(HEARD_BUTTON).setView(scroll).setPositiveButton("మూసివేయి",null);
  if(rearmedOnlineTurn!=null)traceRow(rows,"మొదటి ప్రయత్నం మైక్ సమయం",rearmedOnlineTurn.timing());
  if(onlineTurn!=null&&onlineTurn!=rearmedOnlineTurn)traceRow(rows,"మైక్ సమయం",onlineTurn.timing());
  if(!traceMode.isEmpty()||!traceMiss.isEmpty()||onlineTurn!=null||rearmedOnlineTurn!=null)b.setNeutralButton("తొలగించు",(d,w)->{traceMode="";traceHeard="";traceAction="";traceDetail="";traceMiss="";onlineTurn=null;rearmedOnlineTurn=null;});
  b.show();
 }
 void traceRow(LinearLayout rows,String label,String value){
  TextView title=new TextView(this);title.setText(label);title.setTextSize(17);title.setPadding(0,dp(10),0,dp(3));title.setTypeface(null,android.graphics.Typeface.BOLD);
  if(Build.VERSION.SDK_INT>=28)title.setAccessibilityHeading(true);
  rows.addView(title);TextView text=new TextView(this);text.setText(value);text.setTextSize(19);rows.addView(text);
 }
 void onlineMiss(boolean first,boolean signalled){
  failedTrace(signalled?"మైక్ సిద్ధమైంది, కానీ మాట స్పష్టంగా వినిపించలేదు.":"మైక్ సిద్ధం కాలేదు.");
  if(!first){retryVoice();return;}
  firstListen=false;
  // The provider already closed its mic. Don't immediately launch a second beep.
  String notice=signalled?"స్పష్టంగా వినిపించలేదు. మళ్ళీ నొక్కి బీప్ తర్వాత మాట్లాడండి.":"మైక్ సిద్ధం కాలేదు. మళ్ళీ నొక్కండి.";
  speak(notice,()->{stop();status.setText(notice);});
 }
 void onlineReady(int token,OnlineTurn turn){
  if(!active||!foreground||generation!=token||turn.ready>=0)return;
  turn.ready=SystemClock.elapsedRealtime();
  // Let a recognizer that immediately closes settle before telling the user to speak.
  main.postDelayed(()->{
   if(turn.shouldWaitForCue()&&signalMicReady(token))turn.cue=SystemClock.elapsedRealtime();
  },ONLINE_CUE_GUARD_MS);
  main.postDelayed(()->{if(active&&generation==token){turn.outcome="watchdog";onlineMiss(firstListen,true);}},20000);
 }
 void onlineDrop(int token,OnlineTurn turn,Runnable rearm){
  if(!active||!foreground||generation!=token)return;
  String reason=firstListen&&!firstOnlineRecoveryUsed?turn.recoveryReason(SystemClock.elapsedRealtime()):"";
  if(!reason.isEmpty()){
   firstOnlineRecoveryUsed=true;turn.rearmReason=reason;rearmedOnlineTurn=turn;
   int next=++generation;clearRecognizer();mascotState("preparing");status.setText("మైక్ మళ్ళీ సిద్ధమవుతోంది...");
   main.postDelayed(()->{if(active&&foreground&&generation==next)rearm.run();},ONLINE_REARM_MS);
   return;
  }
  onlineMiss(firstListen,turn.ready>=0);
 }
 void listen(){if(!active||!foreground)return;if(useOfflineSpeech){listenOffline();return;}mascotState("preparing");int token=++generation;clearRecognizer();status.setText("మైక్ సిద్ధమవుతోంది...");try{sr=SpeechRecognizer.createSpeechRecognizer(this);OnlineTurn turn=new OnlineTurn(SystemClock.elapsedRealtime());onlineTurn=turn;var listener=new RecognitionListener(){public void onReadyForSpeech(Bundle b){onlineReady(token,turn);}public void onBeginningOfSpeech(){if(active&&generation==token&&turn.speech<0){turn.speech=SystemClock.elapsedRealtime();mascotState("listening");}}public void onRmsChanged(float f){}public void onBufferReceived(byte[] b){}public void onEndOfSpeech(){if(generation==token){turn.end=SystemClock.elapsedRealtime();mascotState("preparing");status.setText("అర్థం చేసుకుంటున్నాను...");}}public void onPartialResults(Bundle b){}public void onEvent(int i,Bundle b){}public void onError(int e){if(generation!=token||!active)return;turn.result=SystemClock.elapsedRealtime();turn.outcome="error "+e;if(e==SpeechRecognizer.ERROR_NO_MATCH||e==SpeechRecognizer.ERROR_SPEECH_TIMEOUT){onlineDrop(token,turn,MainActivity.this::listen);}else onlineUnavailable(e);}public void onResults(Bundle b){if(generation!=token||!active)return;turn.result=SystemClock.elapsedRealtime();turn.outcome="result";ArrayList<String>a=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);if(a==null||a.isEmpty()||a.get(0)==null||a.get(0).trim().isEmpty()){onlineDrop(token,turn,MainActivity.this::listen);return;}firstListen=false;alternatives=new ArrayList<>(a);if((engine.state==ConversationEngine.State.CONFIRM||messages.active())&&IntentParser.parse(a.get(0)).kind==IntentParser.Kind.YES){for(String alt:a){IntentParser.Kind k=IntentParser.parse(alt).kind;if(k==IntentParser.Kind.NO||k==IntentParser.Kind.STOP){alternatives=Collections.emptyList();retryVoice();return;}}}handle(a.get(0));}};sr.setRecognitionListener(listener);Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,SpokenSender.recognitionLocale(englishNameListen));i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,5);sr.startListening(i);main.postDelayed(()->{if(active&&generation==token&&turn.ready<0){turn.outcome="never ready";onlineMiss(firstListen,false);}},12000);}catch(Exception e){if(onlineTurn!=null)onlineTurn.outcome="startup failed";onlineUnavailable(-1);}}
 void handle(String raw){IntentParser.Intent intent=IntentParser.parse(raw);recordTrace(raw,intent);
 if(intent.kind==IntentParser.Kind.SEND_UNSUPPORTED||intent.kind==IntentParser.Kind.MESSAGE_CALLBACK_UNSUPPORTED){
  callbackNumber=null;callbackName=null;familyPending=null;aiSuggestion=null;clearSenderLookup();engine.reset();
  if(intent.kind==IntentParser.Kind.SEND_UNSUPPORTED){
   traceAction="మెసేజ్ పంపడం అందుబాటులో లేదు.";
   if(messages.active()&&inboxSessionPermitted())promptMessage(traceAction+" "+messages.resumePrompt());
   else sayAndEnd(traceAction);
  }else{
   traceAction="మెసేజ్ నుంచి నేరుగా కాల్ చేయలేదు.";
   messages.clear();alternatives=Collections.emptyList();
   promptMessage(traceAction+" "+engine.accept("call",Collections.emptyList(),null).text);
  }
  return;
 }
 if((intent.kind==IntentParser.Kind.NO||intent.kind==IntentParser.Kind.STOP)
     &&(engine.callInProgress()||engine.awaitingCallFollowUp()||callbackNumber!=null||familyPending!=null)){
  clearSenderLookup();callbackNumber=null;callbackName=null;familyPending=null;aiSuggestion=null;
  messages.clear();resumeMessages=false;messageRetries=0;alternatives=Collections.emptyList();firstListen=false;
  restoreVoice();
  if(intent.kind==IntentParser.Kind.STOP||engine.awaitingCallFollowUp()){
   engine.reset();respond(engine.accept(raw,Collections.emptyList(),null));
  }else respond(engine.cancelCall());
  return;
 }if(IntentParser.callNeedsName(intent,alternatives)){
 clearSenderLookup();callbackNumber=null;callbackName=null;familyPending=null;aiSuggestion=null;
 messages.clear();resumeMessages=false;messageRetries=0;alternatives=Collections.emptyList();
 traceAction="కాల్ · ఎవరికి కాల్ చేయాలో అడిగింది";respond(engine.accept("call",Collections.emptyList(),null));return;
 }if(handleSpokenSender(raw,intent))return;if(handleReminder(raw))return;if(handleHistory(raw))return;if(handleHelp(raw,intent))return;if(handleFamily(raw,intent))return;if(tryLocalAi(raw,intent))return;
 // A new explicit call leaves playback and uses the usual contact confirmation.
 if(messages.active()&&intent.kind==IntentParser.Kind.CALL){messages.clear();resumeMessages=false;messageRetries=0;}
 if(handleMessages(intent))return;if(messages.active()){retryVoice();return;}boolean needsContacts=(intent.kind==IntentParser.Kind.CALL&&!intent.query.isEmpty())||(engine.state==ConversationEngine.State.CONTACT&&intent.kind==IntentParser.Kind.UNKNOWN);if(needsContacts&&!granted(Manifest.permission.READ_CONTACTS)){generation++;clearRecognizer();pendingTranscript=raw;permissionInFlight=true;requestPermissions(new String[]{Manifest.permission.READ_CONTACTS},2);return;}List<ContactMatcher.Entry> contacts=Collections.emptyList();if(needsContacts&&granted(Manifest.permission.READ_CONTACTS)){try{contacts=new ContactRepository(this,getPreferences(0)).load();}catch(Exception e){speak("కాంటాక్ట్స్ చదవలేకపోయాను.",this::stop);return;}}if(needsContacts){String query=intent.kind==IntentParser.Kind.CALL?intent.query:raw;List<ContactMatcher.Entry> matched=ContactMatcher.find(query,contacts);String chosen=raw;boolean conflict=false;Set<String> ids=new HashSet<>();for(ContactMatcher.Entry e:matched)ids.add(e.id+":"+e.number);
 for(String alt:alternatives){IntentParser.Intent ai=IntentParser.parse(alt);String aq=ai.kind==IntentParser.Kind.CALL?ai.query:(engine.state==ConversationEngine.State.CONTACT&&ai.kind==IntentParser.Kind.UNKNOWN?alt:"");if(aq.isEmpty())continue;List<ContactMatcher.Entry> m=ContactMatcher.find(aq,contacts);if(m.isEmpty())continue;Set<String> other=new HashSet<>();for(ContactMatcher.Entry e:m)other.add(e.id+":"+e.number);if(matched.isEmpty()){chosen=alt;matched=m;ids=other;}else if(!ids.equals(other)){conflict=true;}}
 StringBuilder d=new StringBuilder("Phone contact rows: "+contacts.size()+"\nRecognized: "+raw+"\nAlternatives: "+alternatives+"\nQuery: "+query+"\nLatin: "+ContactMatcher.latin(query)+"\nChosen transcript: "+chosen+"\nMatches: ");for(ContactMatcher.Entry e:matched)d.append(e.name).append("; ");diagnostic=d+"\nConflicting alternatives: "+conflict;alternatives=Collections.emptyList();if(conflict){retryVoice();return;}raw=chosen;}alternatives=Collections.emptyList();respond(engine.accept(raw,contacts,sharedMessage));}
 @Override public void onRequestPermissionsResult(int req,String[] p,int[] result){super.onRequestPermissionsResult(req,p,result);if(req==86||req==87){status.setText(result.length>0&&result[0]==PackageManager.PERMISSION_GRANTED?"History permission granted.":"History permission unavailable; notifications only.");return;}if(req==85){if(result.length>0&&result[0]==PackageManager.PERMISSION_GRANTED)reminders.scheduleAll();return;}permissionInFlight=false;boolean allowed=result.length>0&&result[0]==PackageManager.PERMISSION_GRANTED;
 if(req==3||req==89||!allowed){
  stop();
  permissionNotice=req==89?(allowed?"ఎస్ ఎం ఎస్ అనుమతి వచ్చింది. మెసేజ్ చదవమని మళ్ళీ చెప్పడానికి నొక్కండి.":"ఎస్ ఎం ఎస్ అనుమతి ఇవ్వలేదు. మళ్ళీ ప్రయత్నించడానికి నొక్కండి."):req==3?(allowed?"ఫోన్ అనుమతి వచ్చింది. ఎవరికి కాల్ చేయాలో మళ్ళీ చెప్పడానికి నొక్కండి.":"ఫోన్ అనుమతి ఇవ్వలేదు. మెసేజ్‌లు మాత్రం చదవగలను. మళ్ళీ నొక్కండి."):req==2?"కాంటాక్ట్స్ అనుమతి ఇవ్వలేదు. పేరు చూడలేను. మళ్ళీ నొక్కండి.":"మాట వినడానికి మైక్ అనుమతి కావాలి. మళ్ళీ నొక్కండి లేదా ఫోన్ సెట్టింగ్స్ చూడండి.";
 }
 resumePending();}
 void receiveShared(Intent i){if(i!=null&&Intent.ACTION_SEND.equals(i.getAction())&&"text/plain".equals(i.getType())){CharSequence s=i.getCharSequenceExtra(Intent.EXTRA_TEXT);if(s!=null){sharedMessage=s.toString();status.setText("Message received. Tap anywhere to read.");}}}
 @Override protected void onNewIntent(Intent i){super.onNewIntent(i);stop();setIntent(i);receiveShared(i);}
 void setup(){stop();caregiverLock.unlock(this,this::settingsMenu);}void settingsMenu(){new AlertDialog.Builder(this).setTitle("Caregiver settings").setItems(new String[]{"Enable contacts","Load demo message","Add relationship alias","Text-to-speech settings","Enable direct calling","Contact diagnostics","Test listening beep","Message Settings (SMS / WhatsApp)","Local AI diagnostics","Telugu translation test","Family & Relationships","Caregiver PIN","Emergency family contact","Missed call settings","Reminders & medicine alerts"},(d,w)->{if(w==14)reminders.show(this);if(w==11)caregiverLock.configure(this);if(w==12)helpSettings();if(w==13)missedSettings();if(w==10)new FamilySettings(this,family).show();if(w==0){permissionInFlight=true;requestPermissions(new String[]{Manifest.permission.READ_CONTACTS},2);}if(w==1){sharedMessage="అమ్మా, నేను సాయంత్రం ఆరు గంటలకు ఇంటికి వస్తాను.";status.setText("Demo message ready.");}if(w==2)alias();if(w==5)diagnostics();if(w==6)testReadyTone();if(w==7)messageSetup();if(w==8)aiDiagnostics();if(w==9)translationTest();if(w==4){permissionInFlight=true;requestPermissions(new String[]{Manifest.permission.CALL_PHONE},3);}if(w==3)try{startActivity(new Intent("com.android.settings.TTS_SETTINGS"));}catch(Exception e){status.setText("Open system text-to-speech settings");}}).show();}
 void missedSettings(){android.content.SharedPreferences p=getSharedPreferences("help_settings",MODE_PRIVATE);Switch sw=new Switch(this);sw.setText("Read visible missed call notifications");sw.setChecked(p.getBoolean("missed",false));sw.setOnCheckedChangeListener((v,b)->p.edit().putBoolean("missed",b).apply());new AlertDialog.Builder(this).setTitle("Missed calls").setView(sw).setMessage("Allow call history for direct queries; notifications remain optional.").setNegativeButton("Allow call history",(d,w)->requestPermissions(new String[]{"android.permission.READ_CALL_LOG"},87)).setNeutralButton("Notification access",(d,w)->{try{startActivity(new Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));}catch(Exception e){}}).setPositiveButton("Close",null).show();}
 void helpSettings(){List<FamilyStore.Member> members=family.list();String[] labels=new String[members.size()+1];labels[0]="None";for(int i=0;i<members.size();i++)labels[i+1]=members.get(i).relation+" · "+members.get(i).name;new AlertDialog.Builder(this).setTitle("Choose emergency family contact").setItems(labels,(d,w)->{getSharedPreferences("help_settings",MODE_PRIVATE).edit().putString("help_id",w==0?"":members.get(w-1).id).apply();}).show();}
 List<MessageSession.Item> identifySmsContacts(List<MessageSession.Item> rows){Map<String,String> names=new HashMap<>();try{if(granted(Manifest.permission.READ_CONTACTS)){for(ContactMatcher.Entry e:new ContactRepository(this,getPreferences(0)).load()){String n=contactKey(e.number);if(n!=null)names.putIfAbsent(n,e.name);}}}catch(Exception ignored){}List<MessageSession.Item> out=new ArrayList<>();for(MessageSession.Item x:rows){String n="sms".equals(x.source)?contactKey(x.sender):null;String name=n==null?null:names.get(n);out.add(name!=null?new MessageSession.Item(x.source,name,x.body,x.time,x.group,true):x);}return out;}
 static String contactKey(String s){if(s==null||!s.matches("[+0-9 ()-]+"))return null;String n=android.telephony.PhoneNumberUtils.normalizeNumber(s);if(!n.matches("\\+?[0-9]{7,15}"))return null;return n.replaceFirst("^\\+?91(?=[0-9]{10}$)","");}
 void clearSenderLookup(){pendingSender=null;pendingSenderConfirmation=null;pendingSenderChoices=Collections.emptyList();senderRetries=0;englishNameListen=false;}
 void askEnglishSenderName(){
  if(useOfflineSpeech){pendingSenderConfirmation=null;englishNameListen=false;promptMessage("పూర్తి పేరు మళ్ళీ చెప్పండి. ఆప్షన్లు ఉంటే నంబర్ చెప్పండి.");return;}
  pendingSenderConfirmation=null;englishNameListen=true;
  promptMessage("నా మాట పూర్తయ్యాక కాంటాక్ట్స్‌లో ఉన్న ఇంగ్లీష్ పేరు మాత్రమే చెప్పండి.");
 }
 void askSenderAgain(){
  pendingSenderConfirmation=null;
  boolean lastWasEnglish=englishNameListen;englishNameListen=false;
  if(++senderRetries>=3){speak("ఆ పేరు స్పష్టంగా దొరకలేదు. మళ్ళీ నొక్కి పూర్తి పేరు చెప్పండి.",this::stop);return;}
  if(!pendingSenderChoices.isEmpty()){promptSenderChoices();return;}
  if(!useOfflineSpeech&&!lastWasEnglish){askEnglishSenderName();return;}
  promptMessage("పేరు స్పష్టంగా దొరకలేదు. కాంటాక్ట్స్‌లో ఉన్న పూర్తి పేరు చెప్పండి.");
 }
 void promptSenderChoices(){
  englishNameListen=false;
  StringBuilder prompt=new StringBuilder("ఎవరి మెసేజ్ కావాలి? ");
  String[] ord={"మొదటిది","రెండోది","మూడోది"};
  for(int i=0;i<Math.min(pendingSenderChoices.size(),SpokenSender.MAX_CHOICES);i++){
   ContactMatcher.Entry c=pendingSenderChoices.get(i).contact;boolean same=false;
   for(SpokenSender.Match m:pendingSenderChoices)if(m.contact!=c&&SpokenSender.sameName(c.name,m.contact.name)){same=true;break;}
   prompt.append(ord[i]).append(": ").append(same?c.spokenLabel():c.name).append(". ");
  }
  if(pendingSenderChoices.size()>SpokenSender.MAX_CHOICES)prompt.append("ఇంకా పేర్లు ఉన్నాయి. ఇక్కడ లేకపోతే పూర్తి పేరు చెప్పండి.");
  else prompt.append("పేరు లేదా ఆప్షన్ నంబర్ చెప్పండి.");
  if(!useOfflineSpeech)prompt.append("పేరు ఇంగ్లీషులో చెప్పాలంటే, ఇంగ్లీష్ అనండి.");
  promptMessage(prompt.toString());
 }
 boolean handleSpokenSender(String raw,IntentParser.Intent in){
 if(engine.state!=ConversationEngine.State.COMMAND||familyPending!=null||callbackNumber!=null||aiSuggestion!=null)return false;
 List<SpokenSender.Request> requests=SpokenSender.requests(raw,alternatives);
 SpokenSender.Request current=pendingSender;
 List<String> names=new ArrayList<>();
 if(current!=null){
  if(!englishNameListen&&SpokenSender.englishNameRequest(raw)){askEnglishSenderName();return true;}
  if(in.kind==IntentParser.Kind.STOP||in.kind==IntentParser.Kind.NO){stop();return true;}
  if(!pendingSenderChoices.isEmpty()){
   int choice=SpokenSender.ordinal(raw);
   if(choice>0){
    for(String alt:alternatives){
     IntentParser.Kind k=IntentParser.parse(alt).kind;if(k==IntentParser.Kind.NO||k==IntentParser.Kind.STOP){stop();return true;}
     int other=SpokenSender.ordinal(alt);if(other>0&&other!=choice){askSenderAgain();return true;}
    }
    if(choice>Math.min(SpokenSender.MAX_CHOICES,pendingSenderChoices.size())){askSenderAgain();return true;}
    ContactMatcher.Entry c=pendingSenderChoices.get(choice-1).contact;clearSenderLookup();
    return readHistory(current.query,c.number,c.name,current.readNow);
   }
  }
  if(in.kind==IntentParser.Kind.YES&&pendingSenderConfirmation!=null){
   for(String alt:alternatives){IntentParser.Kind k=IntentParser.parse(alt).kind;if(k==IntentParser.Kind.NO||k==IntentParser.Kind.STOP){stop();return true;}}
   ContactMatcher.Entry c=pendingSenderConfirmation.contact;clearSenderLookup();
   return readHistory(current.query,c.number,c.name,current.readNow);
  }
  if(in.kind==IntentParser.Kind.CALL){clearSenderLookup();return false;}
  if(in.kind==IntentParser.Kind.UNKNOWN){
   names.add(raw);
   for(String alt:alternatives)if(IntentParser.parse(alt).kind==IntentParser.Kind.UNKNOWN)names.add(alt);
  }
 }else{
  if(requests.isEmpty())return false;
  current=requests.get(0);
 }
 traceAction=(current.query.whatsapp?"WhatsApp":"SMS")+" · పేరు: "+current.query.person;
 for(SpokenSender.Request req:requests)if(req.query.whatsapp==current.query.whatsapp)names.add(req.query.person);
 messages.clear();
 diagnostic="Sender voice locale: "+(useOfflineSpeech?"Offline Telugu":SpokenSender.recognitionLocale(englishNameListen))+"\nRecognized: "+raw+"\nAlternatives: "+alternatives;
 try{
  List<ContactMatcher.Entry> contacts=new ArrayList<>();
  if(granted(Manifest.permission.READ_CONTACTS))contacts.addAll(new ContactRepository(this,getPreferences(0)).load());
  for(String name:names){
   List<FamilyStore.Member> familyHits=family.match(name);
   if(RelationshipMeaning.wifeNickname(name)){
    Set<String> ids=new HashSet<>();for(FamilyStore.Member m:familyHits)ids.add(m.id);
    for(FamilyStore.Member m:family.match("wife"))if(ids.add(m.id))familyHits.add(m);
   }
   for(FamilyStore.Member member:familyHits)contacts.add(new ContactMatcher.Entry("family",member.name,member.number,"",Collections.singletonList(name)));
  }
  List<SpokenSender.Match> matches=SpokenSender.find(names,contacts,SpokenSender.isNamedRequest(raw)||pendingSender!=null&&in.kind==IntentParser.Kind.UNKNOWN);
  if(matches.size()==1){
   SpokenSender.Match match=matches.get(0);
   traceDetail=match.needsConfirmation?"పేరు దొరికింది. నిర్ధారణ అడిగింది.":"పేరు దొరికింది.";
   if(match.needsConfirmation){pendingSender=current;pendingSenderConfirmation=match;pendingSenderChoices=Collections.emptyList();englishNameListen=false;promptMessage(match.contact.name+" నుంచి వచ్చిన మెసేజ్ కావాలా?");return true;}
   clearSenderLookup();return readHistory(current.query,match.contact.number,match.contact.name,current.readNow);
  }
  if(contacts.isEmpty()&&!granted(Manifest.permission.READ_CONTACTS)){requestFeaturePermission("పేరు వెతకడానికి కాంటాక్ట్స్ అనుమతి ఇవ్వండి. తర్వాత పేరు మళ్ళీ చెప్పండి.",Manifest.permission.READ_CONTACTS,2);return true;}
  pendingSender=current;pendingSenderConfirmation=null;
  traceDetail=matches.isEmpty()?"సరిపడే పేరు దొరకలేదు.":"ఒకటి కంటే ఎక్కువ పేర్లు దొరికాయి.";
  if(matches.size()>1&&senderRetries<2){pendingSenderChoices=matches;senderRetries++;promptSenderChoices();}
  else if(matches.isEmpty()&&RelationshipMeaning.wifeNickname(names.isEmpty()?current.query.person:names.get(0))){
   pendingSenderChoices=Collections.emptyList();
   if(++senderRetries>=3)speak("సరిపడే పేరు దొరకలేదు. ఫ్యామిలీ సెట్టింగ్స్ లో పేరు జోడించండి.",this::stop);
   else {englishNameListen=!useOfflineSpeech;promptMessage("ఆ పేరుతో కాంటాక్ట్ దొరకలేదు. సేవ్ చేసిన పూర్తి పేరు చెప్పండి.");}
  }else askSenderAgain();
 }catch(Exception e){clearSenderLookup();traceDetail="కాంటాక్ట్స్ చదవలేకపోయాను.";speak("కాంటాక్ట్స్ చదవలేకపోయాను.",this::stop);}
 return true;
 }
 boolean handleHistory(String raw){
 if(engine.state!=ConversationEngine.State.COMMAND||familyPending!=null||callbackNumber!=null||aiSuggestion!=null)return false;
 HistoryQuery q=HistoryQuery.parse(raw);if(q==null)return false;
 String number=null,label=q.person;try{
 if(!q.person.isEmpty()){List<FamilyStore.Member> members=family.match(q.person);if(members.size()==1){number=members.get(0).number;label=RelationshipMeaning.spoken(members.get(0).relation);}else if(members.size()>1){promptMessage("ఏ వ్యక్తి గురించి అడుగుతున్నారు? పేరు చెప్పండి.");return true;}else if(granted(Manifest.permission.READ_CONTACTS)){List<ContactMatcher.Entry> m=ContactMatcher.find(q.person,new ContactRepository(this,getPreferences(0)).load());if(m.size()==1&&ContactMatcher.score(q.person,m.get(0).name)>=85){number=m.get(0).number;label=m.get(0).name;}}if(number==null){speak("ఆ వ్యక్తి పేరు స్పష్టంగా దొరకలేదు. కుటుంబ సభ్యుల సెట్టింగ్స్ చూడండి.",this::stop);return true;}}
 return readHistory(q,number,label,false);
 }catch(Exception e){speak("ఫోన్ హిస్టరీ చదవలేకపోయాను. అనుమతులు తనిఖీ చేయండి.",this::stop);return true;}
 }
 boolean readHistory(HistoryQuery q,String number,String label,boolean readNow){
 try{
 Calendar cal=Calendar.getInstance();cal.set(Calendar.HOUR_OF_DAY,0);cal.set(Calendar.MINUTE,0);cal.set(Calendar.SECOND,0);cal.set(Calendar.MILLISECOND,0);
 if(q.day.equals("yesterday")){speak("నిన్నటి ప్రత్యేక ఫిల్టర్ ఇంకా అందుబాటులో లేదు.",this::stop);return true;}if(q.day.equals("recent")&&!q.unread)cal.add(Calendar.DAY_OF_YEAR,-30);long since=q.unread&&q.day.equals("recent")?0:cal.getTimeInMillis();
 if(q.call){if(!granted("android.permission.READ_CALL_LOG")){if(number==null)return false;speak("కాల్ హిస్టరీ అనుమతి లేదు. కేర్ గివర్ సెట్టింగ్స్ లో ఇవ్వండి.",this::stop);return true;}
 PhoneHistory.Calls calls=PhoneHistory.calls(this,number,q.missed,q.unread,since);String scope=q.day.equals("today")?"ఈ రోజు":q.unread?"కొత్తగా గుర్తించిన కాల్స్ లో":"గత 30 రోజులలో";speak(scope+" "+(number==null?"":label+" నుంచి ")+calls.count+" "+(q.missed?"మిస్డ్ కాల్స్":"వచ్చిన కాల్స్")+". "+(calls.count>0?"చివరి కాల్ "+calls.latest+" నుంచి.":""),this::stop);return true;}
 android.content.SharedPreferences prefs=getSharedPreferences("message_settings",MODE_PRIVATE);
 boolean sourceEnabled=prefs.getBoolean(q.whatsapp?"whatsapp":"sms",!q.whatsapp);
  if(!sourceEnabled){speak("ఈ మెసేజ్ సేవ ఆఫ్ లో ఉంది. కేర్ గివర్ సెట్టింగ్స్ లో ఆన్ చేయండి.",this::stop);return true;}
  if(q.whatsapp||!granted(Manifest.permission.READ_SMS)){if(!messageAccess()||!MessageListener.connected()){if(!q.whatsapp){requestFeaturePermission("ఎస్ ఎం ఎస్ చదవడానికి అనుమతి ఇవ్వండి. తర్వాత మెసేజ్ చదవమని మళ్ళీ చెప్పండి.",Manifest.permission.READ_SMS,89);return true;}speak("వాట్సాప్ కోసం కేర్ గివర్ సెట్టింగ్స్ లో నోటిఫికేషన్ అనుమతి ఇవ్వండి.",this::stop);return true;}List<MessageSession.Item> visible=MessageListener.snapshot(!q.whatsapp,q.whatsapp);List<MessageSession.Item> selected=new ArrayList<>();for(MessageSession.Item x:visible){if(x.time<since)continue;if(number==null||SenderIdentity.matchesNotification(x,q.whatsapp,number,label))selected.add(x);}messages.includePromotional(prefs.getBoolean("promotional",false));messages.smartSummary(prefs.getBoolean("smart_summary",true));inboxSessionHistory=false;inboxSessionNotifications=true;int n=messages.load(identifySmsContacts(selected),"");if(n==0){speak("కనిపించే నోటిఫికేషన్లు లేవు. పూర్తి మెసేజ్ హిస్టరీ చూడలేను.",this::stop);return true;}if(readNow)readFirstSenderMessage();else promptMessage("కనిపించే నోటిఫికేషన్లు. "+messages.overview()+" చదవనా?");return true;}
 List<MessageSession.Item> rows=PhoneHistory.sms(this,number,label,q.unread,since);messages.includePromotional(prefs.getBoolean("promotional",false));messages.smartSummary(prefs.getBoolean("smart_summary",true));inboxSessionHistory=true;inboxSessionNotifications=false;int n=messages.load(identifySmsContacts(rows),"sms");if(n==0){speak(number==null?messages.overview()+" చదవదగిన ఎస్ ఎం ఎస్ లేవు. వాట్సాప్ హిస్టరీ చూడలేదు.":label+" నుంచి "+(q.unread?"చదవని ":q.day.equals("today")?"ఈ రోజు ":"గత 30 రోజులలో ")+"ఎస్ ఎం ఎస్ ఏదీ దొరకలేదు. వాట్సాప్ హిస్టరీ చూడలేదు.",this::stop);return true;}if(readNow)readFirstSenderMessage();else promptMessage((q.day.equals("today")?"ఈ రోజు":q.unread?"చదవని":"గత 30 రోజులలో")+" ఎస్ ఎం ఎస్. "+messages.overview()+" చదవనా?");return true;
 }catch(Exception e){speak("ఫోన్ హిస్టరీ చదవలేకపోయాను. అనుమతులు తనిఖీ చేయండి.",this::stop);return true;}
 }
 void readFirstSenderMessage(){
  String text=messages.next();MessageSession.Item selected=messages.selected();
  if(messages.usesSmartSummary()&&selected!=null&&!MessageSession.sensitive(selected.sender+" "+selected.body))readHybrid(selected,text);
  else messageSpeakOriginal(text);
 }
 boolean handleReminder(String raw){
 if(engine.state!=ConversationEngine.State.COMMAND||familyPending!=null||callbackNumber!=null||aiSuggestion!=null||messages.active())return false;
 String q=IntentParser.norm(raw);
 if(q.matches(".*(రిమైండర్లు|reminders|మందుల సమయం).*")&&!q.matches(".*[0-9].*")){speak(reminders.summary(),this::stop);return true;}
 if(!q.matches(".*(remind|రిమైండ్|గుర్తు చేయి|గుర్తు చెయ్|గుర్తుచేయి).*"))return false;
 java.util.regex.Matcher mt=java.util.regex.Pattern.compile("(?:^|\\s)([0-9]{1,3})\\s*(?:minutes?|mins?|నిమిషాలు|నిమిషాల|నిమిషం)(?:\\s|$)").matcher(q);
 if(!mt.find()){speak("ఎన్ని నిమిషాల తర్వాత గుర్తు చేయాలో చెప్పండి. ఉదాహరణకు ఐదు అని కాకుండా 5 నిమిషాల తర్వాత మందులు గుర్తు చేయి.",()->listen());return true;}
 int minutes=Integer.parseInt(mt.group(1));if(minutes<1||minutes>720){speak("ఒకటి నుంచి 720 నిమిషాల మధ్య చెప్పండి.",this::stop);return true;}
 if(android.os.Build.VERSION.SDK_INT>=33&&!granted("android.permission.POST_NOTIFICATIONS")){speak("రిమైండర్ కోసం నోటిఫికేషన్ అనుమతి అవసరం. కేర్ గివర్ సెట్టింగ్స్ లో ఇవ్వండి.",this::stop);return true;}
 String title=q.matches(".*(మందు|మందుల|medicine|tablet|టాబ్లెట్).*")?"మందుల రిమైండర్":"రిమైండర్: "+raw;
 if(reminders.add(title,System.currentTimeMillis()+minutes*60000L,false)){speak(minutes+" నిమిషాల తర్వాత గుర్తు చేస్తాను. ఫోన్ సెట్టింగ్స్ వల్ల ఆలస్యం కావచ్చు.",this::stop);}else speak("రిమైండర్ సేవ్ కాలేదు.",this::stop);return true;
 }
 boolean handleHelp(String raw,IntentParser.Intent in){
 if(callbackNumber!=null){String n=callbackNumber,label=callbackName;callbackNumber=null;callbackName=null;boolean yes=in.kind==IntentParser.Kind.YES||IntentParser.norm(raw).matches("చెయ్|చేయి|చెయ్యి|chey|cheyi");for(String alt:alternatives){IntentParser.Kind k=IntentParser.parse(alt).kind;if(k==IntentParser.Kind.NO||k==IntentParser.Kind.STOP)yes=false;}if(yes){speak(label+" కి కాల్ చేస్తున్నాను.",()->placeCall(n));return true;}if(in.kind==IntentParser.Kind.NO||in.kind==IntentParser.Kind.STOP){stop();return true;}promptMessage("సరే. మీకు ఏం సహాయం చేయాలి?");return true;}
 if(engine.state!=ConversationEngine.State.COMMAND||familyPending!=null||aiSuggestion!=null||messages.active())return false;
 String q=IntentParser.norm(raw);android.content.SharedPreferences p=getSharedPreferences("help_settings",MODE_PRIVATE);
 if(q.matches(".*(సహాయం కావాలి|ఎమర్జెన్సీ సహాయం|emergency help|help me).*")){String id=p.getString("help_id","");for(FamilyStore.Member m:family.list())if(m.id.equals(id)){callbackNumber=m.number;callbackName=RelationshipMeaning.spoken(m.relation);promptMessage(callbackName+" కి ఫోన్ చేయాలా? అవును లేదా వద్దు చెప్పండి.");return true;}speak("కేర్ గివర్ సెట్టింగ్స్ లో సహాయం కోసం కుటుంబ సభ్యుడిని ఎంచుకోండి.",this::stop);return true;}
 if(!q.matches(".*(మిస్డ్ కాల్|మిస్స్డ్ కాల్|missed calls?|ఎవరైనా.*(?:కాల్|ఫోన్)|ఎవరు.*(?:కాల్|ఫోన్)|call back|callback|తిరిగి.*(?:కాల్|ఫోన్)).*"))return false;
 if(!p.getBoolean("missed",false)||!messageAccess()||!MessageListener.connected()){speak("మిస్డ్ కాల్స్ కోసం కేర్ గివర్ సెట్టింగ్స్ లో అనుమతి ఇవ్వండి.",this::stop);return true;}
 try{List<String[]> calls=MessageListener.missed();if(calls.isEmpty()){speak("ప్రస్తుతం కనిపించే మిస్డ్ కాల్ నోటిఫికేషన్లు లేవు.",this::stop);return true;}
 StringBuilder text=new StringBuilder("మిస్డ్ కాల్ నోటిఫికేషన్లు "+calls.size()+". ");for(int i=0;i<Math.min(5,calls.size());i++)text.append(calls.get(i)[0]).append(". ");
 String name=calls.get(0)[0];
 List<FamilyStore.Member> match=new ArrayList<>();
 if(calls.size()==1)for(FamilyStore.Member m:family.list())if(!IntentParser.norm(name).isEmpty()&&IntentParser.norm(name).equals(IntentParser.norm(m.name)))match.add(m);
 if(match.size()==1){callbackNumber=match.get(0).number;callbackName=match.get(0).name;}
 if(callbackNumber==null){speak(text+" తిరిగి కాల్ చేయడానికి వ్యక్తి పేరు చెప్పండి.",()->{engine.state=ConversationEngine.State.CONTACT;listen();});}else promptMessage(text+callbackName+" కి తిరిగి కాల్ చేయాలా? అవును లేదా వద్దు చెప్పండి.");return true;
 }catch(Exception e){speak("మిస్డ్ కాల్స్ అందుబాటులో లేవు.",this::stop);return true;}
 }
 boolean handleFamily(String raw,IntentParser.Intent in){
 if(familyPending!=null){FamilyStore.Member m=familyPending;familyPending=null;if(in.kind==IntentParser.Kind.YES){for(String alt:alternatives){IntentParser.Kind k=IntentParser.parse(alt).kind;if(k==IntentParser.Kind.NO||k==IntentParser.Kind.STOP){promptMessage("మళ్ళీ చెప్పండి.");return true;}}speak(RelationshipMeaning.spoken(m.relation)+" కి కాల్ చేస్తున్నాను.",()->placeCall(m.number));}else if(in.kind==IntentParser.Kind.NO||in.kind==IntentParser.Kind.STOP){stop();}else{promptMessage("సరే. ఎవరికి ఫోన్ చేయాలి?");engine.state=ConversationEngine.State.CONTACT;}return true;}
 if(messages.active()||aiSuggestion!=null||!(engine.state==ConversationEngine.State.COMMAND||engine.state==ConversationEngine.State.CONTACT))return false;
 String query=in.kind==IntentParser.Kind.CALL?in.query:engine.state==ConversationEngine.State.CONTACT&&in.kind==IntentParser.Kind.UNKNOWN?raw:"";
 if(query.isEmpty())return false;List<FamilyStore.Member> matches=family.match(query);if(matches.isEmpty())return false;
 boolean conflict=matches.size()!=1;FamilyStore.Member m=matches.get(0);
 for(String alt:alternatives){IntentParser.Intent a=IntentParser.parse(alt);if(a.kind==IntentParser.Kind.STOP||a.kind==IntentParser.Kind.NO){conflict=true;continue;}String q=a.kind==IntentParser.Kind.CALL?a.query:engine.state==ConversationEngine.State.CONTACT&&a.kind==IntentParser.Kind.UNKNOWN?alt:"";if(!q.isEmpty()){List<FamilyStore.Member> other=family.match(q);if(!other.isEmpty()&&(other.size()!=1||!other.get(0).id.equals(m.id)))conflict=true;else if(other.isEmpty()&&!RelationshipMeaning.keys(query).containsAll(RelationshipMeaning.keys(q))){try{List<ContactMatcher.Entry> phone=ContactMatcher.find(q,new ContactRepository(this,getPreferences(0)).load());for(ContactMatcher.Entry e:phone)if(!android.telephony.PhoneNumberUtils.compare(e.number,m.number))conflict=true;}catch(Exception e){conflict=true;}}}}
 alternatives=Collections.emptyList();
 if(conflict){engine.state=ConversationEngine.State.CONTACT;promptMessage("ఎవరికి ఫోన్ చేయాలో స్పష్టంగా పూర్తి పేరు చెప్పండి.");return true;}
 if(family.direct()&&m.direct){speak(RelationshipMeaning.spoken(m.relation)+" కి కాల్ చేస్తున్నాను.",()->placeCall(m.number));}else{familyPending=m;promptMessage(RelationshipMeaning.spoken(m.relation)+" కి ఫోన్ చేయాలా? అవును లేదా వద్దు చెప్పండి.");}return true;
 }
 void promptMessage(String text){speak(text,()->afterVoiceSpeech(this::listen));}
 boolean inboxSessionPermitted(){
  return (!inboxSessionHistory||granted(Manifest.permission.READ_SMS))
   &&(!inboxSessionNotifications||(messageAccess()&&MessageListener.connected()))
   &&(inboxSessionHistory||inboxSessionNotifications);
 }
 void pauseMessages(){if(!messages.active()){stop();return;}resumeMessages=true;halt();status.setText("మెసేజ్‌లు కొనసాగించడానికి నొక్కండి");}
 void retryVoice(){aiSuggestion=null;if(pendingSender!=null){askSenderAgain();return;}if(messages.active()){if(++messageRetries>=3){speak("మెసేజ్‌లు కొనసాగించడానికి మళ్ళీ నొక్కండి.",this::pauseMessages);}else promptMessage("స్పష్టంగా వినిపించలేదు. "+messages.resumePrompt());return;}if(firstListen){firstListen=false;promptMessage(useOfflineSpeech?"మళ్ళీ చెప్పండి. బీప్ తర్వాత మాట్లాడండి.":"నా మాట పూర్తయ్యాక మళ్ళీ చెప్పండి.");return;}respond(engine.retry());}
 @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req!=88||result!=RESULT_OK||data==null||data.getData()==null)return;Uri uri=data.getData();status.setText("Checking offline model files...");new Thread(()->{try{MiniAi[] pair=ModelInstall.install(this,uri);commandMini=pair[0];smsMini=pair[1];runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())new AlertDialog.Builder(this).setTitle("Mini AI ready").setMessage("Both original trained models verified and installed. Open Local AI diagnostics to test them.").setPositiveButton("OK",null).show();});}catch(Exception e){runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())new AlertDialog.Builder(this).setTitle("Import failed").setMessage("Choose the original Bujji_Mini_AI_Model_Assets.zip. "+e.getMessage()).setPositiveButton("OK",null).show();});}},"mini-ai-import").start();}
 void initializeMiniAi(){
 if(commandMini!=null&&smsMini!=null)return;
 if(!modelBusy.compareAndSet(false,true))return;
 new Thread(()->{try{MiniAi[] pair;try{pair=ModelInstall.read(this);}catch(Exception absent){android.util.Log.e("BujjiAI","Bundled model load failed",absent);throw absent;}commandMini=pair[0];smsMini=pair[1];modelSetupState="Offline Mini AI ready";}catch(Exception e){modelSetupState="Bundled model load failed: "+e.getClass().getSimpleName()+": "+e.getMessage();}finally{modelBusy.set(false);}},"mini-ai-setup").start();
 }
 void aiDiagnostics(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);TextView info=new TextView(this);info.setText("Command model: "+(commandMini!=null?"loaded":"not installed or loading")+"\nSMS model: "+(smsMini!=null?"loaded":"not installed or loading")+"\n"+modelSetupState+"\n"+aiDiagnostic);EditText input=new EditText(this);input.setHint("Enter a sample command or SMS");Button b=new Button(this);b.setText("Classify command (no action)");Button sms=new Button(this);sms.setText("Classify SMS (no action)");l.addView(info);l.addView(input);l.addView(b);l.addView(sms);Button retry=new Button(this);retry.setText("Retry inbuilt model loading");l.addView(retry);retry.setOnClickListener(v->{initializeMiniAi();info.setText("Setup status: "+modelSetupState+"\nReopen diagnostics to refresh.");});Button imp=new Button(this);imp.setText("Import Mini AI model ZIP");l.addView(imp);imp.setOnClickListener(v->{try{Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT);pick.setType("*/*");pick.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(pick,88);}catch(Exception e){info.setText("File picker unavailable");}});b.setOnClickListener(v->info.setText(commandMini==null?"Converted command model unavailable":miniResult(commandMini,input.getText().toString())));sms.setOnClickListener(v->info.setText(smsMini==null?"Converted SMS model unavailable":miniResult(smsMini,input.getText().toString())));new AlertDialog.Builder(this).setTitle("Mini AI diagnostics").setView(l).setPositiveButton("Close",null).show();}
 String miniResult(MiniAi model,String input){if(input.length()>4000)return "Sample too long";long t=System.nanoTime();MiniAi.Prediction p;try{p=model.predict(input);}catch(RuntimeException e){android.util.Log.e("BujjiAI","Prediction failed",e);return "Classifier unavailable ("+e.getClass().getSimpleName()+")";}return p.label+" · "+Math.round(p.confidence*100)+"% model confidence\n"+((System.nanoTime()-t)/1000000.0)+" ms";}
 boolean tryLocalAi(String raw,IntentParser.Intent in){
 if(localAi==null&&commandMini==null)return false;
 if(aiSuggestion!=null){
  String action=aiSuggestion;aiSuggestion=null;
  if(in.kind==IntentParser.Kind.YES){
   for(String alt:alternatives){IntentParser.Kind k=IntentParser.parse(alt).kind;if(k==IntentParser.Kind.NO||k==IntentParser.Kind.STOP){retryVoice();return true;}}
   alternatives=Collections.emptyList();handle(action);return true;
  }
  if(in.kind==IntentParser.Kind.NO||in.kind==IntentParser.Kind.STOP){promptMessage("సరే. మీకు ఏం కావాలో చెప్పండి.");return true;}
 }
 if(in.kind!=IntentParser.Kind.UNKNOWN||engine.state!=ConversationEngine.State.COMMAND)return false;
 String prediction;if(commandMini!=null){MiniAi.Prediction result;try{result=commandMini.predict(raw);}catch(RuntimeException e){android.util.Log.e("BujjiAI","Command prediction failed",e);return false;}aiDiagnostic="Mini AI: "+result.label+" "+result.confidence;if(result.confidence<0.85)return false;switch(result.label){case "read_message":prediction="READ";break;case "check_messages":prediction="CHECK";break;case "next":prediction="NEXT";break;case "repeat":prediction="REPEAT";break;default:return false;}}else{prediction=localAi.predict(raw);aiDiagnostic="Legacy model: "+prediction;}
 // Never infer a contact, permission, call confirmation, or yes/no from the classifier.
 String question=null,command=null;
 switch(prediction){
 case "CALL":if(!messages.active()){question="ఫోన్ చేయాలా?";command="call";}break;
 case "READ":if(!messages.active()){question="మెసేజ్ చదవాలా?";command="read";}break;
 case "CHECK":if(!messages.active()){question="మెసేజ్‌లు ఉన్నాయో చూడాలా?";command="check messages";}break;
 case "NEXT":if(messages.active()){question="తర్వాతి మెసేజ్ చదవాలా?";command="next";}break;
 case "PREVIOUS":if(messages.active()){question="ముందు మెసేజ్ చదవాలా?";command="previous";}break;
 case "REPEAT":if(messages.active()){question="మళ్ళీ చదవాలా?";command="repeat";}break;
 default:break;
 }
 if(command==null)return false;
 aiSuggestion=command;alternatives=Collections.emptyList();promptMessage(question+" అవును లేదా వద్దు చెప్పండి.");return true;
 }
 void interruptMessage(){if(!active)return;generation++;readingMessage=false;if(tts!=null)tts.stop();restoreVoice();surface.setText("ఆపడానికి నొక్కండి");promptMessage("తర్వాతది చదవనా? మళ్ళీ చదవనా? లేక ఆపనా?");}
 void restoreTranslation(){if(!getPreferences(0).getBoolean("translateEnabled",false))return;try{translator=com.google.mlkit.nl.translate.Translation.getClient(new com.google.mlkit.nl.translate.TranslatorOptions.Builder().setSourceLanguage("en").setTargetLanguage("te").build());com.google.mlkit.common.model.RemoteModelManager.getInstance().isModelDownloaded(new com.google.mlkit.nl.translate.TranslateRemoteModel.Builder("te").build()).addOnSuccessListener(ok->translationReady=ok);}catch(Exception ignored){}}
 void messageSetup(){
 LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(dp(20),dp(12),dp(20),dp(12));android.content.SharedPreferences prefs=getSharedPreferences("message_settings",MODE_PRIVATE);
 Switch sms=new Switch(this);sms.setText("SMS reading");sms.setChecked(prefs.getBoolean("sms",true));l.addView(sms);
 Switch wa=new Switch(this);wa.setText("WhatsApp reading");wa.setChecked(prefs.getBoolean("whatsapp",false));l.addView(wa);
 Button directSms=new Button(this);directSms.setText("Allow direct SMS history");l.addView(directSms);directSms.setOnClickListener(v->requestPermissions(new String[]{"android.permission.READ_SMS"},86));Switch smart=new Switch(this);smart.setText("Experimental Smart Summary");smart.setChecked(prefs.getBoolean("smart_summary",true));l.addView(smart);smart.setOnCheckedChangeListener((v,on)->{prefs.edit().putBoolean("smart_summary",on).apply();messages.clear();});Button test=new Button(this);test.setText("Test Smart Summary");l.addView(test);test.setOnClickListener(v->summaryTest());Switch promo=new Switch(this);promo.setText("Include promotional messages");promo.setChecked(prefs.getBoolean("promotional",false));l.addView(promo);
 sms.setOnCheckedChangeListener((v,on)->{prefs.edit().putBoolean("sms",on).apply();messages.clear();});wa.setOnCheckedChangeListener((v,on)->{prefs.edit().putBoolean("whatsapp",on).apply();messages.clear();});promo.setOnCheckedChangeListener((v,on)->{prefs.edit().putBoolean("promotional",on).apply();messages.clear();});
 TextView info=new TextView(this);info.setPadding(0,dp(16),0,dp(8));info.setText("Notification access: "+(messageAccess()?"Granted":"Not granted")+"\nAndroid uses a shared notification permission. Bujji only reads enabled sources when asked. No history is saved or uploaded. Sensitive messages are skipped; filtering may miss some messages.");l.addView(info);
 new AlertDialog.Builder(this).setTitle("Message Settings").setView(l).setPositiveButton("Close",null).setNeutralButton("Notification access",(d,w)->{try{startActivity(new Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));}catch(Exception e){status.setText("Notification access settings unavailable.");}}).show();
 }
 void summaryTest(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(dp(16),dp(8),dp(16),dp(8));EditText input=new EditText(this);input.setText("Your appointment on Monday at 9 AM has been cancelled. Do not visit the clinic. We will contact you with a new date.");l.addView(input);Button b=new Button(this);b.setText("Test offline summary");l.addView(b);TextView output=new TextView(this);output.setTextIsSelectable(true);l.addView(output);b.setOnClickListener(v->{String sample=input.getText().toString();if(sample.length()>4000){output.setText("Sample too long");return;}b.setEnabled(false);output.setText("Testing...");new Thread(()->{String report;try{long start=System.nanoTime();SmartSummary.Result result=SmartSummary.summarize(sample);report=result.mode+"\n"+result.text+"\n"+((System.nanoTime()-start)/1000000.0)+" ms";}catch(RuntimeException e){android.util.Log.e("BujjiAI","Summary failed",e);report="Summary unavailable ("+e.getClass().getSimpleName()+").";}MiniAi model=smsMini;if(model!=null)report+="\nAdvisory category: "+miniResult(model,sample);else report+="\nSMS model not installed";final String display=report;runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()){output.setText(display);b.setEnabled(true);}});},"summary-test").start();});ScrollView sc=new ScrollView(this);sc.addView(l);new AlertDialog.Builder(this).setTitle("Smart Summary test").setView(sc).setPositiveButton("Close",null).show();}
 boolean messageAccess(){return android.provider.Settings.Secure.getString(getContentResolver(),"enabled_notification_listeners")!=null&&Arrays.asList(android.provider.Settings.Secure.getString(getContentResolver(),"enabled_notification_listeners").split(":")).stream().map(ComponentName::unflattenFromString).anyMatch(c->new ComponentName(this,MessageListener.class).equals(c));}
 void readHybrid(MessageSession.Item item,String original){
  readingMessage=true;surface.setText("మధ్యలో ఆపడానికి నొక్కండి");int token=++generation;clearRecognizer();status.setText("మెసేజ్ అర్థం చేసుకుంటున్నాను...");
  // Capture the selected item, not mutable message-session state.
  final String prefix=(item.source.equals("whatsapp")?"వాట్సాప్. ":"ఎస్ ఎం ఎస్. ")+InboxUnderstanding.senderLabel(item)+" నుంచి. "+(item.time>0?new java.text.SimpleDateFormat("dd-MM-yyyy",Locale.ROOT).format(new Date(item.time))+". ":"");
  final String suffix=original.endsWith(" తర్వాతి మెసేజ్ చదవనా?")?" తర్వాతి మెసేజ్ చదవనా?":" ఇంకా మెసేజ్‌లు లేవు. మళ్ళీ చదవాలంటే చెప్పండి.";
  messageWorker.execute(()->{String result;try{result=HybridMessage.understand(item,indicTrans::translate);}catch(Exception|LinkageError e){result="తెలుగులో పూర్తి అర్థం నిర్ధారించలేకపోయాను. అసలు సందేశం. "+item.body;}final String spoken=prefix+result+suffix;main.post(()->{if(active&&foreground&&generation==token)messageSpeakOriginal(spoken);});});
  main.postDelayed(()->{if(active&&foreground&&generation==token)messageSpeakOriginal(original);},60000);
 }
 void messageSpeak(String text){readingMessage=true;surface.setText("మధ్యలో ఆపడానికి నొక్కండి");
 if(!getSharedPreferences("message_settings",MODE_PRIVATE).getBoolean("smart_summary",true)&&translationReady&&translator!=null&&text.matches("(?s).*[A-Za-z]{3,}.*")&&!text.matches("(?s).*సున్నితమైన సమాచారం.*")){int token=++generation;clearRecognizer();status.setText("తెలుగులోకి అనువదిస్తున్నాను...");translator.translate(text).addOnSuccessListener(t->{if(active&&foreground&&generation==token)messageSpeakOriginal(t!=null&&t.matches("(?s).*[ఀ-౿].*")?"అనువాదం. "+t:text);}).addOnFailureListener(e->{if(active&&foreground&&generation==token)messageSpeakOriginal(text);});main.postDelayed(()->{if(active&&foreground&&generation==token)messageSpeakOriginal(text);},10000);return;}messageSpeakOriginal(text);
 }
 void messageSpeakOriginal(String text){
  if(messages.active()&&!inboxSessionPermitted()){messages.clear();sayAndEnd("మెసేజ్ అనుమతి అందుబాటులో లేదు.");return;}
 // Use a local Telugu voice for private message content. Do not send messages to network TTS.
 android.speech.tts.Voice original=tts.getVoice();
 if(!selectInstalledTeluguVoice()){messages.clear();speak("మెసేజ్ చదవడానికి ఆఫ్‌లైన్ తెలుగు వాయిస్ అవసరం. సెట్టింగ్స్ లో ఏర్పాటు చేయండి.",this::stop);return;}
 offlineMessageVoice=original;
 speak(text,()->{readingMessage=false;surface.setText("ఆపడానికి నొక్కండి");restoreVoice();int token=generation;main.postDelayed(()->{if(active&&foreground&&generation==token)listen();},useOfflineSpeech?185:450);});
 }
 void translationTest(){
 LinearLayout l=new LinearLayout(this);l.setOrientation(1);EditText input=new EditText(this);input.setText("Please come home by 6 PM. We have a doctor's appointment tomorrow at 10 AM.");TextView output=new TextView(this);output.setText("Download offline model over Wi-Fi first. Translation only, not summarization.");Button download=new Button(this);download.setText("Download model");Button test=new Button(this);test.setText("Translate locally");l.addView(input);l.addView(download);l.addView(test);l.addView(output);
 try{if(translator==null)translator=com.google.mlkit.nl.translate.Translation.getClient(new com.google.mlkit.nl.translate.TranslatorOptions.Builder().setSourceLanguage("en").setTargetLanguage("te").build());}catch(Exception e){output.setText("Telugu model unsupported: "+e.getClass().getSimpleName());}
 download.setOnClickListener(v->{if(translator==null)return;output.setText("Downloading model...");translator.downloadModelIfNeeded(new com.google.mlkit.common.model.DownloadConditions.Builder().requireWifi().build()).addOnSuccessListener(x->{translationReady=true;getPreferences(0).edit().putBoolean("translateEnabled",true).apply();output.setText("Model ready. Translation enabled for message reading.");}).addOnFailureListener(e->output.setText("Download failed: "+e.getMessage()));});
 test.setOnClickListener(v->{if(translator==null||!translationReady){output.setText("Download model first.");return;}long start=android.os.SystemClock.elapsedRealtime();translator.translate(input.getText().toString()).addOnSuccessListener(t->output.setText(t+"\n\n"+(android.os.SystemClock.elapsedRealtime()-start)+" ms")).addOnFailureListener(e->output.setText("Translation failed: "+e.getMessage()));});new AlertDialog.Builder(this).setTitle("Offline Telugu translation test").setView(l).setPositiveButton("Close",null).show();
 }
 void restoreVoice(){if(offlineMessageVoice!=null&&tts!=null){tts.setVoice(offlineMessageVoice);offlineMessageVoice=null;}}
 boolean handleMessages(IntentParser.Intent in){
 if(engine.state==ConversationEngine.State.CONFIRM)return false;
 if(in.kind==IntentParser.Kind.CALL){messages.clear();return false;}
 if(messages.active()&&(in.kind==IntentParser.Kind.STOP||in.kind==IntentParser.Kind.NO)){messages.clear();return false;}
 if(messages.active()&&(in.kind==IntentParser.Kind.YES||in.kind==IntentParser.Kind.NEXT_MESSAGE||in.kind==IntentParser.Kind.PREVIOUS_MESSAGE||in.kind==IntentParser.Kind.REPEAT||(in.kind==IntentParser.Kind.READ&&in.query.isEmpty()))){
 if(!inboxSessionPermitted()){messages.clear();speak("మెసేజ్ అనుమతి అందుబాటులో లేదు.",this::stop);return true;}
 messageRetries=0;String text=in.kind==IntentParser.Kind.REPEAT?messages.current():in.kind==IntentParser.Kind.PREVIOUS_MESSAGE?messages.previous():messages.next();MessageSession.Item selected=messages.selected();if(messages.usesSmartSummary()&&selected!=null&&!MessageSession.sensitive(selected.sender+" "+selected.body)&&text.startsWith("చదవడానికి మెసేజ్ లేదు.")==false&&!text.equals("ఇంకా మెసేజ్‌లు లేవు.")&&!text.equals("ఇదే మొదటి మెసేజ్.")){readHybrid(selected,text);}else messageSpeak(text);return true;
 }
 if(in.kind!=IntentParser.Kind.READ&&in.kind!=IntentParser.Kind.CHECK_MESSAGES&&in.kind!=IntentParser.Kind.READ_SENDER)return false;
 try{
  android.content.SharedPreferences prefs=getSharedPreferences("message_settings",MODE_PRIVATE);
  boolean sms=prefs.getBoolean("sms",true),wa=prefs.getBoolean("whatsapp",false);
  boolean wantSms=sms&&!"whatsapp".equals(in.query),wantWa=wa&&!"sms".equals(in.query);
  boolean notify=messageAccess()&&MessageListener.connected();
  boolean direct=wantSms&&granted(Manifest.permission.READ_SMS);
  if(!wantSms&&!wantWa){messages.clear();speak("ఈ మెసేజ్ సేవ ఆఫ్ లో ఉంది. కేర్ గివర్ సెట్టింగ్స్ లో ఆన్ చేయండి.",this::stop);return true;}
  if(!direct&&!notify){
   if(sharedMessage!=null&&in.kind==IntentParser.Kind.READ&&in.query.isEmpty()){
    if(MessageSession.sensitive(sharedMessage))speak("సున్నితమైన మెసేజ్ చదవడం లేదు.",this::stop);
    else messageSpeak(prefs.getBoolean("smart_summary",true)?SmartSummary.summarize(sharedMessage).text:sharedMessage);return true;
   }
   if(wantSms){requestFeaturePermission("ఎస్ ఎం ఎస్ చదవడానికి అనుమతి ఇవ్వండి. తర్వాత మెసేజ్ చదవమని మళ్ళీ చెప్పండి.",Manifest.permission.READ_SMS,89);return true;}
   speak("వాట్సాప్ కోసం కేర్ గివర్ సెట్టింగ్స్ లో నోటిఫికేషన్ అనుమతి ఇవ్వండి.",this::stop);return true;
  }
  engine.reset();messageRetries=0;
  List<MessageSession.Item> inbox=new ArrayList<>();
  if(direct)try{
   Calendar since=Calendar.getInstance();since.add(Calendar.DAY_OF_YEAR,-30);
   inbox.addAll(PhoneHistory.sms(this,null,null,false,since.getTimeInMillis()));
  }catch(RuntimeException historyError){if(!notify)throw historyError;direct=false;}
  inboxSessionHistory=direct;
  inboxSessionNotifications=notify&&(wantSms&&!direct||wantWa);
  if(inboxSessionNotifications)inbox.addAll(MessageListener.snapshot(wantSms&&!direct,wantWa));
  List<MessageSession.Item> snapshot=identifySmsContacts(inbox);
  messages.includePromotional(prefs.getBoolean("promotional",false));messages.smartSummary(prefs.getBoolean("smart_summary",true));
  int n=in.kind==IntentParser.Kind.READ_SENDER?messages.loadSender(snapshot,in.query):messages.load(snapshot,in.query);
  if(n==0){speak(direct?"గత 30 రోజుల్లో చదవడానికి మెసేజ్‌లు లేవు.":"ప్రస్తుతం చదవడానికి మెసేజ్ నోటిఫికేషన్లు లేవు.",this::stop);return true;}
 if(in.kind==IntentParser.Kind.READ_SENDER){messageSpeak(messages.next());}else promptMessage(messages.overview()+" చదవనా? లేదా ఎవరి మెసేజ్ కావాలో చెప్పండి.");
 }catch(Exception e){messages.clear();speak("మెసేజ్‌లు అందుబాటులో లేవు. అనుమతి తనిఖీ చేయండి.",this::stop);}
 return true;
 }
 void testReadyTone(){if(readyTone!=null)readyTone.startTone(android.media.ToneGenerator.TONE_PROP_ACK,140);new AlertDialog.Builder(this).setTitle("Listening beep test").setMessage("Use the phone media volume buttons to adjust the beep. Bluetooth or headphones may change where the sound is heard.").setPositiveButton("Play again",(d,w)->testReadyTone()).setNegativeButton("Close",null).show();}
 void diagnostics(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);TextView info=new TextView(this);OfflineTurn timing=lastRecognizedOfflineTurn!=null?lastRecognizedOfflineTurn:offlineTurn;info.setText(timing==null?"No offline speech attempt yet.":"Last "+(timing==lastRecognizedOfflineTurn?"recognized command":"attempt")+"\n"+timing.numeric()+(offlineTurn!=timing&&offlineTurn!=null?"\n\nLatest attempt: "+offlineTurn.numeric():""));EditText q=new EditText(this);q.setHint("Test saved name, e.g. Daddy");Button check=new Button(this);check.setText("Search contacts (no call)");l.addView(info);l.addView(q);l.addView(check);check.setOnClickListener(v->{try{List<ContactMatcher.Entry> c=new ContactRepository(this,getPreferences(0)).load();List<ContactMatcher.Entry> m=ContactMatcher.find(q.getText().toString(),c);StringBuilder s=new StringBuilder("Phone contact rows: "+c.size()+"\nMatches: "+m.size()+"\n");for(ContactMatcher.Entry e:m)s.append(e.name).append("\n");info.setText(s);}catch(Exception ex){info.setText("Contact read failed: "+ex.getClass().getSimpleName());}});ScrollView scroll=new ScrollView(this);scroll.addView(l);new AlertDialog.Builder(this).setTitle("Local contact diagnostics").setView(scroll).setPositiveButton("Close",null).show();}
 void alias(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);EditText a=new EditText(this),n=new EditText(this);a.setHint("Spoken name e.g. మా అబ్బాయి");n.setHint("Exact saved contact name");l.addView(a);l.addView(n);new AlertDialog.Builder(this).setTitle("Relationship alias").setView(l).setPositiveButton("Save",(d,w)->{String k=IntentParser.norm(a.getText().toString()),v=n.getText().toString().trim();if(!k.isEmpty()&&!v.isEmpty())getPreferences(0).edit().putString("alias:"+k,v).apply();}).setNegativeButton("Cancel",null).show();}
 @Override protected void onResume(){super.onResume();foreground=true;if(useOfflineSpeech)offlineSpeech.prewarm();resumePending();}@Override protected void onPause(){foreground=false;if(!permissionInFlight)stop();super.onPause();}@Override protected void onStop(){super.onStop();if(!permissionInFlight)welcomeDue=true;}@Override protected void onDestroy(){stop();offlineSpeech.close();messageWorker.shutdownNow();if(mascotMotion!=null)mascotMotion.cancel();main.removeCallbacksAndMessages(null);if(translator!=null)translator.close();if(tts!=null)tts.shutdown();if(readyTone!=null){readyTone.release();readyTone=null;}super.onDestroy();}
}