# pipeline
This repository contains a proof of concept implementation of chatbot AI agent which guides researchers to define their AI research problems in a structured format. and then generate the corresponding AI pipeline.

## Conversation artifacts

The backend stores generated inputs and outputs under
`specifications/<conversationID>/`. The same conversation ID must be used
throughout a notebook's stages.

| Artifact | Filename |
| --- | --- |
| Problem definition | `problem.txt` |
| Compute specification | `compute.txt` |
| Preprocessing | `preprocessing.txt` |
| Pipeline specification | `pipeline.txt` |
| Current generated/refined/repaired code | `code.txt` |
| Training metrics | `metrics.txt` |
| Runtime error | `error.txt` |

`OutputHandler.saveArtifact(conversationId, artifact, content)` and
`loadArtifact(conversationId, artifact)` share one path resolver. Conversation
IDs must start with a letter or digit and contain at most 128 letters, digits,
hyphens or underscores.

Missing artifacts do not fall back to the example files in this repository.
Save the required upstream stages first. Refinement additionally requires that
conversation's metrics; repair requires its error log. Run-result ingestion is
not implemented by the current chat API, so those artifacts must be supplied
explicitly through the storage helper until run integration is added.

Existing flat files are not automatically migrated. Move a known conversation's
artifacts into its folder explicitly; do not assign shared examples to every
conversation. For example, `spec_problem_abc123.txt` belongs at
`abc123/problem.txt`, and `spec_codeabc123.txt` belongs at `abc123/code.txt`,
relative to `specifications/`.

The `/chat` request and response shape is unchanged. Conversation ownership
checks and frontend integration remain separate work.

Focused tests: `sh ./mvnw -Dtest=ChatServiceTest,OutputHandlerTest test`.
