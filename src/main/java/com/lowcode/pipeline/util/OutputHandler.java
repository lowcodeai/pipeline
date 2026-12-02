package com.lowcode.pipeline.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Objects;
import java.util.regex.Pattern;

@Component
public class OutputHandler {

    public enum Artifact {
        PROBLEM("problem.txt"),
        COMPUTE("compute.txt"),
        PREPROCESSING("preprocessing.txt"),
        PIPELINE("pipeline.txt"),
        CODE("code.txt"),
        METRICS("metrics.txt"),
        ERROR("error.txt");

        private final String fileName;

        Artifact(String fileName) {
            this.fileName = fileName;
        }
    }

    private static final Logger log = LoggerFactory.getLogger(OutputHandler.class);
    private static final Pattern CONVERSATION_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_-]{0,127}");
    private final Path root;

    public OutputHandler() {
        this(Paths.get("specifications"));
    }

    OutputHandler(Path root) {
        this.root = root.toAbsolutePath().normalize();
    }

    public void saveArtifact(String conversationId, Artifact artifact, String content) {
        Path path = artifactPath(conversationId, artifact);
        Objects.requireNonNull(content, "Artifact content is required");
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, content, StandardCharsets.UTF_8);
            log.info("Saved {} artifact for conversation {}", artifact, conversationId);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to save " + artifact + " for conversation " + conversationId, e);
        }
    }

    public String loadArtifact(String conversationId, Artifact artifact) throws IOException {
        Path path = artifactPath(conversationId, artifact);
        if (!Files.isRegularFile(path)) {
            throw new IOException("Missing " + artifact + " artifact for conversation " + conversationId);
        }
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private Path artifactPath(String conversationId, Artifact artifact) {
        if (conversationId == null || !CONVERSATION_ID.matcher(conversationId).matches()) {
            throw new IllegalArgumentException("Conversation ID must contain 1-128 letters, digits, hyphens or underscores, starting with a letter or digit");
        }
        Objects.requireNonNull(artifact, "Artifact type is required");
        Path path = root.resolve(conversationId).resolve(artifact.fileName).normalize();
        if (!path.startsWith(root)) {
            throw new IllegalArgumentException("Artifact path must stay inside the specification directory");
        }
        return path;
    }
}
