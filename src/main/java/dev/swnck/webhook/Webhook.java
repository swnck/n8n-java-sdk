package dev.swnck.webhook;

import dev.swnck.N8nException;
import dev.swnck.N8nInstance;
import dev.swnck.node.Nodes;
import dev.swnck.util.Json;

import com.fasterxml.jackson.databind.JsonNode;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

public class Webhook {

    private final N8nInstance n8n;
    private final String path;
    private final Map<String, String> headers = new LinkedHashMap<>();
    private String method = "POST";
    private boolean test;
    private Duration timeout = Duration.ofMinutes(2);

    public Webhook(N8nInstance n8n, String path) {
        this.n8n = n8n;
        this.path = path.startsWith("/") ? path.substring(1) : path;
    }

    public Webhook method(String method) { this.method = method; return this; }

    public Webhook testUrl(boolean test) { this.test = test; return this; }

    public Webhook header(String name, String value) { headers.put(name, value); return this; }

    public Webhook timeout(Duration timeout) { this.timeout = timeout; return this; }

    public URI uri() {
        return URI.create(n8n.baseUrl() + (test ? "/webhook-test/" : "/webhook/") + path);
    }

    /**
     * SYNC: blocks until n8n answers. With responseMode {@code lastNode}/{@code responseNode} this is the
     * workflow result; with {@code onReceived} it returns right away.
     *
     * @param jsonBody JSON string, or {@code null} for no body (GET)
     */
    public WebhookResponse call(String jsonBody) {
        try {
            return callAsync(jsonBody).join();
        } catch (java.util.concurrent.CompletionException e) {
            throw e.getCause() instanceof N8nException n ? n : new N8nException("webhook call failed", e.getCause());
        }
    }

    public WebhookResponse call(Object body) {
        return call(toJson(body));
    }

    public CompletableFuture<WebhookResponse> callAsync(String jsonBody) {
        HttpRequest.Builder req = HttpRequest.newBuilder(uri()).timeout(timeout);
        headers.forEach(req::header);
        if (jsonBody == null) {
            req.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            req.header("Content-Type", "application/json");
            req.method(method, HttpRequest.BodyPublishers.ofString(jsonBody));
        }
        return n8n.http().sendAsync(req.build(), HttpResponse.BodyHandlers.ofString())
                .thenApply(r -> new WebhookResponse(r.statusCode(), r.body(), r.headers()));
    }

    public CompletableFuture<WebhookResponse> callAsync(Object body) {
        return callAsync(toJson(body));
    }

    public CompletableFuture<Void> callAsync(Object body, Consumer<WebhookResponse> onResponse, Consumer<Throwable> onError) {
        return callAsync(body).thenAccept(onResponse).exceptionally(e -> {
            onError.accept(unwrap(e));
            return null;
        });
    }

    public CompletableFuture<Void> triggerAndAwait(String workflowId, Object body, Duration maxWait,
                                                   Consumer<JsonNode> onDone, Consumer<Throwable> onError) {
        return triggerAndAwait(workflowId, body, maxWait).thenAccept(onDone).exceptionally(e -> {
            onError.accept(unwrap(e));
            return null;
        });
    }

    private static Throwable unwrap(Throwable e) {
        return e instanceof java.util.concurrent.CompletionException && e.getCause() != null ? e.getCause() : e;
    }

    /**
     * ASYNC fire-and-collect: triggers the webhook, then polls the execution API until the run ends.
     * Completes with the execution JSON (incl. data). Needs API key.
     * <p>If the webhook answers JSON with {@code executionId} (see {@link Nodes#respondWithExecutionId}) that id
     * is used. Otherwise falls back to "newest execution of {@code workflowId} after the call", which can mix
     * up concurrent runs.
     */
    public CompletableFuture<JsonNode> triggerAndAwait(String workflowId, Object body, Duration maxWait) {
        long before = n8n.latestExecutionId(workflowId);
        return callAsync(body).thenApplyAsync(resp -> {
            if (!resp.ok()) {
                throw new N8nException(resp.status(), "webhook failed: " + resp.body());
            }
            String execId = executionId(resp);
            return execId != null
                    ? n8n.awaitExecution(execId, maxWait)
                    : n8n.awaitExecutionAfter(workflowId, before, maxWait);
        });
    }

    private static String executionId(WebhookResponse resp) {
        try {
            JsonNode id = resp.json().path("executionId");
            return id.isMissingNode() || id.isNull() ? null : id.asText();
        } catch (N8nException e) {
            return null;
        }
    }

    private static String toJson(Object body) {
        try {
            return body instanceof String s ? s : Json.MAPPER.writeValueAsString(body);
        } catch (Exception e) {
            throw new N8nException("cannot serialize body", e);
        }
    }
}
