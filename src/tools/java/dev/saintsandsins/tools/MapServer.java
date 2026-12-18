package dev.saintsandsins.tools;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.awt.Desktop;
import java.io.*;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Locale;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * The Corinthio map editor's local server (gradlew corinthioMap). Reads corinthio.bin, serves the map page from
 * src/tools/map, and loads and saves the map's notes and terrain edits (map-edits.json, which the mod applies when it
 * generates new chunks). Listens on 127.0.0.1 only.
 *
 * Args: binFile pageDir editsFile baseElevation [port]
 */
public final class MapServer {
    static byte[] meta, elev, features;
    static Path pageDir, editsFile;

    public static void main(String[] args) throws Exception {
        Path bin = Paths.get(args[0]);
        pageDir = Paths.get(args[1]);
        editsFile = Paths.get(args[2]);
        int base = Integer.parseInt(args[3]);
        int port = args.length > 4 ? Integer.parseInt(args[4]) : 8765;
        long t0 = System.currentTimeMillis();
        load(bin, base);
        System.out.printf("Loaded %s in %d ms (terrain %d KiB, features %d KiB)%n", bin.getFileName(), System.currentTimeMillis() - t0, elev.length >> 10, features.length >> 10);

        HttpServer s = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
        s.createContext("/", MapServer::handle);
        s.start();
        String url = "http://127.0.0.1:" + port + "/";
        System.out.println("Corinthio map editor: " + url + "   (edits save to " + editsFile.toAbsolutePath() + "; Ctrl+C to stop)");
        if (System.getenv("CORINTHIO_MAP_NOBROWSER") != null) return;
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) Desktop.getDesktop().browse(new URI(url));
            else new ProcessBuilder("cmd", "/c", "start", url).start();
        } catch (Exception e) {
            System.out.println("Open " + url + " in your browser.");
        }
    }

    // ------------------------------------------------------------------ http

    static void handle(HttpExchange ex) throws IOException {
        try {
            String path = ex.getRequestURI().getPath();
            String method = ex.getRequestMethod();
            switch (path) {
                case "/data/meta" -> send(ex, 200, "application/json", meta, false);
                case "/data/elev" -> send(ex, 200, "application/octet-stream", elev, true);
                case "/data/features" -> send(ex, 200, "application/json", features, true);
                case "/data/edits" -> {
                    if (method.equals("PUT") || method.equals("POST")) {
                        byte[] body = ex.getRequestBody().readAllBytes();
                        String txt = new String(body, StandardCharsets.UTF_8).trim();
                        if (!txt.startsWith("{") || !txt.endsWith("}") || body.length > 64 << 20) { send(ex, 400, "text/plain", "not a map-edits object".getBytes(), false); return; }
                        Files.createDirectories(editsFile.toAbsolutePath().getParent());
                        if (Files.exists(editsFile)) Files.copy(editsFile, editsFile.resolveSibling(editsFile.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
                        Path tmp = editsFile.resolveSibling(editsFile.getFileName() + ".tmp");
                        Files.write(tmp, body);
                        Files.move(tmp, editsFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                        System.out.println("Saved " + editsFile.getFileName() + " (" + body.length + " bytes)");
                        send(ex, 200, "application/json", "{\"ok\":true}".getBytes(), false);
                    } else {
                        byte[] b = Files.exists(editsFile) ? Files.readAllBytes(editsFile) : "{}".getBytes();
                        send(ex, 200, "application/json", b, false);
                    }
                }
                default -> {
                    String rel = path.equals("/") ? "index.html" : path.substring(1);
                    Path f = pageDir.resolve(rel).normalize();
                    if (!f.startsWith(pageDir.normalize()) || !Files.isRegularFile(f)) { send(ex, 404, "text/plain", "not found".getBytes(), false); return; }
                    String type = rel.endsWith(".html") ? "text/html; charset=utf-8" : rel.endsWith(".js") ? "text/javascript; charset=utf-8"
                            : rel.endsWith(".css") ? "text/css; charset=utf-8" : "application/octet-stream";
                    send(ex, 200, type, Files.readAllBytes(f), false);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
            try { send(ex, 500, "text/plain", String.valueOf(e).getBytes(), false); } catch (Exception ignored) { }
        } finally {
            ex.close();
        }
    }

    static void send(HttpExchange ex, int code, String type, byte[] body, boolean gz) throws IOException {
        ex.getResponseHeaders().set("Content-Type", type);
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        String ae = ex.getRequestHeaders().getFirst("Accept-Encoding");
        if (gz && ae != null && ae.contains("gzip")) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream(body.length / 3);
            try (GZIPOutputStream g = new GZIPOutputStream(bo)) { g.write(body); }
            body = bo.toByteArray();
            ex.getResponseHeaders().set("Content-Encoding", "gzip");
        }
        ex.sendResponseHeaders(code, body.length);
        try (OutputStream o = ex.getResponseBody()) { o.write(body); }
    }

    // ------------------------------------------------------------------ corinthio.bin (same layout RegionData reads)

    static void load(Path bin, int base) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(bin), 1 << 16), 1 << 16))) {
            int magic = in.readInt();
            if (magic != 0x44433034) throw new IOException("expected a DC04 file, got " + Integer.toHexString(magic));
            double lat0 = in.readDouble(), lon0 = in.readDouble();
            int minX = in.readInt(), minZ = in.readInt(), maxX = in.readInt(), maxZ = in.readInt();
            String[] str = new String[in.readInt()];
            for (int i = 0; i < str.length; i++) str[i] = in.readUTF();
            int eStep = in.readInt(), eW = in.readInt(), eH = in.readInt(), eOx = in.readInt(), eOz = in.readInt();
            ByteBuffer eb = ByteBuffer.allocate(eW * eH * 2).order(ByteOrder.LITTLE_ENDIAN);
            for (int i = 0; i < eW * eH; i++) eb.putShort(in.readShort());
            elev = eb.array();

            double phi = Math.toRadians(lat0);
            double mz = 111132.92 - 559.82 * Math.cos(2 * phi) + 1.175 * Math.cos(4 * phi);
            double mx = 111412.84 * Math.cos(phi) - 93.5 * Math.cos(3 * phi);
            meta = String.format(Locale.ROOT,
                    "{\"eStep\":%d,\"eW\":%d,\"eH\":%d,\"eOx\":%d,\"eOz\":%d,\"minX\":%d,\"minZ\":%d,\"maxX\":%d,\"maxZ\":%d,"
                            + "\"lat0\":%.7f,\"lon0\":%.7f,\"mx\":%.4f,\"mz\":%.4f,\"base\":%d,\"sea\":63}",
                    eStep, eW, eH, eOx, eOz, minX, minZ, maxX, maxZ, lat0, lon0, mx, mz, base).getBytes(StandardCharsets.UTF_8);

            StringBuilder sb = new StringBuilder(16 << 20);
            sb.append("{\"b\":[");
            int nb = in.readInt();
            for (int i = 0; i < nb; i++) {
                String kind = str[in.readInt()]; in.readInt(); in.readInt(); in.readInt(); in.readInt();
                String name = str[in.readInt()];
                String addr = str[in.readInt()]; in.readInt(); in.readShort();
                in.readInt();                                        // facts
                double h = in.readInt() / 10.0; in.readInt(); in.readByte();
                int[][] rings = rings(in);
                if (i > 0) sb.append(',');
                sb.append('[').append(Math.round(h)).append(',');
                quote(sb, name.isEmpty() ? addr : name).append(',');
                quote(sb, kind).append(',');
                pts(sb, rings[0]).append(']');
            }
            sb.append("],\"a\":[");
            int na = in.readInt();
            for (int i = 0; i < na; i++) {
                String type = str[in.readInt()], name = str[in.readInt()];
                in.readInt();
                int[][] rings = rings(in);
                if (i > 0) sb.append(',');
                sb.append('[');
                quote(sb, type).append(',');
                quote(sb, name);
                for (int[] r : rings) pts(sb.append(','), r);
                sb.append(']');
            }
            sb.append("],\"l\":[");
            int nl = in.readInt();
            for (int i = 0; i < nl; i++) {
                String type = str[in.readInt()]; in.readInt();
                String name = str[in.readInt()];
                in.readInt();
                boolean bridge = in.readByte() != 0;
                in.readInt();
                int np = in.readInt();
                int[] p = new int[np * 2];
                for (int k = 0; k < p.length; k++) p[k] = Math.round(in.readInt() / 10f);
                if (i > 0) sb.append(',');
                sb.append('[');
                quote(sb, type).append(',');
                quote(sb, name).append(',').append(bridge ? 1 : 0).append(',');
                pts(sb, p).append(']');
            }
            sb.append("],\"n\":[");
            int nt = in.readInt();
            for (int i = 0; i < nt; i++) { in.readInt(); in.readInt(); in.readInt(); }
            int nn = in.readInt();
            for (int i = 0; i < nn; i++) {
                String name = str[in.readInt()];
                int x = in.readInt(), z = in.readInt();
                if (i > 0) sb.append(',');
                sb.append('[');
                quote(sb, name).append(',').append(x).append(',').append(z).append(']');
            }
            sb.append("]}");
            features = sb.toString().getBytes(StandardCharsets.UTF_8);
        }
    }

    static int[][] rings(DataInputStream in) throws IOException {
        int nr = in.readShort() & 0xffff;
        int[][] out = new int[nr][];
        for (int r = 0; r < nr; r++) {
            int np = in.readInt();
            int[] p = new int[np * 2];
            for (int k = 0; k < p.length; k++) p[k] = Math.round(in.readInt() / 10f);
            out[r] = p;
        }
        return out.length == 0 ? new int[][]{new int[0]} : out;
    }

    static StringBuilder pts(StringBuilder sb, int[] p) {
        sb.append('[');
        for (int k = 0; k < p.length; k++) { if (k > 0) sb.append(','); sb.append(p[k]); }
        return sb.append(']');
    }

    static StringBuilder quote(StringBuilder sb, String s) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') sb.append('\\').append(c);
            else if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
            else sb.append(c);
        }
        return sb.append('"');
    }
}
