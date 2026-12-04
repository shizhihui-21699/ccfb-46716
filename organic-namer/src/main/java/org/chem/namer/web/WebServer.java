package org.chem.namer.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.chem.namer.engine.NamingEngine;
import org.chem.namer.json.JsonWriter;
import org.chem.namer.model.Molecule;
import org.chem.namer.parse.ChineseNameParser;
import org.chem.namer.parse.EnglishNameParser;
import org.chem.namer.parse.NameSpec;
import org.chem.namer.parse.StructureBuilder;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** 零依赖 HTTP 服务：静态页面 + /api/name + /api/parse。 */
public final class WebServer {

    private final Path webRoot;
    private HttpServer server;

    public WebServer(Path webRoot) {
        this.webRoot = webRoot;
    }

    public void start(int port) throws IOException {
        server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/api/name", this::handleName);
        server.createContext("/api/parse", this::handleParse);
        server.createContext("/", this::handleStatic);
        server.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(4));
        server.start();
        System.out.println("有机化合物命名工具已启动： http://localhost:" + port + "/");
    }

    public void stop() {
        if (server != null) server.stop(0);
    }

    private void handleName(HttpExchange ex) throws IOException {
        if (!"POST".equals(ex.getRequestMethod())) { jsonError(ex, 405, "仅支持 POST"); return; }
        try {
            String body = readBody(ex);
            Molecule mol = MolCodec.fromJson(body);
            NamingEngine.Result r = NamingEngine.name(mol);
            Map<String, Object> resp = JsonWriter.obj(
                    "cn2017", r.cn2017,
                    "cnTraditional", r.cnTraditional,
                    "english", r.english,
                    "principal", r.principal == null ? "" : r.principal.cnName,
                    "ringParent", r.ringParent,
                    "parentSize", r.parentSize,
                    "steps", r.steps,
                    "warnings", r.warnings);
            jsonOk(ex, JsonWriter.write(resp));
        } catch (Exception e) {
            jsonError(ex, 400, "命名失败：" + e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private void handleParse(HttpExchange ex) throws IOException {
        if (!"POST".equals(ex.getRequestMethod())) { jsonError(ex, 405, "仅支持 POST"); return; }
        try {
            Map<String, Object> req = (Map<String, Object>)
                    org.chem.namer.json.JsonParser.parse(readBody(ex));
            String name = String.valueOf(req.getOrDefault("name", "")).trim();
            if (name.isEmpty()) {
                jsonError(ex, 400, "名称不能为空");
                return;
            }
            NameSpec spec = containsChinese(name)
                    ? new ChineseNameParser().parse(name)
                    : new EnglishNameParser().parse(name);
            Molecule mol = new StructureBuilder().build(spec);
            jsonOk(ex, MolCodec.toJson(mol));
        } catch (Exception e) {
            jsonError(ex, 400, "解析失败：" + e.getMessage());
        }
    }

    private boolean containsChinese(String s) {
        return s.codePoints().anyMatch(c -> c >= 0x4E00 && c <= 0x9FFF);
    }

    private void handleStatic(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        if ("/".equals(path)) path = "/index.html";
        Path file = webRoot.resolve(path.substring(1)).normalize();
        if (!file.startsWith(webRoot) || !Files.exists(file) || Files.isDirectory(file)) {
            jsonError(ex, 404, "资源不存在");
            return;
        }
        byte[] data = Files.readAllBytes(file);
        ex.getResponseHeaders().set("Content-Type", contentType(file));
        ex.sendResponseHeaders(200, data.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(data); }
    }

    private String contentType(Path file) {
        String n = file.getFileName().toString().toLowerCase();
        if (n.endsWith(".html")) return "text/html; charset=utf-8";
        if (n.endsWith(".js")) return "application/javascript; charset=utf-8";
        if (n.endsWith(".css")) return "text/css; charset=utf-8";
        if (n.endsWith(".svg")) return "image/svg+xml";
        return "application/octet-stream";
    }

    private String readBody(HttpExchange ex) throws IOException {
        try (InputStream is = ex.getRequestBody()) {
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private void jsonOk(HttpExchange ex, String json) throws IOException {
        byte[] data = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(200, data.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(data); }
    }

    private void jsonError(HttpExchange ex, int code, String msg) throws IOException {
        byte[] data = JsonWriter.write(JsonWriter.obj("error", msg)).getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(code, data.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(data); }
    }

    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
        Path root = Path.of(args.length > 1 ? args[1] : "web").toAbsolutePath();
        new WebServer(root).start(port);
    }
}
