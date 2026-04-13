package com.example.socialproofing.domain;

import java.time.Instant;

public record CachedSocialProof(String message, Strategy strategy, Instant generatedAt) {
}