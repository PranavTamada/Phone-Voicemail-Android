package app.iris;

import java.util.*;

// Only a matching phone number AND provider contact ID can update a linked card.
final class ContactNames {
    static final class Entry {
        final String key,name;
        Entry(String key,String name){this.key=key;this.name=name;}
    }
    private final Map<String,Map<String,String>> rows=new HashMap<>();
    void add(String number,String key,String name){
        if(key==null||key.isEmpty()||name==null||name.trim().isEmpty())return;
        rows.computeIfAbsent(number,k->new LinkedHashMap<>()).put(key,name.trim());
    }
    Entry match(String number,String linked){
        Map<String,String> options=rows.get(number);
        if(options==null)return null;
        if(linked==null){
            if(options.size()!=1)return null;
            linked=options.keySet().iterator().next();
        }
        String name=options.get(linked);
        return name==null?null:new Entry(linked,name);
    }
}
