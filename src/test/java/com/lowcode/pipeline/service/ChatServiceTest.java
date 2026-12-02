package com.lowcode.pipeline.service;

import com.lowcode.pipeline.ui.request.ChatType;
import com.lowcode.pipeline.util.OutputHandler;
import com.lowcode.pipeline.util.SystemMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.prompt.ChatOptions;

import java.io.IOException;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatServiceTest {

    @Mock
    private ChatClient chatClient;
    @Mock
    private ChatClient.ChatClientRequestSpec request;
    @Mock
    private ChatClient.CallResponseSpec response;
    @Mock
    private ChatClient.AdvisorSpec advisor;
    @Mock
    private OutputHandler outputHandler;

    private ChatService service;

    @BeforeEach
    void setUp() throws IOException {
        service = new ChatService(chatClient, new SystemMessage(), outputHandler,
                ChatOptions.builder().build());
        when(chatClient.prompt()).thenReturn(request);
        when(request.options(any(ChatOptions.class))).thenReturn(request);
        when(request.system(anyString())).thenReturn(request);
        when(request.user(anyString())).thenReturn(request);
        when(request.advisors(any(Consumer.class))).thenAnswer(invocation -> {
            Consumer<ChatClient.AdvisorSpec> customize = invocation.getArgument(0);
            customize.accept(advisor);
            return request;
        });
        when(request.call()).thenReturn(response);
        when(response.content()).thenReturn("A clarification question");
    }

    @ParameterizedTest
    @EnumSource(value = ChatType.class, names = "PROBLEM_DEFINITION", mode = EnumSource.Mode.EXCLUDE)
    void includesContextAndUserMessageOnFirstAndSubsequentTurns(ChatType stage) throws IOException {
        stubStageInputs();
        send(stage, "conversation-a", "First request for " + stage);
        send(stage, "conversation-a", "Follow-up request for " + stage);

        List<String> prompts = userPrompts(2);
        assertIncludesStageInputs(stage, prompts.get(0));
        assertIncludesStageInputs(stage, prompts.get(1));
        assertTrue(prompts.get(0).contains("First request for " + stage));
        assertTrue(prompts.get(1).contains("Follow-up request for " + stage));
        verify(advisor, times(2)).param(ChatMemory.CONVERSATION_ID, "conversation-a");
    }

    @ParameterizedTest
    @EnumSource(value = ChatType.class, names = "PROBLEM_DEFINITION", mode = EnumSource.Mode.EXCLUDE)
    void initializesAnotherConversationIndependently(ChatType stage) throws IOException {
        stubStageInputs();
        send(stage, "conversation-a", "Request from A");
        send(stage, "conversation-b", "Request from B");

        List<String> prompts = userPrompts(2);
        assertIncludesStageInputs(stage, prompts.get(1));
        assertTrue(prompts.get(1).contains("Request from B"));
        assertFalse(prompts.get(1).contains("Request from A"));
        verify(advisor).param(ChatMemory.CONVERSATION_ID, "conversation-a");
        verify(advisor).param(ChatMemory.CONVERSATION_ID, "conversation-b");
    }

    @Test
    void switchingStagesDoesNotSkipTheirContext() throws IOException {
        stubStageInputs();
        send(ChatType.COMPUTE_SPECIFICATION, "conversation-a", "Set up compute");
        send(ChatType.PIPELINE_SPECIFICATION, "conversation-a", "Propose pipelines");
        send(ChatType.CODE_GENERATION, "conversation-a", "Generate code");

        List<String> prompts = userPrompts(3);
        assertIncludesStageInputs(ChatType.COMPUTE_SPECIFICATION, prompts.get(0));
        assertIncludesStageInputs(ChatType.PIPELINE_SPECIFICATION, prompts.get(1));
        assertIncludesStageInputs(ChatType.CODE_GENERATION, prompts.get(2));
        assertTrue(prompts.get(1).contains("Propose pipelines"));
        assertTrue(prompts.get(2).contains("Generate code"));
    }

    @Test
    void subsequentTurnsUseUpdatedInputs() throws IOException {
        when(outputHandler.readFile("specifications/problem_definition.txt"))
                .thenReturn("PROBLEM_REVISION_ONE", "PROBLEM_REVISION_TWO");

        send(ChatType.COMPUTE_SPECIFICATION, "conversation-a", "Initial request");
        send(ChatType.COMPUTE_SPECIFICATION, "conversation-a", "Use my edited problem");

        List<String> prompts = userPrompts(2);
        assertTrue(prompts.get(0).contains("PROBLEM_REVISION_ONE"));
        assertTrue(prompts.get(1).contains("PROBLEM_REVISION_TWO"));
        assertFalse(prompts.get(1).contains("PROBLEM_REVISION_ONE"));
        assertTrue(prompts.get(1).contains("Use my edited problem"));
    }

    @Test
    void retryAfterProviderFailureStillIncludesContext() throws IOException {
        stubStageInputs();
        when(response.content()).thenThrow(new IllegalStateException("Provider unavailable"))
                .thenReturn("A clarification question");

        assertThrows(IllegalStateException.class, () ->
                send(ChatType.COMPUTE_SPECIFICATION, "conversation-a", "Initial request"));
        send(ChatType.COMPUTE_SPECIFICATION, "conversation-a", "Retry request");

        String retryPrompt = userPrompts(2).get(1);
        assertIncludesStageInputs(ChatType.COMPUTE_SPECIFICATION, retryPrompt);
        assertTrue(retryPrompt.contains("Retry request"));
    }

    private void stubStageInputs() throws IOException {
        when(outputHandler.readFile(anyString())).thenAnswer(invocation ->
                "CURRENT_INPUT:" + invocation.getArgument(0));
    }

    private void send(ChatType stage, String conversationId, String message) throws IOException {
        switch (stage) {
            case PROBLEM_DEFINITION -> service.problemDefinition(conversationId, message);
            case COMPUTE_SPECIFICATION -> service.computeSpecification(conversationId, message);
            case PREPROCESSING -> service.preprocessingGeneration(conversationId, message);
            case PIPELINE_SPECIFICATION -> service.pipelineGeneration(conversationId, message);
            case CODE_GENERATION -> service.codeGeneration(conversationId, message);
            case REFINE_CODE -> service.refineCode(conversationId, message);
            case FIX_ERROR -> service.fixError(conversationId, message);
        }
    }

    private List<String> userPrompts(int count) {
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(request, times(count)).user(captor.capture());
        assertEquals(count, captor.getAllValues().size());
        return captor.getAllValues();
    }

    private void assertIncludesStageInputs(ChatType stage, String prompt) {
        List<String> files = switch (stage) {
            case COMPUTE_SPECIFICATION -> List.of("problem_definition");
            case PREPROCESSING -> List.of("problem_definition", "compute_specification");
            case PIPELINE_SPECIFICATION -> List.of("problem_definition", "compute_specification", "preprocessing");
            case CODE_GENERATION -> List.of("problem_definition", "compute_specification", "pipeline_generation");
            case REFINE_CODE -> List.of("problem_definition", "compute_specification", "code", "metrics");
            case FIX_ERROR -> List.of("problem_definition", "compute_specification", "code", "error");
            default -> throw new IllegalArgumentException("Stage does not load upstream inputs: " + stage);
        };
        for (String file : files) {
            assertTrue(prompt.contains("CURRENT_INPUT:specifications/" + file + ".txt"),
                    () -> stage + " is missing " + file);
        }
    }
}
