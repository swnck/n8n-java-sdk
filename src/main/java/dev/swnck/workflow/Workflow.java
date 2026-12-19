package dev.swnck.workflow;

import dev.swnck.node.Node;
import dev.swnck.util.Json;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Builder for a n8n workflow. Wire nodes with {@link Node#bind}, then add the start node(s):
 * everything reachable via {@code bind} is included.
 *
 * <pre>{@code
 * hook.bind(code).bind(respond);
 * Workflow.named("x").add(hook);
 * }</pre>
 */
public class Workflow {

    private final String name;
    private final Map<String, Node> nodes = new LinkedHashMap<>();
    private Node last;

    public Workflow(String name) {
        this.name = name;
    }

    public static Workflow named(String name) {
        return new Workflow(name);
    }

    public String name() { return name; }

    public Workflow add(Node node) {
        collect(node, java.util.Collections.newSetFromMap(new IdentityHashMap<>()));
        last = node;
        return this;
    }

    public Workflow then(Node node) {
        Node prev = last;
        add(node);
        if (prev != null) prev.bind(node);
        return this;
    }

    private void collect(Node node, Set<Node> seen) {
        if (!seen.add(node)) return;
        Node existing = nodes.putIfAbsent(node.name(), node);
        if (existing != null && existing != node) {
            throw new IllegalArgumentException("duplicate node name: " + node.name());
        }
        node.outputs().values().forEach(targets -> targets.forEach(t -> collect(t, seen)));
    }

    public ObjectNode toJson() {
        ObjectNode root = Json.MAPPER.createObjectNode();
        root.put("name", name);
        ArrayNode nodeArr = root.putArray("nodes");
        ObjectNode connections = root.putObject("connections");
        int i = 0;
        for (Node n : nodes.values()) {
            ObjectNode nj = n.toJson();
            if (!nj.has("position")) nj.putArray("position").add(250.0 * i).add(300);
            i++;
            nodeArr.add(nj);
            if (n.outputs().isEmpty()) continue;
            ArrayNode main = connections.putObject(n.name()).putArray("main");
            int max = n.outputs().keySet().stream().mapToInt(k -> k).max().orElse(0);
            for (int o = 0; o <= max; o++) {
                ArrayNode out = main.addArray();
                for (Node to : n.outputs().getOrDefault(o, List.of())) {
                    out.addObject().put("node", to.name()).put("type", "main").put("index", 0);
                }
            }
        }
        root.putObject("settings").put("executionOrder", "v1");
        return root;
    }
}
