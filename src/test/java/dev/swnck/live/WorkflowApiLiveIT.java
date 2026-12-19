package dev.swnck.live;

import dev.swnck.*;
import dev.swnck.node.*;
import dev.swnck.webhook.*;
import dev.swnck.workflow.*;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class WorkflowApiLiveIT extends LiveTestBase {

    @Test
    void createGetListDelete() {
        var start = Nodes.manualTrigger("Start");
        start.bind(Nodes.noOp("End"));
        String id = create(named("api-crud").add(start));

        JsonNode wf = n8n.getWorkflow(id);
        assertEquals(id, wf.path("id").asText());
        assertEquals(2, wf.path("nodes").size());

        boolean listed = false;
        for (JsonNode w : n8n.listWorkflows().path("data")) listed |= w.path("id").asText().equals(id);
        assertTrue(listed, "workflow not in list");

        n8n.deleteWorkflow(id);
        workflows.clear();
        assertEquals(404, assertThrows(N8nException.class, () -> n8n.getWorkflow(id)).status());
    }

    @Test
    void activateAndDeactivate() throws Exception {
        String p = path();
        var hook = Nodes.webhook("Hook", p, "POST", Nodes.ResponseMode.LAST_NODE);
        hook.bind(Nodes.noOp("End"));
        String id = deploy(named("api-activate").add(hook));
        assertTrue(n8n.getWorkflow(id).path("active").asBoolean()
                || !n8n.getWorkflow(id).path("activeVersionId").isNull());

        n8n.deactivate(id);
        assertFalse(n8n.getWorkflow(id).path("active").asBoolean());
    }

    @Test
    void invalidApiKey_throws401() {
        var bad = new N8nInstance(n8n.baseUrl(), "not-a-key");
        assertEquals(401, assertThrows(N8nException.class, bad::listWorkflows).status());
    }

    @Test
    void credentialCreateDelete() {
        String id = n8n.createCredential("sdk-test-cred-" + UUID.randomUUID(), "httpHeaderAuth",
                Map.of("name", "X-Test", "value", "v"));
        credentials.add(id);
        assertFalse(id.isEmpty());
        n8n.deleteCredential(id);
        credentials.clear();
    }

    @Test
    void executionsAreListedAndReadable() throws Exception {
        String p = path();
        var hook = Nodes.webhook("Hook", p, "POST", Nodes.ResponseMode.LAST_NODE);
        hook.bind(Nodes.code("Echo", "return [{json: {v: 1}}];"));
        String id = deploy(named("api-executions").add(hook));

        assertEquals(200, retry404(() -> n8n.webhook(p).call(Map.of())).status());

        JsonNode list = n8n.listExecutions(id, 5).path("data");
        assertFalse(list.isEmpty());
        JsonNode ex = n8n.awaitExecution(list.get(0).path("id").asText(), java.time.Duration.ofSeconds(30));
        assertEquals("success", ex.path("status").asText());
        assertEquals(id, ex.path("workflowId").asText());
        assertFalse(ex.path("data").isMissingNode());
    }
}
