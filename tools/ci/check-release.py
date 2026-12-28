#!/usr/bin/env python3
import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
import tempfile
import zipfile
from pathlib import Path


def run(*args):
    return subprocess.check_output(args, text=True).strip()


def require(ok, message):
    if not ok:
        raise SystemExit(message)


def api(path):
    return json.loads(run("gh", "api", f"repos/{os.environ['GITHUB_REPOSITORY']}/{path}"))


def version(ref):
    config = run("git", "show", f"{ref}:androidApp/build.gradle.kts")
    name = re.search(r'^\s*versionName\s*=\s*"([^"]+)"\s*$', config, re.MULTILINE)
    code = re.search(r"^\s*versionCode\s*=\s*(\d+)\s*$", config, re.MULTILINE)
    require(name and code, f"Cannot read Android version at {ref}")
    return name[1], int(code[1])


def check(tag, local=False):
    require(re.fullmatch(r"v(0|[1-9]\d*)(\.(0|[1-9]\d*)){2}", tag, re.ASCII), "Expected vMAJOR.MINOR.PATCH")
    sha = run("git", "rev-parse", "HEAD")
    require(sha == api("commits/refs/heads/main")["sha"], "Only the current main commit can be released")
    if local:
        require(not run("git", "status", "--porcelain") and run("git", "rev-parse", "--is-shallow-repository") == "false",
                "Use a clean, full checkout of reviewed main with all tags")
    else:
        require(sha == run("git", "rev-parse", os.environ["GITHUB_SHA"] + "^{commit}"), "Wrong checkout")
        ref = os.environ["GITHUB_REF"]
        if os.environ["GITHUB_EVENT_NAME"] == "push":
            require(ref == f"refs/tags/{tag}" and api(f"commits/{ref}")["sha"] == sha, "Tag moved")
            require(os.environ["GITHUB_REF_PROTECTED"] == "true", "Protect release tags before signing")
        else:
            require(os.environ["GITHUB_EVENT_NAME"] == "workflow_dispatch" and ref == "refs/heads/main",
                    "Run the dry run on main")
            require(not run("git", "tag", "--list", tag), "This tag already exists")

    name, code = version("HEAD")
    require(f"v{name}" == tag, "Tag must match Android versionName")
    previous = run("git", "tag", "--merged", "HEAD", "--sort=-version:refname", "--list", "v*").splitlines()
    last = next((t for t in previous if t != tag and re.fullmatch(r"v\d+\.\d+\.\d+", t)), None)
    old_name, old_code = version(f"refs/tags/{last}") if last else ("0.1.2", 3)
    require(tuple(map(int, name.split("."))) > tuple(map(int, old_name.split("."))) and code > old_code,
            f"Increase both versionName and versionCode over {old_name} ({old_code})")
    require(any(pr["merged_at"] and pr["base"]["ref"] == "main" and pr["merge_commit_sha"] == sha
                for pr in api(f"commits/{sha}/pulls")), "Main must be the result of a merged PR")
    runs = api(f"actions/workflows/ci.yml/runs?branch=main&event=push&head_sha={sha}&per_page=1")["workflow_runs"]
    require(runs and runs[0]["conclusion"] == "success", "Wait for successful Mobile CI on this main SHA")
    print(f"Mewnth {name} ({code}) from {sha}")
    return name, code, sha, runs[0]


def payload(apk):
    with zipfile.ZipFile(apk) as archive:
        return [(entry.filename, entry.compress_type, hashlib.sha256(archive.read(entry)).digest())
                for entry in archive.infolist()]


def local_release(args):
    require(not os.environ.get("GITHUB_ACTIONS"), "Local release is not available in Actions")
    require(not any(key.startswith("MEWNTH_KEY") for key in os.environ), "Keep signing credentials off this machine")
    repo = os.environ["GITHUB_REPOSITORY"] = "shubhu121/mewnth"
    metadata = json.loads(run("gh", "api", f"repos/{repo}"))
    require(metadata["private"] and metadata["full_name"] == repo, "Local release requires the private Mewnth repository")
    require(run("gh", "api", "user", "--jq", ".login") == metadata["owner"]["login"], "Use the owner's gh session")
    require(Path.cwd() == Path(run("git", "rev-parse", "--show-toplevel")), "Run from the root of the reviewed checkout")
    name, code, sha, ci = check(args.local, local=True)
    outside = (args.export or args.signed).resolve()
    require(not outside.is_relative_to(Path.cwd()), "Use a file outside the checkout")
    with tempfile.TemporaryDirectory() as folder:
        work = Path(folder)
        run("gh", "run", "download", str(ci["id"]), "--repo", repo, "--name", "android-signing-input", "--dir", folder)
        original = work / "signing-input.bin"
        with zipfile.ZipFile(original) as archive:
            revision = archive.read("META-INF/version-control-info.textproto").decode()
            require(f'revision: "{sha}"' in revision, "CI input is not from this commit")
        if args.export:
            with outside.open("xb") as output:
                output.write(original.read_bytes())
            print("Exported CI input for offline signing only. No release created.")
            return

        apk = work / f"Mewnth-{name}.apk"
        shutil.copyfile(outside, apk)
        require(payload(original) == payload(apk), "Signed APK payload differs from the verified CI build")
        checksum = work / f"{apk.name}.sha256"
        checksum.write_text(f"{hashlib.sha256(apk.read_bytes()).hexdigest()}  {apk.name}\n")
        subprocess.run(["tools/ci/check-apk.sh", name, str(code), str(apk)], check=True)
        subprocess.run(["sha256sum", "--check", checksum.name], cwd=work, check=True)
        if not args.draft:
            print("Dry run passed. No release created.")
            return

        require(api("commits/refs/heads/main")["sha"] == sha == api(f"commits/refs/tags/{args.local}")["sha"],
                "Main and the existing release tag must still match the tested commit")
        require(json.loads(run("gh", "api", f"repos/{repo}"))["private"], "Repository is no longer private")
        subprocess.run(["gh", "release", "create", args.local, str(apk), str(checksum), "--repo", repo,
                        "--draft", "--verify-tag", "--title", f"Mewnth {name}", "--generate-notes", "--notes",
                        f"Android {name} (build {code}) · {sha}. Not an in-place update for debug-signed previews. "
                        f"Verify with: sha256sum -c {checksum.name}"], check=True)


def main():
    parser = argparse.ArgumentParser(allow_abbrev=False)
    parser.add_argument("--local", metavar="vX.Y.Z")
    files = parser.add_mutually_exclusive_group()
    files.add_argument("--export", type=Path, help="Export the verified CI input for offline signing")
    files.add_argument("--signed", type=Path, help="Check a locally signed APK on an emulator")
    parser.add_argument("--draft", action="store_true", help="Create a private draft after verification")
    args = parser.parse_args()
    if args.local is not None:
        require(args.export or args.signed, "Choose --export or --signed")
        require(not args.draft or args.signed, "Only a verified --signed APK can become a draft")
        local_release(args)
    else:
        require(not (args.export or args.signed or args.draft), "Local options require --local vX.Y.Z")
        require(os.environ.get("RELEASE_TAG"), "Run with --local vX.Y.Z --export FILE or --signed APK")
        name, code, sha, _ = check(os.environ["RELEASE_TAG"])
        with Path(os.environ["GITHUB_OUTPUT"]).open("a") as output:
            print(f"version={name}\ncode={code}\nsha={sha}", file=output)


if __name__ == "__main__":
    main()
