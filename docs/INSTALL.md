# Install

[Back to the README](../README.md)

**Windows**: download `RepoDex-<version>-setup.exe` from the releases and run it.
It installs for your user only and needs no admin rights.
The app goes to `%LOCALAPPDATA%\Programs\RepoDex`.

**Mac**: open `RepoDex-<version>-mac-arm64.dmg` and drag RepoDex to Applications.
The app is signed but not notarised by Apple yet, so macOS stops it the first time.
Open System Settings, Privacy & Security, and click Open Anyway. You only do this once.
If you would rather use a terminal:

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

## The hidden browser

The hidden browser is a small helper, `repodex-web`, on the web view the system already has: WebView2 on Windows, WebKit on Mac, WebKitGTK on Linux.
It comes inside every package.
Where it cannot run, RepoDex uses the Chrome or Edge on the computer instead (Chromium and Brave work too), over the DevTools protocol.
Both keep a profile of their own, so passed bot checks stay apart from your own browsing.
Without either, everything else works and pages that need a browser fail with a clear message.
