package dev.shiva.player;

import java.io.*;
import java.net.*;
import java.util.concurrent.atomic.*;

public class BufferCheck {
    static final long LENGTH = 3000000000L;
    static final AtomicBoolean retry = new AtomicBoolean();
    static volatile boolean corrupt;

    static URL upstream() throws Exception {
        return new URL(null,"https://fixture.invalid/movie.mkv",new URLStreamHandler() {
            protected URLConnection openConnection(URL url) {
                return new HttpURLConnection(url) {
                    long start,end;
                    public void connect() {}
                    public void disconnect() {}
                    public boolean usingProxy() { return false; }
                    public int getResponseCode() {
                        String[] bounds = getRequestProperty("Range").substring(6).split("-");
                        start=Long.parseLong(bounds[0]);
                        end=Long.parseLong(bounds[1]);
                        if (start==777) retry.set(true);
                        return 206;
                    }
                    public String getHeaderField(String name) {
                        return corrupt ? "invalid" : "bytes "+start+"-"+end+"/"+LENGTH;
                    }
                    public InputStream getInputStream() {
                        byte[] bytes = new byte[start==0 ? 777 : (int)(end-start+1)];
                        for (int i=0; i<bytes.length; i++) bytes[i]=(byte)(start+i);
                        return new ByteArrayInputStream(bytes);
                    }
                };
            }
        });
    }

    static HttpURLConnection request(String address,String range) throws Exception {
        HttpURLConnection c = (HttpURLConnection)new URL(address).openConnection();
        c.setReadTimeout(5000);
        c.setRequestProperty("Range","bytes="+range);
        return c;
    }

    public static void main(String[] args) throws Exception {
        try (StreamBuffer server = new StreamBuffer(upstream(),LENGTH)) {
            String address=server.address();
            for (long start : new long[]{0,2400000000L,LENGTH-37}) {
                long end=Math.min(start+3500000,LENGTH-1);
                HttpURLConnection c=request(address,start+"-"+end);
                assert c.getResponseCode()==206;
                byte[] bytes=c.getInputStream().readAllBytes();
                assert bytes.length==end-start+1;
                for (int i=0;i<bytes.length;i++) assert bytes[i]==(byte)(start+i);
            }
            assert retry.get();
            assert request(address,LENGTH+"-").getResponseCode()==416;
            assert request(address+"x","0-9").getResponseCode()==404;
            corrupt=true;
            assert request(address,"100-199").getInputStream().read()==-1;
        }
        System.out.println("PASS: ordered playback, partial retry, long seek, EOF, invalid range, private path, wrong upstream range");
    }
}
