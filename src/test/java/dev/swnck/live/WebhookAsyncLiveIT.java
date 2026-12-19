package dev.swnck.live;

import dev.swnck.*;
import dev.swnck.node.*;
import dev.swnck.webhook.*;
import dev.swnck.workflow.*;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class WebhookAsyncLiveIT extends LiveTestBase {

    String doubler(String p) throws Exception {
        var hook = Nodes.webhook("Hook", p, "POST", Nodes.ResponseMode.LAST_NODE);
        hook.bind(Nodes.code("Double", "return [{json: {n: $input.first().json.body.n * 2}}];"));
        String id = deploy(named("async-doubler").add(hook));
        assertEquals(200, retry404(() -> n8n.webhook(p).call(Map.of("n", 0))).status());
        return id;
    }

    @Test
    void future_singleCall() throws Exception {
        String p = path();
        doubler(p);
        CompletableFuture<WebhookResponse> f = n8n.webhook(p).callAsync(Map.of("n", 21));
        assertEquals(42, f.get(30, TimeUnit.SECONDS).json().path("n").asInt());
    }

    @Test
    void future_manyParallelCalls() throws Exception {
        String p = path();
        doubler(p);
        List<CompletableFuture<WebhookResponse>> calls = new ArrayList<>();
        for (int i = 1; i <= 5; i++) calls.add(n8n.webhook(p).callAsync(Map.of("n", i)));
        CompletableFuture.allOf(calls.toArray(CompletableFuture[]::new)).get(60, TimeUnit.SECONDS);
        for (int i = 1; i <= 5; i++) {
            assertEquals(i * 2, calls.get(i - 1).get().json().path("n").asInt());
        }
    }

    @Test
    void callback_onResponse() throws Exception {
        String p = path();
        doubler(p);
        var got = new AtomicReference<JsonNode>();
        n8n.webhook(p).callAsync(Map.of("n", 5), r -> got.set(r.json()), e -> fail(e)).get(30, TimeUnit.SECONDS);
        assertEquals(10, got.get().path("n").asInt());
    }

    @Test
    void triggerAndAwait_withExecutionId() throws Exception {
        String p = path();
        var hook = Nodes.webhook("Hook", p, "POST", Nodes.ResponseMode.RESPONSE_NODE);
        hook.bind(Nodes.respondWithExecutionId("Ack"))
            .bind(Nodes.code("Work", "return [{json: {result: 'done-' + $('Hook').first().json.body.id}}];"));
        String wfId = deploy(named("async-ack").add(hook));
        assertEquals(200, retry404(() -> n8n.webhook(p).call(Map.of("id", "probe"))).status());

        JsonNode ex = n8n.webhook(p).triggerAndAwait(wfId, Map.of("id", "A1"), Duration.ofSeconds(60))
                .get(90, TimeUnit.SECONDS);
        assertEquals("success", ex.path("status").asText());
        assertEquals("done-A1", ex.at("/data/resultData/runData/Work/0/data/main/0/0/json/result").asText());
    }

    @Test
    void triggerAndAwait_callback() throws Exception {
        String p = path();
        var hook = Nodes.webhook("Hook", p, "POST", Nodes.ResponseMode.RESPONSE_NODE);
        hook.bind(Nodes.respondWithExecutionId("Ack")).bind(Nodes.code("Work", "return [{json: {v: 1}}];"));
        String wfId = deploy(named("async-ack-cb").add(hook));
        assertEquals(200, retry404(() -> n8n.webhook(p).call(Map.of())).status());

        var done = new AtomicReference<JsonNode>();
        n8n.webhook(p).triggerAndAwait(wfId, Map.of(), Duration.ofSeconds(60), done::set, e -> fail(e))
                .get(90, TimeUnit.SECONDS);
        assertEquals("success", done.get().path("status").asText());
    }

    @Test
    void triggerAndAwait_fallbackWithoutExecutionId() throws Exception {
        String p = path();
        var hook = Nodes.webhook("Hook", p, "POST", Nodes.ResponseMode.ON_RECEIVED);
        hook.bind(Nodes.code("Work", "return [{json: {result: 'late-' + $('Hook').first().json.body.id}}];"));
        String wfId = deploy(named("async-fallback").add(hook));
        assertEquals(200, retry404(() -> n8n.webhook(p).call(Map.of("id", "probe"))).status());

        JsonNode ex = n8n.webhook(p).triggerAndAwait(wfId, Map.of("id", "B2"), Duration.ofSeconds(60))
                .get(90, TimeUnit.SECONDS);
        assertEquals("success", ex.path("status").asText());
        assertEquals("late-B2", ex.at("/data/resultData/runData/Work/0/data/main/0/0/json/result").asText());
    }

    @Test
    void triggerAndAwait_failingWorkflow_reportsErrorStatus() throws Exception {
        String p = path();
        var hook = Nodes.webhook("Hook", p, "POST", Nodes.ResponseMode.RESPONSE_NODE);
        hook.bind(Nodes.respondWithExecutionId("Ack")).bind(Nodes.code("Boom", "throw new Error('boom');"));
        String wfId = deploy(named("async-fail").add(hook));
        assertEquals(200, retry404(() -> n8n.webhook(p).call(Map.of())).status());

        JsonNode ex = n8n.webhook(p).triggerAndAwait(wfId, Map.of(), Duration.ofSeconds(60)).get(90, TimeUnit.SECONDS);
        assertEquals("error", ex.path("status").asText());
    }
}
