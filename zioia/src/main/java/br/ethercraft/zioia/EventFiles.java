package br.ethercraft.zioia;
import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.Properties;

final class EventFiles {
    static Properties read(Path path) throws IOException {
        var p=new Properties();
        if (Files.exists(path)) try(var input=Files.newInputStream(path)){p.load(input);}
        return p;
    }
    static void save(Path path,Properties p)throws IOException {
        Files.createDirectories(path.getParent());
        Path tmp=Files.createTempFile(path.getParent(),"saving-",".tmp");
        try {
            try(var output=Files.newOutputStream(tmp)){p.store(output,null);}
            try(var channel=FileChannel.open(tmp, StandardOpenOption.WRITE)){channel.force(true);}
            Files.move(tmp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally {Files.deleteIfExists(tmp);}
    }
}
