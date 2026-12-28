#!/usr/bin/env python3
import json
import os
import re
import subprocess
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


def main():
    tag = os.environ["RELEASE_TAG"]
    require(re.fullmatch(r"v(0|[1-9]\d*)(\.(0|[1-9]\d*)){2}", tag, re.ASCII), "Expected vMAJOR.MINOR.PATCH")
    sha = run("git", "rev-parse", "HEAD")
    require(sha == run("git", "rev-parse", os.environ["GITHUB_SHA"] + "^{commit}"), "Wrong checkout")
    require(sha == api("commits/refs/heads/main")["sha"], "Only the current main commit can be released")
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
    with Path(os.environ["GITHUB_OUTPUT"]).open("a") as output:
        print(f"version={name}\ncode={code}\nsha={sha}", file=output)


if __name__ == "__main__":
    main()
