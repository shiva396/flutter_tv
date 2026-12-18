package dev.shiva.player;

import java.net.*;
import java.util.concurrent.*;

public class DecodeCheck {
    public static void main(String[] args) throws Exception {
        URL url = URI.create(args[0]).toURL();
        if (!"archive.org".equals(url.getHost())) throw new IllegalArgumentException();
        try (StreamBuffer buffer = new StreamBuffer(url, Long.parseLong(args[1]))) {
            Process decode = new ProcessBuilder("ffmpeg","-nostdin","-hide_banner","-loglevel","error",
                    "-cpucount","1","-protocol_whitelist","http,tcp","-i",buffer.address(),
                    "-map","0:v:0","-frames:v","1","-f","framemd5","v"+args[2],
                    "-map","0:a:0","-frames:a","1","-f","framemd5","a"+args[2])
                    .redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if (!decode.waitFor(30,TimeUnit.SECONDS)) {
                decode.destroyForcibly();
                throw new TimeoutException();
            }
            if (decode.exitValue()!=0) throw new IllegalStateException();
        }
    }
}
