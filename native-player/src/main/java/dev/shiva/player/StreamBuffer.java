package dev.shiva.player;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

/** One private, seekable loopback URL per movie. Never accepts a client-supplied upstream. */
final class StreamBuffer implements Closeable {
    private static final int BLOCK = 1024 * 1024;
    private static final Pattern RANGE = Pattern.compile("(?im)^Range: *bytes=([0-9]+)-([0-9]*) *$");
    private final URL source;
    private final long length;
    private final ServerSocket server;
    private final String path;
    private final ExecutorService fetchers = Executors.newFixedThreadPool(3);
    private final ExecutorService clients = new ThreadPoolExecutor(0,2,10,TimeUnit.SECONDS,
            new SynchronousQueue<>(),new ThreadPoolExecutor.AbortPolicy());
    private final Set<Socket> sockets = ConcurrentHashMap.newKeySet();
    private final Set<HttpURLConnection> requests = ConcurrentHashMap.newKeySet();
    private volatile boolean closed;
    private volatile URL target;
    private volatile boolean delivered;

    StreamBuffer(URL source,long length) throws IOException {
        if (!"https".equals(source.getProtocol()) || length <= 0) throw new IOException("Invalid media");
        this.source = target = source;
        this.length = length;
        path = "/" + UUID.randomUUID() + (source.getPath().endsWith(".mkv") ? ".mkv" : ".mp4");
        server = new ServerSocket(0,3,InetAddress.getByName("127.0.0.1"));
        new Thread(this::accept,"MovieBuffer").start();
    }

    String address() { return "http://127.0.0.1:" + server.getLocalPort() + path; }
    boolean started() { return delivered; }

    private void accept() {
        while (!closed) {
            try {
                Socket socket = server.accept();
                sockets.add(socket);
                try { clients.execute(() -> serve(socket)); }
                catch (RejectedExecutionException busy) { sockets.remove(socket); socket.close(); }
            } catch (IOException stop) { break; }
        }
    }

    private static void write(OutputStream out,String headers) throws IOException {
        out.write(headers.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
    }

    private void serve(Socket socket) {
        Queue<Future<byte[]>> pending = new ArrayDeque<>();
        try (Socket owned = socket) {
            owned.setSoTimeout(6000);
            InputStream in = new BufferedInputStream(owned.getInputStream());
            OutputStream out = owned.getOutputStream();
            StringBuilder lines = new StringBuilder();
            while (lines.length()<8192) {
                int v = in.read();
                if (v<0) return;
                if (v!='\r') lines.append((char)v);
                if (v=='\n' && lines.length()>1 && lines.charAt(lines.length()-2)=='\n') break;
            }
            String request = lines.toString();
            boolean head = request.startsWith("HEAD " + path + " HTTP/");
            if (!request.endsWith("\n\n") || (!head && !request.startsWith("GET " + path + " HTTP/"))) {
                write(out,"HTTP/1.1 404 Not Found\r\nConnection: close\r\n\r\n");
                return;
            }
            Matcher range = RANGE.matcher(request);
            boolean partial = range.find();
            long start = partial ? Long.parseLong(range.group(1)) : 0;
            long end = partial && !range.group(2).isEmpty()
                    ? Math.min(length-1,Long.parseLong(range.group(2))) : length-1;
            if (start>end || (!partial && request.toLowerCase(Locale.ROOT).contains("\nrange:"))) {
                write(out,"HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */" + length + "\r\n\r\n");
                return;
            }
            write(out,"HTTP/1.1 " + (partial ? "206 Partial Content\r\nContent-Range: bytes " +
                    start + "-" + end + "/" + length : "200 OK") +
                    "\r\nAccept-Ranges: bytes\r\nContent-Type: " +
                    (path.endsWith(".mkv") ? "video/x-matroska" : "video/mp4") +
                    "\r\nContent-Length: " + (end-start+1) + "\r\nConnection: close\r\n\r\n");
            if (head) return;
            long next = start;
            while (!closed && (next<=end || !pending.isEmpty())) {
                while (pending.size()<3 && next<=end) {
                    long offset = next;
                    int amount = (int)Math.min(next == start ? 65536 : BLOCK,end-next+1);
                    pending.add(fetchers.submit(() -> readBlock(offset,amount)));
                    next += amount;
                    if (offset == start) break;
                }
                byte[] block = pending.element().get();
                pending.remove();
                out.write(block);
                if (!delivered) System.out.println("MovieBuffer streaming");
                delivered = true;
            }
        } catch (IOException | ExecutionException | InterruptedException | RejectedExecutionException |
                 CancellationException | NumberFormatException stopped) {
            // Closing this response lets the decoder retry or request another offset.
        } finally {
            for (Future<?> f : pending) f.cancel(true);
            sockets.remove(socket);
        }
    }

    private byte[] readBlock(long offset,int size) throws IOException {
        byte[] block = new byte[size];
        int filled = 0;
        long end = offset+size-1;
        for (int attempt=0; attempt<3; attempt++) {
            if (closed || Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
            HttpURLConnection connection = (HttpURLConnection)target.openConnection();
            requests.add(connection);
            try {
                connection.setConnectTimeout(6000);
                connection.setReadTimeout(10000);
                connection.setRequestProperty("Accept-Encoding","identity");
                connection.setRequestProperty("Range","bytes=" + (offset+filled) + "-" + end);
                String expected = "bytes " + (offset+filled) + "-" + end + "/" + length;
                if (connection.getResponseCode()!=206 || !expected.equals(connection.getHeaderField("Content-Range"))
                        || !"https".equals(connection.getURL().getProtocol())) {
                    System.out.println("MovieBuffer bad response " + connection.getResponseCode());
                    throw new IOException("Bad range");
                }
                target = connection.getURL();
                try (InputStream input = connection.getInputStream()) {
                    while (filled<size) {
                        if (closed || Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
                        int count = input.read(block,filled,size-filled);
                        if (count<0) throw new EOFException();
                        filled += count;
                    }
                }
                return block;
            } catch (IOException failed) {
                if (!closed) System.out.println("MovieBuffer retry " + attempt + " " + failed.getClass().getSimpleName());
                target = source;
                if (attempt==2) throw failed;
            } finally {
                requests.remove(connection);
                connection.disconnect();
            }
        }
        throw new IOException("Incomplete transfer");
    }

    @Override public void close() {
        closed = true;
        try { server.close(); } catch (IOException ignored) {}
        for (Socket s : sockets) try { s.close(); } catch (IOException ignored) {}
        clients.shutdownNow();
        fetchers.shutdownNow();
        new Thread(() -> {
            for (HttpURLConnection c : requests) c.disconnect();
        },"CloseBuffer").start();
    }
}
