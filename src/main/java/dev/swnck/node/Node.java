package dev.swnck.node;

import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.List;
import java.util.Map;

/**
 * A node of an n8n workflow. Implement it (or extend {@link BaseNode}) for custom nodes:
 * the SDK only emits JSON, the node type must be installed on the n8n server.
 */
public interface Node {

    String name();

    String type();

    ObjectNode toJson();

    Map<Integer, List<Node>> outputs();

    /** Connects output 0 to {@code target}, returns {@code target} for chaining: {@code a.bind(b).bind(c)}. */
    default Node bind(Node target) {
        return bind(0, target);
    }

    /** Connects output {@code output} (e.g. If: 0=true, 1=false) to {@code target}; returns {@code target}. */
    default Node bind(int output, Node target) {
        outputs().computeIfAbsent(output, k -> new java.util.ArrayList<>()).add(target);
        return target;
    }
}
