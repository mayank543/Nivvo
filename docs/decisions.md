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
