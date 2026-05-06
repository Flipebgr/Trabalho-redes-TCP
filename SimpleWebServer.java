import java.net.*;
import java.io.*;
import java.time.*;
import java.time.format.*;
import java.util.*;

public class SimpleWebServer {

    private static final int PORT = 8080;
    private static final String WEB_ROOT = "www";      // pasta com arquivos estáticos

    private static int totalRequests = 0;
    private static int successRequests = 0;
    private static int notFoundRequests = 0;
    private static long serverStartTime = System.currentTimeMillis();

    public static void main(String[] args) throws IOException {

        ServerSocket serverSocket = new ServerSocket(PORT);

        System.out.println("  Servidor Web TCP - Porta " + PORT);
        System.out.println("  Acesse: http://localhost:" + PORT);
        System.out.println("  Rotas dinâmicas: /tempo  |  /stats");
        System.out.println("  Pressione Ctrl+C para encerrar.");

        // aceita conexões TCP e trata cada uma sequencialmente
        while (true) {
            Socket clientSocket = serverSocket.accept();
            handleRequest(clientSocket);          // síncrono -> sequencial
        }
    }

    private static void handleRequest(Socket clientSocket) {
        String clientIP = clientSocket.getInetAddress().getHostAddress();

        try (
            BufferedReader in = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));
            OutputStream out = clientSocket.getOutputStream()
        ) {
            String requestLine = in.readLine();
            if (requestLine == null || requestLine.isEmpty()) return;

            // lê e descarta os cabeçalhos http
            String line;
            while ((line = in.readLine()) != null && !line.isEmpty()) {
            }

            // parsing
            String[] tokens = requestLine.split(" ");
            String method = tokens.length > 0 ? tokens[0] : "GET";
            String path = tokens.length > 1 ? tokens[1] : "/";

            // /pagina?foo=bar -> /pagina
            int qmark = path.indexOf('?');
            if (qmark != -1) path = path.substring(0, qmark);

            totalRequests++;

            if (path.equals("/tempo")) {
                sendDynamicTime(out);
                successRequests++;
                log(clientIP, method, path, "200 (dinâmico)");

            } else if (path.equals("/stats")) {
                sendDynamicStats(out);
                successRequests++;
                log(clientIP, method, path, "200 (dinâmico)");

            } else {
                serveStaticFile(out, path, clientIP, method);
            }

        } catch (IOException e) {
            System.err.println("[ERRO] " + e.getMessage());
        }
    }

    private static void serveStaticFile(OutputStream out,
                                        String path,
                                        String clientIP,
                                        String method) throws IOException {

        // "/" -> index.html
        if (path.equals("/")) path = "/index.html";

        File file = new File(WEB_ROOT + path);

        if (file.exists() && !file.isDirectory()) {
            byte[] body = readFile(file);
            String  contentType = getContentType(path);
            sendResponse(out, 200, "OK", contentType, body);
            successRequests++;
            log(clientIP, method, path, "200");
        } else {
            send404(out);
            notFoundRequests++;
            log(clientIP, method, path, "404");
        }
    }

    // /tempo
    private static void sendDynamicTime(OutputStream out) throws IOException {
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
        String agora = LocalDateTime.now().format(fmt);

        String html = "<!DOCTYPE html><html lang='pt-br'><head>"
            + "<meta charset='UTF-8'>"
            + "<title>Hora do Servidor</title>"
            + "<link rel='stylesheet' href='/estilo.css'>"
            + "</head><body>"
            + "<div class='container'>"
            + "<h1>Hora do Servidor</h1>"
            + "<p class='destaque'>" + agora + "</p>"
            + "<p>Fuso: " + ZoneId.systemDefault() + "</p>"
            + "<a href='/'><- Voltar</a>"
            + "</div></body></html>";

        sendResponse(out, 200, "OK", "text/html; charset=UTF-8", html.getBytes("UTF-8"));
    }

    //  /stats
    private static void sendDynamicStats(OutputStream out) throws IOException {
        long uptimeMs = System.currentTimeMillis() - serverStartTime;
        long uptimeSec = uptimeMs / 1000;
        long uptimeMin = uptimeSec / 60;
        long uptimeHour = uptimeMin / 60;

        String uptime = uptimeHour + "h " + (uptimeMin % 60) + "m " + (uptimeSec % 60) + "s";

        String html = "<!DOCTYPE html><html lang='pt-br'><head>"
            + "<meta charset='UTF-8'>"
            + "<title>Estatísticas</title>"
            + "<link rel='stylesheet' href='/estilo.css'>"
            + "</head><body>"
            + "<div class='container'>"
            + "<h1>Estatísticas do Servidor</h1>"
            + "<table>"
            + "<tr><th>Métrica</th><th>Valor</th></tr>"
            + "<tr><td>Total de requisições</td><td>" + totalRequests + "</td></tr>"
            + "<tr><td>Respostas 200 (OK)</td><td>" + successRequests + "</td></tr>"
            + "<tr><td>Respostas 404 (Não encontrado)</td><td>" + notFoundRequests + "</td></tr>"
            + "<tr><td>Uptime do servidor</td><td>" + uptime + "</td></tr>"
            + "</table>"
            + "<a href='/'><- Voltar</a>"
            + "</div></body></html>";

        sendResponse(out, 200, "OK", "text/html; charset=UTF-8", html.getBytes("UTF-8"));
    }

    private static void send404(OutputStream out) throws IOException {
        String html = "<!DOCTYPE html><html lang='pt-br'><head>"
            + "<meta charset='UTF-8'>"
            + "<title>404 - Não Encontrado</title>"
            + "<link rel='stylesheet' href='/estilo.css'>"
            + "</head><body>"
            + "<div class='container'>"
            + "<h1>404 — Página não encontrada</h1>"
            + "<p>O recurso solicitado não existe neste servidor.</p>"
            + "<a href='/'><- Voltar para a página inicial</a>"
            + "</div></body></html>";

        sendResponse(out, 404, "Not Found", "text/html; charset=UTF-8", html.getBytes("UTF-8"));
    }

    private static void sendResponse(OutputStream out,
                                     int statusCode,
                                     String statusText,
                                     String contentType,
                                     byte[] body) throws IOException {
        PrintWriter header = new PrintWriter(new OutputStreamWriter(out, "UTF-8"), true);
        header.println("HTTP/1.1 " + statusCode + " " + statusText);
        header.println("Content-Type: " + contentType);
        header.println("Content-Length: " + body.length);
        header.println("Connection: close");
        header.println();
        header.flush();
        out.write(body);
        out.flush();
    }

    // utils
    private static byte[] readFile(File file) throws IOException {
        FileInputStream fis = new FileInputStream(file);
        byte[] data = fis.readAllBytes();
        fis.close();
        return data;
    }

    private static String getContentType(String path) {
        if (path.endsWith(".html")) return "text/html; charset=UTF-8";
        if (path.endsWith(".css"))  return "text/css";
        if (path.endsWith(".js"))   return "application/javascript";
        if (path.endsWith(".png"))  return "image/png";
        if (path.endsWith(".jpg") || path.endsWith(".jpeg")) return "image/jpeg";
        if (path.endsWith(".ico"))  return "image/x-icon";
        return "application/octet-stream";
    }

    private static void log(String ip, String method, String path, String status) {
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
        String timestamp = LocalDateTime.now().format(fmt);
        System.out.printf("[%s] %s | %-4s %-30s -> %s%n",
                          timestamp, ip, method, path, status);
    }
}
