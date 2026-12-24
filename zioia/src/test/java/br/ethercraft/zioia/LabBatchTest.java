package br.ethercraft.zioia;
import java.util.*;
class LabBatchTest {
    @org.junit.jupiter.api.Test void validatesBatch(){
        var pairs=new HashMap<String,String>();
        for(int i=0;i<12;i++)pairs.put("id"+i,"id"+(i^1));
        var list=LabBatch.plan(pairs);
        if(list.size()!=36||new HashSet<>(list).size()!=36)throw new AssertionError();
        pairs.put("last","@zio");
        if(LabBatch.plan(pairs).size()!=39)throw new AssertionError();
        for(String invalid:List.of("","last","id2","absent")){
            pairs.put("last",invalid);
            try{LabBatch.plan(pairs);throw new AssertionError();}catch(IllegalArgumentException ok){}
        }
        System.out.println("OK: 36, 39, invalid pairs rejected");
    }
}