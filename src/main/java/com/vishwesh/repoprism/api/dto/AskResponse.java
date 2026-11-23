package com.vishwesh.repoprism.api.dto;

import com.vishwesh.repoprism.answer.AnswerResult;
import java.util.List;

public record AskResponse(
    String answer,
    List<CitationResponse> citations,
    boolean refused,
    String refusalReason,
    long latencyMs,
    boolean cached) {

  public static AskResponse from(AnswerResult result) {
    return new AskResponse(
        result.answer(),
        result.citations().stream().map(CitationResponse::from).toList(),
        result.refused(),
        result.reason().name(),
        result.latencyMs(),
        result.cached());
  }
}
