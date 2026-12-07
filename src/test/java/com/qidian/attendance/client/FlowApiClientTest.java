package com.qidian.attendance.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qidian.attendance.config.FlowApiProperties;
import com.qidian.attendance.dto.AuditResponse;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FlowApiClientTest {

    private HttpServer server;
    private final AtomicReference<String> capturedPath = new AtomicReference<>();
    private final AtomicReference<String> capturedBody = new AtomicReference<>();
    private final AtomicReference<String> capturedAuthorization = new AtomicReference<>();
    private final AtomicReference<String> capturedContentType = new AtomicReference<>();

    @BeforeEach
    void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/client/flow/handleAudit", exchange -> {
            capturedPath.set(exchange.getRequestURI().getPath());
            capturedAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            capturedContentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            capturedBody.set(new String(readAll(exchange.getRequestBody()), StandardCharsets.UTF_8));
            byte[] response = "{\"Code\":1,\"Msg\":\"操作成功\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json;charset=UTF-8");
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(response);
            }
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void handleAuditSendsDynamicAuditTypeAndComment() throws Exception {
        FlowApiProperties props = new FlowApiProperties();
        props.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
        props.setCorpid("test-corp");

        FlowApiClient client = new FlowApiClient(props, new ObjectMapper());
        AuditResponse response = client.handleAudit("task-123", "REJECT", "补卡时间有误",
                "authorization: Bearer test-token");

        assertEquals(1, response.Code);
        assertEquals("/client/flow/handleAudit", capturedPath.get());
        assertEquals("Bearer test-token", capturedAuthorization.get());
        assertEquals(true, capturedContentType.get().startsWith("application/json"));

        @SuppressWarnings("unchecked")
        Map<String, Object> body = new ObjectMapper().readValue(capturedBody.get(), Map.class);
        assertEquals("test-corp", body.get("corpid"));
        assertEquals("task-123", body.get("taskId"));
        assertEquals("REJECT", body.get("auditType"));
        assertEquals("补卡时间有误", body.get("comment"));
    }

    @Test
    void normalizeAuthorizationAddsBearerPrefix() {
        assertEquals("Bearer abc", FlowApiClient.normalizeAuthorization("abc"));
        assertEquals("Bearer abc", FlowApiClient.normalizeAuthorization("Bearer abc"));
        assertEquals("Bearer abc", FlowApiClient.normalizeAuthorization("authorization: Bearer abc"));
        assertEquals("", FlowApiClient.normalizeAuthorization("  "));
        assertEquals("", FlowApiClient.normalizeAuthorization(null));
    }

    private static byte[] readAll(java.io.InputStream in) throws java.io.IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        int len;
        while ((len = in.read(buffer)) != -1) {
            out.write(buffer, 0, len);
        }
        return out.toByteArray();
    }
}
