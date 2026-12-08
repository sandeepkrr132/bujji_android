package org.bujji.voice.core;

/** Never use an SMS notification display label as proof of a phone number. */
public final class SenderIdentity {
    private SenderIdentity() {}
    private static String normalizedNumber(String raw) {
        if (raw==null || !raw.matches("[+0-9 ().-]+")) return "";
        String n=raw.replaceAll("[ ().-]","");
        if(!n.matches("\\+?[0-9]{7,15}")) return "";
        return n.replaceFirst("^\\+?91(?=[0-9]{10}$)","");
    }
    public static boolean sameNumber(String a,String b) {
        String first=normalizedNumber(a);
        return !first.isEmpty() && first.equals(normalizedNumber(b));
    }
    public static boolean matchesNotification(MessageSession.Item item,boolean whatsapp,
                                              String selectedNumber,String selectedLabel) {
        if(item.group || !(whatsapp?"whatsapp":"sms").equals(item.source))return false;
        if(sameNumber(item.sender,selectedNumber))return true;
        // WhatsApp notifications can expose a title without a number. Allow only exact titles;
        // SMS lookups always need a number, since copied or ambiguous titles are not identity.
        String label=IntentParser.norm(selectedLabel);
        return whatsapp&&!label.isEmpty()&&label.equals(IntentParser.norm(item.sender));
    }
}
