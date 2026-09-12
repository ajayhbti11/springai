# Requirements Document

## Introduction

This feature adds a social media content generation capability to the Spring AI educational application. The feature enables content creators to sell Spring AI tutorials by generating platform-optimized content for Instagram and Facebook. Using the existing `ChatClient` pattern backed by OpenAI, the feature exposes REST endpoints under the `/api` base path that produce video scripts, captions, hashtags, and content ideas tailored to promote Spring AI tutorials on social media.

## Glossary

- **SocialMediaController**: The Spring `@RestController` class that handles all social media content generation HTTP requests under `/api/social`.
- **ContentGenerationService**: The Spring `@Service` class that orchestrates ChatClient calls and applies platform-specific prompt strategies.
- **ChatClient**: The Spring AI `ChatClient` bean (qualifier `openAiChatClient`) used to call the OpenAI API for all content generation.
- **VideoScript**: A structured response containing a title, hook, body sections, and a call-to-action for a short-form video.
- **Caption**: Platform-formatted text accompanying a social media post, sized to the target platform's character limits.
- **Hashtag**: A keyword prefixed with `#` used for discovery on Instagram and Facebook.
- **ContentIdea**: A brief topic and angle suggestion for a future Spring AI tutorial video.
- **Platform**: The target social media platform; valid values are `INSTAGRAM` and `FACEBOOK`.
- **Topic**: A free-text string describing the Spring AI concept to create content about (e.g., "ChatClient basics", "RAG with Spring AI").

## Requirements

### Requirement 1: Video Script Generation

**User Story:** As a Spring AI content creator, I want to generate a structured video script for a given Spring AI topic, so that I can record tutorial videos optimized for Instagram Reels or Facebook Videos.

#### Acceptance Criteria

1. WHEN a GET request is made to `/api/social/script` with `topic` and `platform` query parameters, THE SocialMediaController SHALL return a `VideoScript` response containing a `title`, `hook`, `body`, and `callToAction` field.
2. WHEN the `platform` parameter value is `INSTAGRAM`, THE ContentGenerationService SHALL instruct the ChatClient to generate a script for a video of 30 to 60 seconds duration.
3. WHEN the `platform` parameter value is `FACEBOOK`, THE ContentGenerationService SHALL instruct the ChatClient to generate a script for a video of 1 to 3 minutes duration.
4. IF the `topic` parameter is blank or absent, THEN THE SocialMediaController SHALL return HTTP 400 with an error message indicating the topic is required.
5. IF the `platform` parameter is absent or contains a value other than `INSTAGRAM` or `FACEBOOK`, THEN THE SocialMediaController SHALL return HTTP 400 with an error message listing the valid platform values.
6. THE ContentGenerationService SHALL include the Spring AI educational context in the system prompt so the ChatClient generates content relevant to Java developers learning Spring AI.

### Requirement 2: Caption Generation

**User Story:** As a Spring AI content creator, I want to generate an engaging caption for a social media post about a given Spring AI topic, so that I can attract followers and drive traffic to my tutorials.

#### Acceptance Criteria

1. WHEN a GET request is made to `/api/social/caption` with `topic` and `platform` query parameters, THE SocialMediaController SHALL return a plain-text caption string.
2. WHEN the `platform` parameter value is `INSTAGRAM`, THE ContentGenerationService SHALL generate a caption of at most 2,200 characters that includes an emoji and ends with a call-to-action.
3. WHEN the `platform` parameter value is `FACEBOOK`, THE ContentGenerationService SHALL generate a caption of at most 63,206 characters that is written in a conversational tone and ends with a question to encourage comments.
4. IF the `topic` parameter is blank or absent, THEN THE SocialMediaController SHALL return HTTP 400 with an error message indicating the topic is required.
5. IF the `platform` parameter is absent or contains a value other than `INSTAGRAM` or `FACEBOOK`, THEN THE SocialMediaController SHALL return HTTP 400 with an error message listing the valid platform values.

### Requirement 3: Hashtag Generation

**User Story:** As a Spring AI content creator, I want to generate a relevant set of hashtags for a Spring AI topic and platform, so that my posts reach Java developers and AI enthusiasts.

#### Acceptance Criteria

1. WHEN a GET request is made to `/api/social/hashtags` with `topic` and `platform` query parameters, THE SocialMediaController SHALL return a `List<String>` where each element is a hashtag string prefixed with `#`.
2. WHEN the `platform` parameter value is `INSTAGRAM`, THE ContentGenerationService SHALL return between 15 and 30 hashtags that include a mix of niche Spring AI tags and broader Java and AI tags.
3. WHEN the `platform` parameter value is `FACEBOOK`, THE ContentGenerationService SHALL return between 3 and 10 hashtags focused on community discoverability.
4. IF the `topic` parameter is blank or absent, THEN THE SocialMediaController SHALL return HTTP 400 with an error message indicating the topic is required.
5. IF the `platform` parameter is absent or contains a value other than `INSTAGRAM` or `FACEBOOK`, THEN THE SocialMediaController SHALL return HTTP 400 with an error message listing the valid platform values.
6. THE ContentGenerationService SHALL deduplicate the returned hashtag list so that no hashtag appears more than once.

### Requirement 4: Content Idea Generation

**User Story:** As a Spring AI content creator, I want to generate a list of content ideas for future Spring AI tutorial videos, so that I maintain a consistent publishing schedule.

#### Acceptance Criteria

1. WHEN a GET request is made to `/api/social/ideas` with an optional `count` query parameter, THE SocialMediaController SHALL return a `List<ContentIdea>` where each element contains a `title` and `description` field.
2. WHEN the `count` parameter is provided and is a positive integer between 1 and 20 inclusive, THE ContentGenerationService SHALL return exactly that many `ContentIdea` objects.
3. WHEN the `count` parameter is absent, THE ContentGenerationService SHALL return 5 `ContentIdea` objects by default.
4. IF the `count` parameter is provided and is less than 1 or greater than 20, THEN THE SocialMediaController SHALL return HTTP 400 with an error message stating the count must be between 1 and 20.
5. THE ContentGenerationService SHALL generate content ideas covering different Spring AI features such as ChatClient, RAG, embeddings, advisors, and vector stores so that the ideas span a variety of tutorial topics.

### Requirement 5: ChatClient Integration

**User Story:** As a developer, I want the social media content generation to use the existing OpenAI ChatClient bean, so that the feature is consistent with the application's established AI integration patterns.

#### Acceptance Criteria

1. THE SocialMediaController SHALL inject the `ChatClient` bean using the qualifier `openAiChatClient`, consistent with the existing controller pattern in the application.
2. THE ContentGenerationService SHALL use `chatClient.prompt().system(...)user(...).call()` fluent API for all content generation calls, consistent with the existing `ChatClient` usage pattern in the application.
3. WHEN the OpenAI API returns an error response, THE ContentGenerationService SHALL propagate a descriptive exception message to the SocialMediaController.
4. IF the OpenAI API call fails due to a network timeout or connectivity issue, THEN THE SocialMediaController SHALL return HTTP 503 with an error message indicating the AI service is temporarily unavailable.

### Requirement 6: Structured Response Models

**User Story:** As an API consumer, I want social media content generation endpoints to return structured JSON responses for composite content types, so that I can easily parse and display the results in a frontend or downstream system.

#### Acceptance Criteria

1. THE SocialMediaController SHALL return `VideoScript` as a JSON object with fields: `title` (String), `hook` (String), `body` (String), and `callToAction` (String).
2. THE SocialMediaController SHALL return `ContentIdea` as a JSON object with fields: `title` (String) and `description` (String).
3. THE ContentGenerationService SHALL use Spring AI's `entity()` method on the ChatClient call to deserialize `VideoScript` and `ContentIdea` responses directly into their respective Java record or class types.
4. WHILE the application is running, THE SocialMediaController SHALL set the `Content-Type` response header to `application/json` for all endpoints returning structured objects.
