package dev.osunolimits.routes.get;

import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import spark.Request;
import spark.Response;
import spark.Route;

/**
 * Videos from static/video, also in parts. Phones ask for parts of a video, and the static files
 * of Spark can neither send a part nor say how long the file is, so there it freezes.
 */
public class ServeVideo implements Route {

    private static final Pattern RANGE = Pattern.compile("bytes=(\\d{0,18})-(\\d{0,18})");

    record Part(long from, long to) {
        long length() {
            return to - from + 1;
        }
    }

    /** The part asked for, the whole file when nothing sensible was asked for, null when it is past the end. */
    static Part part(String header, long size) {
        Part whole = new Part(0, size - 1);
        Matcher m = header == null ? null : RANGE.matcher(header.trim());
        if (m == null || !m.matches() || (m.group(1).isEmpty() && m.group(2).isEmpty())) return whole;
        if (m.group(1).isEmpty()) { // the last n bytes
            long last = Long.parseLong(m.group(2));
            return last == 0 ? null : new Part(Math.max(0, size - last), size - 1);
        }
        long from = Long.parseLong(m.group(1));
        long to = m.group(2).isEmpty() ? size - 1 : Math.min(Long.parseLong(m.group(2)), size - 1);
        if (from >= size) return null;
        return to < from ? whole : new Part(from, to);
    }

    @Override
    public Object handle(Request req, Response res) throws Exception {
        String name = req.params("name");
        Path file = name != null && name.matches("[a-zA-Z0-9_-]{1,64}\\.mp4") ? Path.of("static", "video", name) : null;
        if (file == null || !Files.isRegularFile(file)) {
            res.status(404);
            return "";
        }
        long size = Files.size(file);
        String range = req.headers("Range");
        Part part = part(range, size);
        res.header("Accept-Ranges", "bytes");
        res.header("Cache-Control", "public, max-age=2592000");
        if (part == null) {
            res.status(416);
            res.header("Content-Range", "bytes */" + size);
            return "";
        }
        if (part.length() < size) {
            res.status(206);
            res.header("Content-Range", "bytes " + part.from() + "-" + part.to() + "/" + size);
        }
        res.raw().setContentType("video/mp4");
        res.raw().setContentLengthLong(part.length());
        try (RandomAccessFile in = new RandomAccessFile(file.toFile(), "r")) {
            in.seek(part.from());
            OutputStream out = res.raw().getOutputStream();
            byte[] buffer = new byte[65536];
            for (long left = part.length(); left > 0;) {
                int n = in.read(buffer, 0, (int) Math.min(buffer.length, left));
                if (n < 0) break;
                out.write(buffer, 0, n);
                left -= n;
            }
            out.flush();
        }
        return res.raw();
    }
}
