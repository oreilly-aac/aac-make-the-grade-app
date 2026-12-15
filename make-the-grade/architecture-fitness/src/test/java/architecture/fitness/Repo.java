package architecture.fitness;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

/** Files of the repository the build tests read: chart values, application.yaml, contracts, POMs. */
final class Repo {

    static final Path ROOT = Path.of(System.getProperty("mtg.root", "..")).toAbsolutePath().normalize();
    static final YAMLMapper YAML = YAMLMapper.builder().build();

    private Repo() {
    }

    static Path path(String relative) {
        return ROOT.resolve(relative);
    }

    static JsonNode yaml(Path file) {
        return YAML.readTree(file.toFile());
    }

    static JsonNode yaml(String relative) {
        return yaml(path(relative));
    }

    static String text(String relative) {
        try {
            return Files.readString(path(relative));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The service's own chart values (charts/mtg/charts/<service>/values.yaml) merged under the umbrella's. */
    static JsonNode chartValues(Adl.Service service) {
        return yaml("charts/mtg/charts/" + service.as() + "/values.yaml");
    }

    static String chartValue(Adl.Service service, String key) {
        JsonNode umbrella = yaml("charts/mtg/values.yaml").path(service.chartKey()).path(key);
        JsonNode own = chartValues(service).path(key);
        JsonNode chosen = umbrella.isMissingNode() || umbrella.isNull() ? own : umbrella;
        return chosen.isMissingNode() || chosen.isNull() ? "" : chosen.asString();
    }

    static JsonNode applicationYaml(Adl.Service service) {
        return yaml(service.moduleDir() + "/src/main/resources/application.yaml");
    }
}
