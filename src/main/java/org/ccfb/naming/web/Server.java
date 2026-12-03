package org.ccfb.naming.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.ccfb.naming.model.Molecule;
import org.ccfb.naming.naming.Layout;
import org.ccfb.naming.naming.NameParser;
import org.ccfb.naming.naming.NamingEngine;
import org.ccfb.naming.util.Json;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * 零依赖 HTTP 服务：/api/* 命名接口 + 静态页面（src/main/resources/static）。
 * 用法: java org.ccfb.naming.web.Server [port]
 */
public class Server {
    public static void main(String[] args) throws Exception {
        int port = 8080;
        if (args.length > 0) port = Integer.parseInt(args[0]);
        String envPort = System.getenv("PORT");
        if (envPort != null && !envPort.isBlank() && args.length == 0) port = Integer.parseInt(envPort.trim());

        Path staticDir = resolveStaticDir();
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        NamingEngine engine = new NamingEngine();

        server.createContext("/api/", new ApiHandler(engine));
        server.createContext("/", new StaticHandler(staticDir));
        server.setExecutor(Executors.newFixedThreadPool(8));
        server.start();
        System.out.println("有机物命名工具已启动: http://localhost:" + port + "  (静态目录 " + staticDir + ")");
    }

    static Path resolveStaticDir() {
        String env = System.getenv("STATIC_DIR");
        if (env != null && !env.isBlank()) {
            Path p = Path.of(env);
            if (Files.isDirectory(p)) return p.toAbsolutePath();
        }
        Path cwd = Path.of(System.getProperty("user.dir"));
        Path[] candidates = {
                cwd.resolve("src/main/resources/static"),
                cwd.resolve("organic-naming-tool/src/main/resources/static"),
                Path.of("src/main/resources/static")
        };
        for (Path p : candidates) if (Files.isDirectory(p)) return p.toAbsolutePath().normalize();
        try {
            File loc = new File(Server.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            Path classes = loc.toPath();
            Path parent = classes.getParent();
            Path root = (parent != null && parent.getFileName() != null
                    && parent.getFileName().toString().equals("build"))
                    ? parent.getParent() : parent;
            if (root != null) {
                Path p = root.resolve("src/main/resources/static");
                if (Files.isDirectory(p)) return p.normalize();
            }
        } catch (Exception ignored) { }
        return candidates[0].toAbsolutePath();
    }

    // ---------------- API ----------------

    static class ApiHandler implements HttpHandler {
        private final NamingEngine engine;
        ApiHandler(NamingEngine engine) { this.engine = engine; }

        @Override
        public void handle(HttpExchange ex) throws IOException {
            try {
                String path = ex.getRequestURI().getPath();
                String method = ex.getRequestMethod();
                if ("GET".equals(method) && "/api/health".equals(path)) {
                    writeJson(ex, 200, Map.of("ok", true, "service", "organic-naming-tool"));
                    return;
                }
                if ("GET".equals(method) && "/api/rules".equals(path)) {
                    writeJson(ex, 200, Rules.data());
                    return;
                }
                if ("POST".equals(method) && "/api/name/structure".equals(path)) {
                    Map<String, Object> req = readJson(ex);
                    Map<String, Object> molMap = Json.asObj(req.get("molecule"));
                    Molecule m = Molecule.fromJson(molMap);
                    String mode = Json.str(req, "orderMode", "alpha");
                    String style = Json.str(req, "locantStyle", "2017");
                    Map<String, Object> result = engine.name(m, mode, style);
                    writeJson(ex, 200, result);
                    return;
                }
                if ("POST".equals(method) && "/api/name/parse".equals(path)) {
                    Map<String, Object> req = readJson(ex);
                    String name = Json.str(req, "name", "");
                    try {
                        NameParser.Parsed parsed = NameParser.parse(name);
                        Layout.layoutFromName(parsed.molecule, parsed.ezHints, parsed.rsHints,
                                parsed.skeletonOrder, parsed.skeletonRing);
                        Map<String, Object> result = engine.name(parsed.molecule, "alpha", "2017");
                        Map<String, Object> resp = Json.obj();
                        resp.put("ok", true);
                        resp.put("molecule", parsed.molecule.toJson());
                        resp.put("result", result);
                        resp.put("warnings", parsed.warnings);
                        writeJson(ex, 200, resp);
                    } catch (NameParser.ParseException e) {
                        writeJson(ex, 400, Map.of("ok", false, "error", "名称解析失败：" + e.getMessage()));
                    }
                    return;
                }
                if ("POST".equals(method) && "/api/layout".equals(path)) {
                    Map<String, Object> req = readJson(ex);
                    Molecule m = Molecule.fromJson(Json.asObj(req.get("molecule")));
                    Layout.forceLayout(m);
                    writeJson(ex, 200, Map.of("ok", true, "molecule", m.toJson()));
                    return;
                }
                writeJson(ex, 404, Map.of("ok", false, "error", "未知接口 " + path));
            } catch (Exception e) {
                e.printStackTrace();
                writeJson(ex, 500, Map.of("ok", false, "error", String.valueOf(e.getMessage())));
            }
        }

        private Map<String, Object> readJson(HttpExchange ex) throws IOException {
            byte[] body = readAll(ex.getRequestBody());
            if (body.length == 0) return Json.obj();
            return Json.parseObj(new String(body, StandardCharsets.UTF_8));
        }
    }

    // ---------------- 静态资源 ----------------

    static class StaticHandler implements HttpHandler {
        private final Path root;
        StaticHandler(Path root) { this.root = root; }

        @Override
        public void handle(HttpExchange ex) throws IOException {
            String path = ex.getRequestURI().getPath();
            if ("/".equals(path)) path = "/index.html";
            try {
                Path target = root.resolve(path.substring(1)).normalize();
                if (!target.startsWith(root) || !Files.isRegularFile(target)) {
                    byte[] nf = "Not Found".getBytes(StandardCharsets.UTF_8);
                    ex.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
                    ex.sendResponseHeaders(404, nf.length);
                    try (OutputStream os = ex.getResponseBody()) { os.write(nf); }
                    return;
                }
                String ct = contentType(target.getFileName().toString());
                byte[] data = Files.readAllBytes(target);
                ex.getResponseHeaders().set("Content-Type", ct);
                ex.getResponseHeaders().set("Cache-Control", "no-cache");
                ex.sendResponseHeaders(200, data.length);
                try (OutputStream os = ex.getResponseBody()) { os.write(data); }
            } catch (Exception e) {
                writeJson(ex, 500, Map.of("ok", false, "error", String.valueOf(e.getMessage())));
            }
        }

        static String contentType(String name) {
            String n = name.toLowerCase();
            if (n.endsWith(".html") || n.endsWith(".htm")) return "text/html; charset=utf-8";
            if (n.endsWith(".js") || n.endsWith(".mjs")) return "application/javascript; charset=utf-8";
            if (n.endsWith(".css")) return "text/css; charset=utf-8";
            if (n.endsWith(".json")) return "application/json; charset=utf-8";
            if (n.endsWith(".svg")) return "image/svg+xml";
            if (n.endsWith(".png")) return "image/png";
            if (n.endsWith(".ico")) return "image/x-icon";
            return "application/octet-stream";
        }
    }

    // ---------------- 工具 ----------------

    static void writeJson(HttpExchange ex, int status, Object body) throws IOException {
        byte[] data = Json.write(body).getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        ex.sendResponseHeaders(status, data.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(data); }
    }

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) >= 0) bos.write(buf, 0, n);
        return bos.toByteArray();
    }
}
