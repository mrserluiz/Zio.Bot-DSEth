package br.ethercraft.zioia;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import static br.ethercraft.zioia.GiftRecord.State.*;

class EventTest {
    private GiftRecord.Order order(String run,int i,boolean npc){
        return new GiftRecord.Order("natal_2026",run,"u",i,npc,"ethermoveis:natal_2026_picareta",
            "Estrela de Armênia","Felicidades!","ethermoveis:presente_02");
    }
    @Test void distinctIds(){
        var ids=new HashSet<String>();
        for(int i=0;i<3;i++)for(boolean npc:List.of(true,false))assertTrue(ids.add(order("teste",i,npc).id()));
        assertTrue(ids.add(order("",0,false).id()));
        assertFalse(ids.add(order("teste",0,false).id()));
        assertTrue(ids.add(order("outro",0,false).id()));
    }
    @Test void recovery(@TempDir Path d)throws Exception{
        var r=new GiftRecord(d,order("teste",1,false));
        r.owner=UUID.randomUUID();r.nick="Pessoa";
        var s=new GiftRecord.Spot(UUID.randomUUID(),-521.5,69,923.5,UUID.randomUUID(),UUID.randomUUID());
        r.save(TREE,s);
        var again=GiftRecord.load(r.file);
        assertEquals(s,again.spot);assertEquals(r.order,again.order);
        assertFalse(again.usable(r.owner));
        again.authorized=true;again.freshUntil=Long.MAX_VALUE;
        assertFalse(again.usable(UUID.randomUUID()));assertTrue(again.usable(r.owner));
        again.save(REVIEW,s);
        assertTrue(GiftRecord.load(r.file).terminal());
        again.save(QUEUED,null);assertNull(GiftRecord.load(r.file).spot);
        again.save(DELIVERED,null);assertTrue(GiftRecord.load(r.file).terminal());
    }
    @Test void noAdminOverride(@TempDir Path d){
        var r=new GiftRecord(d,order("teste",0,true));
        r.owner=UUID.randomUUID();r.authorized=true;r.freshUntil=Long.MAX_VALUE;
        assertFalse(r.usable(r.owner));
    }
    @Test void boundaries(){
        var from=Instant.parse("2026-12-25T03:00:00Z");var end=Instant.parse("2026-12-31T03:00:00Z");
        var e=new EventEngine.Event("n","N",true,from,end,List.of(),"s",Map.of(),List.of(),true,true,true,true);
        assertEquals("scheduled",e.phase(from.minusSeconds(1)));
        assertEquals("delivery",e.phase(from));assertEquals("delivery",e.phase(end.minusMillis(1)));
        assertEquals("fallback",e.phase(end));
    }
    @Test void conditionalWrites(){
        var doc=Portal.parse("minecraftIdentity/u",null);
        assertFalse(doc.put("state","pending").getAsJsonObject("currentDocument").get("exists").getAsBoolean());
        var pending=new Portal.Doc(doc.path(),"v1",Portal.object("code",Portal.object("stringValue","123")));
        var write=pending.put("state","verified","code",null);
        assertFalse(write.getAsJsonObject("update").getAsJsonObject("fields").has("code"));
        assertEquals("v1",write.getAsJsonObject("currentDocument").get("updateTime").getAsString());
        assertTrue(pending.delete().has("currentDocument"));
        assertThrows(IllegalArgumentException.class,()->Portal.key("a/../../b"));
    }
}
