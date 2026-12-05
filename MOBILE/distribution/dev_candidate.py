"""Trusted APF Dev distribution gate. Never execute this file from a PR checkout."""
import argparse
import base64
import json
import os
from pathlib import Path
import re
import subprocess

REPO = "Ced59/AmusementParkProject"
REPO_ID = 709471281
OWNER_ID = 48866272
CI_WORKFLOW_ID = 282483164
CI_PATH = ".github/workflows/production.yml"
REVIEW_BOT_ID = 199175422
LEDGER = "refs/tags/mobile/dev/build/"
REQUIRED_JOBS = (
    "Required CI", "Classify changes and test CI policy", "Mobile version and policy",
    "Mobile Android build and tests", "Mobile iOS simulator build and tests",
)


def require(condition, message):
    if not condition:
        raise ValueError(message)


def sha(value):
    require(isinstance(value, str) and re.fullmatch(r"[a-f0-9]{40}", value), "Invalid commit SHA")
    return value


def positive(value):
    require(re.fullmatch(r"[1-9][0-9]{0,18}", str(value)), "Invalid numeric identifier")
    return int(value)


def api(path, *args):
    return json.loads(subprocess.check_output(
        ["gh", "api", "repos/" + REPO + "/" + path, *args], text=True
    ))


def verify_run(run):
    require(run.get("workflow_id") == CI_WORKFLOW_ID and run.get("path") == CI_PATH,
            "Not the approved CI workflow")
    require((run.get("repository") or {}).get("id") == REPO_ID
            and (run.get("head_repository") or {}).get("id") == REPO_ID, "Foreign repository")
    require(run.get("status") == "completed" and run.get("conclusion") == "success", "Source CI not green")
    require(run.get("event") in ("pull_request", "push"), "Unsupported source event")
    sha(run["head_sha"])
    positive(run["run_attempt"])


def verify_jobs(payload):
    jobs = payload["jobs"]
    require(payload["total_count"] == len(jobs), "Incomplete CI job list")
    for name in REQUIRED_JOBS:
        matches = [j for j in jobs if j["name"] == name]
        require(len(matches) == 1 and matches[0]["status"] == "completed"
                and matches[0]["conclusion"] == "success", "CI job not green: " + name)


def verify_review(comments, head):
    states = []
    for comment in comments:
        if (comment.get("user") or {}).get("id") != REVIEW_BOT_ID:
            continue
        if (comment.get("performed_via_github_app") or {}).get("slug") != "chatgpt-codex-connector":
            continue
        marker = re.search(r"<!-- codex-review-state:v1 (\{[^\n]*\}) -->", comment.get("body") or "")
        if marker:
            states.append(json.loads(marker[1]))
    require(len(states) == 1, "Missing or ambiguous authenticated Codex summary")
    state = states[0]
    review = state.get("code_review") or {}
    require(review.get("commit_sha") == head and review.get("status") == "completed"
            and review.get("has_unresolved_findings") is False, "Code review is not clear for this head")
    security = state.get("security_review") or {}
    if security.get("status") is not None:
        require(security.get("commit_sha") == head and security.get("status") == "completed"
                and security.get("has_unresolved_findings") is False, "Security review is not clear for this head")


def verify_pr(pr, source, master, requested_pr):
    require(pr.get("state") == "open" and pr.get("draft") is False, "PR is not ready for review")
    require(pr["base"]["ref"] == "master" and pr["base"]["sha"] == master, "PR base changed")
    require(pr["base"]["repo"]["id"] == REPO_ID and pr["head"]["repo"]["id"] == REPO_ID, "Foreign PR")
    require(pr["head"]["sha"] == source["head_sha"], "PR head changed")
    records = source["pull_requests"]
    require(len(records) == 1, "Ambiguous source PR")
    record = records[0]
    require(record["number"] == pr["number"] and record["head"]["sha"] == source["head_sha"]
            and record["base"]["sha"] == master, "CI does not match the current PR head/base")
    if requested_pr:
        require(requested_pr == pr["number"], "Comment is on a different PR")


def requested_source():
    event = os.environ["GITHUB_EVENT_NAME"]
    require(os.environ["GITHUB_REPOSITORY"] == REPO
            and os.environ["GITHUB_REF"] == "refs/heads/master", "Trusted master only")
    require(os.environ["GITHUB_RUN_ATTEMPT"] == "1", "Use a fresh request, not a workflow rerun")
    if event == "issue_comment":
        payload = json.loads(Path(os.environ["GITHUB_EVENT_PATH"]).read_text())
        comment = payload["comment"]
        require(comment["user"]["id"] == OWNER_ID and comment["author_association"] == "OWNER"
                and payload["issue"].get("pull_request"), "Owner PR comment required")
        match = re.fullmatch(r"/apf-dev-apk ([1-9][0-9]{0,18})", comment["body"].strip())
        require(match, "Expected /apf-dev-apk SOURCE_RUN_ID")
        return positive(match[1]), positive(payload["issue"]["number"])
    require(event == "workflow_dispatch", "Unsupported distribution request")
    require(os.environ["GITHUB_ACTOR_ID"] == str(OWNER_ID), "Owner dispatch required")
    return positive(os.environ["SOURCE_RUN_ID"]), None


def version_code(run_number, baseline):
    result = 10000 + positive(run_number)
    require(isinstance(baseline, int) and not isinstance(baseline, bool)
            and 1 <= baseline <= result <= 2100000000, "Invalid Dev allocation")
    return result


def verify_environment(environment, policies):
    policy = environment.get("deployment_branch_policy") or {}
    require(environment.get("name") == "apf-dev-signing"
            and policy.get("custom_branch_policies") is True
            and policy.get("protected_branches") is False,
            "Configure a dedicated custom master-only signing environment")
    require(environment.get("can_admins_bypass") is not True, "Disable administrator bypass")
    branches = policies.get("branch_policies") or []
    require(policies.get("total_count") == len(branches) == 1
            and branches[0].get("name") == "master"
            and branches[0].get("type", "branch") == "branch",
            "Signing environment must allow only the master branch")
    reviewers = [r for r in environment.get("protection_rules", [])
                 if r.get("type") == "required_reviewers"]
    require(len(reviewers) == 1 and reviewers[0].get("prevent_self_review") is False,
            "Require owner approval for every signature")
    allowed = reviewers[0].get("reviewers") or []
    require(len(allowed) == 1 and allowed[0].get("type") == "User"
            and (allowed[0].get("reviewer") or {}).get("id") == OWNER_ID,
            "Only the owner may approve Dev signature")


def candidate(source_id, requested_pr):
    verify_environment(api("environments/apf-dev-signing"),
                       api("environments/apf-dev-signing/deployment-branch-policies?per_page=100"))
    source = api("actions/runs/" + str(source_id))
    verify_run(source)
    master = sha(api("git/ref/heads/master")["object"]["sha"])
    head = sha(source["head_sha"])
    attempt = positive(source["run_attempt"])
    verify_jobs(api(f"actions/runs/{source_id}/attempts/{attempt}/jobs?per_page=100"))
    pr_number = 0
    if source["event"] == "pull_request":
        require(len(source["pull_requests"]) == 1, "Missing PR association")
        pr_number = positive(source["pull_requests"][0]["number"])
        pr = api("pulls/" + str(pr_number))
        verify_pr(pr, source, master, requested_pr)
        comparison = api(f"compare/{master}...{head}")
        require(comparison["merge_base_commit"]["sha"] == master
                and comparison["status"] in ("ahead", "identical"), "Update PR from master and rerun CI")
        # A PR cannot authorize itself by changing the production gates or the signer.
        # Bootstrap such infrastructure on master after normal CI/review instead.
        files = comparison.get("files")
        require(isinstance(files, list) and 0 < len(files) < 300, "Missing or too many changed paths for verified distribution")
        for file in files:
            for path in (file["filename"], file.get("previous_filename", "")):
                require(not (path.startswith(".github/workflows/") or path.startswith("tools/ci/")
                             or path.startswith("MOBILE/distribution/")),
                        "Distribution infrastructure changes require reviewed master bootstrap")
        pages = api(f"issues/{pr_number}/comments?per_page=100", "--paginate", "--slurp")
        verify_review([comment for page in pages for comment in page], head)
    else:
        require(requested_pr is None and source["head_branch"] == "master" and head == master,
                "Bootstrap requires the current master push CI")
    manifest = json.loads(base64.b64decode(api("contents/MOBILE/release-version.json?ref=" + head)["content"]))
    version = manifest["version"]
    require(isinstance(version, str) and re.fullmatch(r"(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)", version),
            "Invalid marketing version")
    code = version_code(os.environ["GITHUB_RUN_NUMBER"], manifest["androidVersionCode"])
    return {"source_sha": head, "base_sha": master, "source_run": str(source_id),
            "source_attempt": str(attempt), "pr": str(pr_number), "version": version, "code": str(code)}


def verify_expected(values):
    for key, value in values.items():
        require(os.environ["EXPECTED_" + key.upper()] == value, "Candidate changed: " + key)


def highest_reserved(output):
    highest = 0
    for line in output.splitlines():
        commit, ref = line.split("\t")
        sha(commit)
        require(ref.startswith(LEDGER), "Unexpected ledger ref")
        number = ref.removeprefix(LEDGER)
        require(re.fullmatch(r"[1-9][0-9]{0,9}", number) and int(number) <= 2100000000, "Malformed ledger ref")
        highest = max(highest, int(number))
    return highest


def ledger_highest():
    refs = subprocess.check_output(
        ["git", "ls-remote", "--refs", "--tags", "https://github.com/" + REPO + ".git", LEDGER + "*"],
        text=True,
    )
    return highest_reserved(refs)


def reserve(values):
    # No PR checkout, no PR code, no signing key in this write-enabled job.
    code = int(values["code"])
    require(code > ledger_highest(), "Dev versionCode already allocated or older than high-water mark")
    api("git/refs", "-X", "POST", "-f", "ref=" + LEDGER + str(code), "-f", "sha=" + values["source_sha"])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("operation", choices=("prepare", "reserve", "recheck"))
    args = parser.parse_args()
    source_id, requested_pr = requested_source()
    values = candidate(source_id, requested_pr)
    if args.operation == "prepare":
        with open(os.environ["GITHUB_OUTPUT"], "a") as out:
            for key, value in values.items():
                out.write(f"{key}={value}\n")
    else:
        verify_expected(values)
        if args.operation == "reserve":
            reserve(values)
        else:
            tag = api("git/ref/tags/mobile/dev/build/" + values["code"])
            require(tag["object"]["sha"] == values["source_sha"] and ledger_highest() == int(values["code"]),
                    "Allocation missing, altered or superseded")
    print("Validated Dev candidate: " + json.dumps(values))


if __name__ == "__main__":
    main()
