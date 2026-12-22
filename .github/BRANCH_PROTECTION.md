# Main branch protection

The repository's connected GitHub integration can inspect repository content and Actions runs, but it does not expose the repository-administration write operation needed to create branch protection rules. Apply the following rule in GitHub repository Settings → Rules → Rulesets (or Branches → Branch protection rules):

- Target the `main` branch.
- Require a pull request before merging.
- Require the **Compile, test, lint, and assemble** status check.
- Require the branch to be up to date before merging, if desired.
- Block force pushes and branch deletion.
- Apply the rule to administrators as well.

Verify the rule is active after saving. This file is a setup checklist only; it does not itself enforce GitHub settings.