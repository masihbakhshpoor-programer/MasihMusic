package com.masihbakhshpoor.masihmusic;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.HashMap;
import java.util.Map;

// Tiny localhost HTTP server that streams MediaStore audio to the WebView
// with Range support and CORS headers, so HTML5 audio (and the WebAudio
// equalizer) can actually play and seek local songs.
public class LocalAudioServer {
    private final ContentResolver resolver;
    private ServerSocket serverSocket;
    private Thread thread;
    private volatile boolean running = false;
    private int port = -1;

    public LocalAudioServer(ContentResolver resolver) {
        this.resolver = resolver;
    }

    public synchronized void start() {
        if (running) return;
        try {
            serverSocket = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
            port = serverSocket.getLocalPort();
            running = true;
            thread = new Thread(() -> {
                while (running) {
                    try {
                        Socket client = serverSocket.accept();
                        new Thread(() -> handle(client)).start();
                    } catch (IOException e) {
                        if (!running) break;
                    }
                }
            });
            thread.start();
        } catch (IOException e) {
            port = -1;
        }
    }

    public String baseUrl() {
        return port > 0 ? "http://127.0.0.1:" + port : null;
    }

    private void handle(Socket client) {
        try {
            InputStream in = client.getInputStream();
            OutputStream out = client.getOutputStream();
            BufferedReader reader = new BufferedReader(new InputStreamReader(in));
            String requestLine = reader.readLine();
            if (requestLine == null) { client.close(); return; }
            Map<String, String> headers = new HashMap<>();
            String line;
            while ((line = reader.readLine()) != null && !line.isEmpty()) {
                int idx = line.indexOf(':');
                if (idx > 0) headers.put(line.substring(0, idx).trim().toLowerCase(),
                        line.substring(idx + 1).trim());
            }
            String[] parts = requestLine.split(" ");
            String path = parts.length > 1 ? parts[1] : "";
            // Expect /audio/<id>
            long id = -1;
            if (path.startsWith("/audio/")) {
                try { id = Long.parseLong(path.substring("/audio/".length()).split("[/?]")[0]); }
                catch (NumberFormatException ignored) {}
            }
            if (id < 0) {
                writeText(out, 404, "Not Found");
                client.close();
                return;
            }
            Uri contentUri = ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id);
            String mime = resolver.getType(contentUri);
            if (mime == null) mime = "audio/mpeg";

            ParcelFileDescriptor pfd = resolver.openFileDescriptor(contentUri, "r");
            if (pfd == null) { writeText(out, 404, "Not Found"); client.close(); return; }
            long fileSize = pfd.getStatSize();
            FileInputStream fis = new FileInputStream(pfd.getFileDescriptor());

            long start = 0, end = fileSize - 1;
            boolean partial = false;
            String range = headers.get("range");
            if (range != null && range.startsWith("bytes=")) {
                try {
                    String[] r = range.substring(6).split("-", 2);
                    if (!r[0].isEmpty()) start = Long.parseLong(r[0]);
                    if (r.length > 1 && !r[1].isEmpty()) end = Long.parseLong(r[1]);
                    if (end >= fileSize) end = fileSize - 1;
                    if (start <= end) partial = true;
                } catch (NumberFormatException ignored) {
                    start = 0; end = fileSize - 1; partial = false;
                }
            }
            long length = end - start + 1;
            StringBuilder head = new StringBuilder();
            head.append(partial ? "HTTP/1.1 206 Partial Content\r\n" : "HTTP/1.1 200 OK\r\n");
            head.append("Content-Type: ").append(mime).append("\r\n");
            head.append("Content-Length: ").append(length).append("\r\n");
            head.append("Accept-Ranges: bytes\r\n");
            if (partial) head.append("Content-Range: bytes ")
                    .append(start).append("-").append(end).append("/").append(fileSize).append("\r\n");
            head.append("Access-Control-Allow-Origin: *\r\n");
            head.append("Access-Control-Allow-Headers: Range\r\n");
            head.append("Access-Control-Expose-Headers: Content-Range, Content-Length, Accept-Ranges\r\n");
            head.append("Connection: close\r\n\r\n");
            out.write(head.toString().getBytes("UTF-8"));

            if (start > 0) skipFully(fis, start);
            byte[] buf = new byte[16384];
            long remaining = length;
            while (remaining > 0) {
                int read = fis.read(buf, 0, (int) Math.min(buf.length, remaining));
                if (read < 0) break;
                out.write(buf, 0, read);
                remaining -= read;
            }
            out.flush();
            fis.close();
            pfd.close();
            client.close();
        } catch (Exception e) {
            try { client.close(); } catch (Exception ignored) {}
        }
    }

    private void skipFully(InputStream in, long n) throws IOException {
        long skipped = 0;
        while (skipped < n) {
            long s = in.skip(n - skipped);
            if (s <= 0) {
                if (in.read() < 0) break;
                s = 1;
            }
            skipped += s;
        }
    }

    private void writeText(OutputStream out, int code, String text) throws IOException {
        byte[] body = text.getBytes("UTF-8");
        String head = "HTTP/1.1 " + code + " " + text + "\r\n"
                + "Content-Type: text/plain\r\n"
                + "Content-Length: " + body.length + "\r\n"
                + "Access-Control-Allow-Origin: *\r\n"
                + "Connection: close\r\n\r\n";
        out.write(head.getBytes("UTF-8"));
        out.write(body);
        out.flush();
    }
}
