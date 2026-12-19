package dev.swnck.live;

import dev.swnck.*;
import dev.swnck.node.*;
import dev.swnck.webhook.*;
import dev.swnck.workflow.*;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.*;

class TriggersLiveIT extends LiveTestBase {

    @Test
    void formTrigger_servesForm() throws Exception {
        String p = path();
        var form = Triggers.form("Form", p, "SDK Test Form", Nodes.ResponseMode.ON_RECEIVED, "Name");
        form.bind(Nodes.noOp("End"));
        deploy(named("trigger-form").add(form));

        HttpResponse<String> r = null;
        for (int i = 0; i < 20; i++) {
            r = HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(URI.create(n8n.baseUrl() + "/form/" + p)).build(),
                    HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() != 404) break;
            Thread.sleep(500);
        }
        assertEquals(200, r.statusCode());
        assertTrue(r.body().contains("SDK Test Form"));
    }

    @Test
    void scheduleTrigger_activates() {
        var s = Triggers.scheduleCron("Yearly", "0 0 1 1 *");
        s.bind(Nodes.noOp("End"));
        String id = deploy(named("trigger-schedule").add(s));
        assertTrue(n8n.getWorkflow(id).path("active").asBoolean()
                || !n8n.getWorkflow(id).path("activeVersionId").isNull());
    }

    @Test
    void intervalScheduleTrigger_isAccepted() {
        var s = Triggers.schedule("Every", "hours", 6);
        s.bind(Nodes.noOp("End"));
        assertDoesNotThrow(() -> create(named("trigger-interval").add(s)));
    }

    @Test
    void errorAndExecuteWorkflowTrigger_areAccepted() {
        var err = Triggers.error("Err");
        err.bind(Nodes.noOp("End"));
        var sub = Triggers.executedByWorkflow("Sub");
        sub.bind(Nodes.noOp("End"));
        String a = create(named("trigger-error").add(err));
        String b = create(named("trigger-subflow").add(sub));
        assertEquals(2, n8n.getWorkflow(a).path("nodes").size());
        assertEquals(2, n8n.getWorkflow(b).path("nodes").size());
    }
}
