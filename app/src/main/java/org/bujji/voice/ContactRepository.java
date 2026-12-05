package org.bujji.voice;
import android.content.Context;import android.content.SharedPreferences;import android.database.Cursor;import android.provider.ContactsContract.CommonDataKinds.Phone;import java.util.*;import org.bujji.voice.core.ContactMatcher;
final class ContactRepository {
 private final Context context;private final SharedPreferences prefs;
 ContactRepository(Context c,SharedPreferences p){context=c;prefs=p;}
 List<ContactMatcher.Entry> load(){List<ContactMatcher.Entry> out=new ArrayList<>();
 try(Cursor c=context.getContentResolver().query(Phone.CONTENT_URI,new String[]{Phone.CONTACT_ID,Phone.DISPLAY_NAME,Phone.NUMBER,Phone.TYPE,Phone.LABEL},null,null,null)){
 if(c!=null)while(c.moveToNext()){String id=c.getString(0),name=c.getString(1),raw=c.getString(2);if(name==null||raw==null||!raw.matches("[+0-9 ()-]+"))continue;String num=raw.replaceAll("[^+0-9]","");if(!num.matches("\\+?[0-9]{3,15}"))continue;String label=Phone.getTypeLabel(context.getResources(),c.getInt(3),c.getString(4)).toString();List<String> aliases=new ArrayList<>();for(Map.Entry<String,?> e:prefs.getAll().entrySet())if(e.getKey().startsWith("alias:")&&name.equalsIgnoreCase(String.valueOf(e.getValue())))aliases.add(e.getKey().substring(6));out.add(new ContactMatcher.Entry(id,name,num,label,aliases));}}
 return out;}
}