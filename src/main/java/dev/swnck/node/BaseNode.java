package dev.swnck.node;

import dev.swnck.util.Json;

import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class BaseNode implements Node {

    private static final java.util.Set<String> WEBHOOK_TYPES = java.util.Set.of(
            "n8n-nodes-base.webhook", "n8n-nodes-base.formTrigger",
            "@n8n/n8n-nodes-langchain.chatTrigger", "@n8n/n8n-nodes-langchain.mcpTrigger");

    private final String id = UUID.randomUUID().toString();
    private final String name;
    private final String type;
    private final double typeVersion;
    private final ObjectNode parameters = Json.MAPPER.createObjectNode();
    private final ObjectNode credentials = Json.MAPPER.createObjectNode();
    private double x;
    private double y;
    private boolean disabled;
    private boolean positioned;
    private final Map<Integer, List<Node>> outputs = new LinkedHashMap<>();

    public BaseNode(String name, String type, double typeVersion) {
        this.name = name;
        this.type = type;
        this.typeVersion = typeVersion;
    }

    public BaseNode param(String key, Object value) {
        parameters.set(key, Json.MAPPER.valueToTree(value));
        return this;
    }

    public BaseNode params(Map<String, ?> values) {
        values.forEach(this::param);
        return this;
    }

    public BaseNode credential(String credentialType, String credentialId, String credentialName) {
        credentials.putObject(credentialType).put("id", credentialId).put("name", credentialName);
        return this;
    }

    public BaseNode position(double x, double y) {
        this.x = x;
        this.y = y;
        this.positioned = true;
        return this;
    }

    public BaseNode disabled(boolean disabled) {
        this.disabled = disabled;
        return this;
    }

    @Override public String name() { return name; }
    @Override public String type() { return type; }
    @Override public Map<Integer, List<Node>> outputs() { return outputs; }

    @Override
    public ObjectNode toJson() {
        ObjectNode n = Json.MAPPER.createObjectNode();
        n.put("id", id);
        n.put("name", name);
        n.put("type", type);
        n.put("typeVersion", typeVersion);
        if (positioned) n.putArray("position").add(x).add(y);
        n.set("parameters", parameters.deepCopy());
        if (!credentials.isEmpty()) n.set("credentials", credentials.deepCopy());
        if (disabled) n.put("disabled", true);
        if (WEBHOOK_TYPES.contains(type)) n.put("webhookId", id);
        return n;
    }
}
