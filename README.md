# RepoDex

RepoDex is a desktop app for making and testing sources in the Inkstone format.
You open a repository folder, edit or build sources, run them, and check that they still work.

RepoDex ships no sources and names no sites. You bring your own repository.

Sources run on the RepoDex engine in `engine/`: QuickJS with the same app functions, cheerio and CryptoJS the Inkstone app gives them.

RepoDex is a fork of two projects by [not-akari](https://github.com/not-akari), brought together in one repository:

- [Tsukuri](https://github.com/Sumizuri/Tsukuri), a maker and tester for sources, is where the app in `app/` comes from.
- [Hashiri](https://github.com/Sumizuri/Hashiri), an engine for sources, is where `engine/` and `webhelper/` come from.

Both are MIT licensed, and so is RepoDex.

## What it does

**Make**

- **Start**: open a folder, or get a repository from GitHub or a link. It is cloned or downloaded as your own folder.
- **Sources**: every source in the repository, with filters, sorts, the last check result and actions per row.
  Delete moves a folder to the trash and takes it out of `versioning.json`.
- **Editor**: file tree, tabs, colors, line numbers, autocomplete, find and replace, live syntax check and auto save.
- **Blocks**: build a source without writing code.
  Paste a site address, click the parts of the page RepoDex asks for, and it writes a plain `index.js`.
  That file runs anywhere, with no RepoDex needed.
- **Playground**: run any method of a source and see the result drawn and as JSON.
  Bad fields are marked, and an error line opens the editor at that line.

**Check**

- **Check all sources**: runs every source at once, each one alone with a time limit.
  One broken source never stops the rest.
  Each run is saved, so you see what newly broke, what got fixed and what is flaky.
  A full check walks a source like an app would: every feed, page 2, search, filters, settings, details, chapters and pages.
- **Changes and git**: status, a diff with line numbers, commit, fetch, pull, push and discard.

**Look inside**

- **Network**: every request a source made, with replay and copy as curl.
- **JS console**: run JavaScript inside a loaded source.
- **Selector tester**: try a CSS selector on any page.

**Also**

- A hidden browser for sites with a bot check, and a window to pass one by hand, which closes once it is passed.
- Alerts when a source breaks: a desktop notice, or a message through ntfy or a Discord webhook.
- A command palette on Ctrl+K and keys for every screen.
- A command line and a local MCP server, so scripts and AI tools on your computer can use it.
  There is no AI inside the app.

## Systems

| System | Package | Tested |
| --- | --- | --- |
| Windows 10 and 11 | Setup file | Not yet on this rebuild |
| macOS on Apple chips | DMG | Yes |
| Linux, Debian and Ubuntu | DEB | Not yet |

The hidden browser is a small helper, `repodex-web`, on the web view the system already has: WebView2 on Windows, WebKit on Mac, WebKitGTK on Linux.
It comes inside every package.
Where it cannot run, RepoDex uses the Chrome or Edge on the computer instead (Chromium and Brave work too), over the DevTools protocol.
Both keep a profile of their own, so passed bot checks stay apart from your own browsing.
Without either, everything else works and pages that need a browser fail with a clear message.

## Install

**Windows**: download `RepoDex-<version>-setup.exe` from the releases and run it.
It installs for your user only and needs no admin rights.
The app goes to `%LOCALAPPDATA%\Programs\RepoDex`.

**Mac**: open `RepoDex-<version>-mac-arm64.dmg` and drag RepoDex to Applications.
The app is not signed, so the first time, right click it and pick Open.
If the Mac says the app is damaged, run this once:

```sh
xattr -dr com.apple.quarantine /Applications/RepoDex.app
```

**Linux**: install the DEB.
The hidden browser needs WebKitGTK. If pages fail to render, run `sudo apt install libwebkit2gtk-4.1-0`.

```sh
sudo apt install ./RepoDex-<version>-linux-amd64.deb
```

The app goes to `/opt/repodex`, with its launcher in `/opt/repodex/bin`.

Your settings and saved runs live here:

| System | Folder |
| --- | --- |
| Windows | `%APPDATA%\RepoDex` |
| Mac | `~/Library/Application Support/RepoDex` |
| Linux | `~/.config/repodex` |

Repositories you get through RepoDex go to `~/RepoDex` unless you pick another folder.

On a Mac every Ctrl key in this file is Cmd.

## Command line

Every check the window does also works in a terminal.
Add `--json` to get JSON.

```text
repodex                                   open the window
repodex list <repo>                       list the sources of a repository
repodex run <repo|file> <id> browse [feed]
repodex run <repo|file> <id> search <words>
repodex run <repo|file> <id> details <mangaId>
repodex run <repo|file> <id> chapters <mangaId>
repodex run <repo|file> <id> pages <mangaId> <chapterId>
repodex run <repo|file> <id> videos <mangaId> <chapterId>
repodex run <repo|file> <id> genres | feeds
repodex run <repo|file> <id> call <method> '<json list of arguments>'
repodex eval <repo|file> <id> <javascript>
repodex check <repo|file> <id> [--quick]
repodex check-all <repo> [--parallel 8] [--quick] [--only a,b] [--alert]
repodex select <url> <css selector> [--attr href] [--repo <repo> --source <id>]
repodex history [repo] [--last 10]
repodex get <github page | owner/name | link> [--into <folder>]
repodex update <repo>
repodex render <url> [--wait css] [--script js] [--html]
repodex solve <url>
repodex hashes <repo> [--fix]
repodex delete <repo> <id> --yes
repodex blocks new <folder> <site> [--template auto|plain|madara|themesia|json]
repodex blocks run <folder> browse [feed] | search <words> | details <id> | chapters <id> | pages <id> <chapter>
repodex blocks code <folder>
repodex blocks write <folder>
repodex blocks suggest <url> <search|details|chapters|pages> <text on the page>
repodex ci <repo> [--changed <git base>] [--quick] [--files-only] [--format text|github|json] [--junit <file>] [--fail-on warn]
repodex ci init <repo>
repodex ai list | add <app> | remove <app> | test | tools
repodex guide [workflow|format|api|example|checks|blocks]
repodex mcp                               local MCP server on stdin and stdout
```

## MCP

`repodex mcp` is a local MCP server for AI apps such as Claude, Cursor, VS Code and Codex.
It talks over stdin and stdout and never opens a port.

### Add it to an AI app

Open Settings, then AI and command line.
Each AI app found on the computer has an Add button.
RepoDex writes its entry into that app's MCP list and keeps the old file beside it as `.bak`.
Restart the AI app after.

The same from a terminal:

```powershell
repodex ai list
repodex ai add claudedesktop
```

Known apps: `claudedesktop`, `claudecode`, `cursor`, `vscode`, `windsurf`, `codex`, `gemini` and `lmstudio`.
A config file with comments in it is left alone, and RepoDex says so.
Test MCP in Settings, or `repodex ai test`, starts the server once and counts its tools.

By hand, the entry looks like this on Windows:

```json
{
  "mcpServers": {
    "repodex": {
      "command": "C:\\Users\\you\\AppData\\Local\\Programs\\RepoDex\\RepoDex.exe",
      "args": ["mcp"]
    }
  }
}
```

On a Mac the command is `/Applications/RepoDex.app/Contents/MacOS/RepoDex`. On Linux it is the launcher in `/opt/repodex/bin`. Settings always shows the right one.

### What AI apps may do

Reading and running are always allowed.
Three switches in Settings decide the rest.
A tool that is off is not shown to the AI app at all.

| Switch | Default | Tools |
| --- | --- | --- |
| Change files | on | write and edit files, new and copied sources, entries, versions, hashes, block sources, downloads |
| Use git | off | commit, pull, push |
| Delete sources | off | delete a source, which still needs `confirm` |

Tools only open files inside a folder with `versioning.json`, and never inside `.git`.
Tools that change things run one at a time, in the order they came.

### Tools

| Group | Tools |
| --- | --- |
| Guide | `guide` |
| Run | `list_sources`, `source_info`, `source_settings`, `set_source_setting`, `run_method`, `call_method`, `eval_js`, `shape_check` |
| Check | `check_source`, `check_all`, `ci_check`, `last_run`, `run_history`, `source_history` |
| Files | `list_files`, `read_file`, `write_file`, `edit_file`, `undo_change`, `search_code`, `syntax_check` |
| Entries | `get_entry`, `update_entry`, `bump_version`, `hashes`, `fix_hashes`, `new_source`, `copy_source`, `delete_source` |
| Web | `fetch_url`, `test_selector`, `find_search`, `render_page`, `solve_check`, `browser_log` |
| Repositories | `recent_repos`, `get_repo`, `update_repo` |
| Git | `git_status`, `git_diff`, `git_log`, `git_commit`, `git_pull`, `git_push` |
| Blocks | `blocks_new`, `blocks_run`, `blocks_code`, `blocks_write`, `blocks_suggest` |

Most tools take `repo`. Left out, it is the repository last opened in the window.
`check_source` and `check_all` send progress while they run, and stop when the AI app cancels them.
Long lists are cut to 40 items and long texts are cut, with a note saying so. `max_items` or `full: true` shows more.
Tools give text, and JSON results also come as structured content.

`edit_file` takes many changes at once, which all apply or none do. It keeps Windows line ends as they are and says the line of each change.
Every file a tool changes is copied first, and `undo_change` puts it back, one change at a time.
A read waits for the changes sent before it.

### Guide, resources and prompts

The guide tells an AI app how to work: which tools to call for each job, the source format, the App API, a whole example source, checks and blocks.
The API part is made from the same list the editor suggests from.
Read it with the `guide` tool, as `repodex://guide/<topic>` resources, or with `repodex guide` in a terminal. Topics: `workflow`, `format`, `api`, `example`, `checks`, `blocks`.

Apps that ask for suggestions while a prompt is filled in get source ids, topics and repositories.

Other resources: `repodex://source/<id>` for a source's code and `repodex://run/last` for the last check run.

Prompts: `fix_source`, `new_source`, `review_source`, `triage_run` and `blocks_source`.

Every tool call is written to `tool-use.log` in the settings folder, and Settings shows the last ones.

## CI

`repodex ci` checks a repository the way a pull request needs.

- File checks: `versioning.json` parses, ids are not used twice, every `index.js` parses, sha256 matches, name and version are there, the hosts list is not empty.
- With `--changed <base>`, only the sources changed since that git base are checked, and a changed `index.js` must come with a new version.
- Then the sources run, as in Check all. `--quick` runs only the main steps, `--files-only` skips this.

Inside GitHub Actions the problems show as notes on the files, at the line of the entry in `versioning.json` or of the syntax error, and a table goes to the run's summary.
`--junit <file>` writes a test report.
It ends with exit code 1 when something is broken. `--fail-on warn` also fails on warnings.
AI apps get the same checks through the `ci_check` tool.

`repodex ci init <repo>` writes `.github/workflows/repodex.yml` into a source repository.
That workflow installs the Linux build of RepoDex from this project's releases, checks the changed sources on every pull request, and checks every source once a day.
It needs a release with the Linux file first.

## Build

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

### Rust

The browser helper in `webhelper` is a Rust program, so building the app needs Rust (`cargo`).
On Linux it also needs the WebKitGTK headers: `libwebkit2gtk-4.1-dev libgtk-3-dev libsoup-3.0-dev libjavascriptcoregtk-4.1-dev`.
`./gradlew :app:copyWebHelper` builds it alone.
The Windows setup file also has a Rust launcher, in `app/launcher`.

### GitHub build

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

## License

MIT. See [LICENSE](LICENSE).
It keeps the copyright notice of Hashiri and Tsukuri, both by not-akari.
