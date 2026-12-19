package dev.swnck.node;

import java.util.Map;

public final class Nodes {

    private Nodes() {}

    /** How the webhook answers the HTTP caller. */
    public enum ResponseMode {
        /** Async: answers immediately, workflow keeps running. */
        ON_RECEIVED("onReceived"),
        /** Sync: answers with output of the last executed node. */
        LAST_NODE("lastNode"),
        /** Sync: answers when a "Respond to Webhook" node runs. */
        RESPONSE_NODE("responseNode");

        final String value;
        ResponseMode(String value) { this.value = value; }
    }

    public static BaseNode manualTrigger(String name) {
        return new BaseNode(name, "n8n-nodes-base.manualTrigger", 1);
    }

    public static BaseNode webhook(String name, String path, String httpMethod, ResponseMode mode) {
        return new BaseNode(name, "n8n-nodes-base.webhook", 2)
                .param("path", path)
                .param("httpMethod", httpMethod)
                .param("responseMode", mode.value);
    }

    public static BaseNode respondToWebhook(String name, String jsonBody) {
        return new BaseNode(name, "n8n-nodes-base.respondToWebhook", 1.1)
                .param("respondWith", "json")
                .param("responseBody", jsonBody);
    }

    /**
     * Respond to Webhook that answers {@code {"executionId": ...}} while the workflow keeps running.
     * Use right after a webhook with {@link ResponseMode#RESPONSE_NODE} for async runs.
     */
    public static BaseNode respondWithExecutionId(String name) {
        return respondToWebhook(name, "={{ JSON.stringify({executionId: $execution.id}) }}");
    }

    public static BaseNode code(String name, String jsCode) {
        return new BaseNode(name, "n8n-nodes-base.code", 2)
                .param("jsCode", jsCode);
    }

    public static BaseNode set(String name, Map<String, String> stringFields) {
        var assignments = stringFields.entrySet().stream()
                .map(e -> Map.of(
                        "id", java.util.UUID.randomUUID().toString(),
                        "name", e.getKey(),
                        "value", e.getValue(),
                        "type", "string"))
                .toList();
        return new BaseNode(name, "n8n-nodes-base.set", 3.4)
                .param("assignments", Map.of("assignments", assignments))
                .param("options", Map.of());
    }

    public static BaseNode httpRequest(String name, String method, String url) {
        return new BaseNode(name, "n8n-nodes-base.httpRequest", 4.2)
                .param("method", method)
                .param("url", url)
                .param("options", Map.of());
    }

    /** Any node type, e.g. a community/custom node: {@code custom("X", "n8n-nodes-mypkg.myNode", 1)}. */
    public static BaseNode custom(String name, String type, double typeVersion) {
        return new BaseNode(name, type, typeVersion);
    }

    /**
     * If node with one condition. Output 0 = true, 1 = false (use {@code bind(0, a)} / {@code bind(1, b)}).
     * Example: {@code ifNode("If", "={{ $json.n }}", "number", "gt", 10)}.
     */
    public static BaseNode ifNode(String name, String left, String type, String operation, Object right) {
        var condition = Map.of(
                "id", java.util.UUID.randomUUID().toString(),
                "leftValue", left,
                "rightValue", right,
                "operator", Map.of("type", type, "operation", operation));
        return new BaseNode(name, "n8n-nodes-base.if", 2)
                .param("conditions", Map.of(
                        "options", Map.of("caseSensitive", true, "leftValue", "", "typeValidation", "strict", "version", 2),
                        "conditions", java.util.List.of(condition),
                        "combinator", "and"));
    }

    public static BaseNode noOp(String name) {
        return new BaseNode(name, "n8n-nodes-base.noOp", 1);
    }

}
