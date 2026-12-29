<p align="center">
  <img src="docs/assets/banner.png" alt="RepoDex: make, test and fix Inkstone sources. Inkstone only, for Windows, macOS and Linux" width="100%">
</p>

<p align="center">
  <a href="https://github.com/realinkstone/RepoDex/releases/latest"><img alt="Latest version" src="https://img.shields.io/github/v/release/realinkstone/RepoDex?style=flat-square&label=latest&color=c8402f&labelColor=1a1712"></a>
  <a href="https://github.com/realinkstone/RepoDex/actions/workflows/build.yml"><img alt="Build" src="https://img.shields.io/github/actions/workflow/status/realinkstone/RepoDex/build.yml?style=flat-square&label=build&labelColor=1a1712"></a>
  <img alt="Format: Inkstone only" src="https://img.shields.io/badge/format-Inkstone_only-c8402f?style=flat-square&labelColor=1a1712">
  <a href="LICENSE"><img alt="License: MIT" src="https://img.shields.io/badge/license-MIT-3a332b?style=flat-square&labelColor=1a1712"></a>
</p>

<p align="center">
  <b>The workbench for Inkstone sources.</b><br>
  Open a repository, build or edit a source, run it, and see what broke.
</p>

<p align="center">
  <a href="https://github.com/realinkstone/RepoDex/releases/latest">Download</a> ·
  <a href="docs/CLI.md">Command line</a> ·
  <a href="docs/MCP.md">MCP</a> ·
  <a href="docs/CI.md">CI</a> ·
  <a href="docs/BUILD.md">Build</a>
</p>

---

## Inkstone only, on purpose

| One format | Nothing else |
| --- | --- |
| **No Java extensions** | It does not open JAR or APK files, and has no Keiyoushi compatibility layer. |
| **One engine** | Sources run in QuickJS with the app functions, cheerio and CryptoJS the Inkstone app gives them. |
| **Plain files** | A source is a plain `index.js`. What you make here runs without RepoDex. |
| **Nothing built in** | No sources, no site names and no AI inside. You bring your own repository. |

## What it does

| Make | Check | Look inside |
| --- | --- | --- |
| **Editor** with autocomplete and a live syntax check | **Check all** runs every source at once, each on its own | **Network** shows every request, with replay and copy as curl |
| **Blocks** builds a source by clicking on the page | **History** shows what broke, what got fixed and what is flaky | **Console** runs JavaScript inside a source |
| **Playground** runs any method and marks bad fields | **Alerts** by desktop notice, ntfy or Discord | **Selectors** tries CSS on any page |

Also inside: git, a hidden browser with a window to pass bot checks by hand, a command palette on Ctrl+K, and a light and a dark theme.

## Download

| System | File |
| --- | --- |
| Windows 10 and 11 | [Setup file](https://github.com/realinkstone/RepoDex/releases/latest) `.exe` |
| macOS on Apple chips | [Disk image](https://github.com/realinkstone/RepoDex/releases/latest) `.dmg` |
| Debian and Ubuntu, x64 | [Package](https://github.com/realinkstone/RepoDex/releases/latest) `.deb` |

The Mac app is signed but not notarised by Apple yet, so macOS asks you to allow it the first time. [Install notes](docs/INSTALL.md) cover that and Linux.
The Windows and Linux windows have had little testing so far, so [open an issue](https://github.com/realinkstone/RepoDex/issues) if something breaks.

## From a terminal

```bash
repodex check-all <repo>            # run every source
repodex check <repo> <id>           # run one, step by step
repodex run <repo> <id> search one  # call a single method
repodex ci init <repo>              # check pull requests on GitHub
repodex mcp                         # serve AI apps on this computer
```

[All commands](docs/CLI.md)

## Credits

RepoDex is a fork of two MIT projects by [not-akari](https://github.com/not-akari):
[Tsukuri](https://github.com/Sumizuri/Tsukuri), the app, and [Hashiri](https://github.com/Sumizuri/Hashiri), the engine and browser helper.
Want Java extensions too? Theirs have an experimental part for them.

Released under the [MIT license](LICENSE).
