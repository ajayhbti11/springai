# Implementation Plan: Spring AI Social Media Content Generation

## Overview

This plan implements a social media content generation layer on top of the existing Spring Boot 3.3.2 + Spring AI 1.0.0 application. It introduces a new `social` sub-package, three model types, a service that drives all ChatClient interactions, a REST controller under `/api/social`, and a controller advice for AI error mapping. Property-based tests validate the universal correctness properties defined in the design using jqwik.

## Tasks

- [ ] 1. Add jqwik dependency and create the `social` package skeleton
  - Add `net.jqwik:jqwik` (version `1.9.0`, `<scope>test</scope>`) to `pom.xml`
  - Create source directories:
    - `src/main/java/com/springai/openai/social/model/`
    - `src/main/java/com/springai/openai/social/service/`
    - `src/main/java/com/springai/openai/social/controller/`
    - `src/test/java/com/springai/openai/social/`
  - _Requirements: 5.1, 5.2_

- [ ] 2. Implement the `Platform` enum and domain model records
  - [ ] 2.1 Create `Platform` enum
    - Create `Platform.java` in `com.springai.openai.social.model`
    - Declare constants `INSTAGRAM` and `FACEBOOK`
    - _Requirements: 1.5, 2.5, 3.5_

  - [ ] 2.2 Create `VideoScript` record
    - Create `VideoScript.java` in `com.springai.openai.social.model`
    - Fields: `String title`, `String hook`, `String body`, `String callToAction`
    - _Requirements: 1.1, 6.1_

  - [ ] 2.3 Create `ContentIdea` record
    - Create `ContentIdea.java` in `com.springai.openai.social.model`
    - Fields: `String title`, `String description`
    - _Requirements: 4.1, 6.2_

  - [ ] 2.4 Create `ContentGenerationException` unchecked exception
    - Create `ContentGenerationException.java` in `com.springai.openai.social.service`
    - Extend `RuntimeException`; provide `(String message, Throwable cause)` constructor
    - _Requirements: 5.3, 5.4_

- [ ] 3. Implement `ContentGenerationService`
  - [ ] 3.1 Create service skeleton with ChatClient injection
    - Annotate with `@Service`
    - Constructor-inject `ChatClient` via `@Qualifier("openAiChatClient")`
    - Declare private `ContentType` enum (SCRIPT, CAPTION, HASHTAGS, IDEAS) used internally
    - _Requirements: 5.1, 5.2_

  - [ ] 3.2 Implement `buildSystemPrompt(Platform platform, ContentType type)` helper
    - Always embed the Spring AI educational context: *"You are a social media content expert helping promote Spring AI tutorials for Java developers…"*
    - Append platform-specific constraints for SCRIPT (30–60 s vs 1–3 min), CAPTION (2 200 chars/emoji/CTA vs 63 206 chars/conversational/question), HASHTAGS (15–30 niche+broad vs 3–10 community), IDEAS (variety of ChatClient/RAG/embeddings/advisors/vector stores)
    - _Requirements: 1.2, 1.3, 1.6, 2.2, 2.3, 3.2, 3.3_

  - [ ] 3.3 Implement `generateScript(String topic, Platform platform)`
    - Build user prompt from `topic`
    - Call `chatClient.prompt().system(...).user(...).call().entity(VideoScript.class)`
    - Wrap exceptions in `ContentGenerationException`
    - _Requirements: 1.1, 5.2, 5.3, 6.3_

  - [ ]* 3.4 Write property test for `generateScript` — Property 1
    - **Property 1: VideoScript output always has all required fields**
    - **Validates: Requirements 1.1, 6.1**
    - Use jqwik `@Property` with `@ForAll @AlphaChars @StringLength(min=1, max=50) String topic`
    - Mock `ChatClient` to return a fixed valid `VideoScript` JSON; assert all four fields are non-null and non-blank

  - [ ] 3.5 Implement `generateCaption(String topic, Platform platform)`
    - Build user prompt from `topic`
    - Call `.call().content()` for plain-text response
    - Wrap exceptions in `ContentGenerationException`
    - _Requirements: 2.1, 5.2, 5.3_

  - [ ] 3.6 Implement `generateHashtags(String topic, Platform platform)`
    - Call `.call().content()` to get the newline-separated raw string
    - Implement `parseAndDeduplicateHashtags(String raw)`: split on `\R`, trim, filter blank, filter non-`#` prefix, deduplicate via `distinct()` (stream preserves encounter order)
    - Wrap exceptions in `ContentGenerationException`
    - _Requirements: 3.1, 3.6, 5.2, 5.3_

  - [ ]* 3.7 Write property test for hashtag deduplication — Property 6
    - **Property 6: Hashtag deduplication is idempotent and prefix-preserving**
    - **Validates: Requirements 3.1, 3.6**
    - Use jqwik `@Property` with an `@ForAll` list of arbitrary strings (including duplicates and non-`#` entries); verify every element in the result starts with `#`, no element appears more than once, and applying deduplication again produces the same list

  - [ ] 3.8 Implement `generateIdeas(int count)`
    - Build system + user prompt; use `entity(new ParameterizedTypeReference<List<ContentIdea>>(){})` for deserialization
    - Wrap exceptions in `ContentGenerationException`
    - _Requirements: 4.1, 4.2, 4.3, 4.5, 5.2, 5.3, 6.3_

- [ ] 4. Checkpoint — verify service compiles and unit tests pass
  - Ensure all tests pass, ask the user if questions arise.

- [ ] 5. Implement `SocialMediaController`
  - [ ] 5.1 Create controller skeleton
    - Annotate with `@RestController` and `@RequestMapping("/api/social")`
    - Constructor-inject `ContentGenerationService`
    - _Requirements: 5.1_

  - [ ] 5.2 Implement `GET /api/social/script`
    - Validate `topic` (blank/null → 400 `"topic is required"`)
    - Parse `platform` with `parsePlatform()` helper wrapping `Platform.valueOf(platform.toUpperCase())` in try/catch (invalid → 400 `"platform must be INSTAGRAM or FACEBOOK"`)
    - Delegate to `contentGenerationService.generateScript(topic, platform)` and return `ResponseEntity.ok(...)`
    - _Requirements: 1.1, 1.4, 1.5_

  - [ ]* 5.3 Write property test for blank topic rejection — Property 2
    - **Property 2: Blank or whitespace-only topics are rejected with HTTP 400**
    - **Validates: Requirements 1.4, 2.4, 3.4**
    - Use jqwik `@Property` with `@ForAll @Whitespace String topic`; call all three platform-requiring endpoints via `MockMvc` and assert HTTP 400 for each

  - [ ]* 5.4 Write property test for invalid platform rejection — Property 3
    - **Property 3: Invalid platform values are rejected with HTTP 400**
    - **Validates: Requirements 1.5, 2.5, 3.5**
    - Use jqwik `@Property` with an `@ForAll String platform` filtered to exclude `"INSTAGRAM"` and `"FACEBOOK"` (case-insensitive); assert HTTP 400 for `/script`, `/caption`, `/hashtags`

  - [ ] 5.5 Implement `GET /api/social/caption`
    - Same topic and platform validation as `/script`
    - Return `ResponseEntity.ok(contentGenerationService.generateCaption(topic, platform))`
    - _Requirements: 2.1, 2.4, 2.5_

  - [ ] 5.6 Implement `GET /api/social/hashtags`
    - Same topic and platform validation
    - Return `ResponseEntity<List<String>>`
    - _Requirements: 3.1, 3.4, 3.5_

  - [ ] 5.7 Implement `GET /api/social/ideas`
    - Validate `count` range [1, 20]; return 400 `"count must be between 1 and 20"` when out of range
    - Default `count` to 5 via `@RequestParam(defaultValue = "5")`
    - Delegate to `contentGenerationService.generateIdeas(count)`
    - _Requirements: 4.1, 4.2, 4.3, 4.4_

  - [ ]* 5.8 Write property test for count out-of-range rejection — Property 4
    - **Property 4: Count out-of-range is rejected with HTTP 400**
    - **Validates: Requirements 4.4**
    - Use jqwik `@Property` with `@ForAll @IntRange(min = Integer.MIN_VALUE, max = 0) int n` (and a separate run for values > 20); assert HTTP 400 via `MockMvc`

- [ ] 6. Implement `SocialMediaControllerAdvice`
  - [ ] 6.1 Create `@RestControllerAdvice` class in `com.springai.openai.social.controller`
    - Handle `ContentGenerationException`: inspect wrapped cause type/message — return HTTP 503 for timeout/connectivity failures, HTTP 500 for other AI errors
    - _Requirements: 5.3, 5.4_

  - [ ]* 6.2 Write unit tests for `SocialMediaControllerAdvice`
    - Test that a `ContentGenerationException` wrapping a `java.net.SocketTimeoutException` maps to HTTP 503
    - Test that a `ContentGenerationException` with a generic cause maps to HTTP 500
    - _Requirements: 5.3, 5.4_

- [ ] 7. Final checkpoint — ensure all tests pass
  - Ensure all tests pass, ask the user if questions arise.

## Notes

- Tasks marked with `*` are optional and can be skipped for a faster MVP
- jqwik is the standard property-based testing library for Java + JUnit 5; add it with `<scope>test</scope>` only
- The `ContentType` internal enum in `ContentGenerationService` keeps prompt-building logic type-safe and easy to extend
- No new `application.properties` entries are required; the existing `openAiChatClient` bean from `ChatClientConfig` is used as-is
- Property tests that call the real ChatClient should mock it — only the `parseAndDeduplicateHashtags` property (Property 6) can run without a mock

## Task Dependency Graph

```json
{
  "waves": [
    { "id": 0, "tasks": ["2.1", "2.2", "2.3", "2.4"] },
    { "id": 1, "tasks": ["3.1"] },
    { "id": 2, "tasks": ["3.2"] },
    { "id": 3, "tasks": ["3.3", "3.5", "3.6", "3.8"] },
    { "id": 4, "tasks": ["3.4", "3.7", "5.1"] },
    { "id": 5, "tasks": ["5.2", "5.5", "5.6", "5.7"] },
    { "id": 6, "tasks": ["5.3", "5.4", "5.8", "6.1"] },
    { "id": 7, "tasks": ["6.2"] }
  ]
}
```
