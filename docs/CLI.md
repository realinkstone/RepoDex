# Command line

[Back to the README](../README.md)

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
