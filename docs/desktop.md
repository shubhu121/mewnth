# Mewnth Desk

Build the native Rust + GPUI calendar from a full checkout. The artwork, fonts
and their licenses come from `shared/src/commonMain/composeResources/files/themes`
at build time. Leave that directory in place. No mobile toolchain is needed.

Select a date to see its day, or the year to browse all twelve months. Select
anywhere on a theme card to change the calendar. Stickers belong to their
dates and keep their original design when you change themes.

Create an event or open one to edit it. The editor supports single-day
all-day and timed events. Tab and Shift+Tab move between fields. Enter
dates as `YYYY-MM-DD`; times accept `9:30`, `930` or `2pm`. Use Up/Down
on the date or time to step by a day or 15 minutes. Ctrl+S saves, Esc
cancels, and deleting an existing event requires confirmation.

## Run on Windows

On Windows 11 x64, install [rustup](https://rustup.rs/) and the
[Visual Studio Build Tools](https://visualstudio.microsoft.com/downloads/)
**Desktop development with C++** workload. Include the MSVC x64 tools and a
Windows 11 SDK with `rc.exe` and `fxc.exe`. Use an interactive Windows desktop.

In PowerShell at the repository root:

```powershell
cd desktop
$env:RUSTUP_TOOLCHAIN = '1.100.0-x86_64-pc-windows-msvc'
rustup toolchain install $env:RUSTUP_TOOLCHAIN --profile minimal
cargo run --locked --release
```

GPUI 0.3.0 compiles its Direct3D shaders with `fxc.exe` and embeds them in the
executable. If SDK discovery fails, set `GPUI_FXC_PATH` to the compiler file,
not its directory, then retry. For example, for SDK 10.0.26100.0:

```powershell
$env:GPUI_FXC_PATH = "${env:ProgramFiles(x86)}\Windows Kits\10\bin\10.0.26100.0\x64\fxc.exe"
Test-Path -LiteralPath $env:GPUI_FXC_PATH
```

Use your installed SDK version. Leave `GPUI_SHADERS_DIR` unset; it would bypass
shader compilation.

## Verify a change

Close the app first. From the same `desktop` directory and shell, using x64
[PowerShell 7.4+](https://learn.microsoft.com/powershell/scripting/install/installing-powershell-on-windows):

```powershell
cargo build --locked --release --bin mewnth-desk
cargo test --locked --release --workspace
pwsh -NoProfile -File ..\tools\desktop\smoke-windows.ps1
```

Use a test account without personal calendar data. Keep the desktop unlocked
and the window unobstructed. The check starts `target\release\mewnth-desk.exe`
directly with only Windows system directories on `PATH`. It checks that the
process owns a responsive **Mewnth Desk** GPUI window, confirms Direct3D 11 is
loaded, samples the client area for a nonblank frame and closes the window.
Inspect `target\windows-smoke\window.png` for the rendered calendar and
`launch.json` beside it for the executable and frame hashes and clean exit.
The color check catches a blank surface, not layout defects.

**Mewnth Desk on Windows** runs on same-repository pull requests that change
desktop code, theme resources or these checks. It uses read-only repository
permissions. It builds the 16 Direct3D shaders from source and checks that
none is empty. The run summary records the tested commit, executable SHA-256
and, on a successful launch, the window report. On a PR the tested commit is
the proposed merge. The check rejects a binary that changed after the build.
No executable or screenshot is uploaded.

Build and launch are separate checks. GPUI needs a visible window station and
a DXGI adapter supporting Direct3D 11 at feature level 10.1 or higher with
structured buffers. A hosted Windows Server VM may expose a software adapter,
but a usable desktop and renderer are not guaranteed. If launch fails, the
workflow fails. A successful build or a Linux screenshot is **not** evidence
of a Windows launch. Reproduce on an interactive Windows 11 machine and inspect
the frame before claiming Windows UI coverage.

## Linux development

Use a live X11 or Wayland session and a Vulkan driver. On Ubuntu 24.04 the
prerequisites include `build-essential`, `pkg-config`, `libfontconfig-dev`,
`libfreetype-dev`, `libxkbcommon-dev`, `libxkbcommon-x11-dev`, `libxcb-xkb-dev`,
`libx11-xcb-dev`, `libwayland-dev` and `libvulkan1`. Mesa's software Vulkan
driver is available in `mesa-vulkan-drivers` if there is no hardware adapter.
From the repository root with rustup installed:

```sh
cd desktop
rustup toolchain install 1.100.0 --profile minimal --component rustfmt,clippy
cargo fmt --all --check
cargo clippy --locked --workspace --all-targets -- -D warnings
cargo test --locked --release --workspace
cargo run --locked --release
```

## Local data and licensing

The desktop app uses its own SQLite database. On Windows it is
`Mewnth Desk\desk.sqlite3` under the user's Local App Data folder. On Linux
it is `$XDG_DATA_HOME/mewnth-desk/desk.sqlite3`, normally
`~/.local/share/mewnth-desk/desk.sqlite3`. For an isolated Linux test, run
`XDG_DATA_HOME="$(mktemp -d)" cargo run --locked --release`. Local calendar
dates and times do not shift with the time zone. There is no phone, system
calendar or network sync.

The original program code is GPL-3.0-only. This does **not** license the
illustrations, stickers or Mewnth branding for separate reuse. The bundled
fonts retain their SIL Open Font License 1.1 notices (`OFL-*.txt` in the
theme folders). GPUI and other dependencies retain their own licenses.
Check the repository notices and the resolved Cargo dependencies before
redistributing a build.
