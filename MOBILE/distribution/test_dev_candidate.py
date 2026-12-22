import json
import unittest
import os
import tempfile
from pathlib import Path
from unittest.mock import patch
from copy import deepcopy
from dev_candidate import (
    CI_PATH, CI_WORKFLOW_ID, REPO_ID, REVIEW_BOT_ID, REQUIRED_JOBS, OWNER_ID,
    authenticated_review_comment, requested_source, latest_pr_run, require_new_automatic_head,
    highest_reserved, verify_environment, verify_jobs, verify_owner_override, verify_pr, verify_review, verify_run, version_code,
    ANDROID_REQUIRED_JOBS, IOS_JOB, IOS_ROUTING_JOB, INDEPENDENT_REQUIRED_JOBS, PendingCI, early_receipt_paths, ios_required_for_paths,
)

HEAD = "a" * 40
BASE = "b" * 40


def source():
    return {
        "workflow_id": CI_WORKFLOW_ID, "path": CI_PATH,
        "repository": {"id": REPO_ID}, "head_repository": {"id": REPO_ID},
        "status": "completed", "conclusion": "success", "event": "pull_request",
        "head_sha": HEAD, "run_attempt": 1,
        "pull_requests": [{"number": 123, "head": {"sha": HEAD}, "base": {"sha": BASE}}],
    }


def pr():
    return {"number": 123, "state": "open", "draft": False,
            "base": {"ref": "master", "sha": BASE, "repo": {"id": REPO_ID}},
            "head": {"sha": HEAD, "repo": {"id": REPO_ID}}}


def comment(head=HEAD, unresolved=False):
    state = {"code_review": {"commit_sha": head, "status": "completed",
                            "has_unresolved_findings": unresolved}, "security_review": {}}
    return {"user": {"id": REVIEW_BOT_ID}, "performed_via_github_app": {"slug": "chatgpt-codex-connector"},
            "body": "<!-- codex-review-state:v1 " + json.dumps(state) + " -->"}


class CandidateTests(unittest.TestCase):
    def test_exact_workflow_and_repository(self):
        verify_run(source())
        for field, value in (("workflow_id", 9), ("path", "other.yml"), ("conclusion", "failure"),
                             ("status", "in_progress"), ("head_repository", {"id": 9}),
                             ("event", "workflow_dispatch"), ("head_sha", "bad")):
            run = source()
            run[field] = value
            with self.subTest(field=field), self.assertRaises(ValueError):
                verify_run(run)

    def test_required_jobs_must_all_succeed(self):
        jobs = [{"name": name, "status": "completed", "conclusion": "success"} for name in REQUIRED_JOBS]
        payload = {"total_count": len(jobs), "jobs": jobs}
        verify_jobs(payload)
        for value in ("skipped", "failure", "cancelled"):
            bad = deepcopy(payload)
            bad["jobs"][0]["conclusion"] = value
            with self.assertRaises(ValueError):
                verify_jobs(bad)
        with self.assertRaises(ValueError):
            verify_jobs({"total_count": len(jobs) + 1, "jobs": jobs})

    def test_early_android_does_not_wait_for_ios_but_never_skips_android_checks(self):
        jobs = [{"name": n, "status": "completed", "conclusion": "success"} for n in ANDROID_REQUIRED_JOBS]
        jobs.append({"name": IOS_JOB, "status": "in_progress", "conclusion": None})
        payload = {"total_count": len(jobs), "jobs": jobs}
        verify_jobs(payload, early=True)
        with self.assertRaises(ValueError):
            verify_jobs(payload)
        pending = deepcopy(payload)
        pending["jobs"][0].update(status="in_progress", conclusion=None)
        with self.assertRaises(PendingCI):
            verify_jobs(pending, early=True)
        bad = deepcopy(payload)
        bad["jobs"][-1].update(status="completed", conclusion="failure")
        with self.assertRaises(ValueError):
            verify_jobs(bad, early=True)
        missing = deepcopy(payload)
        missing["jobs"].pop(0)
        missing["total_count"] -= 1
        with self.assertRaises(PendingCI):
            verify_jobs(missing, early=True)

    def test_ios_skip_only_when_not_required_and_exact_scope(self):
        jobs = [{"name": n, "status": "completed", "conclusion": "success"} for n in REQUIRED_JOBS]
        next(j for j in jobs if j["name"] == IOS_JOB)["conclusion"] = "skipped"
        payload = {"total_count": len(jobs), "jobs": jobs}
        verify_jobs(payload, ios_required=False)
        with self.assertRaises(ValueError):
            verify_jobs(payload)
        self.assertFalse(ios_required_for_paths(["MOBILE/androidApp/src/A.kt", "docs/roadmaps/mobile-implementation/07-suivi.md"]))
        for doc in ("AGENTS.md", "README.md", "docs/security/policy.md", "docs/roadmaps/world-integration/france.json"):
            self.assertFalse(ios_required_for_paths(["MOBILE/androidApp/A.kt", doc]))
            self.assertFalse(early_receipt_paths(["MOBILE/androidApp/A.kt", doc]))
        self.assertTrue(ios_required_for_paths(["MOBILE/androidApp/A.kt", "docs/scripts/a.py"]))
        self.assertTrue(ios_required_for_paths(["MOBILE/shared/src/commonMain/A.kt"]))
        self.assertTrue(ios_required_for_paths(["MOBILE/androidApp/A.kt", "API/Foo.cs"]))
        self.assertTrue(early_receipt_paths(["MOBILE/shared/src/commonMain/A.kt", "MOBILE/androidApp/A.kt", "MOBILE/release-version.json", "docs/roadmaps/mobile-implementation/07-suivi.md"]))
        for p in ("API/A.cs", ".github/workflows/production.yml", "MOBILE/distribution/dev_candidate.py", "tools/ci/classify-changes.mjs", "AGENTS.md", "MOBILE/unrecognized"):
            self.assertFalse(early_receipt_paths(["MOBILE/androidApp/A.kt", p]))

    def test_master_bootstrap_uses_trusted_complete_aggregate(self):
        jobs = [{"name": n, "status": "completed", "conclusion": "success"} for n in REQUIRED_JOBS]
        next(j for j in jobs if j["name"] == IOS_JOB)["conclusion"] = "skipped"
        payload = {"total_count": len(jobs), "jobs": jobs}
        verify_jobs(payload, trusted_master_push=True)
        for name in ("Required CI", "Mobile Android build and tests", "Mobile version and policy"):
            bad = deepcopy(payload)
            next(j for j in bad["jobs"] if j["name"] == name)["conclusion"] = "failure"
            with self.assertRaises(ValueError):
                verify_jobs(bad, trusted_master_push=True)
        with self.assertRaises(ValueError):
            verify_jobs(payload, early=True, trusted_master_push=True)
        bad = deepcopy(payload)
        next(j for j in bad["jobs"] if j["name"] == IOS_JOB)["conclusion"] = "failure"
        with self.assertRaises(ValueError):
            verify_jobs(bad, trusted_master_push=True)

    def test_independent_ios_policy_requires_exact_android_and_routing(self):
        jobs = [{"name": n, "status": "completed", "conclusion": "success"}
                for n in INDEPENDENT_REQUIRED_JOBS]
        payload = {"total_count": len(jobs), "jobs": jobs}
        verify_jobs(payload, independent_ios=True)
        verify_jobs(payload, independent_ios=True, trusted_master_push=True)
        for name in INDEPENDENT_REQUIRED_JOBS:
            for conclusion in ("skipped", "failure", "cancelled"):
                bad = deepcopy(payload)
                next(j for j in bad["jobs"] if j["name"] == name)["conclusion"] = conclusion
                with self.assertRaises(ValueError):
                    verify_jobs(bad, independent_ios=True)
        for name in INDEPENDENT_REQUIRED_JOBS:
            missing = [j for j in jobs if j["name"] != name]
            with self.assertRaises(ValueError):
                verify_jobs({"total_count": len(missing), "jobs": missing}, independent_ios=True)
        legacy = jobs + [{"name": IOS_JOB, "status": "completed", "conclusion": "success"}]
        with self.assertRaises(ValueError):
            verify_jobs({"total_count": len(legacy), "jobs": legacy}, independent_ios=True)
        duplicate = jobs + [next(j for j in jobs if j["name"] == IOS_ROUTING_JOB)]
        with self.assertRaises(ValueError):
            verify_jobs({"total_count": len(duplicate), "jobs": duplicate}, independent_ios=True)

    def test_independent_early_receipt_waits_for_routing_and_android(self):
        jobs = [{"name": n, "status": "completed", "conclusion": "success"}
                for n in (*ANDROID_REQUIRED_JOBS, IOS_ROUTING_JOB)]
        payload = {"total_count": len(jobs), "jobs": jobs}
        verify_jobs(payload, early=True, independent_ios=True)
        for job in jobs:
            pending = deepcopy(payload)
            next(j for j in pending["jobs"] if j["name"] == job["name"]).update(status="queued", conclusion=None)
            with self.assertRaises(PendingCI):
                verify_jobs(pending, early=True, independent_ios=True)
        failed = jobs + [{"name": "Backend build and tests", "status": "completed", "conclusion": "failure"}]
        with self.assertRaises(ValueError):
            verify_jobs({"total_count": len(failed), "jobs": failed}, early=True, independent_ios=True)

    def test_pending_ci_identity_still_strict(self):
        run = {**source(), "status": "in_progress", "conclusion": None}
        verify_run(run, allow_pending=True)
        with self.assertRaises(ValueError):
            verify_run(run)
        for change in ({"event":"push"}, {"status":"completed","conclusion":"failure"}, {"workflow_id":99}):
            with self.assertRaises(ValueError):
                verify_run({**run, **change}, allow_pending=True)
        event = {"action":"in_progress", "workflow_run":{**run, "id":789}}
        self.assertEqual(self.request("workflow_run", event), (789, 123, True, None))

    def test_review_must_be_authentic_and_exact(self):
        verify_review([comment()], HEAD)
        fake = comment()
        fake["user"]["id"] = 1
        for items in ([], [fake], [comment(BASE)], [comment(unresolved=True)], [comment(), comment()]):
            with self.assertRaises(ValueError):
                verify_review(items, HEAD)
        bad_security = comment()
        bad_security["body"] = "<!-- codex-review-state:v1 " + json.dumps({
            "code_review": {"commit_sha": HEAD, "status": "completed", "has_unresolved_findings": False},
            "security_review": {"commit_sha": BASE, "status": "completed", "has_unresolved_findings": False},
        }) + " -->"
        with self.assertRaises(ValueError):
            verify_review([bad_security], HEAD)

    def test_current_pr_head_base_and_number(self):
        verify_pr(pr(), source(), BASE, 123)
        for field, value in (("draft", True), ("state", "closed"), ("number", 124)):
            wrong = pr()
            wrong[field] = value
            with self.assertRaises(ValueError):
                verify_pr(wrong, source(), BASE, 123)
        with self.assertRaises(ValueError):
            verify_pr(pr(), source(), HEAD, 123)
        with self.assertRaises(ValueError):
            verify_pr(pr(), source(), BASE, 124)

    def test_environment_fails_closed(self):
        env = {"name": "apf-dev-signing", "can_admins_bypass": False,
               "deployment_branch_policy": {"custom_branch_policies": True, "protected_branches": False},
               "protection_rules": [{"type": "required_reviewers", "prevent_self_review": False,
                                     "reviewers": [{"type": "User", "reviewer": {"id": OWNER_ID}}]}]}
        policies = {"total_count": 1, "branch_policies": [{"name": "master", "type": "branch"}]}
        verify_environment(env, policies)
        auto_env = {**env, "protection_rules": []}
        verify_environment(auto_env, policies, automatic=True)
        verify_environment({**auto_env, "protection_rules": [{"type": "branch_policy"}]}, policies, automatic=True)
        with self.assertRaises(ValueError):
            verify_environment({**auto_env, "protection_rules": [{"type": "wait_timer"}]}, policies, automatic=True)
        for invalid in (env, {**auto_env, "can_admins_bypass": True},
                        {**auto_env, "can_admins_bypass": None}, {**auto_env, "protection_rules": None}):
            with self.assertRaises(ValueError):
                verify_environment(invalid, policies, automatic=True)
        with self.assertRaises(ValueError):
            verify_environment(auto_env, policies)
        with self.assertRaises(ValueError):
            verify_environment(auto_env, {"total_count": 1, "branch_policies": [{"name": "master"}]}, automatic=True)
        for change in ({"protection_rules": []}, {"deployment_branch_policy": None},
                       {"can_admins_bypass": True}):
            with self.assertRaises(ValueError):
                verify_environment({**env, **change}, policies)
        for branch in ("*", "feature", "main"):
            with self.assertRaises(ValueError):
                verify_environment(env, {"total_count": 1, "branch_policies": [{"name": branch, "type": "branch"}]})
        with self.assertRaises(ValueError):
            verify_environment(env, {"total_count": 1, "branch_policies": [{"name": "master", "type": "tag"}]})

    def request(self, event, payload, enabled="true", expected=None):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "event.json"
            path.write_text(json.dumps(payload))
            env = {"GITHUB_EVENT_NAME": event, "GITHUB_EVENT_PATH": str(path),
                   "GITHUB_REPOSITORY": "Ced59/AmusementParkProject", "GITHUB_REF": "refs/heads/master",
                   "GITHUB_RUN_ATTEMPT": "1", "APF_DEV_AUTO_SIGNING_ENABLED": enabled}
            if expected:
                env["EXPECTED_SOURCE_RUN"] = str(expected)
            with patch.dict(os.environ, env, clear=True):
                return requested_source()

    def test_automatic_ci_trigger(self):
        run = {**source(), "id": 789}
        event = {"action": "completed", "workflow_run": run}
        self.assertEqual(self.request("workflow_run", event), (789, 123, True, None))
        with self.assertRaises(ValueError):
            self.request("workflow_run", event, enabled="false")
        for changed in ({**run, "event": "push"}, {**run, "conclusion": "failure"},
                        {**run, "head_repository": {"id": 1}}, {**run, "pull_requests": []}):
            with self.assertRaises(ValueError):
                self.request("workflow_run", {**event, "workflow_run": changed})

    def test_authenticated_review_trigger(self):
        self.assertTrue(authenticated_review_comment(comment()))
        event = {"action": "edited", "issue": {"number": 123, "pull_request": {"url": "fixture"}},
                 "comment": comment()}
        self.assertEqual(self.request("issue_comment", event, expected=789), (789, 123, True, None))
        fake = comment()
        fake["user"]["id"] = 1
        with self.assertRaises(ValueError):
            self.request("issue_comment", {**event, "comment": fake}, expected=789)
        with self.assertRaises(ValueError):
            self.request("issue_comment", event, enabled="false", expected=789)
        owner = {"user": {"id": OWNER_ID}, "author_association": "OWNER", "body": "/apf-dev-apk 789"}
        self.assertEqual(self.request("issue_comment", {**event, "action": "created", "comment": owner},
                                      enabled="false"), (789, 123, False, None))

    def test_owner_override_request(self):
        event = {"action": "created", "issue": {"number": 123, "pull_request": {"url": "fixture"}}}
        owner = {"user": {"id": OWNER_ID}, "author_association": "OWNER",
                 "body": "/apf-dev-apk override 789 " + HEAD}
        self.assertEqual(self.request("issue_comment", {**event, "comment": owner}, enabled="false"),
                         (789, 123, False, HEAD))
        # The override is never accepted from an edited comment, a non-owner
        # account, a missing/short head or an unknown command shape.
        with self.assertRaises(ValueError):
            self.request("issue_comment", {**event, "action": "edited", "comment": owner}, enabled="false")
        for body, user_id, association in (
                ("/apf-dev-apk override 789 " + HEAD, 1, "OWNER"),
                ("/apf-dev-apk override 789 " + HEAD, OWNER_ID, "MEMBER"),
                ("/apf-dev-apk override 789", OWNER_ID, "OWNER"),
                ("/apf-dev-apk override 789 " + HEAD + " extra", OWNER_ID, "OWNER"),
                ("/apf-dev-apk override 789 " + HEAD.upper(), OWNER_ID, "OWNER")):
            forged = {"user": {"id": user_id}, "author_association": association, "body": body}
            with self.subTest(body=body, user_id=user_id), self.assertRaises(ValueError):
                self.request("issue_comment", {**event, "comment": forged}, enabled="false")

    def test_owner_override_gate(self):
        own_pr = {**pr(), "user": {"id": OWNER_ID}}
        verify_owner_override(own_pr, HEAD, HEAD, early=False)
        with self.assertRaises(ValueError):
            verify_owner_override(own_pr, HEAD, BASE, early=False)
        with self.assertRaises(ValueError):
            verify_owner_override(own_pr, HEAD, HEAD, early=True)
        with self.assertRaises(ValueError):
            verify_owner_override({**pr(), "user": {"id": 1}}, HEAD, HEAD, early=False)
        with self.assertRaises(ValueError):
            verify_owner_override(own_pr, HEAD, "not-a-sha", early=False)

    def test_latest_run_and_duplicate_reservation(self):
        runs = [{**source(), "id": 789}, {**source(), "id": 790}]
        with patch("dev_candidate.api", return_value={"total_count": 2, "workflow_runs": runs}):
            self.assertEqual(latest_pr_run(pr()), 790)
        with patch("dev_candidate.api", return_value={"total_count": 3, "workflow_runs": runs}):
            with self.assertRaises(ValueError):
                latest_pr_run(pr())
        with patch("dev_candidate.ledger_refs", return_value=f"{HEAD}\trefs/tags/mobile/dev/build/10010\n"):
            with self.assertRaises(ValueError):
                require_new_automatic_head(HEAD)
            require_new_automatic_head(BASE)

    def test_allocation_monotone_and_bounds(self):
        self.assertEqual(version_code("1", 3), 10001)
        self.assertEqual(version_code("2", 3), 10002)
        for number, baseline in (("1", 10002), ("0", 3), ("2100000000", 3), ("1", True)):
            with self.assertRaises(ValueError):
                version_code(number, baseline)
        self.assertEqual(highest_reserved(""), 0)
        self.assertEqual(highest_reserved(f"{HEAD}\trefs/tags/mobile/dev/build/10007\n"
                                          f"{BASE}\trefs/tags/mobile/dev/build/10003\n"), 10007)
        with self.assertRaises(ValueError):
            highest_reserved(f"{HEAD}\trefs/tags/mobile/dev/build/0001")


if __name__ == "__main__":
    unittest.main()
