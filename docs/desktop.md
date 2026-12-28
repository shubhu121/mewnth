# Mewnth Desk on Windows

Build the native Rust + GPUI calendar from a full checkout. The artwork, fonts
and their licenses come from `shared/src/commonMain/composeResources/files/themes`
at build time. Leave that directory in place. No mobile toolchain is needed.

## Run from source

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
permissions. The run summary records the tested commit, executable SHA-256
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
