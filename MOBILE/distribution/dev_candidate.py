"""Trusted APF Dev distribution gate. Never execute this file from a PR checkout."""
import argparse
import base64
import json
import os
from pathlib import Path
import re
import subprocess
import time

REPO = "Ced59/AmusementParkProject"
REPO_ID = 709471281
OWNER_ID = 48866272
CI_WORKFLOW_ID = 282483164
CI_PATH = ".github/workflows/production.yml"
REVIEW_BOT_ID = 199175422
LEDGER = "refs/tags/mobile/dev/build/"
ANDROID_REQUIRED_JOBS = (
    "Classify changes and test CI policy", "Mobile version and policy",
    "Mobile Android build and tests",
)
IOS_JOB = "Mobile iOS simulator build and tests"
REQUIRED_JOBS = ("Required CI", *ANDROID_REQUIRED_JOBS, IOS_JOB)
IOS_ROUTING_JOB = "iOS qualification routing"
INDEPENDENT_REQUIRED_JOBS = ("Required CI", *ANDROID_REQUIRED_JOBS, IOS_ROUTING_JOB)


class PendingCI(ValueError):
    """Eligible internal receipt is waiting for its exact Android jobs."""


def mobile_doc(path):
    return ((path.startswith("docs/roadmaps/mobile-implementation/") and path.endswith(".md"))
            or re.fullmatch(r"docs/(?:architecture|product)/mobile-[^/]+\.md", path) is not None
            or path == "docs/roadmaps/mobile-implementation-roadmap.md")


def android_only_path(path):
    return re.match(r"^(MOBILE/|MOBILE/experiments/imp-005/)(androidApp/|shared/src/(androidMain|androidUnitTest|androidInstrumentedTest)/)", path) is not None


def documentation_path(path):
    # Match the general documentation classification in tools/ci/classify-changes.mjs.
    # This is deliberately separate from the narrower early-receipt allowlist.
    return ((path.startswith("docs/") and path.endswith(".md"))
            or path in ("README.md", "AGENTS.md")
            or (path.startswith("docs/roadmaps/world-integration/") and path.endswith(".json")))


def ios_required_for_paths(paths):
    changed = [p for p in paths if not documentation_path(p)]
    return not changed or not all(android_only_path(p) for p in changed)


def early_receipt_paths(paths):
    # Closed allowlist: no web, signing infrastructure, policy, unknown root files
    # or generic documentation. Workflow/CI changes must bootstrap on master.
    roots = ("MOBILE/", "MOBILE/experiments/imp-005/")
    prefixes = ("androidApp/", "iosApp/", "shared/", "gradle/", "scripts/")
    files = ("settings.gradle.kts", "build.gradle.kts", "gradle.properties",
             "gradlew", "gradlew.bat", ".gitignore", "README.md")
    def app_path(p):
        return p == "MOBILE/release-version.json" or any(
            p.startswith(root) and (p[len(root):].startswith(prefixes) or p[len(root):] in files)
            for root in roots)
    return bool(paths) and any(app_path(p) for p in paths) and all(
        app_path(p) or mobile_doc(p) for p in paths)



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


def verify_run(run, allow_pending=False):
    require(run.get("workflow_id") == CI_WORKFLOW_ID and run.get("path") == CI_PATH,
            "Not the approved CI workflow")
    require((run.get("repository") or {}).get("id") == REPO_ID
            and (run.get("head_repository") or {}).get("id") == REPO_ID, "Foreign repository")
    green = run.get("status") == "completed" and run.get("conclusion") == "success"
    pending = (allow_pending and run.get("event") == "pull_request"
               and run.get("status") in ("queued", "in_progress") and run.get("conclusion") is None)
    require(green or pending, "Source CI not green")
    require(run.get("event") in ("pull_request", "push"), "Unsupported source event")
    sha(run["head_sha"])
    positive(run["run_attempt"])


def verify_jobs(payload, ios_required=True, early=False, trusted_master_push=False, independent_ios=False):
    jobs = payload["jobs"]
    require(payload["total_count"] == len(jobs), "Incomplete CI job list")
    require(not (early and trusted_master_push), "Master bootstrap requires complete CI")
    if independent_ios:
        require(not any(j["name"] == IOS_JOB for j in jobs),
                "Legacy combined iOS CI cannot authorize independent qualification")
        names = (*ANDROID_REQUIRED_JOBS, IOS_ROUTING_JOB) if early else INDEPENDENT_REQUIRED_JOBS
    else:
        # Historical combined-workflow semantics retained for regression tests.
        names = ANDROID_REQUIRED_JOBS if early else REQUIRED_JOBS
    if early:
        # A known failure or cancellation always stops a new signature.
        require(not any(j["status"] == "completed" and
                        j.get("conclusion") not in ("success", "skipped") for j in jobs),
                "CI already contains a failed or cancelled job")
    for name in names:
        matches = [j for j in jobs if j["name"] == name]
        require(len(matches) <= 1, "Ambiguous CI job: " + name)
        if early and (not matches or matches[0]["status"] != "completed"):
            raise PendingCI("Android receipt waiting for " + name)
        # On an exact current master push, the trusted Required CI aggregate
        # already verified the full push-range classification, including the iOS skip.
        allowed = ("success", "skipped") if name == IOS_JOB and (not ios_required or trusted_master_push) else ("success",)
        require(len(matches) == 1 and matches[0]["status"] == "completed"
                and matches[0]["conclusion"] in allowed, "CI job not green: " + name)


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


def verify_owner_override(pr, head, override_head, early):
    # Explicit owner fallback when the Codex reviewer is unavailable (for
    # example its usage quota is exhausted). The override is bound to one
    # exact head, requires a completed green CI (never the early receipt
    # path) and an owner-authored PR. Every other gate is unchanged.
    require(sha(override_head) == head, "Owner override does not match this head")
    require(not early, "Owner override requires a completed source CI")
    require((pr.get("user") or {}).get("id") == OWNER_ID,
            "Owner override requires an owner-authored PR")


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


def automatic_enabled():
    return os.environ.get("APF_DEV_AUTO_SIGNING_ENABLED") == "true"


def authenticated_review_comment(comment):
    return ((comment.get("user") or {}).get("id") == REVIEW_BOT_ID
            and (comment.get("performed_via_github_app") or {}).get("slug") == "chatgpt-codex-connector"
            and "<!-- codex-review-state:v1 " in (comment.get("body") or ""))


def latest_pr_run(pr):
    head = sha(pr["head"]["sha"])
    result = api(f"actions/workflows/{CI_WORKFLOW_ID}/runs?event=pull_request&head_sha={head}&per_page=100")
    runs = result["workflow_runs"]
    require(result["total_count"] == len(runs), "Incomplete CI run list")
    matches = [r for r in runs if any(p["number"] == pr["number"] for p in r.get("pull_requests", []))]
    require(matches, "No CI for this PR head")
    return positive(max(matches, key=lambda r: positive(r["id"]))["id"])


def requested_source():
    event = os.environ["GITHUB_EVENT_NAME"]
    require(os.environ["GITHUB_REPOSITORY"] == REPO
            and os.environ["GITHUB_REF"] == "refs/heads/master", "Trusted master only")
    require(os.environ["GITHUB_RUN_ATTEMPT"] == "1", "Use a fresh request, not a workflow rerun")
    if event in ("issue_comment", "workflow_run"):
        payload = json.loads(Path(os.environ["GITHUB_EVENT_PATH"]).read_text())
        if event == "workflow_run":
            require(automatic_enabled() and payload["action"] in ("in_progress", "completed"),
                    "Automatic CI trigger disabled")
            run = payload["workflow_run"]
            verify_run(run, allow_pending=payload["action"] == "in_progress")
            require(run["event"] == "pull_request" and len(run["pull_requests"]) == 1,
                    "Automatic builds require exactly one PR")
            return positive(run["id"]), positive(run["pull_requests"][0]["number"]), True, None
        comment = payload["comment"]
        require(payload["issue"].get("pull_request"), "PR comment required")
        number = positive(payload["issue"]["number"])
        if (payload["action"] == "created" and comment["user"]["id"] == OWNER_ID
                and comment["author_association"] == "OWNER"):
            body = comment["body"].strip()
            match = re.fullmatch(r"/apf-dev-apk ([1-9][0-9]{0,18})", body)
            if match:
                return positive(match[1]), number, False, None
            match = re.fullmatch(r"/apf-dev-apk override ([1-9][0-9]{0,18}) ([a-f0-9]{40})", body)
            require(match, "Expected /apf-dev-apk SOURCE_RUN_ID or /apf-dev-apk override SOURCE_RUN_ID HEAD_SHA")
            return positive(match[1]), number, False, sha(match[2])
        require(automatic_enabled() and payload["action"] in ("created", "edited")
                and authenticated_review_comment(comment), "Authenticated automatic review trigger required")
        # Subsequent trusted jobs use the exact source chosen in prepare, never a new candidate.
        expected = os.environ.get("EXPECTED_SOURCE_RUN")
        return (positive(expected) if expected else latest_pr_run(api(f"pulls/{number}"))), number, True, None
    require(event == "workflow_dispatch", "Unsupported distribution request")
    require(os.environ["GITHUB_ACTOR_ID"] == str(OWNER_ID), "Owner dispatch required")
    return positive(os.environ["SOURCE_RUN_ID"]), None, False, None


def version_code(run_number, baseline):
    result = 10000 + positive(run_number)
    require(isinstance(baseline, int) and not isinstance(baseline, bool)
            and 1 <= baseline <= result <= 2100000000, "Invalid Dev allocation")
    return result


def verify_environment(environment, policies, automatic=False):
    policy = environment.get("deployment_branch_policy") or {}
    require(environment.get("name") == "apf-dev-signing"
            and policy.get("custom_branch_policies") is True
            and policy.get("protected_branches") is False,
            "Configure a dedicated custom master-only signing environment")
    require(environment.get("can_admins_bypass") is False, "Disable administrator bypass")
    branches = policies.get("branch_policies") or []
    require(policies.get("total_count") == len(branches) == 1
            and branches[0].get("name") == "master"
            and branches[0].get("type") == "branch",
            "Signing environment must allow only the master branch")
    rules = environment.get("protection_rules")
    require(isinstance(rules, list), "Missing environment protection rules")
    if automatic:
        require(all(rule.get("type") == "branch_policy" for rule in rules) and len(rules) <= 1,
                "Automatic Dev requires explicit removal of manual environment gates")
        return
    reviewers = [r for r in rules
                 if r.get("type") == "required_reviewers"]
    require(len(reviewers) == 1 and reviewers[0].get("prevent_self_review") is False,
            "Require owner approval for every signature")
    allowed = reviewers[0].get("reviewers") or []
    require(len(allowed) == 1 and allowed[0].get("type") == "User"
            and (allowed[0].get("reviewer") or {}).get("id") == OWNER_ID,
            "Only the owner may approve Dev signature")


def candidate(source_id, requested_pr, automatic=False, override_head=None):
    verify_environment(api("environments/apf-dev-signing"),
                       api("environments/apf-dev-signing/deployment-branch-policies?per_page=100"), automatic_enabled())
    source = api("actions/runs/" + str(source_id))
    verify_run(source, allow_pending=automatic)
    early = source["status"] != "completed"
    ios_required = True
    master = sha(api("git/ref/heads/master")["object"]["sha"])
    require(os.environ["GITHUB_SHA"] == master, "Trusted workflow revision is no longer current master")
    head = sha(source["head_sha"])
    attempt = positive(source["run_attempt"])
    pr_number = 0
    if source["event"] == "pull_request":
        require(len(source["pull_requests"]) == 1, "Missing PR association")
        pr_number = positive(source["pull_requests"][0]["number"])
        pr = api("pulls/" + str(pr_number))
        verify_pr(pr, source, master, requested_pr)
        if automatic:
            require((pr.get("user") or {}).get("id") == OWNER_ID, "Automatic Dev requires owner-authored PR")
            require(latest_pr_run(pr) == source_id, "Newer CI exists for this PR")
        comparison = api(f"compare/{master}...{head}")
        require(comparison["merge_base_commit"]["sha"] == master
                and comparison["status"] in ("ahead", "identical"), "Update PR from master and rerun CI")
        # A PR cannot authorize itself by changing the production gates or the signer.
        # Bootstrap such infrastructure on master after normal CI/review instead.
        files = comparison.get("files")
        require(isinstance(files, list) and 0 < len(files) < 300, "Missing or too many changed paths for verified distribution")
        paths = []
        for file in files:
            for path in (file["filename"], file.get("previous_filename", "")):
                if not path:
                    continue
                require(not (path.startswith(".github/workflows/") or path.startswith("tools/ci/")
                             or path.startswith("MOBILE/distribution/")),
                        "Distribution infrastructure changes require reviewed master bootstrap")
                paths.append(path)
        ios_required = ios_required_for_paths(paths)
        if early:
            require(automatic and early_receipt_paths(paths),
                    "Early receipt requires exact application-only changes")
        if override_head is not None:
            require(not automatic, "Owner override is a manual-mode request")
            verify_owner_override(pr, head, override_head, early)
            print("Codex review replaced by explicit owner override for head " + head)
        else:
            pages = api(f"issues/{pr_number}/comments?per_page=100", "--paginate", "--slurp")
            verify_review([comment for page in pages for comment in page], head)
    else:
        require(requested_pr is None and source["head_branch"] == "master" and head == master,
                "Bootstrap requires the current master push CI")
    verify_jobs(api(f"actions/runs/{source_id}/attempts/{attempt}/jobs?per_page=100"),
                ios_required=ios_required, early=early,
                trusted_master_push=source["event"] == "push", independent_ios=True)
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


def ledger_refs():
    return subprocess.check_output(
        ["git", "ls-remote", "--refs", "--tags", "https://github.com/" + REPO + ".git", LEDGER + "*"],
        text=True,
    )


def ledger_highest():
    return highest_reserved(ledger_refs())


def require_new_automatic_head(head):
    refs = ledger_refs()
    highest_reserved(refs)  # validate all entries before trusting them
    require(not any(line.split("\t")[0] == head for line in refs.splitlines()),
            "Already allocated for this head; owner dispatch is required for a retry")


def reserve(values):
    # No PR checkout, no PR code, no signing key in this write-enabled job.
    code = int(values["code"])
    require(code > ledger_highest(), "Dev versionCode already allocated or older than high-water mark")
    api("git/refs", "-X", "POST", "-f", "ref=" + LEDGER + str(code), "-f", "sha=" + values["source_sha"])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("operation", choices=("prepare", "reserve", "recheck"))
    args = parser.parse_args()
    try:
        source_id, requested_pr, automatic, override_head = requested_source()
        # Poll only eligible, authenticated automatic requests waiting on Android.
        # Reserve/sign never wait and independently revalidate the current candidate.
        for retry in range(19 if automatic and args.operation == "prepare" else 1):
            try:
                values = candidate(source_id, requested_pr, automatic, override_head)
                break
            except PendingCI:
                if not automatic or args.operation != "prepare" or retry == 18:
                    raise
                time.sleep(30)
        if automatic and args.operation in ("prepare", "reserve"):
            require_new_automatic_head(values["source_sha"])
    except ValueError as exc:
        if args.operation == "prepare" and automatic_enabled() and (
            os.environ["GITHUB_EVENT_NAME"] == "workflow_run" or
            (os.environ["GITHUB_EVENT_NAME"] == "issue_comment" and authenticated_review_comment(
                json.loads(Path(os.environ["GITHUB_EVENT_PATH"]).read_text())["comment"]))
        ):
            print("Automatic Dev not eligible: " + str(exc))
            return
        raise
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
