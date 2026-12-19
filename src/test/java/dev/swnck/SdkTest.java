package dev.swnck;

import dev.swnck.node.*;
import dev.swnck.webhook.*;
import dev.swnck.workflow.*;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SdkTest {

    @Test
    void workflowJson() {
        var json = Workflow.named("t")
                .then(Nodes.webhook("Hook", "hello", "POST", Nodes.ResponseMode.LAST_NODE))
                .then(Nodes.set("Set", Map.of("a", "b")))
                .toJson();
        assertEquals(2, json.get("nodes").size());
        assertEquals("Set", json.at("/connections/Hook/main/0/0/node").asText());
        assertEquals("lastNode", json.at("/nodes/0/parameters/responseMode").asText());
    }

    @Test
    void bindChainCustomNodeAndIfBranches() {
        var hook = Nodes.webhook("Hook", "x", "POST", Nodes.ResponseMode.LAST_NODE);
        var custom = Nodes.custom("Mine", "n8n-nodes-mypkg.myNode", 1).param("k", "v");
        var yes = Nodes.noOp("Yes");
        var no = Nodes.noOp("No");
        var iff = Nodes.custom("If", "n8n-nodes-base.if", 2);
        hook.bind(custom).bind(iff);
        iff.bind(0, yes);
        iff.bind(1, no);
        var json = Workflow.named("w").add(hook).toJson();
        assertEquals(5, json.get("nodes").size());
        assertEquals("n8n-nodes-mypkg.myNode", json.at("/nodes/1/type").asText());
        assertEquals("No", json.at("/connections/If/main/1/0/node").asText());
        assertTrue(json.at("/nodes/1/position").isArray());
    }

    @Test
    void triggerNodes() {
        var wf = Workflow.named("t");
        var all = java.util.List.of(
                Triggers.schedule("S1", "minutes", 5), Triggers.scheduleCron("S2", "0 9 * * 1-5"),
                Triggers.form("F", "f", "Title", Nodes.ResponseMode.ON_RECEIVED, "Name", "Mail"),
                Triggers.executedByWorkflow("E"), Triggers.chat("C", false), Triggers.error("Err"),
                Triggers.n8nEvents("N", "init"), Triggers.sse("Sse", "http://x"),
                Triggers.emailImap("Im", "1", "imap"), Triggers.mcpServer("M", "m"));
        all.forEach(wf::add);
        var json = wf.toJson();
        assertEquals(all.size(), json.get("nodes").size());
        assertEquals(5, json.at("/nodes/0/parameters/rule/interval/0/minutesInterval").asInt());
        assertEquals("0 9 * * 1-5", json.at("/nodes/1/parameters/rule/interval/0/expression").asText());
        assertEquals("Mail", json.at("/nodes/2/parameters/formFields/values/1/fieldLabel").asText());
        assertFalse(json.at("/nodes/2/webhookId").isMissingNode());
        assertFalse(json.at("/nodes/4/webhookId").isMissingNode());
        assertTrue(json.at("/nodes/5/webhookId").isMissingNode());
    }

    @Test
    void duplicateNodeNameRejected() {
        var wf = Workflow.named("w").add(Nodes.noOp("A"));
        assertThrows(IllegalArgumentException.class, () -> wf.add(Nodes.noOp("A")));
    }

    @Test
    void callbackGetsErrorWhenServerUnreachable() throws Exception {
        var n8n = new N8nInstance("http://127.0.0.1:1", null);
        var err = new java.util.concurrent.atomic.AtomicReference<Throwable>();
        n8n.webhook("x").callAsync(Map.of(), r -> fail("no response expected"), err::set).get();
        assertNotNull(err.get());
    }

    @Test
    void syncCallThrowsN8nExceptionWhenServerUnreachable() {
        assertThrows(N8nException.class, () -> new N8nInstance("http://127.0.0.1:1", null).webhook("x").call(Map.of()));
    }
}
