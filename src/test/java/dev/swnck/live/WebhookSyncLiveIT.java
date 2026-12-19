package dev.swnck.live;

import dev.swnck.*;
import dev.swnck.node.*;
import dev.swnck.webhook.*;
import dev.swnck.workflow.*;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class WebhookSyncLiveIT extends LiveTestBase {

    @Test
    void postJson_lastNode() throws Exception {
        String p = path();
        var hook = Nodes.webhook("Hook", p, "POST", Nodes.ResponseMode.LAST_NODE);
        hook.bind(Nodes.code("Echo", "return [{json: {echo: $input.first().json.body.msg}}];"));
        deploy(named("sync-post").add(hook));

        WebhookResponse r = retry404(() -> n8n.webhook(p).call(Map.of("msg", "hallo")));
        assertEquals(200, r.status(), r.body());
        assertEquals("hallo", r.json().path("echo").asText());
    }

    @Test
    void get_withQueryString() throws Exception {
        String p = path();
        var hook = Nodes.webhook("Hook", p, "GET", Nodes.ResponseMode.LAST_NODE);
        hook.bind(Nodes.code("Echo", "return [{json: {name: $input.first().json.query.name}}];"));
        deploy(named("sync-get").add(hook));

        WebhookResponse r = retry404(() -> n8n.webhook(p + "?name=Nick").method("GET").call((String) null));
        assertEquals("Nick", r.json().path("name").asText(), r.body());
    }

    @Test
    void customHeader_reachesWorkflow() throws Exception {
        String p = path();
        var hook = Nodes.webhook("Hook", p, "POST", Nodes.ResponseMode.LAST_NODE);
        hook.bind(Nodes.code("Echo", "return [{json: {h: $input.first().json.headers['x-test']}}];"));
        deploy(named("sync-header").add(hook));

        WebhookResponse r = retry404(() -> n8n.webhook(p).header("X-Test", "abc").call(Map.of()));
        assertEquals("abc", r.json().path("h").asText(), r.body());
    }

    @Test
    void responseNode_customBody() throws Exception {
        String p = path();
        var hook = Nodes.webhook("Hook", p, "POST", Nodes.ResponseMode.RESPONSE_NODE);
        hook.bind(Nodes.respondToWebhook("Respond", "={{ JSON.stringify({ok: true, got: $json.body.v}) }}"));
        deploy(named("sync-respond").add(hook));

        WebhookResponse r = retry404(() -> n8n.webhook(p).call(Map.of("v", 7)));
        assertTrue(r.json().path("ok").asBoolean(), r.body());
        assertEquals(7, r.json().path("got").asInt());
    }

    @Test
    void ifBranches_chooseOutput() throws Exception {
        String p = path();
        var hook = Nodes.webhook("Hook", p, "POST", Nodes.ResponseMode.LAST_NODE);
        var iff = Nodes.ifNode("If", "={{ $json.body.n }}", "number", "gt", 10);
        hook.bind(iff);
        iff.bind(0, Nodes.set("Big", Map.of("size", "big")));
        iff.bind(1, Nodes.set("Small", Map.of("size", "small")));
        deploy(named("sync-if").add(hook));

        assertEquals("big", retry404(() -> n8n.webhook(p).call(Map.of("n", 50))).json().path("size").asText());
        assertEquals("small", n8n.webhook(p).call(Map.of("n", 1)).json().path("size").asText());
    }

    @Test
    void failingWorkflow_returns500_andExecutionIsError() throws Exception {
        String p = path();
        var hook = Nodes.webhook("Hook", p, "POST", Nodes.ResponseMode.LAST_NODE);
        hook.bind(Nodes.code("Boom", "throw new Error('boom');"));
        String id = deploy(named("sync-error").add(hook));
        retry404(() -> n8n.webhook(p).call(Map.of()));
        long before = n8n.latestExecutionId(id);

        WebhookResponse r = n8n.webhook(p).call(Map.of());
        assertEquals(500, r.status(), r.body());
        assertEquals("error", n8n.awaitExecutionAfter(id, before, Duration.ofSeconds(30)).path("status").asText());
    }

    @Test
    void unknownPath_returns404() {
        WebhookResponse r = n8n.webhook("sdk-does-not-exist-" + path()).call(Map.of());
        assertEquals(404, r.status());
        assertFalse(r.ok());
    }

    @Test
    void deactivatedWorkflow_returns404() throws Exception {
        String p = path();
        var hook = Nodes.webhook("Hook", p, "POST", Nodes.ResponseMode.LAST_NODE);
        hook.bind(Nodes.code("Echo", "return [{json: {ok: 1}}];"));
        String id = deploy(named("sync-deactivate").add(hook));
        assertEquals(200, retry404(() -> n8n.webhook(p).call(Map.of())).status());

        n8n.deactivate(id);
        WebhookResponse r = n8n.webhook(p).call(Map.of());
        for (int i = 0; i < 20 && r.status() != 404; i++) {
            Thread.sleep(500);
            r = n8n.webhook(p).call(Map.of());
        }
        assertEquals(404, r.status());
    }
}
