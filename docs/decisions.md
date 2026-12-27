# Scout — Technical Decision Log

Concise record of architectural and product decisions made while building Scout.

## D-001: Local-first Android architecture
- **Decision:** Build core wishlist, ingestion, filtering, deduplication, and price history locally on-device first using Kotlin, Jetpack Compose, Room, DataStore, and WorkManager.
- **Why:** Scout will run directly on a personal Android phone without depending on a laptop staying online or paying for always-on hosting.
- **Trade-off:** On-device web extraction is best-effort compared to a server; an optional Python/FastAPI backend can be added later only if needed.

## D-002: Single-module MVVM with manual DI
- **Decision:** Keep a single `:app` module with `ui` / `domain` / `data` / `di` packages and a manual `AppContainer` on `ScoutApplication` instead of Hilt or multi-module architecture.
- **Why:** Minimal boilerplate, faster builds, transparent wiring for learning, and easy to refactor later if the app grows.
- **Trade-off:** No compile-time DI graph validation; revisit Hilt only if manual wiring becomes noisy.

## D-003: Keep package name `com.example.scout` and capitalize app name
- **Decision:** Keep `applicationId`/`namespace` as `com.example.scout` and set display name to `Scout`.
- **Why:** Personal-use app; avoids unnecessary churn across Gradle, manifest, and test files.

## D-004: Local Git repository for rollback safety
- **Decision:** Initialize a local Git repository (no remote, no push) and commit per verified milestone.
- **Why:** Safe checkpoints and easy rollback as features evolve incrementally.

## D-005: Default region, currency, and initial deal sources
- **Decision:** Default currency to INR (`₹`). Target Flipkart, Decathlon, Amazon India, and similar free/accessible shopping sources, plus Telegram channels already joined by the user via Android's `NotificationListenerService`.
- **Why:** Ingesting Telegram channel notifications directly on-device avoids needing bot-admin privileges, MTProto user-client setup, or a continuously running backend.
- **Trade-off:** Depends on Telegram notifications being enabled for the channels the user wants Scout to monitor; message text may be truncated or lack direct URLs.

## D-006: Structured wishlist editor before AI/NL parsing
- **Decision:** Start with a deterministic structured wishlist editor (Milestone 3). Layer optional natural-language/AI parsing behind an interface later.
- **Why:** Zero API cost, deterministic validation, and complete user control over matching rules from day one.

## D-007: Vector drawables and Navigation Compose for app shell
- **Decision:** Use bundled 24dp Material vector drawables in `res/drawable/` instead of `material-icons-extended`, and `androidx.navigation:navigation-compose:2.10.2` for the 4 top-level destinations (`Home`, `Wishlist`, `Prices`, `Settings`).
- **Why:** Keeps APK size and build time lean with zero unnecessary icon bloat, while preserving tab state across switches with standard AndroidX Navigation.

## D-008: Room 2.8 + KSP + DataStore for local persistence
- **Decision:** Use Room `2.8.5` (with KSP `2.3.16` and exported schemas in `app/schemas/`), a dependency-free `StringListCodec` for string-list columns, and Preferences DataStore `1.3.0` for app settings and monitored package allowlist. Exclude `scout.db` and `datastore/` from Android cloud backup/device transfer.
- **Why:** Reliable offline persistence isolated behind repository interfaces so a future database migration stays localized; protects privacy by keeping local notification-derived data on-device.
- **Verified package IDs:** Telegram (`org.telegram.messenger`), Flipkart (`com.flipkart.android`), Amazon India (`in.amazon.mShop.android.shopping`), Decathlon India (`com.evamall.evacustomer`).

## D-009: Deal fingerprinting, deduplication, and Room 1→2 migration
- **Decision:** Add `raw_deals` table via explicit `MIGRATION_1_2` with a unique index on SHA-256 `fingerprint`. Fingerprint canonical normalized URLs (stripping tracking parameters such as `utm_*`, `ref`, `tag`, `fbclid`, `gclid`) when present, or normalized text otherwise. Accept `ACTION_SEND` (`text/plain`) shares in `MainActivity` with bounded text lengths and cleared intent extras.
- **Why:** Prevents duplicate deal clutter from repeated shares or different affiliate tags without risking premature product merging. Shortened redirect links (`amzn.in`, `fkrt.it`) will match canonical URLs only after URL expansion is added in Milestone 7.

## D-010: Privacy-first `NotificationListenerService`
- **Decision:** Declare `ScoutNotificationListenerService` with `android:exported="false"` and `BIND_NOTIFICATION_LISTENER_SERVICE`. Reject disabled ingestion and non-allowlisted packages before reading notification extras; require a URL or deal/price signal for Telegram notifications so personal chats are ignored; skip transactional order/OTP alerts from shopping apps.
- **Why:** Keeps personal notification content untouched, avoids logging/network transmission, and minimizes battery/CPU overhead.

## D-011: Dependency-free product extraction and Room v3 `deal_enrichments`
- **Decision:** Extract product facts on explicit user action (**Extract details**) in order: JSON-LD (`schema.org/Product` via a minimal RFC 8259 parser with zero extra deps) → Open Graph metadata → INR heuristic text parser. Persist results in a separate `deal_enrichments` table (Room `MIGRATION_2_3`, `ON DELETE CASCADE`) with explicit source, confidence, and provenance.
- **Why:** Avoids surprise background network/battery drain, keeps raw deal messages immutable, never fabricates missing prices, and degrades gracefully on blocked/CAPTCHA/offline pages.

## D-012: Live deterministic wishlist matching
- **Decision:** Evaluate captured deals against active wishlist items purely in memory using `DealMatcher` inside `HomeViewModel.combine(...)`. Discount percentage alone never makes an unrelated product relevant; excluded brands and non-negotiable attributes immediately reject; unverified prices stay `KEEP WATCHING`.
- **Why:** Zero LLM cost, instant recalculation whenever preferences change, and no stale verdict cache in Room.

## D-013: Conservative price history & explicit feedback (Room v4)
- **Decision:** Store timestamped price observations in `price_observations` (without cascading delete from `raw_deals` so price history survives deal cleanup) and explicit feedback (`SAVED`, `PURCHASED`, `DISMISSED`) in `deal_feedback` via `MIGRATION_3_4`. Suppress duplicate identical prices within 10 minutes. Label "Lowest observed" only when backed by at least 3 observations (never claiming an "all-time low"). Feedback never silently overrides explicit wishlist items.
- **Why:** Honest historical evidence and user control with zero chart-library bloat.

## D-014: Quiet-by-default smart alerts
- **Decision:** Gate outgoing local notifications through `AlertPolicy` with opt-in `alertsEnabled` (default `false`), default threshold `BUY_NOW_ONLY`, and LRU-capped DataStore tracking of up to 300 alerted fingerprints. Trigger offline parsing + matching inside `ScoutNotificationListenerService` with zero background network calls, and re-evaluate on manual enrichment.
- **Why:** Avoids notification fatigue, battery drain, and duplicate alerts while respecting Android 13+ `POST_NOTIFICATIONS` permission.

## D-015: System speech-to-text & synonym/typo-tolerant matching
- **Decision:** Use Android's `RecognizerIntent.ACTION_RECOGNIZE_SPEECH` (zero new deps, no `RECORD_AUDIO` permission) in `WishlistEditorSheet`, pre-filling structured fields via deterministic `WishlistTextParser` for user review before saving. Upgrade `DealMatcher` with `KeywordSynonyms` supporting compound normalization (`t shirt` ↔ `tshirt`), direct synonyms (`sweatpants` ↔ `joggers` ↔ `trackpants`), related garment styles (`t-shirt` → `polo` / `henley` / `crewneck`, capped at `WORTH_CONSIDERING`), and bounded Levenshtein typo tolerance (`sweat pent` → `sweatpant`).
- **Why:** Handles real-world phrasing and typos locally with zero API cost while staying transparent about why a deal matched. When a wishlist title contains a known category noun, that noun family must match so color-only overlap (e.g. "Black socks" vs. "Black t-shirt") is rejected.

## D-016: Personal noise filters & lightweight cached thumbnails
- **Decision:** Filter obvious non-target deals (women's/kids' apparel, TVs, geysers, kitchen/home appliances) via `NoiseFilterPolicy` even in **All**, controlled by DataStore switches in Settings (default ON). Explicit active wishlist matches **always bypass** the filter. Render product preview thumbnails via a bounded in-memory `LruCache` + downsampled `HttpURLConnection` loader (`ProductThumbnail`) with a clean category icon fallback.
- **Why:** Keeps the feed focused on personal menswear/fashion deals with zero extra image-library dependencies or memory bloat.






