package com.vishwesh.repoprism.answer;

import java.util.List;

public record AnswerResult(
    String answer,
    List<Citation> citations,
    boolean refused,
    RefusalReason reason,
    long latencyMs,
    boolean cached) {}
