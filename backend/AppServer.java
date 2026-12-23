import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class AppServer {

    private static final String DB_HOST = env("DB_HOST", "localhost");
    private static final String DB_PORT = env("DB_PORT", "1521");
    private static final String DB_SID = env("DB_SID", "XE");
    private static final String DB_USER = env("DB_USER", "system");
    private static final String DB_PASSWORD = env("DB_PASSWORD", "oracle");
    private static final int APP_PORT = Integer.parseInt(env("APP_PORT", "8081"));

    private static final String JDBC_URL = "jdbc:oracle:thin:@" + DB_HOST + ":" + DB_PORT + ":" + DB_SID;

    public static void main(String[] args) throws Exception {
        Class.forName("oracle.jdbc.driver.OracleDriver");
        System.out.println("Oracle 10g JDBC Driver loaded.");
        System.out.println("Target JDBC URL: " + JDBC_URL + " (user: " + DB_USER + ")");

        try {
            initSchema();
            System.out.println("Oracle 10g schema verified (STUDENTS_DEMO & STUDENTS_DEMO_SEQ).");
        } catch (SQLException e) {
            System.err.println("Warning: Could not initialize schema on startup: " + e.getMessage());
            System.err.println("Server will still start; check DB credentials or Oracle XE service.");
        }

        HttpServer server = HttpServer.create(new InetSocketAddress(APP_PORT), 0);
        server.createContext("/api/health", AppServer::handleHealth);
        server.createContext("/api/students", AppServer::handleStudents);
        server.setExecutor(null);
        server.start();
        System.out.println("Backend API listening on http://0.0.0.0:" + APP_PORT);
    }

    private static String env(String key, String fallback) {
        String val = System.getenv(key);
        return (val == null || val.trim().isEmpty()) ? fallback : val.trim();
    }

    private static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(JDBC_URL, DB_USER, DB_PASSWORD);
    }

    private static void initSchema() throws SQLException {
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            try {
                stmt.execute(
                    "CREATE TABLE STUDENTS_DEMO (" +
                    "  ID NUMBER PRIMARY KEY," +
                    "  NAME VARCHAR2(100) NOT NULL," +
                    "  COURSE VARCHAR2(100) NOT NULL," +
                    "  EMAIL VARCHAR2(150) NOT NULL," +
                    "  CREATED_AT DATE DEFAULT SYSDATE" +
                    ")"
                );
            } catch (SQLException e) {
                if (e.getErrorCode() != 955) throw e; // ORA-00955: table already exists
            }

            try {
                stmt.execute(
                    "CREATE SEQUENCE STUDENTS_DEMO_SEQ START WITH 1 INCREMENT BY 1 NOCACHE"
                );
            } catch (SQLException e) {
                if (e.getErrorCode() != 955) throw e; // ORA-00955: sequence already exists
            }
        }
    }

    private static void handleHealth(HttpExchange ex) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) {
            sendResponse(ex, 204, "");
            return;
        }
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            String banner = "Oracle Database 10g Express Edition";
            try (ResultSet rs = stmt.executeQuery("SELECT BANNER FROM v$version WHERE ROWNUM = 1")) {
                if (rs.next()) {
                    banner = rs.getString(1);
                }
            } catch (SQLException ignored) {
                try (ResultSet rs = stmt.executeQuery("SELECT 1 FROM DUAL")) {
                    rs.next();
                }
            }
            initSchema();
            String json = "{"
                + "\"status\":\"connected\","
                + "\"database\":\"" + escapeJson(banner) + "\","
                + "\"jdbcUrl\":\"" + escapeJson(JDBC_URL) + "\""
                + "}";
            sendResponse(ex, 200, json);
        } catch (SQLException e) {
            String json = "{"
                + "\"status\":\"error\","
                + "\"jdbcUrl\":\"" + escapeJson(JDBC_URL) + "\","
                + "\"error\":\"" + escapeJson(e.getMessage()) + "\""
                + "}";
            sendResponse(ex, 500, json);
        }
    }

    private static void handleStudents(HttpExchange ex) throws IOException {
        String method = ex.getRequestMethod().toUpperCase();
        if ("OPTIONS".equals(method)) {
            sendResponse(ex, 204, "");
            return;
        }

        String path = ex.getRequestURI().getPath();
        try {
            if ("GET".equals(method)) {
                listStudents(ex);
            } else if ("POST".equals(method)) {
                createStudent(ex);
            } else if ("DELETE".equals(method)) {
                deleteStudent(ex, path);
            } else {
                sendResponse(ex, 405, "{\"error\":\"Method not allowed\"}");
            }
        } catch (SQLException e) {
            sendResponse(ex, 500, "{\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
        }
    }

    private static void listStudents(HttpExchange ex) throws IOException, SQLException {
        StringBuilder sb = new StringBuilder("[");
        String sql = "SELECT ID, NAME, COURSE, EMAIL, TO_CHAR(CREATED_AT, 'YYYY-MM-DD HH24:MI') FROM STUDENTS_DEMO ORDER BY ID DESC";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            boolean first = true;
            while (rs.next()) {
                if (!first) sb.append(",");
                first = false;
                sb.append("{")
                  .append("\"id\":").append(rs.getLong(1)).append(",")
                  .append("\"name\":\"").append(escapeJson(rs.getString(2))).append("\",")
                  .append("\"course\":\"").append(escapeJson(rs.getString(3))).append("\",")
                  .append("\"email\":\"").append(escapeJson(rs.getString(4))).append("\",")
                  .append("\"createdAt\":\"").append(escapeJson(rs.getString(5))).append("\"")
                  .append("}");
            }
        }
        sb.append("]");
        sendResponse(ex, 200, sb.toString());
    }

    private static void createStudent(HttpExchange ex) throws IOException, SQLException {
        String body = readBody(ex.getRequestBody());
        String name = extractJsonField(body, "name");
        String course = extractJsonField(body, "course");
        String email = extractJsonField(body, "email");

        if (name.isEmpty() || course.isEmpty() || email.isEmpty()) {
            sendResponse(ex, 400, "{\"error\":\"name, course, and email are required\"}");
            return;
        }

        String sql = "INSERT INTO STUDENTS_DEMO (ID, NAME, COURSE, EMAIL) VALUES (STUDENTS_DEMO_SEQ.NEXTVAL, ?, ?, ?)";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setString(2, course);
            ps.setString(3, email);
            ps.executeUpdate();
        }
        sendResponse(ex, 201, "{\"message\":\"Student added to Oracle 10g XE\"}");
    }

    private static void deleteStudent(HttpExchange ex, String path) throws IOException, SQLException {
        String[] parts = path.split("/");
        if (parts.length < 4) {
            sendResponse(ex, 400, "{\"error\":\"Missing student ID\"}");
            return;
        }
        long id;
        try {
            id = Long.parseLong(parts[3]);
        } catch (NumberFormatException e) {
            sendResponse(ex, 400, "{\"error\":\"Invalid student ID\"}");
            return;
        }

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM STUDENTS_DEMO WHERE ID = ?")) {
            ps.setLong(1, id);
            int deleted = ps.executeUpdate();
            if (deleted == 0) {
                sendResponse(ex, 404, "{\"error\":\"Student not found\"}");
            } else {
                sendResponse(ex, 200, "{\"message\":\"Deleted\"}");
            }
        }
    }

    private static String readBody(InputStream is) throws IOException {
        return new String(is.readAllBytes(), StandardCharsets.UTF_8);
    }

    private static String extractJsonField(String json, String field) {
        Pattern p = Pattern.compile("\"" + Pattern.quote(field) + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");
        Matcher m = p.matcher(json);
        if (!m.find()) return "";
        return m.group(1).replace("\\\"", "\"").replace("\\\\", "\\").trim();
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "");
    }

    private static void sendResponse(HttpExchange ex, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        ex.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, DELETE, OPTIONS");
        ex.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
        ex.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            try (OutputStream os = ex.getResponseBody()) {
                os.write(bytes);
            }
        }
        ex.close();
    }
}
