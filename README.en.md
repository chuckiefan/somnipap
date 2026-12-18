# SomniPAP (夜息)

[中文](README.md) | [English](README.en.md)

A local-first CPAP data hub for ResMed AirSense 10 / AirCurve 10: it parses the SD card data into a local SQLite database and exposes it to clients like ZCode and Claude through MCP (Model Context Protocol, the standard interface for LLMs to read external data), enabling natural-language queries.

## Contents

1. [Why this exists](#why-this-exists)
2. [Quick start](#quick-start)
3. [MCP tools and resources](#mcp-tools-and-resources)
4. [CLI reference](#cli-reference)
5. [Data retention](#data-retention)
6. [Privacy: data stays on your machine](#privacy-data-stays-on-your-machine)
7. [Modules](#modules)
8. [Development](#development)
9. [Roadmap](#roadmap)
10. [License](#license)

## Why this exists

- myAir only shows night-level summaries; **2-second** trends, **25 Hz** waveforms and per-event details live only on the SD card. Published sources say card data is wiped on a rolling basis (PLD trends after **30 days**, BRP waveforms after **7 days**), but no such rolling purge was observed on the one device tested; the reason is unknown.
- The raw files are EDF plus device-specific conventions (statistical semantics, therapy days split at noon), unusable directly.
- Machine data can't reach LLMs: you can't just ask "what was my AHI last night, and when did leaks peak?"

SomniPAP rescues all of it into a local database: import once, query forever — and make a habit of re-reading the card regularly.

## Quick start

### 1. Prerequisites

- Runtime: JDK 21 (needed for the download-the-jar route; on macOS, `brew install openjdk@21`)
- Building (optional if you download a release jar): `./gradlew :somnipap-cli:shadowJar`
- Data: your CPAP SD card in a card reader

### 2. Import the SD card

```bash
java -jar somnipap-0.1.0-all.jar import --card /Volumes/RESMED
```

> The default database and archive directory live under `~/.somnipap/`; override with `--db`/`--archive` or a config file (below). `import` is incremental by default: repeat runs only add new data, already-imported nights are never duplicated.

The command prints a summary (how many nights were imported, refreshed and skipped) and a per-night report (date, trend sample rows, event count, file count); usage hours and AHI are shown by `--dry-run`. Options:

| Option | Effect |
|---|---|
| `--dry-run` | Print the per-night parse report without writing |
| `--full` | Ignore incremental state and re-parse every file (still idempotent) |
| `--db` / `--archive` | Override database and archive paths |

> **Validation status**: structural and end-to-end validation has been completed on one real device (AirSense 10 series) — every EDF file reads, per-night assembly reports no unknown labels, and the full import-and-query chain passes. Values were cross-checked against an independent tool's export of the same card (13 therapy days): every respiratory event matches, all 2-second samples of pressure, EPAP and flow limitation match, and the daily percentiles match; therapy settings match the device's own settings. The other channels (leak and the rest) were only checked for internal consistency, and **device-screen or myAir readings have not been compared directly**. For the first import of a different card, still start with `--dry-run`.

### 3. Connect an MCP client

**ZCode (plugin, recommended)**: in Plugin Marketplace → Add → Add Plugin Marketplace, paste this repository's URL `https://github.com/chuckiefan/somnipap`, then install "SomniPAP (夜息)" under Personal → somnipap. The MCP server connects together with the plugin — no hand-written config. On first start it downloads the runtime jar from the GitHub Release into a local cache (`~/Library/Caches/somnipap/` on macOS) and locates a JDK 21+ automatically (`JAVA_HOME`, macOS `java_home`, or `PATH`); if the download or the detected JDK is not what you want, point the `SOMNIPAP_JAR` / `SOMNIPAP_JAVA` environment variables at the paths yourself. Windows has no plugin script yet — use the manual config below.

**ZCode / Claude Desktop and similar clients** (manual config; launches the server over stdio):

```json
{
  "mcpServers": {
    "somnipap": {
      "command": "java",
      "args": ["-jar", "/path/to/somnipap-0.1.0-all.jar", "serve"]
    }
  }
}
```

> The `java` in `command` must be JDK 21 or newer. If the system default `java` is older (check with `java -version`), replace it with the absolute path of a JDK 21 `java`, e.g. `/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home/bin/java`. In ZCode, add the server under Settings → MCP with the same command and arguments.

**Claude Code**:

```bash
claude mcp add somnipap -- java -jar /path/to/somnipap-0.1.0-all.jar serve
```

### 4. Ask in natural language

Once connected, ask directly — the model picks the tools:

> **You**: How did I sleep last night?
>
> **Client (via SomniPAP)**: On 2026-12-03 you used the device 6 h 58 m, AHI 3.2/h (1 obstructive apnea, 5 hypopneas), median leak 0.02 L/min, 95th percentile 0.12 L/min, median therapy pressure 9.2 cmH2O. Steady night, leak slightly higher in the second half.

> Numbers above are an example. Real values come from the tools; output is for personal reference only and is not medical advice.

## MCP tools and resources

Server name `somnipap`, stdio transport. Seven query tools:

| Tool | Purpose | Size limit |
|---|---|---|
| `list_sessions` | Night list: date, usage, AHI overview (best entry point); keeps the most recent nights when truncated | default 30 nights, max 100 |
| `get_session_summary` | One-night overview: all summary metrics plus therapy settings | single night |
| `get_session_trends` | One-night aggregate trends by minute interval; point i starts at `start_at + i × interval` | default 5 min bins, max 2000 points |
| `list_respiratory_events` | One-night event list: time, type, duration | max 200 |
| `get_period_statistics` | Multi-night statistics: per-night series and metric means/medians | max 400 nights |
| `get_therapy_settings` | Therapy settings: mode, pressure limits, EPR | single night |
| `get_device_info` | Device overview: masked serial, coverage, last import time | — |

All numeric fields carry unit metadata (pressure cmH2O, leak/ventilation L/min, AHI 1/h). Errors return a uniform structure `{"error":{"code","message","hint"}}` where `hint` states the next action (e.g. the valid event types).

> **Therapy settings**: mode, pressure limits, EPR type and EPR level come from `STR.edf`. Only the codes seen on the tested card are mapped for mode (全自动正压通气, auto-CPAP) and EPR type (全部时间, full-time); the two fields are empty for any other code.

Resources and prompt:

- `somnipap://device/info` — device overview (same source as `get_device_info`).
- `somnipap://sessions/{date}/summary` — one-night summary; date is a therapy day (`yyyy-MM-dd`; days split at noon, noon to next noon).
- Prompt `sleep-report` — guides the client model to produce a six-section nightly report (overview / events / leak and pressure / trends / recent comparison / notes).

> Serial masking: tool and resource output keeps only the first and last 2 characters (e.g. `SN123456` → `SN****56`); the raw serial never enters LLM context.

Config file `~/.somnipap/config.toml` (optional):

```toml
db_path     = "~/.somnipap/somnipap.db"
archive_dir = "~/.somnipap/archive"

[import]
default_card = "/Volumes/RESMED"

[mcp]
transport = "stdio"
```

> `~` expands to the home directory. Precedence: command line > config file > defaults.

## CLI reference

| Command | Purpose |
|---|---|
| `somnipap import --card <path> [--full] [--dry-run]` | Scan, parse, import; incremental by default |
| `somnipap serve [--db <path>] [--transport stdio\|http]` | Start the MCP server (stdio only today) |
| `somnipap query night <date>` | One-night detail check |
| `somnipap query trend <date> [--interval 5] [--channels LEAK,...]` | Aggregate trend check |
| `somnipap query events <date> [--type ...] [--limit ...]` | Event list check |
| `somnipap info` | Device info and data coverage |
| `somnipap doctor [--card <path>]` | Database overview, integrity check, unknown-label report, per-type date ranges on the card |

Every command accepts `-h/--help`; the root accepts `-V/--version`.

## Data retention

Published sources say ResMed devices roll SD card data: PLD trends kept **30 days**, BRP waveforms **7 days**, old files overwritten as new ones arrive. Field testing on one AirSense 10 series device in 2026-12 observed **no rolling purge** — the PLD, BRP and SAD files cover every therapy night with data on the card, contradicting the published numbers; the reason is unknown.

`doctor --card` reports the earliest and latest dates of each data type on the card instead of estimating expiry. Nights already imported stay in your local database forever (imports merge per file and never wipe history on rescan).

> BRP waveforms are currently archived but not yet parsed into per-breath parameters (on the roadmap).

## Privacy: data stays on your machine

- Parsing, storage and queries all run locally; MCP uses stdio, with the client launching the process locally and no network listener.
- Raw files are archived under `archive/serial/date/` and can be rebuilt anytime with `--full`.
- Serial numbers are masked before entering MCP output; treat the database and archive directories as personal data.

## Modules

| Module | Responsibility |
|---|---|
| somnipap-edf | Generic EDF/EDF+ reader, usable standalone |
| somnipap-core | Device-agnostic domain model and adapter SPI |
| somnipap-resmed | ResMed S10 adapter (clean-room implementation) |
| somnipap-store | SQLite storage and schema migration |
| somnipap-mcp | MCP server, query tools and prompts (stdio) |
| somnipap-cli | CLI entry: import / serve / query / doctor / info |

## Development

Requires JDK 21 (the Gradle toolchain auto-detects or downloads one).

```bash
./gradlew build                        # build with all checks (CI command)
./gradlew spotlessApply                # format code (ktlint)
./gradlew :somnipap-cli:shadowJar      # build the release uber-jar
```

> To verify a single module, use `./gradlew :<module>:test`, e.g. `./gradlew :somnipap-edf:test`.

CI: GitHub Actions on macOS and Linux, running `./gradlew build` on every push and PR; pushing a `v*` tag builds the uber-jar and publishes it to GitHub Releases.

## Roadmap

- BRP waveform feature extraction (per-breath parameters into the database)
- Desensitized sample dataset (try the full flow without a card)
- Streamable HTTP transport (multiple clients sharing one server)
- AirSense 11 support and adapters for other brands
- `rebuild` database rebuild command

## License

Apache-2.0, see [LICENSE](LICENSE).

> Disclaimer: output from this project is for personal reference only and is not medical advice; consult your doctor for treatment decisions.
