# AMOLED Weather

Ultra-lightweight, pure AMOLED black weather widget for Android — **zero third-party dependencies, zero GPS, zero ads, zero overnight wakeups**.

- **Widget:** Resizable 4×2 card (`#0D0D0D` with `#222222` border, or transparent flat `#000000` toggle) showing a time-of-day greeting, monochrome weather icon, temperature, city, condition, H/L, and feels-like.
- **Data:** Free [Open-Meteo](https://open-meteo.com/) JSON API (~1 KB per fetch) + built-in city search (no location permission, no API key).
- **Battery:** `updatePeriodMillis="0"`. Updates on tap, app open, or optional inexact 2h `JobScheduler` (network + battery-not-low only, off by default). Greeting updates locally with zero network.
- **CI:** Compiled in GitHub Actions (wrapperless Gradle, zero committed binaries). Download APKs from [Releases](../../releases).
