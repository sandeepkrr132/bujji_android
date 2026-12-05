package org.bujji.voice;
import android.content.*;import java.util.*;import org.json.*;import org.bujji.voice.core.*;
final class FamilyStore {
 static final class Member {final String id,relation,name,number,aliases;final boolean direct;Member(String i,String r,String n,String p,String a,boolean d){id=i;relation=r;name=n;number=p;aliases=a;direct=d;}}
 private final SharedPreferences prefs;FamilyStore(Context c){prefs=c.getSharedPreferences("family_memory",Context.MODE_PRIVATE);}
 boolean direct(){return prefs.getBoolean("direct",false);}void direct(boolean v){prefs.edit().putBoolean("direct",v).apply();}
 List<Member> list(){List<Member> l=new ArrayList<>();try{JSONArray a=new JSONArray(prefs.getString("members","[]"));for(int i=0;i<a.length();i++){JSONObject o=a.getJSONObject(i);l.add(new Member(o.getString("id"),o.getString("relation"),o.optString("name"),o.getString("number"),o.optString("aliases"),o.optBoolean("direct")));}}catch(JSONException e){throw new IllegalStateException("Family data could not be read",e);}return l;}
 boolean save(List<Member> l){try{JSONArray a=new JSONArray();for(Member m:l){JSONObject o=new JSONObject();o.put("id",m.id);o.put("relation",m.relation);o.put("name",m.name);o.put("number",m.number);o.put("aliases",m.aliases);o.put("direct",m.direct);a.put(o);}return prefs.edit().putString("members",a.toString()).commit();}catch(JSONException e){return false;}}
 static String key(String s){return ContactMatcher.phonetic(s).replaceAll("\\s+","");}
 static Set<String> keys(Member m){Set<String> k=new HashSet<>();for(String x:(m.relation+","+m.name+","+m.aliases).split(",")){String y=key(x.trim());if(!y.isEmpty())k.add(y);}return k;}
 List<Member> match(String q){Set<String> k=new HashSet<>();k.add(key(q));k.add(key(IntentParser.stripSuffix(q)));k.add(key(q.replaceFirst("(?i)(ki|ku)$","")));k.remove("");List<Member> out=new ArrayList<>();for(Member m:list())if(!Collections.disjoint(k,keys(m)))out.add(m);return out;}
}