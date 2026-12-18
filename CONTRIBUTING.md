# Contributing

Read AGENTS.md and ARCHITECTURE.md. Use JDK 21 and the pinned wrapper. Test offline commands first, then a provider using a test-only model. Run the checks listed in README and include actual results in the pull request. Make new permissions and trust boundaries explicit. Use Flow Lab for reproductions and remove personal data from all examples.

A new planner implements Planner.next and may only propose a typed step. Add contract tests for malformed JSON, invalid references, denial, cancellation and prompt injection. A new action needs policy rules, evidence of its effect and recovery behavior. Explain license and ABI implications for new native dependencies. Never include signing keys, provider tokens or GGUF files in source or test artifacts.
