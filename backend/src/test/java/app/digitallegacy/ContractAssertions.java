package app.digitallegacy;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import tools.jackson.databind.JsonNode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Map;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies the schema keywords used by our OpenAPI; fails closed on unsupported schema types. */
final class ContractAssertions {
    private final JsonNode spec;

    ContractAssertions() throws Exception {
        LoaderOptions limits = new LoaderOptions();
        limits.setCodePointLimit(100_000);
        limits.setMaxAliasesForCollections(10);
        try (var source = Files.newInputStream(Path.of("openapi.yaml"))) {
            Map<?, ?> yaml = new Yaml(new SafeConstructor(limits)).load(source);
            spec = ApiTest.JSON.valueToTree(yaml);
        }
        assertThat(spec.get("openapi").asString()).isEqualTo("3.0.3");
    }

    void verify(String path, String method, HttpResponse<String> response) {
        JsonNode operation = spec.get("paths").get(path).get(method);
        JsonNode contract = resolve(operation.get("responses").get(String.valueOf(response.statusCode())));
        assertThat(contract).as("Documented response for %s %s %s", method, path, response.statusCode()).isNotNull();
        if (response.statusCode() == 204) {
            assertThat(response.body()).isEmpty();
            return;
        }
        assertThat(response.headers().firstValue("content-type").orElse("")).startsWith("application/json");
        var pending = new ArrayDeque<Check>();
        pending.add(new Check(contract.get("content").get("application/json").get("schema"),
                ApiTest.JSON.readTree(response.body())));
        for (int budget = 0; budget < 1000 && !pending.isEmpty(); budget++) {
            Check check = pending.removeFirst();
            JsonNode schema = resolve(check.schema());
            JsonNode value = check.value();
            if (value.isNull() && schema.path("nullable").asBoolean()) continue;
            switch (schema.get("type").asString()) {
                case "object" -> {
                    assertThat(value.isObject()).isTrue();
                    for (JsonNode required : schema.path("required")) assertThat(value.has(required.asString())).isTrue();
                    if (!schema.path("additionalProperties").asBoolean(true))
                        assertThat(value.propertyNames()).containsExactlyInAnyOrderElementsOf(schema.get("properties").propertyNames());
                    for (var entry : value.properties())
                        pending.add(new Check(schema.get("properties").get(entry.getKey()), entry.getValue()));
                }
                case "array" -> {
                    assertThat(value.isArray()).isTrue();
                    assertThat(value.size()).isLessThanOrEqualTo(schema.path("maxItems").asInt(100));
                    for (JsonNode child : value) pending.add(new Check(schema.get("items"), child));
                }
                case "string" -> {
                    assertThat(value.isString()).isTrue();
                    String text = value.asString();
                    assertThat(text.codePointCount(0, text.length()))
                            .isBetween(schema.path("minLength").asInt(0), schema.path("maxLength").asInt(16384));
                    if (schema.has("enum")) {
                        boolean found = false;
                        for (JsonNode permitted : schema.get("enum")) found |= permitted.asString().equals(text);
                        assertThat(found).isTrue();
                    }
                    if ("uuid".equals(schema.path("format").asString())) assertThat(java.util.UUID.fromString(text).toString()).isEqualTo(text);
                    if ("date-time".equals(schema.path("format").asString())) assertThat(java.time.Instant.parse(text).toString()).isEqualTo(text);
                }
                case "integer" -> {
                    assertThat(value.isIntegralNumber()).isTrue();
                    assertThat(value.asInt()).isBetween(schema.path("minimum").asInt(Integer.MIN_VALUE),
                            schema.path("maximum").asInt(Integer.MAX_VALUE));
                }
                default -> throw new AssertionError("Unsupported contract type");
            }
        }
        assertThat(pending).as("Bounded schema traversal completed").isEmpty();
    }

    private JsonNode resolve(JsonNode node) {
        assertThat(node).as("Contract node exists").isNotNull();
        return node.has("$ref") ? spec.at(node.get("$ref").asString().substring(1)) : node;
    }
    private record Check(JsonNode schema, JsonNode value) { }
}
