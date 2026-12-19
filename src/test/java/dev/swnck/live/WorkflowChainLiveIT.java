package dev.swnck.live;

import dev.swnck.*;
import dev.swnck.node.*;
import dev.swnck.webhook.*;
import dev.swnck.workflow.*;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class WorkflowChainLiveIT extends LiveTestBase {

    @Test
    void workflowCallsWorkflow_andWaitsForResult() throws Exception {
        String pathA = path();
        var hookA = Nodes.webhook("Hook A", pathA, "POST", Nodes.ResponseMode.LAST_NODE);
        hookA.bind(Nodes.code("List",
                "const n = $input.first().json.body.n; return [{json: {items: Array.from({length: n}, (_, i) => 'item-' + i)}}];"));
        deploy(named("chain-a").add(hookA));

        String pathB = path();
        var hookB = Nodes.webhook("Hook B", pathB, "POST", Nodes.ResponseMode.LAST_NODE);
        hookB.bind(Nodes.httpRequest("Call A", "POST", n8n.baseUrl() + "/webhook/" + pathA)
                .param("sendBody", true)
                .param("contentType", "json")
                .param("specifyBody", "json")
                .param("jsonBody", "={{ JSON.stringify({n: $json.body.n}) }}"));
        deploy(named("chain-b").add(hookB));

        WebhookResponse r = retry404(() -> n8n.webhook(pathB).call(Map.of("n", 3)));
        assertEquals(200, r.status(), r.body());
        var items = r.json().path("items");
        assertEquals(3, items.size(), r.body());
        assertEquals("item-2", items.get(2).asText());
    }

    @Test
    void callerFailsWhenCalledWorkflowFails() throws Exception {
        String pathA = path();
        var hookA = Nodes.webhook("Hook A", pathA, "POST", Nodes.ResponseMode.LAST_NODE);
        hookA.bind(Nodes.code("Boom", "throw new Error('boom');"));
        deploy(named("chain-fail-a").add(hookA));

        String pathB = path();
        var hookB = Nodes.webhook("Hook B", pathB, "POST", Nodes.ResponseMode.LAST_NODE);
        hookB.bind(Nodes.httpRequest("Call A", "POST", n8n.baseUrl() + "/webhook/" + pathA)
                .param("sendBody", true).param("contentType", "json")
                .param("specifyBody", "json").param("jsonBody", "{}"));
        deploy(named("chain-fail-b").add(hookB));

        WebhookResponse r = retry404(() -> n8n.webhook(pathB).call(Map.of()));
        assertEquals(500, r.status(), r.body());
    }
}
