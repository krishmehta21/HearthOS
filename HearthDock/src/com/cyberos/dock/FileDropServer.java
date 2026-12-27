package com.cyberos.dock;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaScannerConnection;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Build;
import android.os.Environment;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Lightweight zero-dependency LAN HTTP upload server for HearthOS.
 * Binds only to the active Wi-Fi IPv4 interface on port 8080 with a per-session 4-digit PIN.
 */
public class FileDropServer {

    public static final int PORT = 8080;

    private static final int BUFFER_SIZE = 16 * 1024;
    private static final long MAX_UPLOAD_BYTES = 500L * 1024L * 1024L;
    private static final int MAX_WORKERS = 2;
    private static final int SOCKET_TIMEOUT_MS = 30_000;
    private static final int MAX_HEADER_LINE = 8192;

    public static class Callback {
        public void onPhotoSaved(File file) {}
        public void onFileSaved(File file) {}
    }

    private final Context appContext;
    private final Callback callback;
    private final SecureRandom random = new SecureRandom();

    private volatile boolean running = false;
    private ServerSocket serverSocket;
    private ExecutorService workerPool;
    private Thread acceptThread;
    private String boundIp;
    private String sessionPin;
    private String lastError;
    private NsdManager nsdManager;
    private NsdManager.RegistrationListener nsdListener;

    public FileDropServer(Context context, Callback callback) {
        this.appContext = context.getApplicationContext();
        this.callback = callback != null ? callback : new Callback();
    }

    public synchronized boolean start() {
        if (running) {
            return true;
        }
        lastError = null;
        InetAddress wifiAddr = findWifiIpv4Address(appContext);
        if (wifiAddr == null) {
            lastError = "Wi-Fi not connected";
            return false;
        }

        String generatedPin = String.format(Locale.US, "%04d", random.nextInt(10000));
        try {
            ServerSocket ss = new ServerSocket(PORT, 16, wifiAddr);
            ExecutorService pool = Executors.newFixedThreadPool(MAX_WORKERS);
            this.serverSocket = ss;
            this.workerPool = pool;
            this.boundIp = wifiAddr.getHostAddress();
            this.sessionPin = generatedPin;
            this.running = true;

            this.acceptThread = new Thread(this::acceptLoop, "HearthFileDrop-Accept");
            this.acceptThread.setDaemon(true);
            this.acceptThread.start();
            registerMdnsService();
            return true;
        } catch (IOException e) {
            lastError = "Port " + PORT + " unavailable";
            stop();
            return false;
        }
    }

    public synchronized void stop() {
        running = false;
        unregisterMdnsService();
        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
            serverSocket = null;
        }
        if (acceptThread != null) {
            acceptThread.interrupt();
            acceptThread = null;
        }
        if (workerPool != null) {
            workerPool.shutdownNow();
            workerPool = null;
        }
        boundIp = null;
        sessionPin = null;
    }

    public synchronized boolean isRunning() {
        return running;
    }

    public synchronized String getUrl() {
        return running && boundIp != null ? "http://" + boundIp + ":" + PORT : null;
    }

    public synchronized String getPin() {
        return running ? sessionPin : null;
    }

    public synchronized String getLastError() {
        return lastError;
    }

    private void registerMdnsService() {
        try {
            NsdManager mgr = (NsdManager) appContext.getSystemService(Context.NSD_SERVICE);
            if (mgr == null) {
                return;
            }
            NsdServiceInfo info = new NsdServiceInfo();
            info.setServiceName("HearthDrop");
            info.setServiceType("_http._tcp.");
            info.setPort(PORT);
            NsdManager.RegistrationListener listener = new NsdManager.RegistrationListener() {
                @Override
                public void onServiceRegistered(NsdServiceInfo serviceInfo) {}

                @Override
                public void onRegistrationFailed(NsdServiceInfo serviceInfo, int errorCode) {}

                @Override
                public void onServiceUnregistered(NsdServiceInfo serviceInfo) {}

                @Override
                public void onUnregistrationFailed(NsdServiceInfo serviceInfo, int errorCode) {}
            };
            mgr.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener);
            this.nsdManager = mgr;
            this.nsdListener = listener;
        } catch (Exception ignored) {
        }
    }

    private void unregisterMdnsService() {
        NsdManager mgr = this.nsdManager;
        NsdManager.RegistrationListener listener = this.nsdListener;
        this.nsdManager = null;
        this.nsdListener = null;
        if (mgr != null && listener != null) {
            try {
                mgr.unregisterService(listener);
            } catch (Exception ignored) {
            }
        }
    }

    private void acceptLoop() {
        while (running) {
            ServerSocket ss = serverSocket;
            if (ss == null || ss.isClosed()) {
                break;
            }
            try {
                final Socket client = ss.accept();
                ExecutorService pool = workerPool;
                if (pool == null || pool.isShutdown()) {
                    closeQuietly(client);
                    break;
                }
                pool.execute(() -> handleClient(client));
            } catch (IOException e) {
                if (running) {
                    try {
                        Thread.sleep(50);
                    } catch (InterruptedException ignored) {
                        break;
                    }
                }
            }
        }
    }

    private void handleClient(Socket socket) {
        try {
            socket.setSoTimeout(SOCKET_TIMEOUT_MS);
            BufferedInputStream in = new BufferedInputStream(socket.getInputStream(), BUFFER_SIZE);
            OutputStream out = socket.getOutputStream();

            String requestLine = readLineCrlf(in);
            if (requestLine == null || requestLine.isEmpty()) {
                return;
            }
            String[] reqParts = requestLine.split(" ");
            if (reqParts.length < 2) {
                sendResponse(out, 400, "text/plain; charset=utf-8", "Bad Request");
                return;
            }
            String method = reqParts[0].toUpperCase(Locale.US);
            String fullTarget = reqParts[1];
            String path = fullTarget;
            String query = "";
            int qIdx = fullTarget.indexOf('?');
            if (qIdx >= 0) {
                path = fullTarget.substring(0, qIdx);
                query = fullTarget.substring(qIdx + 1);
            }

            Map<String, String> headers = new HashMap<>();
            String line;
            while ((line = readLineCrlf(in)) != null && !line.isEmpty()) {
                int colon = line.indexOf(':');
                if (colon > 0) {
                    String key = line.substring(0, colon).trim().toLowerCase(Locale.US);
                    String val = line.substring(colon + 1).trim();
                    headers.put(key, val);
                }
            }

            if ("GET".equals(method) && ("/".equals(path) || "/index.html".equals(path))) {
                String rawPin = extractQueryParam(query, "pin");
                String prefillPin = "";
                if (rawPin != null) {
                    String digits = rawPin.replaceAll("[^0-9]", "");
                    if (digits.length() == 4) {
                        prefillPin = digits;
                    }
                }
                sendResponse(out, 200, "text/html; charset=utf-8", buildUploadHtml(prefillPin));
                return;
            }

            if ("POST".equals(method) && "/upload".equals(path)) {
                handleUpload(in, out, headers, query);
                return;
            }

            sendResponse(out, 404, "text/plain; charset=utf-8", "Not Found");
        } catch (IOException ignored) {
        } finally {
            closeQuietly(socket);
        }
    }

    private void handleUpload(BufferedInputStream in, OutputStream out, Map<String, String> headers, String query) throws IOException {
        String activePin = sessionPin;
        String providedPin = headers.get("x-pin");
        if (providedPin == null || providedPin.isEmpty()) {
            providedPin = extractQueryParam(query, "pin");
        }
        if (activePin == null || !activePin.equals(providedPin)) {
            sendResponse(out, 403, "application/json; charset=utf-8", "{\"ok\":false,\"error\":\"Invalid PIN\"}");
            return;
        }

        long contentLength = -1;
        String clHeader = headers.get("content-length");
        if (clHeader != null) {
            try {
                contentLength = Long.parseLong(clHeader);
            } catch (NumberFormatException ignored) {
            }
        }
        if (contentLength <= 0) {
            sendResponse(out, 411, "application/json; charset=utf-8", "{\"ok\":false,\"error\":\"Content-Length required\"}");
            return;
        }
        if (contentLength > MAX_UPLOAD_BYTES) {
            sendResponse(out, 413, "application/json; charset=utf-8", "{\"ok\":false,\"error\":\"File exceeds 500 MB limit\"}");
            return;
        }

        String contentType = headers.get("content-type");
        String boundary = extractBoundary(contentType);
        if (boundary == null || boundary.isEmpty()) {
            sendResponse(out, 400, "application/json; charset=utf-8", "{\"ok\":false,\"error\":\"Multipart boundary missing\"}");
            return;
        }

        BoundedInputStream boundedIn = new BoundedInputStream(in, contentLength);
        if (!skipToInitialBoundary(boundedIn, boundary)) {
            sendResponse(out, 400, "application/json; charset=utf-8", "{\"ok\":false,\"error\":\"Malformed multipart body\"}");
            return;
        }

        List<String> savedNames = new ArrayList<>();
        while (true) {
            Map<String, String> partHeaders = new HashMap<>();
            String pLine;
            while ((pLine = readLineCrlf(boundedIn)) != null && !pLine.isEmpty()) {
                int colon = pLine.indexOf(':');
                if (colon > 0) {
                    partHeaders.put(
                            pLine.substring(0, colon).trim().toLowerCase(Locale.US),
                            pLine.substring(colon + 1).trim()
                    );
                }
            }
            if (pLine == null) {
                break;
            }

            String disposition = partHeaders.get("content-disposition");
            String rawFilename = extractFilename(disposition);
            boolean isLastPart;

            if (rawFilename != null && !rawFilename.isEmpty()) {
                String safeName = sanitizeFilename(rawFilename);
                if (safeName == null) {
                    sendResponse(out, 400, "application/json; charset=utf-8", "{\"ok\":false,\"error\":\"Invalid filename\"}");
                    return;
                }
                boolean isPhoto = isImageFilename(safeName);
                File targetDir = getTargetDirectory(isPhoto);
                if (!targetDir.exists() && !targetDir.mkdirs()) {
                    sendResponse(out, 500, "application/json; charset=utf-8", "{\"ok\":false,\"error\":\"Storage directory unavailable\"}");
                    return;
                }
                File outFile;
                if (isPhoto) {
                    File tempRaw = new File(targetDir, ".tmp_" + System.currentTimeMillis() + "_" + safeName);
                    isLastPart = streamPartToFile(boundedIn, boundary, tempRaw);
                    outFile = transcodeImageToWebp(tempRaw, targetDir, safeName);
                } else {
                    outFile = uniqueTargetFile(targetDir, safeName);
                    isLastPart = streamPartToFile(boundedIn, boundary, outFile);
                }

                MediaScannerConnection.scanFile(
                        appContext,
                        new String[]{outFile.getAbsolutePath()},
                        null,
                        null
                );
                savedNames.add(outFile.getName());
                if (isPhoto) {
                    callback.onPhotoSaved(outFile);
                } else {
                    callback.onFileSaved(outFile);
                }
            } else {
                isLastPart = streamPartToFile(boundedIn, boundary, null);
            }

            if (isLastPart) {
                break;
            }
        }

        StringBuilder json = new StringBuilder("{\"ok\":true,\"count\":");
        json.append(savedNames.size()).append(",\"saved\":[");
        for (int i = 0; i < savedNames.size(); i++) {
            if (i > 0) json.append(',');
            json.append('"').append(escapeJson(savedNames.get(i))).append('"');
        }
        json.append("]}");
        sendResponse(out, 200, "application/json; charset=utf-8", json.toString());
    }

    /**
     * Skips preamble bytes up to the initial "--boundary" line.
     * Returns true if a part follows ("--boundary\r\n"), false if end ("--boundary--") or EOF.
     */
    private static boolean skipToInitialBoundary(InputStream in, String boundary) throws IOException {
        String marker = "--" + boundary;
        while (true) {
            String line = readLineCrlf(in);
            if (line == null) {
                return false;
            }
            if (line.equals(marker)) {
                return true;
            }
            if (line.equals(marker + "--")) {
                return false;
            }
        }
    }

    /**
     * Streams a multipart part body directly to outFile (or discards if outFile is null)
     * until "\r\n--boundary" is encountered.
     *
     * Handles both:
     * - "\r\n--boundary--" (final part; returns true)
     * - "\r\n--boundary\r\n" (more parts follow; returns false)
     */
    static boolean streamPartToFile(InputStream in, String boundary, File outFile) throws IOException {
        byte[] delim = ("\r\n--" + boundary).getBytes(StandardCharsets.US_ASCII);
        byte[] buf = new byte[BUFFER_SIZE + delim.length + 4];
        int filled = 0;
        boolean eof = false;

        FileOutputStream fos = outFile != null ? new FileOutputStream(outFile) : null;
        boolean success = false;
        try {
            while (true) {
                if (!eof && filled < buf.length) {
                    int n = in.read(buf, filled, buf.length - filled);
                    if (n == -1) {
                        eof = true;
                    } else {
                        filled += n;
                    }
                }

                int matchIdx = indexOfBytes(buf, filled, delim);
                if (matchIdx >= 0) {
                    if (fos != null && matchIdx > 0) {
                        fos.write(buf, 0, matchIdx);
                    }

                    int afterDelim = matchIdx + delim.length;
                    while (filled - afterDelim < 2 && !eof) {
                        int n = in.read(buf, filled, buf.length - filled);
                        if (n == -1) {
                            eof = true;
                        } else {
                            filled += n;
                        }
                    }

                    if (filled - afterDelim < 2) {
                        throw new IOException("Truncated multipart boundary suffix");
                    }

                    byte b0 = buf[afterDelim];
                    byte b1 = buf[afterDelim + 1];
                    if (b0 == '-' && b1 == '-') {
                        success = true;
                        return true;
                    }
                    if (b0 == '\r' && b1 == '\n') {
                        int leftover = filled - (afterDelim + 2);
                        if (leftover > 0 && in instanceof BoundedInputStream) {
                            ((BoundedInputStream) in).pushBack(buf, afterDelim + 2, leftover);
                        }
                        success = true;
                        return false;
                    }
                    // False positive where "\r\n--boundary" appeared inside body without "--" or "\r\n"
                    int flushLen = afterDelim;
                    if (fos != null) {
                        fos.write(buf, 0, flushLen);
                    }
                    System.arraycopy(buf, flushLen, buf, 0, filled - flushLen);
                    filled -= flushLen;
                    continue;
                }

                int safeFlush = filled - delim.length;
                if (safeFlush > 0) {
                    if (fos != null) {
                        fos.write(buf, 0, safeFlush);
                    }
                    System.arraycopy(buf, safeFlush, buf, 0, filled - safeFlush);
                    filled -= safeFlush;
                } else if (eof) {
                    throw new IOException("Unexpected EOF before multipart boundary");
                }
            }
        } finally {
            if (fos != null) {
                try {
                    if (success) {
                        fos.flush();
                    }
                } catch (IOException ignored) {
                }
                try {
                    fos.close();
                } catch (IOException ignored) {
                }
                if (!success && outFile.exists()) {
                    // Remove partial/corrupted file on aborted upload
                    //noinspection ResultOfMethodCallIgnored
                    outFile.delete();
                }
            }
        }
    }

    private static int indexOfBytes(byte[] haystack, int haystackLen, byte[] needle) {
        if (haystackLen < needle.length) {
            return -1;
        }
        int limit = haystackLen - needle.length;
        byte first = needle[0];
        for (int i = 0; i <= limit; i++) {
            if (haystack[i] != first) {
                continue;
            }
            boolean match = true;
            for (int j = 1; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) {
                    match = false;
                    break;
                }
            }
            if (match) {
                return i;
            }
        }
        return -1;
    }

    private static String readLineCrlf(InputStream in) throws IOException {
        ByteArrayOutputStream lineBuf = new ByteArrayOutputStream(128);
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\n') {
                byte[] raw = lineBuf.toByteArray();
                int len = raw.length;
                if (len > 0 && raw[len - 1] == '\r') {
                    len--;
                }
                return new String(raw, 0, len, StandardCharsets.UTF_8);
            }
            lineBuf.write(b);
            if (lineBuf.size() > MAX_HEADER_LINE) {
                throw new IOException("Header line too long");
            }
        }
        if (lineBuf.size() == 0) {
            return null;
        }
        return new String(lineBuf.toByteArray(), StandardCharsets.UTF_8);
    }

    static String sanitizeFilename(String raw) {
        if (raw == null || raw.indexOf('\0') >= 0 || raw.contains("..")) {
            return null;
        }
        // Strip any client-supplied directory components
        int slash = Math.max(raw.lastIndexOf('/'), raw.lastIndexOf('\\'));
        String base = slash >= 0 ? raw.substring(slash + 1) : raw;
        StringBuilder sb = new StringBuilder(base.length());
        for (int i = 0; i < base.length(); i++) {
            char c = base.charAt(i);
            if (c < 32 || c == '<' || c == '>' || c == ':' || c == '"'
                    || c == '/' || c == '\\' || c == '|' || c == '?' || c == '*') {
                sb.append('_');
            } else {
                sb.append(c);
            }
        }
        String cleaned = sb.toString().trim();
        while (cleaned.startsWith(".")) {
            cleaned = cleaned.substring(1).trim();
        }
        if (cleaned.isEmpty() || cleaned.equals("..")) {
            return null;
        }
        if (cleaned.length() > 160) {
            int dot = cleaned.lastIndexOf('.');
            if (dot > 0 && cleaned.length() - dot <= 16) {
                String ext = cleaned.substring(dot);
                cleaned = cleaned.substring(0, 160 - ext.length()) + ext;
            } else {
                cleaned = cleaned.substring(0, 160);
            }
        }
        return cleaned;
    }

    private static File transcodeImageToWebp(File tempRaw, File targetDir, String safeName) throws IOException {
        Bitmap decoded = null;
        Bitmap scaled = null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(tempRaw.getAbsolutePath(), bounds);

            int outW = bounds.outWidth;
            int outH = bounds.outHeight;
            if (outW <= 0 || outH <= 0) {
                File fallback = uniqueTargetFile(targetDir, safeName);
                if (!tempRaw.renameTo(fallback)) {
                    throw new IOException("Failed to store image");
                }
                return fallback;
            }

            int sample = 1;
            while ((outW / (sample * 2)) >= 1280 || (outH / (sample * 2)) >= 1280) {
                sample *= 2;
            }

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.RGB_565;
            decoded = BitmapFactory.decodeFile(tempRaw.getAbsolutePath(), opts);
            if (decoded == null) {
                File fallback = uniqueTargetFile(targetDir, safeName);
                if (!tempRaw.renameTo(fallback)) {
                    throw new IOException("Failed to decode image");
                }
                return fallback;
            }

            Bitmap toWrite = decoded;
            int maxDim = Math.max(decoded.getWidth(), decoded.getHeight());
            if (maxDim > 1280) {
                float ratio = 1280f / maxDim;
                int nw = Math.max(1, Math.round(decoded.getWidth() * ratio));
                int nh = Math.max(1, Math.round(decoded.getHeight() * ratio));
                scaled = Bitmap.createScaledBitmap(decoded, nw, nh, true);
                if (scaled != null && scaled != decoded) {
                    decoded.recycle();
                    decoded = null;
                    toWrite = scaled;
                }
            }

            int dot = safeName.lastIndexOf('.');
            String stem = dot > 0 ? safeName.substring(0, dot) : safeName;
            File webpFile = uniqueTargetFile(targetDir, stem + ".webp");

            @SuppressWarnings("deprecation")
            Bitmap.CompressFormat fmt = Build.VERSION.SDK_INT >= 30
                    ? Bitmap.CompressFormat.WEBP_LOSSY
                    : Bitmap.CompressFormat.WEBP;

            try (FileOutputStream fos = new FileOutputStream(webpFile)) {
                if (!toWrite.compress(fmt, 80, fos)) {
                    throw new IOException("WebP compress failed");
                }
                fos.flush();
            }
            return webpFile;
        } finally {
            if (scaled != null && !scaled.isRecycled()) {
                scaled.recycle();
            }
            if (decoded != null && !decoded.isRecycled()) {
                decoded.recycle();
            }
            if (tempRaw.exists()) {
                //noinspection ResultOfMethodCallIgnored
                tempRaw.delete();
            }
        }
    }

    static boolean isImageFilename(String name) {
        if (name == null) {
            return false;
        }
        String lower = name.toLowerCase(Locale.US);
        return lower.endsWith(".jpg")
                || lower.endsWith(".jpeg")
                || lower.endsWith(".png")
                || lower.endsWith(".webp")
                || lower.endsWith(".gif")
                || lower.endsWith(".bmp")
                || lower.endsWith(".heic");
    }

    static File uniqueTargetFile(File dir, String filename) {
        File candidate = new File(dir, filename);
        if (!candidate.exists()) {
            return candidate;
        }
        int dot = filename.lastIndexOf('.');
        String stem = dot > 0 ? filename.substring(0, dot) : filename;
        String ext = dot > 0 ? filename.substring(dot) : "";
        for (int i = 1; i < 10_000; i++) {
            File numbered = new File(dir, stem + "_" + i + ext);
            if (!numbered.exists()) {
                return numbered;
            }
        }
        return new File(dir, stem + "_" + System.currentTimeMillis() + ext);
    }

    private static File getTargetDirectory(boolean isPhoto) {
        File extRoot = Environment.getExternalStorageDirectory();
        if (isPhoto) {
            return new File(extRoot, "Pictures/HearthFrame");
        }
        return new File(extRoot, "Download/HearthDrop");
    }

    static InetAddress findWifiIpv4Address(Context ctx) {
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                Network[] networks = cm.getAllNetworks();
                for (Network net : networks) {
                    NetworkCapabilities caps = cm.getNetworkCapabilities(net);
                    if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                        LinkProperties lp = cm.getLinkProperties(net);
                        if (lp != null) {
                            for (LinkAddress la : lp.getLinkAddresses()) {
                                InetAddress addr = la.getAddress();
                                if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                                    return addr;
                                }
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }

        // Fallback to wlan* NetworkInterface scan if ConnectivityManager is restricted
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces != null && ifaces.hasMoreElements()) {
                NetworkInterface nif = ifaces.nextElement();
                if (!nif.isUp() || nif.isLoopback()) {
                    continue;
                }
                String name = nif.getName().toLowerCase(Locale.US);
                if (!name.startsWith("wlan") && !name.startsWith("ap")) {
                    continue;
                }
                Enumeration<InetAddress> addrs = nif.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        return addr;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static String extractBoundary(String contentType) {
        if (contentType == null) {
            return null;
        }
        String[] parts = contentType.split(";");
        for (String p : parts) {
            String t = p.trim();
            if (t.toLowerCase(Locale.US).startsWith("boundary=")) {
                String b = t.substring(9).trim();
                if (b.startsWith("\"") && b.endsWith("\"") && b.length() >= 2) {
                    b = b.substring(1, b.length() - 1);
                }
                return b;
            }
        }
        return null;
    }

    private static String extractFilename(String disposition) {
        if (disposition == null) {
            return null;
        }
        String[] parts = disposition.split(";");
        for (String p : parts) {
            String t = p.trim();
            if (t.toLowerCase(Locale.US).startsWith("filename=")) {
                String val = t.substring(9).trim();
                if (val.startsWith("\"") && val.endsWith("\"") && val.length() >= 2) {
                    val = val.substring(1, val.length() - 1);
                }
                return val;
            }
        }
        return null;
    }

    private static String extractQueryParam(String query, String key) {
        if (query == null || query.isEmpty()) {
            return null;
        }
        String[] pairs = query.split("&");
        for (String pair : pairs) {
            int eq = pair.indexOf('=');
            if (eq > 0 && key.equals(pair.substring(0, eq))) {
                try {
                    return URLDecoder.decode(pair.substring(eq + 1), "UTF-8");
                } catch (Exception e) {
                    return pair.substring(eq + 1);
                }
            }
        }
        return null;
    }

    private static void sendResponse(OutputStream out, int code, String contentType, String body) throws IOException {
        byte[] payload = body.getBytes(StandardCharsets.UTF_8);
        String status = code == 200 ? "OK"
                : code == 400 ? "Bad Request"
                : code == 403 ? "Forbidden"
                : code == 404 ? "Not Found"
                : code == 411 ? "Length Required"
                : code == 413 ? "Payload Too Large"
                : "Internal Server Error";
        String hdr = "HTTP/1.1 " + code + " " + status + "\r\n"
                + "Content-Type: " + contentType + "\r\n"
                + "Content-Length: " + payload.length + "\r\n"
                + "Connection: close\r\n"
                + "Cache-Control: no-store\r\n\r\n";
        out.write(hdr.getBytes(StandardCharsets.US_ASCII));
        out.write(payload);
        out.flush();
    }

    private static String escapeJson(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static void closeQuietly(Socket s) {
        if (s != null) {
            try {
                s.close();
            } catch (IOException ignored) {
            }
        }
    }

    /**
     * Enforces Content-Length cap and supports pushing back leftover bytes read past a boundary.
     */
    private static final class BoundedInputStream extends InputStream {
        private final InputStream delegate;
        private long remaining;
        private byte[] pushback;
        private int pbPos;
        private int pbLen;

        BoundedInputStream(InputStream delegate, long maxBytes) {
            this.delegate = delegate;
            this.remaining = maxBytes;
        }

        void pushBack(byte[] data, int off, int len) {
            if (len <= 0) {
                return;
            }
            this.pushback = new byte[len];
            System.arraycopy(data, off, this.pushback, 0, len);
            this.pbPos = 0;
            this.pbLen = len;
        }

        @Override
        public int read() throws IOException {
            if (pushback != null && pbPos < pbLen) {
                return pushback[pbPos++] & 0xFF;
            }
            if (remaining <= 0) {
                return -1;
            }
            int b = delegate.read();
            if (b != -1) {
                remaining--;
            }
            return b;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (len == 0) {
                return 0;
            }
            if (pushback != null && pbPos < pbLen) {
                int avail = pbLen - pbPos;
                int copy = Math.min(len, avail);
                System.arraycopy(pushback, pbPos, b, off, copy);
                pbPos += copy;
                if (pbPos >= pbLen) {
                    pushback = null;
                }
                return copy;
            }
            if (remaining <= 0) {
                return -1;
            }
            int toRead = (int) Math.min(len, remaining);
            int n = delegate.read(b, off, toRead);
            if (n > 0) {
                remaining -= n;
            }
            return n;
        }
    }

    private static String buildUploadHtml(String prefillPin) {
        String safePin = prefillPin != null ? prefillPin : "";
        return "<!doctype html><html><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<title>HearthOS File Drop</title>"
                + "<style>"
                + "body{margin:0;background:#0B0A09;color:#F2ECE0;font-family:system-ui,sans-serif;display:flex;min-height:100vh;align-items:center;justify-content:center;padding:16px;box-sizing:border-box}"
                + ".card{width:100%;max-width:440px;background:#161310;border:1px solid #3A2E1E;border-radius:16px;padding:22px;box-sizing:border-box}"
                + "h1{margin:0 0 4px;font-size:20px;color:#E5AE53;letter-spacing:.4px}"
                + "p{margin:0 0 16px;font-size:13px;color:#9B8C76}"
                + "label{display:block;font-size:12px;color:#C8B89E;margin-bottom:6px}"
                + "input[type=text]{width:100%;box-sizing:border-box;padding:10px 12px;border-radius:10px;border:1px solid #4A3923;background:#0B0A09;color:#F2ECE0;font-size:16px;letter-spacing:4px;margin-bottom:14px}"
                + ".drop{border:2px dashed #5C462A;border-radius:12px;padding:26px 14px;text-align:center;cursor:pointer;background:#120F0C;margin-bottom:14px}"
                + ".drop.on{border-color:#E5AE53;background:#1D1710}"
                + "button{width:100%;padding:12px;border:0;border-radius:10px;background:#E5AE53;color:#0B0A09;font-weight:700;font-size:14px;cursor:pointer}"
                + "button:disabled{opacity:.45}"
                + ".bar{height:6px;background:#261E14;border-radius:99px;overflow:hidden;margin-top:12px;display:none}"
                + ".fill{height:100%;width:0;background:#E5AE53;transition:width .1s}"
                + "#st{margin-top:10px;font-size:13px;color:#C8B89E;min-height:18px}"
                + "</style></head><body><div class='card'>"
                + "<h1>HearthOS File Drop</h1>"
                + "<p>Photos save to HearthFrame. Other files save to HearthDrop.</p>"
                + "<label>4-Digit PIN</label>"
                + "<input id='pin' type='text' name='pin' value='" + safePin + "' inputmode='numeric' maxlength='4' placeholder='0000'>"
                + "<div id='dz' class='drop'>Tap or drop files here<input id='fi' type='file' name='file' multiple required hidden></div>"
                + "<button id='go' disabled>Send to Tablet</button>"
                + "<div id='bar' class='bar'><div id='fill' class='fill'></div></div>"
                + "<div id='st'></div></div><script>"
                + "const fi=document.getElementById('fi'),dz=document.getElementById('dz'),go=document.getElementById('go'),"
                + "pin=document.getElementById('pin'),st=document.getElementById('st'),bar=document.getElementById('bar'),fill=document.getElementById('fill');"
                + "let files=[];const setF=l=>{files=[...l];go.disabled=!files.length;dz.firstChild.textContent=files.length?files.length+' file(s) ready':'Tap or drop files here'};"
                + "dz.onclick=()=>fi.click();fi.onchange=e=>setF(e.target.files);"
                + "dz.ondragover=e=>{e.preventDefault();dz.classList.add('on')};dz.ondragleave=()=>dz.classList.remove('on');"
                + "dz.ondrop=e=>{e.preventDefault();dz.classList.remove('on');setF(e.dataTransfer.files)};"
                + "go.onclick=async()=>{const p=pin.value.trim();if(p.length!==4){st.textContent='Enter 4-digit PIN';return}"
                + "go.disabled=true;bar.style.display='block';const fd=new FormData();for(const f of files)fd.append('file',f,f.name);"
                + "st.textContent='Uploading '+files.length+' file(s)...';"
                + "const res=await new Promise(r=>{const x=new XMLHttpRequest();x.open('POST','/upload');x.setRequestHeader('X-Pin',p);"
                + "x.upload.onprogress=e=>{if(e.lengthComputable)fill.style.width=Math.round(e.loaded/e.total*100)+'%'};"
                + "x.onload=()=>{try{r(JSON.parse(x.responseText))}catch{r({ok:false,error:'Bad response'})}};"
                + "x.onerror=()=>r({ok:false,error:'Network error'});x.send(fd)});"
                + "if(!res.ok){st.textContent='Error: '+(res.error||'Failed');go.disabled=false;return}"
                + "fill.style.width='100%';st.textContent='Sent '+(res.count||files.length)+' file(s) to HearthOS';setF([])};"
                + "</script></body></html>";
    }
}
