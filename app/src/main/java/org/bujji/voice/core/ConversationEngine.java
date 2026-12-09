package org.bujji.voice.core;
import java.util.*;
public final class ConversationEngine {
 public enum State {COMMAND, CONTACT, CHOICE, CONFIRM}
 public enum Effect {SPEAK, CALL, END}
 public static final class Reply {public final Effect effect;public final String text,number;Reply(Effect e,String t,String n){effect=e;text=t;number=n;}}
 public State state=State.COMMAND; private ContactMatcher.Entry selected;private List<ContactMatcher.Entry> choices=Collections.emptyList();private int attempts;private String lastMessage; private boolean callFollowUp;
 public static final String CALL_CANCELLED="సరే, కాల్ చేయలేదు. ఇంకేమైనా చేయాలా?";
 public void reset(){state=State.COMMAND;selected=null;choices=Collections.emptyList();attempts=0;lastMessage=null;callFollowUp=false;}
 public boolean awaitingCallFollowUp(){return callFollowUp;}
 public boolean callInProgress(){return state==State.CONTACT||state==State.CHOICE||state==State.CONFIRM;}
 public Reply cancelCall(){reset();callFollowUp=true;return say(CALL_CANCELLED);}
 private Reply say(String t){return new Reply(Effect.SPEAK,t,null);}
 private Reply end(String t){reset();return new Reply(Effect.END,t,null);}
 public Reply begin(){reset();return say("నమస్కారం, నేను బుజ్జిని. ఫోన్ చేయాలా, మెసేజ్ చదవాలా? బీప్ వచ్చిన తర్వాత మాట్లాడండి.");}
 private Reply askContact(){selected=null;choices=Collections.emptyList();state=State.CONTACT;return say("ఎవరికి కాల్ చేయాలి?");}
 private Reply confirm(ContactMatcher.Entry e){selected=e;state=State.CONFIRM;attempts=0;return say(e.spokenLabel()+" కి ఫోన్ చేయాలా? అవును లేదా వద్దు చెప్పండి.");}
 private Reply lookup(String q,List<ContactMatcher.Entry> contacts,boolean fromCallCommand){if(q.isEmpty())return askContact();List<ContactMatcher.Entry> found=ContactMatcher.find(q,contacts);if(found.isEmpty())for(SpokenSender.Match m:SpokenSender.find(Collections.singletonList(q),contacts))found.add(m.contact);if(found.isEmpty()){if(fromCallCommand)return askContact();state=State.CONTACT;return say("ఆ పేరు దొరకలేదు. మరో పేరు చెప్పండి.");}if(found.size()==1)return confirm(found.get(0));
 if(fromCallCommand&&(found.size()>3||found.stream().anyMatch(e->!strongInlineName(q,e))))return askContact();
 if(found.size()>3){state=State.CONTACT;return say("చాలా పేర్లు ఉన్నాయి. పూర్తి పేరు చెప్పండి.");}choices=found;state=State.CHOICE;StringBuilder s=new StringBuilder("ఎవరికి కాల్ చేయాలి? ");String[] ord={"మొదటిది","రెండోది","మూడోది"};for(int i=0;i<found.size();i++)s.append(ord[i]).append(" ").append(found.get(i).spokenLabel()).append(". ");return say(s+(found.size()==2?"మొదటిది లేదా రెండోది చెప్పండి.":"మొదటిది, రెండోది లేదా మూడోది చెప్పండి."));}
 private static boolean strongInlineName(String q,ContactMatcher.Entry e){
  if(ContactMatcher.score(q,e.name)>=95)return true;
  return e.aliases.stream().anyMatch(alias->ContactMatcher.score(q,alias)>=95);
 }
 public Reply retry(){if(++attempts>=2)return end("స్పష్టంగా వినిపించలేదు. అవసరమైతే మళ్ళీ నొక్కండి.");if(callFollowUp)return say("ఇంకేమైనా చేయాలా? లేకపోతే వద్దు చెప్పండి.");switch(state){case CONTACT:return say("ఎవరికి కాల్ చేయాలి? పేరు చెప్పండి.");case CHOICE:return say(choices.size()==2?"మొదటిది లేదా రెండోది చెప్పండి.":"మొదటిది, రెండోది లేదా మూడోది చెప్పండి.");case CONFIRM:return say("అవునా, వద్దా?");default:return say("ఫోన్ చేయాలా, మెసేజ్ చదవాలా?");}}
 public Reply accept(String raw,List<ContactMatcher.Entry> contacts,String message){
 IntentParser.Intent in=IntentParser.parse(raw);String s=IntentParser.norm(raw);
 if(in.kind==IntentParser.Kind.STOP)return end("సరే.");
 if(in.kind==IntentParser.Kind.NO)return callInProgress()?cancelCall():end("సరే.");
 if(in.kind==IntentParser.Kind.CALL||in.kind==IntentParser.Kind.READ||in.kind==IntentParser.Kind.REPEAT)callFollowUp=false;
 if(in.kind==IntentParser.Kind.CALL&&in.query.isEmpty()){reset();return askContact();}
 if(state==State.CONFIRM){if(in.kind==IntentParser.Kind.YES&&selected!=null){String n=selected.number;reset();return new Reply(Effect.CALL,"సరే, ఫోన్ చేస్తున్నాను.",n);}if(in.kind==IntentParser.Kind.CALL&&!in.query.isEmpty()){selected=null;attempts=0;return lookup(in.query,contacts,true);}return retry();}
 if(in.kind==IntentParser.Kind.CALL){attempts=0;return lookup(in.query,contacts,true);}
 if(in.kind==IntentParser.Kind.READ){state=State.COMMAND;attempts=0;lastMessage=message;return say(message==null?"చదవడానికి మెసేజ్ లేదు.":"మెసేజ్: "+message);}
 if(in.kind==IntentParser.Kind.REPEAT){attempts=0;return say(lastMessage==null?"మళ్ళీ చదవడానికి మెసేజ్ లేదు.":lastMessage);}
 if(state==State.CHOICE){int i=Arrays.asList("మొదటిది","రెండోది","మూడోది").indexOf(s);if(i<0)i=Arrays.asList("first","second","third").indexOf(s);if(i<0)i=Arrays.asList("1","2","3").indexOf(s);if(i>=0&&i<choices.size())return confirm(choices.get(i));List<ContactMatcher.Entry> m=ContactMatcher.find(s,choices);if(m.size()==1)return confirm(m.get(0));return retry();}
 if(state==State.CONTACT&&in.kind==IntentParser.Kind.UNKNOWN&&!s.isEmpty()){if(attempts>=2)return end("పేరు దొరకలేదు. మళ్ళీ నొక్కండి.");attempts++;return lookup(s,contacts,false);}
 return retry();
 }
}