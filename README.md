# n8n Java SDK

[![CI](https://github.com/swnck/n8n-java-sdk/actions/workflows/ci.yml/badge.svg)](https://github.com/swnck/n8n-java-sdk/actions/workflows/ci.yml)
[![Maven Central](https://img.shields.io/maven-central/v/dev.swnck/n8n-java-sdk.svg?label=Maven%20Central)](https://central.sonatype.com/artifact/dev.swnck/n8n-java-sdk)
[![Java 11+](https://img.shields.io/badge/java-17%2B-blue.svg)](#requirements)
[![License: MIT](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](LICENSE)

A small, community-built Java SDK for [n8n](https://n8n.io). Build workflows in Java code, deploy them to your n8n instance, and trigger them over HTTP webhooks, either **synchronously** (wait for the result) or **asynchronously** (futures, callbacks, or "fire now, collect the result later").

> **Unofficial.** This is a community project. It is not affiliated with, endorsed by, or maintained by n8n GmbH.

## What it is for

- Define n8n workflows as Java code instead of clicking them together or hand-writing JSON.
- Deploy, activate, deactivate and delete workflows through the n8n public REST API.
- Call workflows that start with a webhook and read their response, blocking or non-blocking.
- Start a workflow and wait for the finished execution, including its data.
- Use any n8n node, including community and custom nodes, without waiting for the SDK to add a wrapper.

## Requirements

- Java 17 or newer
- A running n8n instance (self-hosted or cloud) with the public API enabled
- An n8n API key: **Settings → n8n API → Create an API key**

## Setup

### Maven Central

Available on Maven Central once the first release is published ([mvnrepository.com](https://mvnrepository.com) indexes it automatically).

Gradle:

```groovy
dependencies {
    implementation 'dev.swnck:n8n-java-sdk:1.0.0'
}
```

Maven:

```xml
<dependency>
    <groupId>dev.swnck</groupId>
    <artifactId>n8n-java-sdk</artifactId>
    <version>1.0.0</version>
</dependency>
```

Jackson (`jackson-databind`) comes in transitively.

### From source

```bash
git clone <this repository>
cd n8n-java-sdk
./gradlew build
./gradlew publishToMavenLocal   # then use mavenLocal() in your project
```

## Quick start

```java
import dev.swnck.N8nInstance;
import dev.swnck.node.Nodes;
import dev.swnck.webhook.WebhookResponse;
import dev.swnck.workflow.Workflow;

import java.util.Map;

var n8n = new N8nInstance("https://n8n.example.com", System.getenv("N8N_API_KEY"));

var hook = Nodes.webhook("Hook", "hello", "POST", Nodes.ResponseMode.LAST_NODE);
hook.bind(Nodes.code("Echo", "return [{json: {echo: $input.first().json.body.msg}}];"));

String id = n8n.createWorkflow(Workflow.named("hello").add(hook));
n8n.activate(id);

WebhookResponse response = n8n.webhook("hello").call(Map.of("msg", "hi"));
System.out.println(response.json().path("echo").asText()); // hi
```

## Building workflows

Create nodes, connect them with `bind`, and add the start node to a `Workflow`. Everything reachable through `bind` is included automatically, and node positions are set for you.

```java
var hook = Nodes.webhook("Hook", "check", "POST", Nodes.ResponseMode.LAST_NODE);
var big  = Nodes.set("Big",   Map.of("size", "big"));
var small = Nodes.set("Small", Map.of("size", "small"));
var check = Nodes.ifNode("If", "={{ $json.body.n }}", "number", "gt", 10);

hook.bind(check);
check.bind(0, big);     // output 0 = true
check.bind(1, small);   // output 1 = false

n8n.createWorkflow(Workflow.named("check").add(hook));
```

`bind` returns the node you bind **to**, so chains read left to right: `a.bind(b).bind(c)`. For the same reason, `workflow.add(a.bind(b))` adds only `b`. Keep a reference to the start node and add that.

### Triggers

`Triggers` covers the trigger nodes from the n8n editor:

| Trigger | Factory |
|---|---|
| Manual | `Nodes.manualTrigger(name)` |
| Webhook | `Nodes.webhook(name, path, method, responseMode)` |
| Schedule | `Triggers.schedule(name, "minutes", 5)`, `Triggers.scheduleCron(name, "0 9 * * 1-5")` |
| Form submission | `Triggers.form(name, path, title, responseMode, "Field 1", ...)` |
| Executed by another workflow | `Triggers.executedByWorkflow(name)` |
| Chat message | `Triggers.chat(name, publicChat)` |
| Error | `Triggers.error(name)` |
| n8n events | `Triggers.n8nEvents(name, "init", "activate", "update")` |
| SSE | `Triggers.sse(name, url)` |
| Email (IMAP) | `Triggers.emailImap(name, credentialId, credentialName)` |
| MCP server | `Triggers.mcpServer(name, path)` |

"On app event" triggers are not wrapped. Use a custom node for them.

### Any other node, custom nodes, community nodes

The SDK only produces the JSON n8n expects, so every node type works. The node package must be installed on your n8n server.

```java
var node = Nodes.custom("My Node", "n8n-nodes-mypackage.myNode", 1)
        .param("operation", "doSomething")
        .param("options", Map.of("flag", true))
        .credential("myApi", credentialId, "My credential");
```

For your own node classes, extend `BaseNode` or implement `Node`.

## Calling workflows through webhooks

The webhook node's **response mode** decides what you get back:

| Response mode | Behaviour |
|---|---|
| `LAST_NODE` | The call blocks and returns the output of the last node. |
| `RESPONSE_NODE` | The call blocks until a "Respond to Webhook" node answers. The workflow may keep running afterwards. |
| `ON_RECEIVED` | n8n answers immediately; the workflow runs in the background. |

### Synchronous

```java
WebhookResponse r = n8n.webhook("hello").call(Map.of("msg", "hi"));
r.status();   // HTTP status
r.json();     // body as Jackson JsonNode
r.body();     // raw body
```

HTTP error codes (404, 500, ...) do not throw. Check `r.status()` or `r.ok()`. Network failures throw `N8nException`.

### Asynchronous: future or callbacks

```java
CompletableFuture<WebhookResponse> f = n8n.webhook("hello").callAsync(Map.of("msg", "hi"));

n8n.webhook("hello").callAsync(Map.of("msg", "hi"),
        resp -> System.out.println(resp.json()),
        err  -> err.printStackTrace());
```

### Asynchronous: start now, collect the result later

`triggerAndAwait` calls the webhook, then polls the execution API until the run has finished, and gives you the execution including its data.

```java
JsonNode execution = n8n.webhook("run")
        .triggerAndAwait(workflowId, Map.of("id", 1), Duration.ofMinutes(5))
        .get();

execution.path("status").asText(); // success | error | crashed | canceled
```

To make this reliable, answer the webhook with the execution id. Use a `RESPONSE_NODE` webhook and put `Nodes.respondWithExecutionId(...)` first:

```java
hook.bind(Nodes.respondWithExecutionId("Ack")).bind(Nodes.code("Work", "..."));
```

Without an id in the response, the SDK falls back to "the newest execution of this workflow after my call". That can pick the wrong run if the same workflow is started concurrently. Callback variants of `triggerAndAwait` exist as well.

Executions are only readable if n8n stores them. Workflows with `saveDataSuccessExecution: none` cannot be polled.

### Running existing workflows

Any workflow with an **active** webhook trigger works with `n8n.webhook(path)`. The path is the `path` parameter of its webhook node. Workflows with other triggers (schedule, manual, ...) cannot be started through the public API.

## Management API

```java
n8n.createWorkflow(workflow);  n8n.getWorkflow(id);  n8n.listWorkflows();
n8n.activate(id);              n8n.deactivate(id);   n8n.deleteWorkflow(id);
n8n.createCredential("name", "httpHeaderAuth", Map.of("name", "X-Key", "value", "..."));
n8n.deleteCredential(id);
n8n.listExecutions(workflowId, 10);  n8n.getExecution(id, true);  n8n.awaitExecution(id, Duration.ofMinutes(1));
```

## Tests

```bash
./gradlew test
```

- `SdkTest` runs without any server.
- The tests in `dev.swnck.live` run against a real n8n instance and create and delete their own workflows. They are skipped when `N8N_API_KEY` is missing.

Create a `.env` file in the project root (see `.env.example`):

```
N8N_URL=https://n8n.example.com
N8N_API_KEY=your-key
# N8N_KEEP=1   keep the created test workflows instead of deleting them
```

`.env` is in `.gitignore`. Never commit your API key. Use a test instance, not your production one.

## Project layout

```
dev.swnck             N8nInstance (entry point), N8nException
dev.swnck.node        Node, BaseNode, Nodes, Triggers
dev.swnck.workflow    Workflow
dev.swnck.webhook     Webhook, WebhookResponse
dev.swnck.util        Json
```

## Limitations

- Connections support only the `main` type. AI sub-node connections (`ai_tool`, `ai_languageModel`, ...) are not supported yet, so MCP tools and AI agents have to be wired in n8n.
- Node parameters are plain maps. There are no typed models per node.
- Node types and parameters were taken from the n8n source code and checked against one live instance. Other n8n versions may differ.
- `activate` and `deactivate` use endpoints that n8n has marked as deprecated, but they still work.

## Contributing

This is a community project and contributions are welcome. Open an issue for bugs or ideas, or send a pull request. Typical contributions: more node factories, typed models for popular nodes, AI sub-node connections. Please keep the live tests green against a real n8n instance. By contributing you agree that your contribution is licensed under Apache 2.0. Maintainers: see [RELEASING.md](RELEASING.md).

## Credits

- [n8n](https://github.com/n8n-io/n8n) by n8n GmbH. The node types, parameters and API behaviour in this SDK come from their open source code and documentation at [docs.n8n.io](https://docs.n8n.io). n8n is licensed under its own [Sustainable Use License](https://github.com/n8n-io/n8n/blob/master/LICENSE.md).
- [Jackson](https://github.com/FasterXML/jackson) for JSON.
- [JUnit](https://junit.org) for tests.
- Started by swnck.

## License

Licensed under the [Apache License, Version 2.0](LICENSE).

Made with ❤️ in northwestern Germany.