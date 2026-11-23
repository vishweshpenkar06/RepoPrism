package com.vishwesh.repoprism.answer;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.vishwesh.repoprism.TestcontainersConfiguration;
import com.vishwesh.repoprism.ingest.Chunk;
import com.vishwesh.repoprism.ingest.DocumentKind;
import com.vishwesh.repoprism.ingest.DocumentSource;
import com.vishwesh.repoprism.ingest.MarkdownChunker;
import com.vishwesh.repoprism.ingest.store.ChunkStore;
import com.vishwesh.repoprism.ingest.store.DocumentStore;
import com.vishwesh.repoprism.ingest.store.RepositoryStore;
import com.vishwesh.repoprism.support.FakeEmbedder;
import com.vishwesh.repoprism.support.TestFakes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest(
    properties = {
      "spring.ai.model.embedding=none",
      "repoprism.embedding.warmup=false",
      "repoprism.security.api-key-required=false",
      "repoprism.rate-limit.enabled=false",
      "repoprism.ask.timeout=200ms",
      "repoprism.llm.fake-latency=500ms"
    })
@Import({TestcontainersConfiguration.class, TestFakes.class})
class AskDeadlineTests {

  @Autowired private AskService askService;
  @Autowired private RepositoryStore repositories;
  @Autowired private DocumentStore documents;
  @Autowired private ChunkStore chunks;
  @Autowired private JdbcClient jdbc;

  @BeforeEach
  void seed() {
    jdbc.sql("TRUNCATE TABLE repository, ingestion_job, query_log RESTART IDENTITY CASCADE")
        .update();
    long repoId = repositories.insert("acme", "demo");
    String content = "docker compose";
    long documentId =
        documents.upsert(
            repoId,
            new DocumentSource(
                DocumentKind.DOC,
                "docs/docker.md",
                "https://github.com/acme/demo/blob/main/docs/docker.md",
                "Docker",
                content,
                "\"e1\""),
            "h1");
    chunks.insert(
        documentId,
        repoId,
        new Chunk(0, "Docker", content, MarkdownChunker.estimateTokens(content)),
        FakeEmbedder.vectorFor(content));
  }

  @Test
  void enforcesTheConfiguredAskDeadline() {
    assertThatThrownBy(() -> askService.ask(1, "docker compose", null))
        .isInstanceOf(AskTimeoutException.class)
        .hasMessageContaining("deadline");
  }
}
