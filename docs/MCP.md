# MCP

[Back to the README](../README.md)

`repodex mcp` is a local MCP server for AI apps such as Claude, Cursor, VS Code and Codex.
It talks over stdin and stdout and never opens a port.

## Add it to an AI app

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

## What AI apps may do

Reading and running are always allowed.
Four switches in Settings decide the rest.
A tool that is off is not shown to the AI app at all.

| Switch | Default | Tools |
| --- | --- | --- |
| Use the browser | on | the `browser_` tools that drive RepoDex's own browser window |
| Change files | on | write and edit files, new and copied sources, entries, versions, hashes, block sources, downloads |
| Use git | off | commit, pull, push |
| Delete sources | off | delete a source, which still needs `confirm` |

Tools only open files inside a folder with `versioning.json`, and never inside `.git`.
Tools that change things run one at a time, in the order they came.

## Tools

| Group | Tools |
| --- | --- |
| Guide | `guide` |
| Run | `list_sources`, `source_info`, `source_settings`, `set_source_setting`, `run_method`, `call_method`, `eval_js`, `shape_check` |
| Check | `check_source`, `check_all`, `ci_check`, `last_run`, `run_history`, `source_history` |
| Files | `list_files`, `read_file`, `write_file`, `edit_file`, `undo_change`, `search_code`, `syntax_check` |
| Entries | `get_entry`, `update_entry`, `bump_version`, `hashes`, `fix_hashes`, `new_source`, `copy_source`, `delete_source` |
| Web | `fetch_url`, `test_selector`, `find_search`, `render_page`, `solve_check`, `browser_log` |
| Browser | `browser_open`, `browser_read`, `browser_click`, `browser_type`, `browser_go`, `browser_requests`, `browser_selector`, `browser_script` |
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

## The browser

With the `browser_` tools an AI app works in RepoDex's own browser window, so it needs no other browser to look into a site.
It is the browser sources use, with the same cookies and passed bot checks.
The window opens once, stays open between calls, and closes with `browser_go`, or when you close it. You can use it at the same time.

- `browser_open` and `browser_read` give the headings and everything that can be clicked, numbered. After a click only what changed is told, to keep answers short.
- `browser_requests` lists what the page's scripts asked for, with what was sent and what came back. This is where a site's API shows.
- `browser_read` with `parts` finds the lists of a page with their selectors, and with `data` the JSON inside it.
- `browser_selector` tries a selector in the browser and on what a source gets, and says whether a plain request is enough.

Bot checks, logins and passwords stay with you. The tools never fill in a password field, and passwords are left out of the requests they show.
An AI app does see the pages it opens, also on a site you signed in to in that window. Turn the switch off to keep it out.

## Guide, resources and prompts

The guide tells an AI app how to work: which tools to call for each job, the source format, the App API, a whole example source, checks and blocks.
The API part is made from the same list the editor suggests from.
Read it with the `guide` tool, as `repodex://guide/<topic>` resources, or with `repodex guide` in a terminal. Topics: `workflow`, `format`, `api`, `example`, `checks`, `blocks`.

Apps that ask for suggestions while a prompt is filled in get source ids, topics and repositories.

Other resources: `repodex://source/<id>` for a source's code and `repodex://run/last` for the last check run.

Prompts: `fix_source`, `new_source`, `review_source`, `triage_run` and `blocks_source`.

Every tool call is written to `tool-use.log` in the settings folder, and Settings shows the last ones.
