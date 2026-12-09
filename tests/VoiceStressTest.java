import java.util.*;
import org.bujji.voice.core.*;

/** Deterministic simulated transcripts, fake contacts and fabricated messages only. */
public final class VoiceStressTest {
    static final String WHO="ఎవరికి కాల్ చేయాలి?";
    static final List<ContactMatcher.Entry> CONTACTS=Arrays.asList(
        new ContactMatcher.Entry("a","Demo Alpha","7000003001","",Collections.singletonList("Tester")),
        new ContactMatcher.Entry("b","Demo Beta","7000003002","",null),
        new ContactMatcher.Entry("c","Nila North","7000003003","",null),
        new ContactMatcher.Entry("d","Nila South","7000003004","",null));
    static final String[] BARE={"phone chei","ఫోన్ చెయ్","call cheyi","కాల్ చేయ్","phone chay","call chet","ఫోన్ చేసేయ్","phone"};
    static final String[] DISTRACTORS={"yes please wait","no","cancel","ఆపు","వద్దు","thanks","this is not a name","repeat","message chaduvu","yes","అవును","first","second"};
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args){
        Random random=new Random(10791);
        int calls=0,messages=0;
        for(int i=0;i<600;i++){
            ConversationEngine e=new ConversationEngine();e.begin();
            if(random.nextBoolean())e.accept("call Demo Alpha",CONTACTS,null);
            String q=BARE[random.nextInt(BARE.length)];
            check(WHO.equals(e.accept(q,CONTACTS,null).text),"bare call clears any prior callee "+q);
            int k=1+random.nextInt(5);
            for(int j=0;j<k;j++) {
                String noise=DISTRACTORS[random.nextInt(DISTRACTORS.length)];
                check(e.accept(noise,CONTACTS,null).effect!=ConversationEngine.Effect.CALL,"unconfirmed call");
                calls++;
            }
            e.reset();
            check(e.accept("call Demo Beta",CONTACTS,null).effect!=ConversationEngine.Effect.CALL,"named command needs confirmation");
            check(e.accept("అవును",CONTACTS,null).number.equals("7000003002"),"only confirmed intended recipient");
            check(e.accept("yes",CONTACTS,null).effect!=ConversationEngine.Effect.CALL,"no duplicate call");
            calls+=3;
        }
        for(String q:Arrays.asList("wifey message chadivu","wifey message చదువు","వైఫీ మిసేజ్ చదువు","wife sms chadivu")){
            List<SpokenSender.Request> req=SpokenSender.requests(q,Arrays.asList("Demo Alpha message chaduvu"));
            check(!req.isEmpty()&&RelationshipMeaning.wifeNickname(req.get(0).query.person)
                    &&req.stream().allMatch(x->RelationshipMeaning.wifeNickname(x.query.person)), "mixed-script nickname stays sender-scoped: "+q);
        }
        check(SpokenSender.find(Collections.singletonList("wife"),CONTACTS).isEmpty(),"unlinked wife nickname never guesses a sender");
        ContactMatcher.Entry w=new ContactMatcher.Entry("w","Wifey","7000003005","",null);
        List<SpokenSender.Match> matched=SpokenSender.find(Collections.singletonList("వైఫీ"),Collections.singletonList(w));
        check(matched.size()==1&&matched.get(0).needsConfirmation,"spouse recognition variant requires confirmation");
        check(!SpokenSender.find(Collections.singletonList("wifey"),Collections.singletonList(w)).get(0).needsConfirmation,"exact saved nickname");
        check(SenderIdentity.sameNumber("+91 (70000) 03001","7000003001"),"India number formats");
        check(!SenderIdentity.sameNumber("FLOWERS","3569377"),"alphanumeric sender ID cannot masquerade as a number");
        check(!SenderIdentity.matchesNotification(new MessageSession.Item("sms","Demo Alpha","Fake same label",0),false,"7000003001","Demo Alpha"),"SMS requires number, not title");
        check(!SenderIdentity.matchesNotification(new MessageSession.Item("whatsapp","7000003001","Other source",0),false,"7000003001","Demo Alpha"),"named SMS cannot include WhatsApp");
        check(!SenderIdentity.matchesNotification(new MessageSession.Item("sms","7000003002","Other number",0),false,"7000003001","Demo Alpha"),"named SMS excludes other numbers");
        check(SenderIdentity.matchesNotification(new MessageSession.Item("sms","+91 7000003001","Right number",0),false,"7000003001","Demo Alpha"),"named SMS allows verified number");
        for(int i=0;i<300;i++){
            List<MessageSession.Item> inputs=new ArrayList<>();
            inputs.add(new MessageSession.Item("sms","Demo Alpha","Your OTP is 892733",30));
            inputs.add(new MessageSession.Item("sms","Demo Alpha","Meeting at noon",20));
            inputs.add(new MessageSession.Item("sms","Demo Beta","Other sender only",10));
            inputs.add(new MessageSession.Item("whatsapp","Demo Alpha","Wrong source",40));
            Collections.shuffle(inputs,random);
            MessageSession session=new MessageSession();
            check(session.load(inputs,"sms")==3,"SMS source count");
            for(int j=0;j<3;j++){
                String spoken=session.next();
                check(!spoken.contains("892733"),"OTP not emitted");
                check(!spoken.contains("Wrong source"),"WhatsApp excluded");
                messages+=2;
            }
            List<MessageSession.Item> identity=new ArrayList<>();
            for(MessageSession.Item item:inputs)if("sms".equals(item.source)&&"Demo Alpha".equals(item.sender))identity.add(item);
            check(session.load(identity,"sms")==2,"matched sender fixture produces isolated inbox");
            for(int j=0;j<2;j++)check(!session.next().contains("Other sender only"),"other sender not read");
            messages+=3;
        }
        System.out.println("Deterministic call safety checks="+calls+"; SMS source/privacy/session checks="+messages);
    }
}
