# CI

[Back to the README](../README.md)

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
