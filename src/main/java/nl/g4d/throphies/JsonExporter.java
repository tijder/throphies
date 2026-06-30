package nl.g4d.throphies;

import org.springframework.stereotype.Component;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Serialises an export document (a {@code TrophyExport} or {@code MergedExport})
 * to pretty-printed JSON, either to a file or returned as a string.
 */
@Component
public class JsonExporter {

    private final JsonMapper mapper = JsonMapper.builder()
            .enable(SerializationFeature.INDENT_OUTPUT)
            .build();

    /** Serialise to a JSON string. */
    public String toJson(Object export) {
        return mapper.writeValueAsString(export);
    }

    /** Serialise and write to {@code out}, creating parent directories. */
    public void write(Object export, Path out) throws Exception {
        if (out.getParent() != null) {
            Files.createDirectories(out.getParent());
        }
        Files.writeString(out, toJson(export));
    }
}
