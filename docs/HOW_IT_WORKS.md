# How RepoPrism Works

## Design decisions

1. **Hybrid retrieval over either signal alone.** Vector search understands paraphrases; Postgres FTS is precise on identifiers and error text. Reciprocal Rank Fusion (k=60) merges both without a learned reranker. Measured on 56 cases, hybrid hit@6 is 92.9% vs 87.5% vector-only — a modest, real gain, not a dramatic one.
2. **Local embeddings, pluggable chat model.** Ingestion uses ONNX all-MiniLM-L6-v2 locally, so the service runs with no paid embedding key. The chat gateway is split into a deterministic fake (tests/demos) and an OpenAI-compatible client (real answers). This keeps CI hermetic while allowing real models.
3. **Citations are verified, not trusted.** The model must cite numbered context blocks as `[n]`. A verifier checks every citation exists and points at retrieved content. Invalid citations are rejected rather than shown.
4. **Refusal over invention.** If evidence is weak, the service refuses. On the labelled eval this gives 3.6% false refusals and 100% refusal recall on unanswerable cases. The tradeoff is occasionally refusing a borderline answerable question.
5. **Retrieved text is untrusted.** Chunks are wrapped as data, not instructions, and the eval includes an injection fixture (4/4 blocked in the latest run).
6. **Postgres does two jobs.** pgvector holds embeddings; Postgres FTS handles keywords. A dedicated vector connection pool uses pgvector iterative HNSW so vector search does not fight FTS for planner/connection resources. This was the largest load improvement: search went from ~128 req/s (p95 1.5s) to ~2,281 req/s (p95 4ms) at 200 VUs. k6 think time caps the final number.
7. **Caching is bounded and explicit.** API-key auth is cached 60s and repository existence 10m. Revocation therefore takes up to the TTL — a deliberate latency/consistency tradeoff.
8. **Ingestion is incremental.** ETag + content hash skip unchanged documents; unchanged chunks keep embeddings. Chunking is heading-aware (~500 token target) and preserves code fences/tables.

## Tradeoffs and limits

- Hybrid gains are real but small on this dataset; keyword-only retrieval is much weaker because questions are paraphrased.
- Citation validity is not identical to full groundedness: the judge scored 90% grounded on a 20-case sample.
- Virtual threads did not help `/search` (DB-bound); they are expected to matter more on the LLM/ingestion paths.
- Eval cases are agent-drafted (`needs_human_review`); treat the numbers as a harness signal, not human-curated ground truth.

## Uncertain

- Long-term drift of the fake-vs-real answer gap, and whether RRF weights generalize beyond httpx/starlette/httpcore, is **uncertain** without a larger human-reviewed set.
