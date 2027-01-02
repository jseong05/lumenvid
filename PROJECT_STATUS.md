# PROJECT_STATUS.md

Status: Phase 5 — YouTube IFrame player + Media3 local player + PIP + A-B loop, pre-CI (parser fix + no-key manual open added)
Updated: 2027-01-02 (fix session 2)
Last Model: nvidia/z-ai/glm-5.3-flash
Goal: policy-compliant embedded YouTube playback, local Media3 playback with true background audio, PIP, A-B loop (CI-only builds; no local Gradle on Pi 5)
Current: media3 1.4.1 wired; routes player/youtube/{profileId}/{videoId} + player/local/{profileId}; CI compile errors in :data fixed; SearchTab manual URL/id open (no API key) added
Completed:
  - FIX (:data): YouTubeJsonParser — line 95 nullable ThumbnailsDto now via bestUrl(snippet?.thumbnails, videoId) (safe calls, no !!, always non-null URL with mqdefault fallback); parseError now decodes through new ApiErrorResponseDto wrapper ({"error":{...}} wire shape) so code/errors[].reason/message resolve — fixes :data:compileDebugKotlin CI errors at lines 95/115/121/122
  - NEW (:domain, pure JVM): YouTubeUrlParser.extractVideoId(raw: String): String? — watch?v= (extra params), youtu.be, /embed/, /shorts/, m./nocookie/music hosts, scheme-less URLs, bare 11-char [A-Za-z0-9_-]{11} id; rejects empty/non-YouTube/other-schemes with null, never throws; YouTubeUrlParserTest (24 cases) runs in CI gate :domain:test
  - NEW (:app): SearchTab always-visible ManualOpenCard (works in MissingApiKey state too) — "Paste YouTube URL or video ID" + Open button; invalid input = concise inline error; valid id -> onOpenPlayer(videoId) -> player/youtube/{profileId}/{videoId}; 4 new strings.xml entries
  - Untouched per constraint: Media3 service, Phase 6 memos/timers, AGP versions
Blockers: none (CI verification pending; lint non-blocking)
Next: Commit + push, CI verify (:domain:test + :data:testDebugUnitTest + assembleDebug), device test: manual open -> YouTube embed plays + PIP without any API key; then Phase 6 (memos/timers)
