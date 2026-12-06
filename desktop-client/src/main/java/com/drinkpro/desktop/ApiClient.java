package com.drinkpro.desktop;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;

/** HTTP adapter for the DrinkPro API. Called from SwingWorker threads. */
public final class ApiClient {
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final ObjectMapper mapper = new ObjectMapper();
    private final String baseUrl;
    private volatile String token;
    public ApiClient(String baseUrl) { this.baseUrl = baseUrl.replaceAll("/+$", ""); }
    public void setToken(String token) { this.token = token; }
    public JsonNode login(String email, String password) throws IOException, InterruptedException {
        ObjectNode body = mapper.createObjectNode().put("email", email).put("password", password);
        JsonNode result = send("POST", "/api/auth/login", body, false);
        if (result.path("token").asText().isBlank()) throw new ApiException("Login response did not include a token.");
        setToken(result.path("token").asText()); return result;
    }
    public JsonNode branches() throws IOException, InterruptedException { return send("GET", "/api/branches", null, true); }
    public JsonNode drinks(String branchId) throws IOException, InterruptedException { return send("GET", "/api/drinks?branchId=" + java.net.URLEncoder.encode(branchId, java.nio.charset.StandardCharsets.UTF_8), null, true); }
    public JsonNode placeOrder(JsonNode body) throws IOException, InterruptedException { return send("POST", "/api/orders", body, true); }
    public JsonNode myOrders() throws IOException, InterruptedException { return send("GET", "/api/orders/mine", null, true); }
    private JsonNode send(String method, String path, JsonNode body, boolean auth) throws IOException, InterruptedException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(Duration.ofSeconds(15)).header("Accept", "application/json");
        if (body != null) b.header("Content-Type", "application/json");
        if (auth && token != null && !token.isBlank()) b.header("Authorization", "Bearer " + token);
        if ("POST".equals(method)) b.POST(HttpRequest.BodyPublishers.ofString(body == null ? "{}" : mapper.writeValueAsString(body))); else b.GET();
        HttpResponse<String> r;
        try { r = client.send(b.build(), HttpResponse.BodyHandlers.ofString()); }
        catch (java.net.ConnectException | java.net.UnknownHostException e) { throw new ApiException("Cannot connect to " + baseUrl + ". Make sure the DrinkPro API is running.", e); }
        if (r.statusCode() < 200 || r.statusCode() >= 300) {
            String detail = r.body() == null || r.body().isBlank() ? "" : ": " + r.body().substring(0, Math.min(r.body().length(), 350));
            throw new ApiException("API returned HTTP " + r.statusCode() + detail);
        }
        if (r.body() == null || r.body().isBlank()) return mapper.createObjectNode();
        try { return mapper.readTree(r.body()); } catch (Exception e) { throw new ApiException("The API returned unreadable JSON.", e); }
    }
    public static class ApiException extends IOException {
        public ApiException(String m) { super(m); }
        public ApiException(String m, Throwable cause) { super(m, cause); }
    }
}
