import os
import re
import shutil
import subprocess
import sys
import threading
import time
from pathlib import Path


stages = {
    "Downloading https://services.gradle.org/distributions/": "Downloading Gradle",
    "Calculating task graph": "Configuring Gradle",
    "> Task :shared:downloadKotlinNativeDistribution": "Preparing Kotlin/Native",
    "Downloading dependency https://download.jetbrains.com/": "Downloading native dependencies",
    "> Task :shared:compileKotlinIosSimulatorArm64": "Compiling shared code",
    "> Task :shared:linkReleaseFrameworkIosSimulatorArm64": "Linking the release framework",
    "ComputeTargetDependencyGraph": "Resolving Xcode targets",
    "PhaseScriptExecution": "Embedding the shared framework",
    "SwiftCompile": "Compiling Swift",
    "CompileAssetCatalog": "Compiling assets",
    "Ld ": "Linking native executables",
    "ValidateEmbeddedBinary": "Validating embedded extension",
    "Validate ": "Validating application",
}
failures = {
    "No space left on device": "Insufficient disk space",
    "OutOfMemoryError": "JVM out of memory",
    "daemon disappeared": "Gradle daemon exited unexpectedly",
    "Could not resolve": "Dependency resolution failed",
    "Could not download": "Dependency download failed",
    "Undefined symbols for architecture": "Native linker found undefined symbols",
    "xcodebuild: error:": "Xcode project or destination error",
    "Compilation failed": "Compiler error",
}
started = time.monotonic()
finished = threading.Event()
root = Path(__file__).resolve().parents[2]
tracked = set(subprocess.run(["git", "ls-files", "-z"], cwd=root, text=True, stdout=subprocess.PIPE,
                             stderr=subprocess.DEVNULL).stdout.split("\0"))
diagnostics = set()


def compiler_error(line):
    if "error:" not in line and not line.startswith("e: "):
        return None
    match = re.match(r"(?:e:\s*)?(?:file://)?([^:\n]{1,512}\.(swift|kts?)):([1-9][0-9]{0,5})(?=[:\s])", line.strip())
    if not match:
        return None
    category = "Swift compiler error" if match[2] == "swift" else "Kotlin compiler error"
    path = match[1] if match[1] in tracked else os.path.relpath(match[1], root)
    if path in tracked and re.fullmatch(r"[a-zA-Z0-9_./-]{1,180}", path):
        return f"{category} at {path}:{match[3]}"
    return category


def report(message):
    print(f"{time.monotonic() - started:.0f}s: {message}", flush=True)


def heartbeat():
    while not finished.wait(60):
        report(f"Build still running; {shutil.disk_usage('.').free // 2**20} MiB free")


report("Starting build")
threading.Thread(target=heartbeat, daemon=True).start()
with subprocess.Popen(sys.argv[1:], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, errors="replace") as build:
    for line in build.stdout:
        phase = next((key for key in stages if line.startswith(key)), None)
        if phase:
            report(stages.pop(phase))
        failure = next((key for key in failures if key in line), None)
        if failure:
            report(failures.pop(failure))
        if len(diagnostics) < 3:
            diagnostic = compiler_error(line)
            if diagnostic:
                diagnostics.add(diagnostic)
    status = build.wait()
finished.set()
if status:
    for diagnostic in sorted(diagnostics):
        report(diagnostic)
report(f"Finished with status {status}")
sys.exit(status if status >= 0 else 128 - status)
