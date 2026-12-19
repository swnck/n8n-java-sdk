package dev.swnck.live;

import dev.swnck.*;
import dev.swnck.node.*;
import dev.swnck.webhook.*;
import dev.swnck.workflow.*;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Base for tests against a real n8n. Instance: N8N_URL (default htttps://your-n8n.example.com), key: N8N_API_KEY
 * (tests are skipped without it). Both can live in .env. N8N_KEEP=1 keeps the created workflows.
 */
abstract class LiveTestBase {

    static N8nInstance n8n;
    final List<String> workflows = new ArrayList<>();
    final List<String> credentials = new ArrayList<>();

    @BeforeAll
    static void connect() {
        String key = System.getenv("N8N_API_KEY");
        assumeTrue(key != null, "N8N_API_KEY not set");
        n8n = new N8nInstance(System.getenv().get("N8N_URL"), key);
    }

    @AfterEach
    void cleanup() {
        if ("1".equals(System.getenv("N8N_KEEP"))) return;
        for (String id : workflows) {
            try { n8n.deactivate(id); } catch (RuntimeException ignored) { }
            try { n8n.deleteWorkflow(id); } catch (RuntimeException ignored) { }
        }
        for (String id : credentials) {
            try { n8n.deleteCredential(id); } catch (RuntimeException ignored) { }
        }
    }

    String deploy(Workflow wf) {
        String id = create(wf);
        n8n.activate(id);
        return id;
    }

    String create(Workflow wf) {
        String id = n8n.createWorkflow(wf);
        workflows.add(id);
        return id;
    }

    static WebhookResponse retry404(Supplier<WebhookResponse> call) throws InterruptedException {
        WebhookResponse r = call.get();
        for (int i = 0; i < 20 && r.status() == 404; i++) {
            Thread.sleep(500);
            r = call.get();
        }
        return r;
    }

    static String path() { return "sdk-" + UUID.randomUUID(); }

    static Workflow named(String name) { return Workflow.named("sdk-test-" + name); }
}
