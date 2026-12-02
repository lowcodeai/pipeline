package com.lowcode.pipeline.util;

import com.lowcode.pipeline.util.OutputHandler.Artifact;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OutputHandlerTest {

    @TempDir
    Path root;

    @ParameterizedTest
    @EnumSource(Artifact.class)
    void savesAndLoadsArtifactsIndependentlyForEachConversation(Artifact artifact) throws IOException {
        OutputHandler handler = new OutputHandler(root);
        handler.saveArtifact("conversation-a", artifact, "Research A: \u03b1");
        handler.saveArtifact("conversation-b", artifact, "Research B: \u03b2");

        assertEquals("Research A: \u03b1", handler.loadArtifact("conversation-a", artifact));
        assertEquals("Research B: \u03b2", handler.loadArtifact("conversation-b", artifact));
        String fileName = artifact.name().toLowerCase(Locale.ROOT) + ".txt";
        assertTrue(Files.isRegularFile(root.resolve("conversation-a").resolve(fileName)));
        assertTrue(Files.isRegularFile(root.resolve("conversation-b").resolve(fileName)));
    }

    @Test
    void subsequentLoadsUseTheLatestSavedArtifact() throws IOException {
        OutputHandler handler = new OutputHandler(root);
        handler.saveArtifact("conversation-a", Artifact.CODE, "Original generated code");
        handler.saveArtifact("conversation-a", Artifact.CODE, "Latest repaired code");

        assertEquals("Latest repaired code", handler.loadArtifact("conversation-a", Artifact.CODE));
    }

    @Test
    void missingArtifactDoesNotFallBackToExamplesOrAnotherConversation() throws IOException {
        OutputHandler handler = new OutputHandler(root);
        Files.writeString(root.resolve("problem_definition.txt"), "Global example");
        Files.writeString(root.resolve("spec_problem_conversation-a.txt"), "Legacy output");
        handler.saveArtifact("conversation-b", Artifact.PROBLEM, "Another conversation");

        assertThrows(IOException.class, () -> handler.loadArtifact("conversation-a", Artifact.PROBLEM));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "../other", "a/b", "a\\b", "..", ".", "a.b", "with space"})
    void rejectsInvalidConversationIdsForBothReadsAndWrites(String conversationId) {
        OutputHandler handler = new OutputHandler(root);

        assertThrows(IllegalArgumentException.class,
                () -> handler.saveArtifact(conversationId, Artifact.PROBLEM, "content"));
        assertThrows(IllegalArgumentException.class,
                () -> handler.loadArtifact(conversationId, Artifact.PROBLEM));
    }

    @Test
    void rejectsOverlongConversationIds() {
        OutputHandler handler = new OutputHandler(root);
        assertThrows(IllegalArgumentException.class,
                () -> handler.saveArtifact("a".repeat(129), Artifact.PROBLEM, "content"));
    }

    @Test
    void reportsSaveFailuresToTheCaller() throws IOException {
        Path blockedRoot = root.resolve("not-a-directory");
        Files.writeString(blockedRoot, "occupied");
        OutputHandler handler = new OutputHandler(blockedRoot);

        assertThrows(UncheckedIOException.class,
                () -> handler.saveArtifact("conversation-a", Artifact.PROBLEM, "content"));
    }
}
