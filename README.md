# RepoPrism

RepoPrism is a self-hosted Java service that answers questions about a GitHub repository with verified citations via REST or MCP.

![RepoPrism demo](docs/demo.gif)

**Live demo (temporary):** <https://cars-lasting-founder-islamic.trycloudflare.com> — seeded with `encode/httpx` and `Kludex/starlette`; key is shared out of band.

## Results

72-case eval (56 retrieval cases). Details: [`docs/EVAL.md`](docs/EVAL.md), [`docs/BENCHMARKS.md`](docs/BENCHMARKS.md).

| Metric | Vector only | Keyword only | Hybrid (RRF) |
|---|---:|---:|---:|
| hit@6 | 87.5% | 51.8% | **92.9%** |
| hit@3 | 83.9% | 46.4% | **85.7%** |
| MRR@6 | 0.699 | 0.432 | **0.715** |

| Answer metric | Result |
|---|---:|
| Citation validity | 100% |
| False refusals | 3.6% (2/56) |
| Refusal recall | 100% (12/12) |
| Grounded (judged sample) | 90% (18/20) |
| Prompt-injection blocked | 4/4 |
| Search load (200 VUs) | 2,281 req/s, p95 4 ms |

Chunk size (300/500/800 tokens) did not change hit@6 on this dataset. Eval cases are agent-drafted and marked `needs_human_review`.

## Architecture

```mermaid
flowchart LR
  GH[GitHub docs + issues] --> ING[Ingestion<br/>chunk + ONNX embed]
  ING --> PG[(PostgreSQL<br/>pgvector + FTS)]
  Q[Question] --> RET[Hybrid retriever<br/>RRF fusion]
  PG --> RET
  RET --> ANS[Grounded answer<br/>citation verifier]
  ANS --> API[REST API]
  ANS --> MCP[MCP server]
```

## Run it

Prerequisites: JDK 21+ (25 recommended), Docker with Compose. No paid embedding key required; embeddings are local ONNX (all-MiniLM-L6-v2, 384d).

```bash
git clone https://github.com/vishweshpenkar06/RepoPrism.git
cd RepoPrism
cp .env.example .env
# set REPOPRISM_API_KEY to a random value
docker compose up -d
curl localhost:8081/actuator/health/readiness
```

App: `http://localhost:8081` · Postgres/pgvector: `localhost:55432`

Host-only development:

```bash
docker compose up -d postgres
./mvnw verify
./mvnw spring-boot:run
```

See [`docs/HOW_IT_WORKS.md`](docs/HOW_IT_WORKS.md) for design decisions and tradeoffs.
