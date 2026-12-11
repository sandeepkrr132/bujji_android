import org.bujji.voice.core.*;import java.util.*;
public class CoreSmokeTest {
 static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
 public static void main(String[] args){
 for(String raw:Arrays.asList("phone chay","call chay","fone chayi"))check(IntentParser.callNeedsName(IntentParser.parse(raw),Collections.emptyList()),"bare call alias: "+raw);
 for(String raw:Arrays.asList("send SMS","send a message","మెసేజ్ పంపు","sms pampu"))check(IntentParser.parse(raw).kind==IntentParser.Kind.SEND_UNSUPPORTED,"do not read when asked to send: "+raw);
 for(String raw:Arrays.asList("call that message number","aa message number ki call chei","ఆ మెసేజ్ నంబర్ కి కాల్ చేయి"))check(IntentParser.parse(raw).kind==IntentParser.Kind.MESSAGE_CALLBACK_UNSUPPORTED,"no guessing the SMS callback target: "+raw);
 check(IntentParser.parse("Demo Alpha ki phone chei").query.equals("demo alpha"),"mixed Telugu named call");
 check(IntentParser.parse("call Demo Chay").query.equals("demo chay"),"transliterated suffix inside name is preserved");
 check(IntentParser.parse("Ravi Kumar message chaduvu").kind==IntentParser.Kind.READ_SENDER,"normal sender read survives unsupported-action guard");
 check(HistoryQuery.parse("missed calls cheppu").person.isEmpty(),"missed calls cheppu is not a person name");

 String sample="Your appointment on Monday at 9 AM has been cancelled. Do not visit the clinic. We will contact you with a new date.";
 org.bujji.voice.core.SmartSummary.Result sum=org.bujji.voice.core.SmartSummary.summarize(sample);
 if(!sum.mode.equals("restricted_template")||!sum.text.contains("రద్దయింది")||!sum.text.contains("9"))throw new AssertionError("cancel summary");
 if(!org.bujji.voice.core.SmartSummary.summarize(sample+" Bring ID.").mode.equals("original"))throw new AssertionError("extra instructions must remain");
 if(!org.bujji.voice.core.SmartSummary.summarize("Your OTP is 123456").mode.equals("sensitive_skip"))throw new AssertionError("OTP");
 for(String day:new String[]{"Monday","Friday","tomorrow"})for(String time:new String[]{"9 AM","10:30 AM","6 PM","12 AM","12 PM"}){
 String msg="I will come home "+day+" at "+time+". Please have dinner ready.";
 if(!org.bujji.voice.core.SmartSummary.summarize(msg).mode.equals("restricted_template"))throw new AssertionError(msg);
 }

 if(java.util.Collections.disjoint(org.bujji.voice.core.RelationshipMeaning.keys("Mamaiya"),org.bujji.voice.core.RelationshipMeaning.keys(org.bujji.voice.core.IntentParser.parse("మామయ్యకి కాల్ చెయ్").query)))throw new AssertionError("Mamaiya Telugu command");
 if(java.util.Collections.disjoint(org.bujji.voice.core.RelationshipMeaning.keys("mother"),org.bujji.voice.core.RelationshipMeaning.keys("అమ్మ")))throw new AssertionError("Mother meaning");
 if(java.util.Collections.disjoint(org.bujji.voice.core.RelationshipMeaning.keys("Alludu"),org.bujji.voice.core.RelationshipMeaning.keys("son in law")))throw new AssertionError("Son in law meaning");
 if(!java.util.Collections.disjoint(org.bujji.voice.core.RelationshipMeaning.keys("పెద్ద కొడుకు"),org.bujji.voice.core.RelationshipMeaning.keys("చిన్న కొడుకు")))throw new AssertionError("Do not merge elder and younger son");

 List<ContactMatcher.Entry> c=Arrays.asList(new ContactMatcher.Entry("1","Ravi Kumar","9876500001","mobile",Arrays.asList("మా అబ్బాయి")),new ContactMatcher.Entry("2","Amma","9876500002","mobile",null),new ContactMatcher.Entry("3","Suresh Doctor","9876500003","work",null),new ContactMatcher.Entry("4","Suresh Office","9876500004","work",null));
 List<ContactMatcher.Entry> family=Arrays.asList(new ContactMatcher.Entry("5","Daddy","9876500005","mobile",null),new ContactMatcher.Entry("6","Mummy","9876500006","mobile",null),new ContactMatcher.Entry("7","Amma","9876500007","mobile",null));
 for(String q:Arrays.asList("Daddy","DADDY"," daddy ","డాడీ","Dadi","Daddy ki","డాడీకి"))check(ContactMatcher.find(q,family).size()==1&&ContactMatcher.find(q,family).get(0).name.equals("Daddy"),"Daddy variant "+q);
 check(ContactMatcher.find("మమ్మీ",family).size()==1,"Mummy Telugu");check(ContactMatcher.find("అమ్మ",family).size()==1,"Amma Telugu");check(ContactMatcher.find("zzzzzz",family).isEmpty(),"unrelated name");check(IntentParser.parse("Call cheyi").query.isEmpty(),"bare call");check(IntentParser.parse("కాల్ చేయి").query.isEmpty(),"bare Telugu call");check(ContactMatcher.find("రవికి",c).size()==1,"Telugu Ravi");check(ContactMatcher.find("అమ్మకి",c).size()==1,"Telugu Amma");check(ContactMatcher.find("సురేష్",c).size()==2,"duplicate");check(ContactMatcher.find("మా అబ్బాయికి",c).size()==1,"alias");ConversationEngine e=new ConversationEngine();e.begin();e.accept("call cheyi",c,null);check(e.state==ConversationEngine.State.CONTACT,"ask who");e.accept("రవికి",c,null);check(e.state==ConversationEngine.State.CONFIRM,"remember name");check(e.accept("yes but wait",c,null).effect!=ConversationEngine.Effect.CALL,"unsafe yes");ConversationEngine.Reply call=e.accept("అవును",c,null);check(call.effect==ConversationEngine.Effect.CALL&&call.number.equals("9876500001"),"confirmed direct call");check(e.accept("అవును",c,null).effect!=ConversationEngine.Effect.CALL,"no duplicate call");e.begin();check(e.accept("సురేష్ కి కాల్ చేయి",c,null).text.equals("ఎవరికి కాల్ చేయాలి?"),"inline duplicate first name asks whom");check(!e.accept("సురేష్",c,null).text.contains("మూడోది"),"two choices only after explicit name");check(e.state==ConversationEngine.State.CHOICE,"choice");e.accept("రెండోది",c,null);check(e.state==ConversationEngine.State.CONFIRM,"choice confirmation");check(e.accept("వద్దు",c,null).text.equals(ConversationEngine.CALL_CANCELLED),"cancel only the call");
 check(e.state==ConversationEngine.State.COMMAND&&e.awaitingCallFollowUp(),"clear callee and wait for a command");
 check(e.accept("అవును",c,null).effect!=ConversationEngine.Effect.CALL,"stale yes never dials");
 check(e.accept("మెసేజ్ చదువు",c,"demo").text.contains("demo"),"continue with messages");
 for(String exit:Arrays.asList("వద్దు","ఇంకేం వద్దు","inkem vaddu","stop")){e.begin();e.accept("call Ravi",c,null);e.cancelCall();check(e.accept(exit,c,null).effect==ConversationEngine.Effect.END&&!e.awaitingCallFollowUp(),"end follow-up: "+exit);}
 e.begin();e.accept("call cheyi",c,null);check(e.accept("stop",c,null).effect==ConversationEngine.Effect.END,"stop exits pending call");
 e.cancelCall();check(e.retry().effect==ConversationEngine.Effect.SPEAK&&e.retry().effect==ConversationEngine.Effect.END,"bounded follow-up silence");
 e.begin();check(e.accept("మెసేజ్ చదువు",c,"hello").text.contains("hello"),"message");check(e.accept("repeat",c,null).text.equals("hello"),"repeat");e.begin();e.retry();check(e.retry().effect==ConversationEngine.Effect.END,"bounded timeout");MessageSession ms=new MessageSession();List<MessageSession.Item> notifications=Arrays.asList(new MessageSession.Item("whatsapp","Amma","hello",10,false,true),new MessageSession.Item("sms","Ravi","good morning",5),new MessageSession.Item("sms","Bank","OTP 123456",20));check(ms.load(notifications,"whatsapp")==1,"source filter");check(ms.next().contains("hello"),"read message");check(ms.current().contains("hello"),"repeat message");check(ms.load(notifications,"")==3,"all sources");check(ms.next().contains("hello"),"personal priority");check(ms.next().contains("good morning"),"next message");check(!ms.next().contains("123456"),"sensitive message hidden");check(ms.previous().contains("good morning"),"previous message");check(IntentParser.parse("WhatsApp messages").query.equals("whatsapp"),"WhatsApp intent");check(IntentParser.parse("check sms").kind==IntentParser.Kind.CHECK_MESSAGES,"SMS check");check(!MessageSession.sensitive("Meet at 2026 event"),"ordinary number allowed");check(MessageSession.sensitive("OTP 123456"),"OTP protected");check(ms.resumePrompt().contains("తర్వాతి"),"resume current position");check(ms.loadSender(notifications,"Amma")==1,"sender selection");check(ms.next().contains("hello"),"selected sender");check(IntentParser.parse("read message from Daddy").kind==IntentParser.Kind.READ_SENDER,"sender command");check(IntentParser.parse("డాడీ మెసేజ్ చదువు").kind==IntentParser.Kind.READ_SENDER,"Telugu sender command");MessageSession inbox=new MessageSession();inbox.smartSummary(true);inbox.includePromotional(false);
 List<MessageSession.Item> batch=new ArrayList<>();for(int i=0;i<25;i++)batch.add(new MessageSession.Item("sms","AX-TELCOM-P","Enjoy unlimited Wi-Fi. Book now.",100+i));
 batch.add(new MessageSession.Item("sms","Amma","I got a job offer today!",1,false,true));
 batch.add(new MessageSession.Item("sms","AX-HOSPIT-S","Your appointment at the hospital is tomorrow at 10:30 AM.",2));
 batch.add(new MessageSession.Item("sms","AX-POWERB-S","Your electricity bill of Rs. 2,50,000 is due on December 15.",3));
 check(inbox.load(batch,"sms")==3,"filter after full scan");check(inbox.overview().contains("28")&&inbox.overview().contains("25 ప్రకటన"),"accurate counts");
 check(inbox.next().contains("ఉద్యోగ"),"personal priority and summary");check(inbox.next().contains("10 గంటల 30"),"medical time");check(inbox.next().contains("2,50,000"),"Indian amount");
 check(InboxUnderstanding.kind(new MessageSession.Item("sms","AX-HOSPIT-P","Your appointment has been cancelled. Book now.",1))==InboxUnderstanding.Kind.MEDICAL,"important overrides promo");
 check(InboxUnderstanding.spoken(new MessageSession.Item("sms","Amma","I will not come home tomorrow at 6 PM.",1,false,true)).contains("not come"),"retain negation");
 check(InboxUnderstanding.spoken(new MessageSession.Item("sms","AX-HOSPIT-S","Your appointment at the hospital is tomorrow at 10:30 AM. Bring reports.",1)).contains("Bring reports"),"retain extra instructions");
 List<ContactMatcher.Entry> people=Arrays.asList(
  new ContactMatcher.Entry("5","Nikhil Ace New","9876500005","mobile",null),
  new ContactMatcher.Entry("6","Meera Rao","9876500006","mobile",null),
  new ContactMatcher.Entry("7","Ravi Kumar","9876500007","mobile",null),
  new ContactMatcher.Entry("8","Ravi Office","9876500008","work",null));
 check(SpokenSender.requests("నిఖిల్ మెసేజ్ చదువు",Collections.emptyList()).get(0).readNow,"Telugu direct sender command");
 check(SpokenSender.requests("Nikhil message chaduvu",Collections.emptyList()).get(0).query.person.equals("nikhil"),"mixed direct sender command");
 check(SpokenSender.requests("నిఖిల్ నుంచి మెసేజ్ వచ్చిందా?",Collections.emptyList()).get(0).query.person.equals("నిఖిల్"),"Telugu sender history");
 check(SpokenSender.requests("మెసేజ్ వచ్చిందా",Arrays.asList("నిఖిల్ నుంచి మెసేజ్ వచ్చిందా")).get(0).query.person.equals("నిఖిల్"),"named alternative before generic inbox");
 check(SpokenSender.requests("stop",Arrays.asList("Nikhil message chaduvu")).isEmpty(),"do not override stop");
 check(SpokenSender.requests("call Ravi",Arrays.asList("Ravi message chaduvu")).isEmpty(),"do not override calling");
 check(SpokenSender.requests("read messages",Collections.emptyList()).isEmpty(),"generic inbox remains available");
 check(SpokenSender.find(Arrays.asList("నిఖిల్"),people).size()==1,"Telugu first name against saved English");
 List<SpokenSender.Match> spokenFull=SpokenSender.find(Arrays.asList("నిఖిల్ ఏస్ న్యూ"),people);
 check(spokenFull.size()==1&&spokenFull.get(0).needsConfirmation,"ask before using a weak cross-script match");
 check(SpokenSender.find(Arrays.asList("నిఖిల్ ఏస్ న్యూ","Nikhil Ace New"),people).size()==1&&!SpokenSender.find(Arrays.asList("నిఖిల్ ఏస్ న్యూ","Nikhil Ace New"),people).get(0).needsConfirmation,"use exact alternative");
 check(SpokenSender.find(Arrays.asList("మీరా"),people).get(0).contact.name.equals("Meera Rao"),"general Telugu name");
 check(SpokenSender.find(Arrays.asList("రవి"),people).size()==2,"duplicate first name asks");
 check(SpokenSender.find(Arrays.asList("Ravi Kumar","Ravi Office"),people,false).size()==2,"conflicting transcripts ask");
 check(SpokenSender.find(Arrays.asList("Nikhil Kumar"),people).isEmpty(),"do not discard explicit English surname");
 check(SpokenSender.find(Arrays.asList("no-match"),people).isEmpty(),"unknown sender never reads whole inbox");
 check(SpokenSender.identity("+91 98765 00005").equals(SpokenSender.identity("9876500005")),"same Indian number");
 check(SpokenSender.find(Arrays.asList("Nikhil Ace New","Ravi"),people).size()==1,"exact full primary beats unrelated alternate");
 check(SpokenSender.find(Arrays.asList("Nikhil Ace New","Ravi"),people,false).size()==3,"generic primary cannot silently pick a lower alternate");
 check(SpokenSender.find(Arrays.asList("Ravi Kumar","Ravi Office"),people,false).size()==2,"conflicting alternatives can be offered");
 check(SpokenSender.ordinal("రెండోది")==2&&SpokenSender.ordinal("first one")==1&&SpokenSender.ordinal("మూడోది")==3,"spoken numbered options");
 check(SpokenSender.ordinal("no") == 0 && SpokenSender.ordinal("2 minutes") == 0,"not a selection");
 List<ContactMatcher.Entry> similar=Arrays.asList(
  new ContactMatcher.Entry("n1","Neha Rao","7000000001","",null),
  new ContactMatcher.Entry("n2","Neha Roy","7000000002","",null),
  new ContactMatcher.Entry("n3","Neha Kapoor","7000000003","",null),
  new ContactMatcher.Entry("m1","Meera Shah","7000000004","",null),
  new ContactMatcher.Entry("a1","Alex D'Souza","7000000005","",null),
  new ContactMatcher.Entry("a2","Alex Miller","7000000006","",null));
 for(String heard:Arrays.asList("నేహా రాయ్ మిసేజ్ చదువు","నీహారవు మిసేజ్ చదువు")){
  List<SpokenSender.Request> commands=SpokenSender.requests(heard,Collections.emptyList());
  check(commands.size()==1&&commands.get(0).readNow&&!commands.get(0).query.whatsapp,"speech spelling variant remains named SMS");
  List<SpokenSender.Match> choices=SpokenSender.find(Collections.singletonList(commands.get(0).query.person),similar);
  check(choices.size()==2&&choices.get(0).contact.name.equals("Neha Rao")&&choices.get(1).contact.name.equals("Neha Roy")&&choices.stream().allMatch(m->m.needsConfirmation),"similar surnames ask, excluding unrelated surname");
 }
 for(String[] example:new String[][]{{"మీరాషా","Meera Shah"},{"ఎలక్స్ డిసోజా","Alex D'Souza"}}){
  List<SpokenSender.Match> choices=SpokenSender.find(Collections.singletonList(example[0]),similar);
  check(choices.size()==1&&choices.get(0).needsConfirmation&&choices.get(0).contact.name.equals(example[1]),"transcribed name only suggests a contact");
 }
 check(!SpokenSender.find(Collections.singletonList("Neha Roy"),similar).get(0).needsConfirmation,"exact name still takes priority");
 check(SpokenSender.find(Collections.singletonList("Neha Jones"),similar).isEmpty(),"unrelated English surname is not guessed");
 check(ContactMatcher.find("మీరాషా",similar).isEmpty(),"sender-only fuzzy logic does not change calling");
 List<ContactMatcher.Entry> joinedFull=Arrays.asList(
  new ContactMatcher.Entry("f1","Nikhil Ace New","7000000011","",null),
  new ContactMatcher.Entry("f2","Team Nikhil","7000000012","",null),
  new ContactMatcher.Entry("f3","Coach Nikhil","7000000013","",null),
  new ContactMatcher.Entry("f4","Ravi Rose New","7000000014","",null),
  new ContactMatcher.Entry("f5","Ravi Office","7000000015","",null));
 List<SpokenSender.Request> fullRequest=SpokenSender.requests("నిఖిల్ ఎస్న్యూ మెసేజ్ చదువు",Collections.emptyList());
 check(fullRequest.size()==1&&fullRequest.get(0).readNow,"joined full name stays a named SMS");
 List<SpokenSender.Match> fullMatches=SpokenSender.find(Collections.singletonList(fullRequest.get(0).query.person),joinedFull);
 check(fullMatches.size()==1&&fullMatches.get(0).contact.name.equals("Nikhil Ace New")&&fullMatches.get(0).needsConfirmation,"most likely full contact suggested before first-name matches");
 List<SpokenSender.Match> secondFull=SpokenSender.find(Collections.singletonList("రవి రోజ్న్యూ"),joinedFull);
 check(secondFull.size()==1&&secondFull.get(0).contact.name.equals("Ravi Rose New")&&secondFull.get(0).needsConfirmation,"phonetic spelling rules generalize beyond the reported contact");
 check(SpokenSender.find(Collections.singletonList("నిఖిల్"),joinedFull).size()==3,"first-name-only input still asks");
 check(!SpokenSender.find(Collections.singletonList("Nikhil Ace New"),joinedFull).get(0).needsConfirmation,"exact typed full name stays immediate");
 MessageSession callSession=new MessageSession();
 callSession.load(Arrays.asList(new MessageSession.Item("sms","Example Sender","First test note",2),
  new MessageSession.Item("sms","Example Sender","Second test note",1)),"sms");
 check(callSession.next().contains("First test note")&&callSession.next().contains("Second test note"),"read two SMS before calling");
 List<ContactMatcher.Entry> callContacts=Arrays.asList(
  new ContactMatcher.Entry("demo-sms","Example Sender","7000003001","",null),
  new ContactMatcher.Entry("demo-other","Demo Recipient","7000003002","",null));
 ConversationEngine callEngine=new ConversationEngine();callEngine.begin();
 ConversationEngine.Reply askWho=callEngine.accept("call cheyi",callContacts,null);
 check(askWho.effect==ConversationEngine.Effect.SPEAK&&askWho.text.equals("ఎవరికి కాల్ చేయాలి?")&&callEngine.state==ConversationEngine.State.CONTACT,
  "bare call asks for a name instead of using the sender");
 check(callEngine.accept("yes",callContacts,null).effect!=ConversationEngine.Effect.CALL,"no number chosen before user names a contact");
 callEngine.begin();
 check(callEngine.accept("కాల్ చే",callContacts,null).text.equals("ఎవరికి కాల్ చేయాలి?"),"clipped bare command asks who too");
 ConversationEngine.Reply confirmNamed=callEngine.accept("Demo Recipient",callContacts,null);
 check(confirmNamed.effect==ConversationEngine.Effect.SPEAK&&confirmNamed.text.contains("Demo Recipient")&&callEngine.state==ConversationEngine.State.CONFIRM,"confirm the contact named by the user");
 ConversationEngine.Reply approved=callEngine.accept("అవును",callContacts,null);
 check(approved.effect==ConversationEngine.Effect.CALL&&approved.number.equals("7000003002"),"dial only the separately confirmed contact");
 callEngine.accept("call Demo Recipient",callContacts,null);
 check(callEngine.accept("call cheyi",callContacts,null).text.equals("ఎవరికి కాల్ చేయాలి?"),"new bare call discards previous pending recipient");
 String[] namelessCalls={"phone chei","phone cheyi","phone cheyyi","call chei","ఫోన్ చెయి","ఫోన్ చెయ్",
  "ఫోన్ చేయ్","ఫోన్ చేయీ","ఫోను చెయ్","పోన్ చేయి","ఫోన్ చే","ఫోన్ చె","ఫోన్ చేయ","ఫోన్చేయి",
  "బుజ్జి ఫోన్ చెయి","phone చేయి","ఫోన్ chei","fone chei","కాల్ చెయి","కాల్ చేయ్","కాల్ చేయ"};
 for(String phrase:namelessCalls){
  IntentParser.Intent parsed=IntentParser.parse(phrase);
  check(parsed.kind==IntentParser.Kind.CALL&&parsed.query.isEmpty(),"bare call has no recipient: "+phrase);
  ConversationEngine fresh=new ConversationEngine();fresh.begin();
  check(fresh.accept(phrase,Collections.emptyList(),null).text.equals("ఎవరికి కాల్ చేయాలి?")
   &&fresh.state==ConversationEngine.State.CONTACT,"ask whom on first turn: "+phrase);
  ConversationEngine pending=new ConversationEngine();pending.begin();
  pending.accept("call Demo Recipient",callContacts,null);
  check(pending.state==ConversationEngine.State.CONFIRM,"fixture pending call");
  check(pending.accept(phrase,callContacts,null).text.equals("ఎవరికి కాల్ చేయాలి?")
   &&pending.state==ConversationEngine.State.CONTACT,"reset stale contact for "+phrase);
  check(pending.accept("yes",callContacts,null).effect!=ConversationEngine.Effect.CALL,"never dial without named recipient");
 }
 check(IntentParser.parse("Demo Recipient కి ఫోన్ చేయి").query.equals("demo recipient"),"keep explicit call recipient");
 check(IntentParser.parse("phone history").query.equals("history"),"do not swallow other phone utterances");
 check(IntentParser.parse("messages chaduvu").kind==IntentParser.Kind.READ,"keep message reading separate");
 ConversationEngine recoverCall=new ConversationEngine();recoverCall.begin();
 for(String transcript:Arrays.asList("phone chay","call chet","ఫోన్ చేసేయ్","ఫోన్ చెయీ")){
  recoverCall.begin();
  check(recoverCall.accept(transcript,callContacts,null).text.equals("ఎవరికి కాల్ చేయాలి?")
   &&recoverCall.state==ConversationEngine.State.CONTACT,"unresolved call transcript asks who: "+transcript);
  check(recoverCall.accept("yes",callContacts,null).effect!=ConversationEngine.Effect.CALL,"yes cannot place an unresolved call");
  check(recoverCall.accept("Demo Recipient",callContacts,null).text.contains("Demo Recipient")
   &&recoverCall.state==ConversationEngine.State.CONFIRM,"contact supplied after re-prompt still requires confirmation");
 }
 recoverCall.begin();recoverCall.accept("call",callContacts,null);
 check(recoverCall.accept("Unknown Test Contact",callContacts,null).text.contains("ఆ పేరు దొరకలేదు"),"unknown name supplied separately still says no match");
 recoverCall.begin();recoverCall.accept("call Demo Recipient",callContacts,null);
 check(recoverCall.accept("phone chay",callContacts,null).text.equals("ఎవరికి కాల్ చేయాలి?"),"unresolved new call clears pending recipient");
 check(recoverCall.accept("yes",callContacts,null).effect!=ConversationEngine.Effect.CALL,"old recipient was not retained");
 List<ContactMatcher.Entry> sharedFirst=Arrays.asList(
  new ContactMatcher.Entry("a","Anu Lake","7000003011","",null),
  new ContactMatcher.Entry("b","Anu Vale","7000003012","",null));
 recoverCall.begin();
 check(recoverCall.accept("phone Anu",sharedFirst,null).text.equals("ఎవరికి కాల్ చేయాలి?"),"uncertain inline fragment does not list unrelated contacts");
 check(recoverCall.accept("Anu",sharedFirst,null).text.contains("Anu Vale")&&recoverCall.state==ConversationEngine.State.CHOICE,"explicit name can still list matching contacts");
 check(IntentParser.callNeedsName(IntentParser.parse("phone Anu"),Arrays.asList("phone Anu","phone chei")),"online nameless alternative prompts for a name");
 check(!IntentParser.callNeedsName(IntentParser.parse("phone Anu Lake"),Arrays.asList("phone Anu Lake")),"clear named call still works");
 check(!IntentParser.callNeedsName(IntentParser.parse("read messages"),Arrays.asList("phone chei")),"a call alternative cannot hijack a read command");
 ConversationEngine fuzzyCall=new ConversationEngine();fuzzyCall.begin();
 check(fuzzyCall.accept("నిఖిల్ ఎస్న్యూ కి కాల్ చేయి",joinedFull,null).effect==ConversationEngine.Effect.SPEAK&&fuzzyCall.state==ConversationEngine.State.CONFIRM,"fuzzy full name can suggest a call target but must wait for consent");
 check(OfflineSpeechTiming.quietTailMillis(600,100)==800,"keep early pauses between name parts");
 check(OfflineSpeechTiming.quietTailMillis(2200,100)==800,"isolated noise does not speed up endpoint");
 check(OfflineSpeechTiming.quietTailMillis(2200,1100)==650,"shorten quiet tail after a full phrase");
 check(SpokenSender.recognitionLocale(false).equals("te-IN")&&SpokenSender.recognitionLocale(true).equals("en-IN"),"English only for name retry");
 check(SpokenSender.englishNameRequest("ఇంగ్లీష్")&&SpokenSender.englishNameRequest("English name")&&!SpokenSender.englishNameRequest("Nikhil"),"explicit language handoff");
 check(SpokenSender.find(Arrays.asList("Ravi","Nikhil Ace New"),people,false).get(0).contact.name.equals("Nikhil Ace New"),"full alternate outranks short names without hiding ambiguity");
 System.out.println("Core smoke tests passed.");
 }
}