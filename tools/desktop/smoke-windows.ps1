#Requires -Version 7.4
$ErrorActionPreference = 'Stop'
if (-not $IsWindows -or [System.Runtime.InteropServices.RuntimeInformation]::ProcessArchitecture -ne 'X64') {
    throw 'Run the smoke check in x64 PowerShell on Windows.'
}

$target = Join-Path $PSScriptRoot '../../desktop/target'
$out = New-Item -ItemType Directory -Force -Path "$target/windows-smoke"
$png = Join-Path $out.FullName 'window.png'
$json = Join-Path $out.FullName 'launch.json'
[IO.File]::Delete($png)
[IO.File]::Delete($json)
$exe = Get-Item -LiteralPath "$target/release/mewnth-desk.exe"
$hash = (Get-FileHash -LiteralPath $exe.FullName -Algorithm SHA256).Hash
if ($env:MEWNTH_BUILD_SHA256 -and $hash -ne $env:MEWNTH_BUILD_SHA256) {
    throw 'The release executable changed after the build.'
}
if (-not [Environment]::UserInteractive -or [Diagnostics.Process]::GetCurrentProcess().SessionId -eq 0) {
    throw 'No interactive Windows desktop. The build alone does not verify launch.'
}

Add-Type -Namespace Desk -Name Window -MemberDefinition @'
    [DllImport("user32.dll")] public static extern IntPtr SetThreadDpiAwarenessContext(IntPtr context);
    [DllImport("user32.dll")] public static extern IntPtr GetForegroundWindow();
    [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr hwnd);
    [DllImport("user32.dll")] public static extern bool IsIconic(IntPtr hwnd);
    [DllImport("user32.dll")] public static extern bool GetClientRect(IntPtr hwnd, out System.Drawing.Rectangle rect);
    [DllImport("user32.dll")] public static extern bool ClientToScreen(IntPtr hwnd, ref System.Drawing.Point origin);
    [DllImport("user32.dll")] public static extern IntPtr WindowFromPoint(System.Drawing.Point point);
    [DllImport("user32.dll", CharSet = CharSet.Unicode)]
    public static extern int GetClassName(IntPtr hwnd, System.Text.StringBuilder name, int length);
'@

function Save-DeskFrame([IntPtr]$Window) {
    $rect = [Drawing.Rectangle]::Empty
    $origin = [Drawing.Point]::Empty
    if (-not [Desk.Window]::GetClientRect($Window, [ref]$rect) -or
        -not [Desk.Window]::ClientToScreen($Window, [ref]$origin) -or
        $rect.Width -lt 320 -or $rect.Height -lt 240) { return }
    $center = [Drawing.Point]::new($origin.X + $rect.Width / 2, $origin.Y + $rect.Height / 2)
    if ([Desk.Window]::WindowFromPoint($center) -ne $Window) { return }

    $bitmap = [Drawing.Bitmap]::new($rect.Width, $rect.Height)
    try {
        $graphics = [Drawing.Graphics]::FromImage($bitmap)
        try {
            $graphics.CopyFromScreen($origin, [Drawing.Point]::Empty, $rect.Size)
        } finally {
            $graphics.Dispose()
        }
        if ([Desk.Window]::GetForegroundWindow() -ne $Window) { return }
        $colors = [Collections.Generic.HashSet[int]]::new()
        for ($y = 64; $y -lt $rect.Height - 16; $y += 12) {
            for ($x = 16; $x -lt $rect.Width - 16; $x += 12) {
                [void]$colors.Add($bitmap.GetPixel($x, $y).ToArgb() -band 0xf0f0f0)
            }
        }
        if ($colors.Count -lt 20) { return }
        $bitmap.Save($png, [Drawing.Imaging.ImageFormat]::Png)
        return @{ width = $rect.Width; height = $rect.Height; sampledColors = $colors.Count }
    } finally {
        $bitmap.Dispose()
    }
}

$start = [Diagnostics.ProcessStartInfo]::new($exe.FullName)
$start.UseShellExecute = $false
$start.CreateNoWindow = $true
$start.WorkingDirectory = $exe.DirectoryName
$start.Environment['PATH'] = "$env:SystemRoot\System32;$env:SystemRoot"
[void]$start.Environment.Remove('GPUI_FXC_PATH')
$app = [Diagnostics.Process]::Start($start)
$dpi = [IntPtr]::Zero
try {
    $dpi = [Desk.Window]::SetThreadDpiAwarenessContext([IntPtr](-4))
    $timer = [Diagnostics.Stopwatch]::StartNew()
    $frame = $null
    while ($timer.Elapsed.TotalSeconds -lt 45) {
        Start-Sleep -Milliseconds 500
        $app.Refresh()
        if ($app.HasExited) { throw "Mewnth Desk exited before rendering (exit $($app.ExitCode))." }
        $window = $app.MainWindowHandle
        $waitingFor = 'a visible main window titled Mewnth Desk'
        if ($window -eq [IntPtr]::Zero -or $app.MainWindowTitle -cne 'Mewnth Desk') { continue }
        $class = [Text.StringBuilder]::new(128)
        [void][Desk.Window]::GetClassName($window, $class, $class.Capacity)
        $waitingFor = 'a responsive, non-minimized GPUI window'
        if ($class.ToString() -cne 'Zed::Window' -or [Desk.Window]::IsIconic($window) -or -not $app.Responding) { continue }
        if ([Desk.Window]::GetForegroundWindow() -ne $window) {
            $waitingFor = 'foreground focus'
            [void][Desk.Window]::SetForegroundWindow($window)
            continue
        }
        $waitingFor = 'an unobstructed, nonblank client frame'
        $frame = Save-DeskFrame $window
        if ($frame) { break }
    }
    if (-not $frame) { throw "Timed out waiting for $waitingFor. Check the interactive desktop and D3D11 support." }
    if ($app.Modules.ModuleName -notcontains 'd3d11.dll') { throw 'The GPUI process did not load Direct3D 11.' }
    $report = [ordered]@{
        executableSha256 = $hash
        capturedAtUtc = [DateTime]::UtcNow.ToString('o')
        processId = $app.Id
        title = $app.MainWindowTitle
        windowClass = $class.ToString()
        renderer = 'D3D11'
        client = $frame
        pngSha256 = (Get-FileHash -LiteralPath $png -Algorithm SHA256).Hash
    }
    if (-not $app.CloseMainWindow() -or -not $app.WaitForExit(10000) -or $app.ExitCode -ne 0) {
        throw 'Mewnth Desk did not close cleanly.'
    }
    $report.exitCode = $app.ExitCode
    $text = $report | ConvertTo-Json
    $text | Tee-Object -FilePath $json
    if ($env:GITHUB_STEP_SUMMARY) {
        @('Verified GPUI window and clean exit:', '```json', $text, '```') >> $env:GITHUB_STEP_SUMMARY
    }
} finally {
    if ($dpi -ne [IntPtr]::Zero) { [void][Desk.Window]::SetThreadDpiAwarenessContext($dpi) }
    if (-not $app.HasExited) { $app.Kill() }
    $app.Dispose()
}
