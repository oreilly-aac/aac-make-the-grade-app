package architecture.fitness;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import tools.jackson.databind.JsonNode;

/**
 * The backward Compatibility Check: compares a published schema with its released version and lists
 * every change that would break an existing consumer. Breaking: a required field removed or renamed,
 * a field's type changed, a new required field without a default. Adding an optional field is not.
 */
final class SchemaCompatibility {

    private SchemaCompatibility() {
    }

    /** The payload JSON Schema of the (single) message in an AsyncAPI 3.0 document. */
    static JsonNode payloadSchema(JsonNode asyncApi) {
        JsonNode schemas = asyncApi.path("components").path("schemas");
        return schemas.properties().iterator().next().getValue();
    }

    static List<String> breakingChanges(JsonNode released, JsonNode current) {
        List<String> problems = new ArrayList<>();
        compare("", released, current, problems);
        return problems;
    }

    private static void compare(String path, JsonNode released, JsonNode current, List<String> problems) {
        if (!released.path("type").equals(current.path("type"))) {
            problems.add(path + ": type changed from " + released.path("type") + " to " + current.path("type"));
            return;
        }
        compareRequired(path, released, current, problems);
        compareProperties(path, released, current, problems);
        if (released.has("items")) {
            compare(path + "[]", released.path("items"), current.path("items"), problems);
        }
    }

    private static void compareRequired(String path, JsonNode released, JsonNode current, List<String> problems) {
        Set<String> was = names(released.path("required"));
        Set<String> now = names(current.path("required"));
        for (String field : was) {
            if (!current.path("properties").has(field)) {
                problems.add(path + "." + field + ": required field removed or renamed");
            }
        }
        for (String field : now) {
            boolean hasDefault = current.path("properties").path(field).has("default");
            if (!was.contains(field) && !hasDefault) {
                problems.add(path + "." + field + ": new required field without a default");
            }
        }
    }

    private static void compareProperties(String path, JsonNode released, JsonNode current, List<String> problems) {
        for (var entry : released.path("properties").properties()) {
            JsonNode now = current.path("properties").path(entry.getKey());
            if (!now.isMissingNode()) {
                compare(path + "." + entry.getKey(), entry.getValue(), now, problems);
            }
        }
    }

    private static Set<String> names(JsonNode array) {
        Set<String> out = new HashSet<>();
        array.forEach(n -> out.add(n.asString()));
        return out;
    }
}
