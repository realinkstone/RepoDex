# Build

[Back to the README](../README.md)

You need git and a JDK 17 or newer to start Gradle, on Windows, Mac or Linux.
Gradle downloads the Java 25 it packages with by itself.

Inside the repository:

```bash
./gradlew :app:run
```

`./gradlew :engine:jvmTest` runs the engine tests.

Other tasks:

| Task | What it makes |
| --- | --- |
| `:app:run` | Opens the window from the build. |
| `:app:writeLauncher` | `app/build/repodex.args`, so `java @app/build/repodex.args help` runs the command line. |
| `:app:createDistributable` | The app folder in `app/build/compose/binaries`. |
| `:app:packageSetup` | Windows: `app/build/installer/RepoDex-<version>-setup.exe`. |
| `:app:packageDmg` | Mac: a DMG in `app/build/compose/binaries/main/dmg`. |
| `:app:packageDeb` | Linux: a DEB in `app/build/compose/binaries/main/deb`. |

Each system can only build its own package.

The version comes from `app.version` in `gradle.properties`.
A Mac bundle needs a first number above zero, so a 0.x version is written as 1.0.0 inside the bundle. The app still shows the real version.

## Rust

The browser helper in `webhelper` is a Rust program, so building the app needs Rust (`cargo`).
On Linux it also needs the WebKitGTK headers: `libwebkit2gtk-4.1-dev libgtk-3-dev libsoup-3.0-dev libjavascriptcoregtk-4.1-dev`.
`./gradlew :app:copyWebHelper` builds it alone.
The Windows setup file also has a Rust launcher, in `app/launcher`.

## GitHub build

`.github/workflows/build.yml` builds all three packages on every push.
Each build runs the engine tests, then runs the app once: `help`, `guide`, and an MCP start with its tool list.
A tag like `v0.1.0` also puts them on a release.

## Files

| Place | What is there |
| --- | --- |
| `engine` | The engine: source runtime, requests, shape checks, full checks, the hidden browser |
| `webhelper` | The Rust browser helper on the system web view |
| `app/src/jvmMain/.../cli` | Command line and MCP server |
| `app/src/jvmMain/.../core` | Repositories, checks, history, git, alerts, the browser |
| `app/src/jvmMain/.../core/blocks` | Blocks: the model, the code it writes, page picking |
| `app/src/jvmMain/.../ui` | Every screen |
| `app/src/jvmMain/.../setup` | The Windows setup and uninstall |
| `app/launcher` | The Rust launcher of the setup file |
