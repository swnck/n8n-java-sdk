package dev.swnck.node;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Factories for n8n trigger nodes (types and parameters taken from the n8n source).
 * Not covered: "On app event" triggers (hundreds, use {@link Nodes#custom}), Evaluation Trigger.
 */
public final class Triggers {

    private Triggers() {}

    public static BaseNode schedule(String name, String unit, int every) {
        return scheduleRule(name, Map.of("field", unit, unit + "Interval", every));
    }

    public static BaseNode scheduleCron(String name, String cron) {
        return scheduleRule(name, Map.of("field", "cronExpression", "expression", cron));
    }

    private static BaseNode scheduleRule(String name, Map<String, Object> interval) {
        return new BaseNode(name, "n8n-nodes-base.scheduleTrigger", 1.2)
                .param("rule", Map.of("interval", List.of(interval)));
    }

    /** n8n Form Trigger ("On form submission"); URL is {@code /form/<path>} (typeVersion 2.1: from 2.2 on n8n serves the form under the webhookId instead). Fields: required text inputs. */
    public static BaseNode form(String name, String path, String title, Nodes.ResponseMode mode, String... textFieldLabels) {
        var fields = Arrays.stream(textFieldLabels)
                .map(l -> Map.of("fieldLabel", l, "fieldType", "text", "requiredField", true))
                .toList();
        return new BaseNode(name, "n8n-nodes-base.formTrigger", 2.1)
                .param("path", path)
                .param("formTitle", title)
                .param("formFields", Map.of("values", fields))
                .param("responseMode", mode.value);
    }

    public static BaseNode executedByWorkflow(String name) {
        return new BaseNode(name, "n8n-nodes-base.executeWorkflowTrigger", 1.1)
                .param("inputSource", "passthrough");
    }

    public static BaseNode chat(String name, boolean publicChat) {
        return new BaseNode(name, "@n8n/n8n-nodes-langchain.chatTrigger", 1.1)
                .param("public", publicChat)
                .param("options", Map.of("responseMode", "lastNode"));
    }

    public static BaseNode error(String name) {
        return new BaseNode(name, "n8n-nodes-base.errorTrigger", 1);
    }

    /** n8n Trigger. Events: {@code update} (published workflow updated), {@code init} (instance started), {@code activate} (workflow published). */
    public static BaseNode n8nEvents(String name, String... events) {
        return new BaseNode(name, "n8n-nodes-base.n8nTrigger", 1).param("events", List.of(events));
    }

    public static BaseNode sse(String name, String url) {
        return new BaseNode(name, "n8n-nodes-base.sseTrigger", 1).param("url", url);
    }

    public static BaseNode emailImap(String name, String credentialId, String credentialName) {
        return new BaseNode(name, "n8n-nodes-base.emailReadImap", 2)
                .param("mailbox", "INBOX")
                .param("postProcessAction", "read")
                .param("format", "simple")
                .credential("imap", credentialId, credentialName);
    }

    /** MCP Server Trigger, exposes tools (connected via AI "tool" connections, not supported by bind) at {@code /mcp/<path>}. */
    public static BaseNode mcpServer(String name, String path) {
        return new BaseNode(name, "@n8n/n8n-nodes-langchain.mcpTrigger", 1).param("path", path);
    }
}
