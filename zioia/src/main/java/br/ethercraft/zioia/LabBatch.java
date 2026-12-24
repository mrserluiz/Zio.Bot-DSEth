package br.ethercraft.zioia;

import java.util.*;

final class LabBatch {
    record Parcel(int player, String item) {}
    static List<Parcel> plan(Map<String,String> pairs) {
        if (pairs.isEmpty() || pairs.size()>24) throw new IllegalArgumentException("Use 1 a 24 inscritos.");
        var list=new ArrayList<Parcel>();
        var ids=new TreeSet<>(pairs.keySet());
        int index=0;
        for (String id:ids) {
            String source=pairs.get(id);
            if (id.isBlank() || source==null || source.isBlank() ||
                (!source.equals("@zio") && (id.equals(source) || !id.equals(pairs.get(source)))))
                throw new IllegalArgumentException("Há inscrições sem par confirmado.");
            index++;
            for (String item:List.of("Picareta","Espada","Pá")) list.add(new Parcel(index,item));
        }
        return List.copyOf(list);
    }
}
