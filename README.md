# War of the Worlds (`wotw`)

Minecraft mod for NeoForge 1.21.1 based on H. G. Wells' *The War of the Worlds* (1898):
Martian cylinders, 30-block fighting-machines (tripods) with the Heat-Ray and the Black Smoke,
a field gun to bring them down, and capturable tripods you can repair and pilot.

- Plan: https://claude.ai/artifact/RJqmh1C8Dc2yShho3jY3U5
- Working notes for Claude Code: `CLAUDE.md`
- MCP servers for Claude Code: `.mcp.json` (Blockbench, Context7)

## Build

```bash
./gradlew runClient
./gradlew runData
./gradlew build
```

Requires Java 21 (Gradle toolchains download it automatically via foojay).
