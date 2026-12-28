# Scout

> **Status: Work in Progress** · Personal Android project built for personal use.

Scout is a privacy-first, wishlist-driven **shopping intelligence Android app** (repository: `Nivvo`). Rather than acting as a generic deal aggregator, it monitors selected shopping sources, filters noise, extracts structured product metadata, and surfaces only opportunities that match explicit user preferences — progressively learning from feedback while keeping AI strictly as a last resort.

---

## Key Capabilities

- **Multi-Source Deal Ingestion** — Captures offers from allowlisted shopping apps and Telegram channels via `NotificationListenerService`, plus manual links and Android Share Sheet input (`text/plain` & `image/*`), with URL normalization and fingerprinting for deduplication.
- **Wishlist & Structured Preferences** — Supports manual specifications, natural-language entry, and speech-to-text parsing into typed constraints (brands, categories, colors, materials, sizes, budgets, substitutions, and priority levels) with synonym expansion.
- **Taxonomy, Entity Extraction & Enrichment** — Combines rule-based Named Entity Recognition (brand normalization, gender, attributes, retailer, sale type), a hierarchical product taxonomy, platform-wide live sale grouping, and metadata enrichment (JSON-LD, Open Graph, and HTML heuristics) with provenance and confidence tracking.
- **Cascading Preference Ranking (On-Device First)** — Opt-in learning system built on an append-only event log, stopping at the earliest confident stage:
  1. Deduplication & ingestion filtering
  2. Explicit wishlist constraints (always take precedence)
  3. Recency-decayed learned rule weights (dual half-life for lasting taste vs. one-time needs)
  4. On-device semantic embeddings (ML Kit EmbeddingGemma when available, with deterministic offline fallback)
  5. Gated local logistic-regression classifier trained on user actions and promoted only if holdout accuracy improves
  6. Optional LLM fallback — on-device Gemini Nano first, then opt-in Gemini REST with strict JSON schema validation, exact/tag-only caching, PII sanitization, and daily call caps
- **Price History & Noise-Controlled Alerts** — Stores timestamped price observations, supports pull-to-refresh and two-step swipe-to-archive with restore, reserves exploration slots so discovery stays fresh, and suppresses duplicate or low-value notifications.
- **Built-In Evaluation & Transparency** — Surfaces per-card ranking explanations, editable/deletable learned weights and shared references, and an evaluation view tracking Top-10 hit rate (learned vs. baseline ordering), LLM calls per 100 deals, and cache hit rate.

---

## Tech Stack

| Layer | Technologies |
|---|---|
| **Language & UI** | Kotlin, Jetpack Compose, Material 3, Navigation Compose |
| **Architecture** | Pragmatic MVVM, Coroutines & Kotlin Flow, manual dependency injection |
| **Persistence** | Room (explicit migrations v1 → v7 with exported schemas), DataStore Preferences |
| **Background & OS** | WorkManager (charging/idle constraints), `NotificationListenerService`, Android Share Sheet |
| **On-Device & Cloud AI** | ML Kit GenAI Embeddings & Prompt API (Gemini Nano), optional Gemini REST (`HttpURLConnection`, configurable model) |
| **Security & Privacy** | Android Keystore (AES-256-GCM) for user-entered API keys, backup exclusions, payload sanitizer (no raw notification text sent to cloud APIs) |
| **Testing** | JUnit 4 (143 unit tests covering matching, taxonomy, extraction, sanitization, caching, ranking, and evaluation) |

---

## Privacy & Design Principles

- **Local-first by default:** Wishlist items, captured deals, event logs, and price history live on-device and are excluded from cloud backups.
- **Opt-in intelligence:** Both preference learning and LLM fallback are disabled by default; Scout remains fully functional offline without an API key.
- **No scraping or embedded secrets:** No credentials are shipped in source or the APK, and third-party social links without content are never scraped.
- **Never hides by score:** Learned models only re-order items lower rather than silently suppressing deals.

---

## Project Structure

```text
app/src/main/java/com/example/scout/
├── data/        # Room DB & migrations, DataStore, WorkManager, Keystore, ML Kit / REST clients, notification listener
├── di/          # Manual AppContainer wiring
├── domain/      # Models, taxonomy, NER, matching, pricing, alerts, filtering, preference learning & evaluation
└── ui/          # Compose screens (Home, Wishlist, Price Intelligence, Settings, Share sheet) & ViewModels
```

---

## Building Locally

1. Open the project in Android Studio (JDK 11+, Android SDK 37, `minSdk 26`).
2. Run Gradle sync and execute:
   ```bash
   ./gradlew :app:assembleDebug :app:testDebugUnitTest
   ```
3. *(Optional)* Grant **Notification Access** inside **Settings** to ingest shopping alerts, or enable **Preference Learning / AI fallback** and supply your own Gemini API key directly in the app.

---

## Roadmap

- Live-device calibration of ML Kit EmbeddingGemma & Gemini Nano across AICore-supported hardware
- Expanded retailer/source adapters and richer historical price trend charts
- Export/backup tooling and long-term cross-device storage evaluation

---

*Note: This is an active personal project maintained for individual use and learning, not a commercial product or public service.*
