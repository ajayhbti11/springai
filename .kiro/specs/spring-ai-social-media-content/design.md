# Design Document: Spring AI Social Media Content Generation

## Overview

This feature adds a social media content generation layer to the existing Spring Boot 3.3.2 + Spring AI 1.0.0 application. It follows the same patterns already used across the project: a `@RestController` that injects `ChatClient` via the `openAiChatClient` qualifier and delegates to a `@Service` that builds prompts using the fluent `chatClient.prompt().system(...).user(...).call()` API.

Four REST endpoints are exposed under `/api/social`:
- `GET /api/social/script` — structured `VideoScript` JSON
- `GET /api/social/caption` — plain-text caption string
- `GET /api/social/hashtags` — `List<String>` of hashtag strings
- `GET /api/social/ideas` — structured `List<ContentIdea>` JSON

---

## Architecture

```
HTTP Request
    │
    ▼
SocialMediaController          (@RestController, /api/social)
    │   ├─ input validation (blank topic / invalid platform / out-of-range count)
    │   └─ delegates to ──►  ContentGenerationService  (@Service)
                                │   ├─ builds system prompt (platform + Spring AI context)
                                │   ├─ builds user prompt (topic + count)
                                │   └─ calls ChatClient (openAiChatClient)
                                │           └─ .prompt().system(...).user(...).call().entity(…)
                                │                                               or .content()
                                ▼
                         Response model / String
                                │
                                ▼
                         HTTP JSON / text response
```

The controller handles all HTTP concerns (validation, status codes, Content-Type). The service handles all AI interaction. No additional configuration bean is required; the existing `openAiChatClient` bean defined in `ChatClientConfig` is injected directly.

---

## Components

### 1. `Platform` enum

```java
package com.springai.openai.social.model;

public enum Platform {
    INSTAGRAM,
    FACEBOOK
}
```

Encapsulates the two valid platform values and drives prompt customization.

---

### 2. `VideoScript` record

```java
package com.springai.openai.social.model;

public record VideoScript(
    String title,
    String hook,
    String body,
    String callToAction
) {}
```

Spring AI's `entity(VideoScript.class)` deserializes the JSON response from OpenAI directly into this record. Jackson serializes it back as `application/json`.

---

### 3. `ContentIdea` record

```java
package com.springai.openai.social.model;

public record ContentIdea(
    String title,
    String description
) {}
```

Same deserialization approach via `entity(new ParameterizedTypeReference<List<ContentIdea>>(){})`.

---

### 4. `ContentGenerationService`

Package: `com.springai.openai.social.service`

Responsibilities:
- Compose platform-aware system prompts that embed Spring AI educational context.
- Compose user prompts from the `topic` / `count` inputs.
- Call `ChatClient` via the fluent API.
- Deduplicate hashtag lists.
- Propagate AI exceptions with descriptive messages.

Key method signatures:

```java
public VideoScript generateScript(String topic, Platform platform);
public String generateCaption(String topic, Platform platform);
public List<String> generateHashtags(String topic, Platform platform);
public List<ContentIdea> generateIdeas(int count);
```

#### System prompt strategy

A private helper `buildSystemPrompt(Platform platform, ContentType type)` produces a prompt string that:
1. Always includes the Spring AI educational context — *"You are a social media content expert helping promote Spring AI tutorials for Java developers…"*
2. Appends platform-specific constraints:
   - Script / INSTAGRAM → *"…for a short video of 30–60 seconds"*
   - Script / FACEBOOK → *"…for a video of 1–3 minutes"*
   - Caption / INSTAGRAM → *"…max 2200 characters, include an emoji, end with a call-to-action"*
   - Caption / FACEBOOK → *"…max 63206 characters, conversational tone, end with a question"*
   - Hashtags / INSTAGRAM → *"…return between 15 and 30 hashtags, mix niche Spring AI and broader Java/AI tags, one per line, each prefixed with #"*
   - Hashtags / FACEBOOK → *"…return between 3 and 10 hashtags focused on community discoverability, one per line, each prefixed with #"*
   - Ideas → *"…cover a variety of Spring AI features: ChatClient, RAG, embeddings, advisors, vector stores"*

#### Hashtag parsing and deduplication

OpenAI returns hashtags as a newline-separated list. The service splits on newlines, trims whitespace, filters blank lines, and then deduplicates using `LinkedHashSet` to preserve order:

```java
private List<String> parseAndDeduplicateHashtags(String raw) {
    return Arrays.stream(raw.split("\\R"))
        .map(String::trim)
        .filter(s -> !s.isBlank())
        .filter(s -> s.startsWith("#"))
        .distinct()                         // preserves encounter order via Stream
        .collect(Collectors.toList());
}
```

#### Error handling

```java
try {
    return chatClient.prompt().system(systemPrompt).user(userPrompt).call().entity(VideoScript.class);
} catch (Exception e) {
    throw new ContentGenerationException(
        "Failed to generate video script for topic '" + topic + "': " + e.getMessage(), e);
}
```

A `ContentGenerationException` (unchecked) carries a descriptive message. A `@RestControllerAdvice` maps it to the appropriate HTTP status.

---

### 5. `SocialMediaController`

Package: `com.springai.openai.social.controller`

```java
@RestController
@RequestMapping("/api/social")
public class SocialMediaController {

    private final ContentGenerationService contentGenerationService;

    public SocialMediaController(
            ContentGenerationService contentGenerationService) {
        this.contentGenerationService = contentGenerationService;
    }

    @GetMapping("/script")
    public ResponseEntity<VideoScript> generateScript(
            @RequestParam String topic,
            @RequestParam String platform) { ... }

    @GetMapping("/caption")
    public ResponseEntity<String> generateCaption(
            @RequestParam String topic,
            @RequestParam String platform) { ... }

    @GetMapping("/hashtags")
    public ResponseEntity<List<String>> generateHashtags(
            @RequestParam String topic,
            @RequestParam String platform) { ... }

    @GetMapping("/ideas")
    public ResponseEntity<List<ContentIdea>> generateIdeas(
            @RequestParam(defaultValue = "5") int count) { ... }
}
```

The controller does **not** inject `ChatClient` directly. All AI calls are in the service. Validation uses manual guard checks (matching the existing project's style — no Bean Validation annotations are present in the codebase):

```java
if (topic == null || topic.isBlank()) {
    return ResponseEntity.badRequest().body(/* error */);
}
Platform p = parsePlatform(platform); // throws IllegalArgumentException for unknown values
```

`parsePlatform` wraps `Platform.valueOf(platform.toUpperCase())` in a try/catch and returns `null` for invalid values, which the controller maps to HTTP 400 with a message listing valid values.

---

### 6. `SocialMediaControllerAdvice`

Package: `com.springai.openai.social.controller`

```java
@RestControllerAdvice
public class SocialMediaControllerAdvice {

    @ExceptionHandler(ContentGenerationException.class)
    public ResponseEntity<String> handleAiError(ContentGenerationException ex) {
        // Return 503 for network/timeout issues, 500 for other AI failures
    }
}
```

Distinguishes timeout/connectivity failures (HTTP 503) from general AI errors (HTTP 500) by inspecting the wrapped exception type or message.

---

## Data Models

| Class | Type | Fields | Serialized as |
|---|---|---|---|
| `VideoScript` | Java record | `title`, `hook`, `body`, `callToAction` | JSON object |
| `ContentIdea` | Java record | `title`, `description` | JSON object in array |
| `Platform` | enum | `INSTAGRAM`, `FACEBOOK` | query param string |
| `ContentGenerationException` | unchecked exception | `message`, `cause` | HTTP error body |

---

## Interfaces

### REST API

| Endpoint | Method | Query params | Success response | Error responses |
|---|---|---|---|---|
| `/api/social/script` | GET | `topic` (required), `platform` (required) | `200 VideoScript` | `400` blank topic / invalid platform |
| `/api/social/caption` | GET | `topic` (required), `platform` (required) | `200 String` | `400` blank topic / invalid platform |
| `/api/social/hashtags` | GET | `topic` (required), `platform` (required) | `200 List<String>` | `400` blank topic / invalid platform |
| `/api/social/ideas` | GET | `count` (optional, default 5, range 1–20) | `200 List<ContentIdea>` | `400` out-of-range count |

All endpoints set `Content-Type: application/json` automatically via Spring's `@RestController`.

---

## ChatClient Usage Pattern

All four service methods follow the same call chain, consistent with `StructuredOutputController` and `PromptTemplateController`:

```java
// Structured response (VideoScript, List<ContentIdea>)
VideoScript result = chatClient
    .prompt()
    .system(systemPrompt)
    .user(userPrompt)
    .call()
    .entity(VideoScript.class);

// Plain text (caption, raw hashtag lines)
String raw = chatClient
    .prompt()
    .system(systemPrompt)
    .user(userPrompt)
    .call()
    .content();
```

The service does **not** use advisors, memory, or streaming — keeping it self-contained and consistent with the simpler controller patterns in the project.

---

## Error Handling

| Scenario | Service behaviour | Controller / Advice response |
|---|---|---|
| Blank / null `topic` | Controller validates before calling service | HTTP 400 + `"topic is required"` |
| Invalid `platform` | Controller validates before calling service | HTTP 400 + `"platform must be INSTAGRAM or FACEBOOK"` |
| `count` out of range | Controller validates before calling service | HTTP 400 + `"count must be between 1 and 20"` |
| OpenAI API error | Service wraps in `ContentGenerationException` | HTTP 500 via `@RestControllerAdvice` |
| Network timeout / connectivity | Service wraps in `ContentGenerationException` with timeout cause | HTTP 503 via `@RestControllerAdvice` |

---

## File Structure

```
src/main/java/com/springai/openai/social/
├── controller/
│   ├── SocialMediaController.java
│   └── SocialMediaControllerAdvice.java
├── model/
│   ├── Platform.java
│   ├── VideoScript.java
│   └── ContentIdea.java
└── service/
    └── ContentGenerationService.java
```

No new configuration beans or `application.properties` entries are required. The existing `openAiChatClient` bean is injected by constructor into `ContentGenerationService`.

---

## Correctness Properties

*A property is a characteristic or behavior that should hold true across all valid executions of a system — essentially, a formal statement about what the system should do. Properties serve as the bridge between human-readable specifications and machine-verifiable correctness guarantees.*

### Property 1: VideoScript output always has all required fields

*For any* non-blank topic string and valid platform value, the `VideoScript` returned by `ContentGenerationService.generateScript()` shall have non-null, non-blank values for `title`, `hook`, `body`, and `callToAction`.

**Validates: Requirements 1.1, 6.1**

---

### Property 2: Blank or whitespace-only topics are rejected with HTTP 400

*For any* string composed entirely of whitespace characters (including the empty string), sending that string as the `topic` parameter to any of the four endpoints shall result in HTTP 400.

**Validates: Requirements 1.4, 2.4, 3.4**

---

### Property 3: Invalid platform values are rejected with HTTP 400

*For any* string that is not exactly `"INSTAGRAM"` or `"FACEBOOK"` (case-insensitive), sending that string as the `platform` parameter to `/api/social/script`, `/api/social/caption`, or `/api/social/hashtags` shall result in HTTP 400.

**Validates: Requirements 1.5, 2.5, 3.5**

---

### Property 4: Count out-of-range is rejected with HTTP 400

*For any* integer `n` where `n < 1` or `n > 20`, sending `n` as the `count` parameter to `/api/social/ideas` shall result in HTTP 400.

**Validates: Requirements 4.4**

---

### Property 5: ContentIdea list size matches requested count

*For any* integer `n` in `[1, 20]`, calling `ContentGenerationService.generateIdeas(n)` shall return a list of exactly `n` `ContentIdea` objects.

**Validates: Requirements 4.2**

---

### Property 6: Hashtag deduplication is idempotent and prefix-preserving

*For any* list of strings returned from `parseAndDeduplicateHashtags`, every element starts with `"#"` and no element appears more than once. Furthermore, applying deduplication a second time produces the same list (idempotence).

**Validates: Requirements 3.1, 3.6**

---

### Property 7: System prompt always embeds Spring AI educational context

*For any* content generation call (script, caption, hashtags, or ideas), the system prompt string assembled by `ContentGenerationService` shall contain the Spring AI educational context keywords (e.g., `"Spring AI"`, `"Java developers"`).

**Validates: Requirements 1.6**

---

### Property 8: ContentIdea output always has non-blank title and description

*For any* valid `count` in `[1, 20]`, every `ContentIdea` in the list returned by `ContentGenerationService.generateIdeas(count)` shall have a non-null, non-blank `title` and a non-null, non-blank `description`.

**Validates: Requirements 4.1, 6.2**

---

### Property 9: Platform-specific prompt constraints are included

*For any* non-blank topic and platform `INSTAGRAM`, the user or system prompt sent to ChatClient for script generation shall reference the 30–60 second duration. *For any* non-blank topic and platform `FACEBOOK`, the prompt shall reference the 1–3 minute duration. Analogous constraints apply to caption character limits and hashtag count ranges.

**Validates: Requirements 1.2, 1.3, 2.2, 2.3, 3.2, 3.3**
