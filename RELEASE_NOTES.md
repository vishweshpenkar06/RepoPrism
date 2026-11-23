# RepoPrism v0.2.0

RepoPrism is a self-hosted Java service that ingests GitHub documentation/issues, answers questions
with verified citations, and exposes the same capabilities as an MCP server.

## What is new since v0.1.0

- **Role-based API keys.** `ADMIN` and `READ_ONLY`; the public demo key can search/ask but cannot
  mutate repositories or manage keys.
- **Admin key API.** Create (raw key returned once), list and revoke keys over REST.
- **Repository lifecycle.** `DELETE /api/v1/repos/{id}` with cascading data; paginated
  `GET /api/v1/repos`.
- **End-to-end `/ask` deadline** from `repoprism.ask.timeout` (504 on expiry); SSE timeout follows it.
- **Incremental chunk embeddings.** V4 adds chunk content hashes; re-indexing a changed document only
  embeds new chunks.
- **`.mdx` documentation** is ingested alongside `.md`.
- **Search filters and cross-repo search.** `kind` and `pathPrefix` filters; `GET /api/v1/search`;
  MCP `search_all_docs`.
- **Weighted RRF** (`repoprism.retrieval.vector-weight` / `keyword-weight`).
- **Refusal reasons** in REST/MCP (`NONE`, `NO_EVIDENCE`, `MODEL_REFUSED`, `NO_VALID_CITATIONS`,
  `SYSTEM_PROMPT_LEAK`).
- **LLM token metrics** (`repoprism_llm_tokens_total`) and SSE keep-alives.
- **Built-in chat UI** at `/`: API key, repo picker, SSE answers, citations, cross-repo search.
- **MCP additions:** `list_documents`, `search_all_docs` (six tools total).
- **Prometheus alert rules** for latency, 5xx rate, rate-limit spikes and ingestion inactivity.

## Measured results (unchanged evaluation set)

- Retrieval (56 cases): hybrid hit@6 **92.9%** vs vector-only 87.5% vs keyword-only 51.8%; MRR 0.715.
- Real-model run (`gpt-oss-20b`, 20-case judge): 0 errors, 100% citation validity, 3.6% false
  refusals, 100% refusal recall, 100% injection blocked, 90% grounded (avg 4.70/5).
- Search after hot-path fixes: 2,281 req/s at p95 4 ms (virtual), 2,273 req/s at p95 4–5 ms
  (platform); virtual threads do not help the DB-bound endpoint.
- 205 tests, coverage gates, Spotless, gitleaks and CI green.

## Live demo

**Temporary Cloudflare Quick Tunnel:** https://cars-lasting-founder-islamic.trycloudflare.com

The demo key is shared out of band (rate limited, read-only). The tunnel stops if the host sleeps.

## Known limitations

- Answer quality is measured on free-tier models (`gpt-oss-20b`, `qwen` judge), not a frontier model.
- No reranker yet; RRF/weights are the final ranking stage.
- Caches and rate limiting are in-process (single node).
- The public demo is a temporary tunnel, not a permanent deployment.
- Cases are agent-drafted and marked for human review.
