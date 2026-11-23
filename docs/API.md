# REST API

Base path: `/api/v1`. All requests need `X-API-Key` (except `/actuator/health`,
`/actuator/prometheus` and the static UI). Errors are RFC 7807 `application/problem+json`.

Keys have a role:

- `ADMIN`: everything, including repository mutation, delete and key management.
- `READ_ONLY`: `GET` requests, `POST .../ask`, `/mcp` tools, no repository/key mutation (403).

The admin key bootstrap is controlled by `REPOPRISM_BOOTSTRAP_API_KEY_ROLE` (default `ADMIN`).

Headers:

| Header | Direction | Meaning |
|---|---|---|
| `X-API-Key` | request | required for `/api/*` and `/mcp` |
| `X-Request-Id` | request/response | optional `[A-Za-z0-9._-]{1,128}`; generated when absent |
| `RateLimit-Limit` / `Remaining` / `Reset` / `Scope` | response | token-bucket state |
| `Retry-After` | 429 response | seconds until the next token |

## Repositories

### `POST /repos` → 202

```json
{"url": "https://github.com/encode/httpx"}
```

```json
{"repoId": 1, "jobId": 1, "status": "PENDING"}
```

Only `https://github.com/{owner}/{name}` is accepted (SSRF guard). Ingestion is asynchronous;
poll the repo for status. Duplicate repository → 409.

### `GET /repos?page=1&size=50` → 200

`size` is clamped 1..100. The response is a page:

```json
{
  "items": [{
    "id": 1, "owner": "encode", "name": "httpx", "slug": "encode/httpx",
    "status": "READY", "defaultBranch": "master",
    "lastIngestedAt": "2026-11-15T11:35:53Z", "contentVersion": "198c...",
    "createdAt": "2026-11-15T11:33:56Z",
    "latestJob": {"id": 2, "status": "SUCCEEDED", "docsSeen": 26, "chunksWritten": 353,
                  "startedAt": "...", "finishedAt": "...", "error": null}
  }],
  "total": 1, "page": 1, "size": 50
}
```

`status`: `PENDING | INGESTING | READY | FAILED`.

### `GET /repos/{id}` → 200 / 404

Same object as a list entry.

### `DELETE /repos/{id}` → 204 / 404

Admin only. Deletes the repository and cascades documents, chunks and jobs.

### `POST /repos/{id}/reindex` → 202

Starts an incremental job (ETag + content hash; unchanged documents are not re-embedded). Returns
`{repoId, jobId, status}`. 409 while another job for the repo is running.

## Search

### `GET /repos/{id}/search?q=&k=&kind=&pathPrefix=` → 200

`q` required, max 1,000 chars; `k` clamped 1..12 (default 6). Optional `kind`
(`README|DOC|ISSUE|DISCUSSION`) and `pathPrefix` (for example `docs/`) filter both retrievers.
Results are fused with RRF (k=60, weights configurable).

```json
[{
  "chunkId": 12, "documentId": 4, "kind": "DOC", "pathOrRef": "docs/quickstart.md",
  "url": "https://github.com/encode/httpx/blob/master/docs/quickstart.md",
  "title": "Quickstart", "headingPath": "Quickstart",
  "snippet": "Make a request with...", "score": 0.0322,
  "vectorRank": 1, "keywordRank": 3
}]
```

`vectorRank` / `keywordRank` are 1-based and `null` when that retriever did not return the chunk.

### `GET /search?q=&k=&kind=&pathPrefix=` → 200

The same result shape, searched across **all** repositories. Useful when the client has not chosen a
repository.

## Answers

### `POST /repos/{id}/ask` → 200

```json
{"question": "How do I make a GET request?", "topK": 6}
```

```json
{
  "answer": "Use `httpx.get(...)` [1].",
  "citations": [{"index": 1, "title": "Quickstart", "url": "https://github.com/...",
                 "headingPath": "Quickstart", "snippet": "..."}],
  "refused": false,
  "refusalReason": "NONE",
  "latencyMs": 420,
  "cached": false
}
```

`refusalReason` is one of `NONE`, `NO_EVIDENCE`, `MODEL_REFUSED`, `NO_VALID_CITATIONS`,
`SYSTEM_PROMPT_LEAK`. `topK` is clamped 1..12; the whole operation is bounded by
`repoprism.ask.timeout` (504 on expiry). `refused=true` means the model or verifier found insufficient evidence;
`citations` is then empty. Invalid citation markers are stripped; a system-prompt leak forces a
refusal. Answers are cached by `(repoId, contentVersion, normalizedQuestion, topK)`.

### `GET /repos/{id}/ask/stream?question=&topK=` → `text/event-stream`

Events:

```
event:token
data:Use

event:token
data:`httpx.get(...)`

event:final
data:{"answer":"...","citations":[...],"refused":false,"latencyMs":420,"cached":false}
```

The final event is authoritative: if verification refuses, discard streamed tokens and use the
final payload.

## Admin keys

Admin keys only.

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/v1/admin/keys` | body `{label, role}`, returns the raw key **once** |
| `GET` | `/api/v1/admin/keys` | list id/label/role/created/revoked |
| `POST` | `/api/v1/admin/keys/{id}/revoke` | revoke immediately |

Raw keys are never stored or logged; only SHA-256 hashes are persisted.

## Errors

| Status | When |
|---|---|
| 400 | invalid repo URL, blank/overlong question or query, malformed JSON |
| 401 | missing/invalid/revoked `X-API-Key` |
| 403 | read-only key used for a mutating/admin operation |
| 404 | unknown repository or document |
| 409 | duplicate repo, concurrent ingestion |
| 429 | rate limit exceeded (`Retry-After`, `RateLimit-*`) |
| 502 | LLM provider failure |
| 503 | retrieval timeout/failure |
| 504 | `/ask` exceeded the configured deadline |

Problem body:

```json
{"type":"about:blank","title":"Invalid repository URL","status":400,
 "detail":"Only https://github.com URLs are allowed","instance":"/api/v1/repos"}
```

## MCP

The same capabilities are exposed as MCP tools over `/mcp` (streamable HTTP, `X-API-Key` required)
and stdio. Tool inputs/outputs and client configs: `docs/MCP_SETUP.md`.
