package dev.swnck;

import dev.swnck.util.Json;
import dev.swnck.webhook.Webhook;
import dev.swnck.workflow.Workflow;

import com.fasterxml.jackson.databind.JsonNode;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Entry point: one n8n server.
 *
 * <pre>{@code
 * N8nInstance n8n = new N8nInstance("http://localhost:5678", apiKey);
 * String id = n8n.createWorkflow(workflow);
 * n8n.activate(id);
 * WebhookResponse r = n8n.webhook("hello").call("{\"a\":1}");
 * }</pre>
 */
public class N8nInstance {

    private final String baseUrl;
    private final String apiKey;
    private final HttpClient http = HttpClient.newHttpClient();

    /** @param apiKey n8n API key (Settings > n8n API); may be null if only webhooks are used */
    public N8nInstance(String baseUrl, String apiKey) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.apiKey = apiKey;
    }

    public String baseUrl() { return baseUrl; }

    public HttpClient http() { return http; }


    public Webhook webhook(String path) {
        return new Webhook(this, path);
    }


    public String createWorkflow(Workflow workflow) {
        return api("POST", "/workflows", workflow.toJson().toString()).path("id").asText();
    }

    public JsonNode getWorkflow(String id) {
        return api("GET", "/workflows/" + id, null);
    }

    public JsonNode listWorkflows() {
        return api("GET", "/workflows", null);
    }

    public void activate(String id) {
        api("POST", "/workflows/" + id + "/activate", null);
    }

    public void deactivate(String id) {
        api("POST", "/workflows/" + id + "/deactivate", null);
    }

    public void deleteWorkflow(String id) {
        api("DELETE", "/workflows/" + id, null);
    }


    /** Creates credential (e.g. type {@code discordBotApi}, data {@code {"botToken": ...}}), returns its id. */
    public String createCredential(String name, String type, Object data) {
        var body = Json.MAPPER.createObjectNode().put("name", name).put("type", type);
        body.set("data", Json.MAPPER.valueToTree(data));
        return api("POST", "/credentials", body.toString()).path("id").asText();
    }

    public void deleteCredential(String id) {
        api("DELETE", "/credentials/" + id, null);
    }


    public JsonNode getExecution(String id, boolean includeData) {
        return api("GET", "/executions/" + id + "?includeData=" + includeData, null);
    }

    public JsonNode listExecutions(String workflowId, int limit) {
        return api("GET", "/executions?workflowId=" + enc(workflowId) + "&limit=" + limit, null);
    }

    public long latestExecutionId(String workflowId) {
        JsonNode data = listExecutions(workflowId, 1).path("data");
        return data.isEmpty() ? 0 : data.get(0).path("id").asLong();
    }

    public JsonNode awaitExecution(String id, Duration maxWait) {
        long deadline = System.nanoTime() + maxWait.toNanos();
        while (true) {
            try {
                JsonNode ex = getExecution(id, true);
                if (isTerminal(ex.path("status").asText())) return ex;
            } catch (N8nException e) {
                if (e.status() != 404) throw e;
            }
            sleepOrTimeout(deadline, maxWait);
        }
    }

    public JsonNode awaitExecutionAfter(String workflowId, long afterId, Duration maxWait) {
        long deadline = System.nanoTime() + maxWait.toNanos();
        while (true) {
            JsonNode data = listExecutions(workflowId, 1).path("data");
            if (!data.isEmpty() && data.get(0).path("id").asLong() > afterId) {
                return awaitExecution(data.get(0).path("id").asText(), Duration.ofNanos(Math.max(1, deadline - System.nanoTime())));
            }
            sleepOrTimeout(deadline, maxWait);
        }
    }

    private static boolean isTerminal(String status) {
        return status.equals("success") || status.equals("error") || status.equals("crashed") || status.equals("canceled");
    }

    private static void sleepOrTimeout(long deadline, Duration maxWait) {
        if (System.nanoTime() >= deadline) throw new N8nException(-1, "execution not finished within " + maxWait);
        try {
            Thread.sleep(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new N8nException("interrupted", e);
        }
    }


    private JsonNode api(String method, String path, String body) {
        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(baseUrl + "/api/v1" + path))
                .timeout(Duration.ofSeconds(30))
                .header("Accept", "application/json");
        if (apiKey != null) req.header("X-N8N-API-KEY", apiKey);
        if (body == null) {
            req.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            req.header("Content-Type", "application/json");
            req.method(method, HttpRequest.BodyPublishers.ofString(body));
        }
        try {
            HttpResponse<String> r = http.send(req.build(), HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() / 100 != 2) {
                throw new N8nException(r.statusCode(), method + " " + path + " -> " + r.statusCode() + ": " + r.body());
            }
            return r.body().isBlank() ? Json.MAPPER.nullNode() : Json.MAPPER.readTree(r.body());
        } catch (java.io.IOException e) {
            throw new N8nException(method + " " + path + " failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new N8nException("interrupted", e);
        }
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
