# General principles

Prefer minimal, targeted changes that fully satisfy the requested task.

Do not sacrifice correctness, robustness, or maintainability merely
to minimize the number of changed lines.

Avoid unrelated cleanup, modernization, or refactoring.

Preserve existing functionality, algorithms, interfaces, file formats,
and package organization wherever practical.

Prefer extending existing implementations over replacing them.

Avoid introducing duplicate functionality or unnecessary dependencies.

Preserve existing indentation, naming conventions, coding style,
and documentation style.

You may modify any tracked file and install any tools necessary
to accomplish the requested task.

# Repository-specific considerations

This repository contains Android applications originally developed
using Eclipse ADT, some for Android 4.1.2 and subsequently updated
for newer Android versions.

When migrating applications to newer Android versions:

- Preserve the original functionality and behavior wherever practical.
- Prefer compatibility fixes over architectural redesigns.
- Modernize the build toolchain when necessary.
- Do not replace deprecated APIs merely because they are deprecated.
- Preserve compatibility with older Android versions where practical.
- Select Android SDK versions according to actual requirements.
- Avoid unnecessarily increasing minSdkVersion or targetSdkVersion.
- Avoid fixing unrelated limitations that were already acceptable
  in previous versions.

Preserve compatibility with older Android versions whenever reasonably possible. Do not increase minSdkVersion solely because compileSdkVersion or targetSdkVersion is increased. Prefer standard Android framework APIs and runtime API-level checks over introducing additional dependencies. If maintaining legacy compatibility is impractical, explain the specific technical limitations and prefer shared source code with separate build configurations over maintaining independent application implementations.

Maintain consistency between applications whenever relevant.

Before introducing new implementation patterns, inspect similar
functionality in other applications in this repository.

Prefer adapting existing implementation patterns rather than
introducing substantially different architectures.

Do not refactor unrelated applications merely for consistency.

When applicable, prefer standalone APK files that can be installed
and used without an online store, an online account, or Internet access.

Prefer automatic APK signing without requiring ordinary developers
or users to manage signing credentials.

Do not commit private signing keys or credentials.

# Efficiency and verification

Work efficiently and iteratively.

Respect task-specific priorities and time budgets.

When practical, establish a baseline before making changes.

Prioritize useful working build outputs over extensive optional
investigation or testing infrastructure.

After each logical group of changes, run appropriate validation.

If a build or test fails:

1. Identify the first meaningful error.
2. Determine its underlying cause.
3. Correct the underlying problem.
4. Repeat the relevant check.

Do not repeatedly run failing commands without a relevant change
or a new hypothesis.

Whenever practical, perform iterative builds and tests directly
in the agent's development environment.

Do not make development progress unnecessarily dependent on
separate GitHub Actions workflow runs that require human approval.

Use GitHub Actions workflows to provide reproducible builds,
automated validation, and downloadable artifacts.

If workflow execution requires human authorization, identify
the exact approval required.

Avoid redundant GitHub Actions runs on pull requests. Restrict push
triggers to permanent integration branches, while preserving
pull_request triggers, relevant path filters, and manual workflow
execution where appropriate.

Do not create additional branches or pull requests merely to
circumvent approval requirements.

Do not remove functionality, weaken tests, or suppress errors
merely to obtain successful builds or tests.

Distinguish application failures from limitations of the testing
environment.

Before finalizing a task, independently review the complete diff
against the original requirements.

Identify and revert unnecessary changes. Verify that existing
behavior is preserved wherever possible.

Investigate and correct build and test failures autonomously.

Do not consider a successful build sufficient evidence of
correct runtime behavior.

Clearly report any requirements that could not be verified.

# GitHub Actions verification

When using GitHub Actions to build or test changes, monitor the
corresponding workflow runs and inspect their actual results.

Do not consider triggering a workflow equivalent to executing
or passing its tests.

If a workflow fails, investigate its logs, make the necessary
corrections, and run the relevant checks again.

Whenever practical, complete this build-test-fix cycle within
the same agent task.

If a workflow requires human authorization, identify the exact
workflow and approval required.

Prefer direct builds and tests in the agent environment when
this avoids unnecessary workflow approval delays.

Do not report a build or test as successful unless its result
has actually been verified.

# Completion and reporting

Before finishing, review the changes and build and test the affected
project whenever practical.

Provide reproducible builds and downloadable binaries when requested.

Summarize:

- Changes made and reasons for significant modifications.
- Builds and tests performed and their results.
- Remaining issues, limitations, and unverified functionality.

If the complete task cannot reasonably be accomplished, deliver
the most useful working solution obtained.

Do not claim that functionality has been verified unless the
corresponding checks were actually performed.

Do not automatically merge the resulting pull request.
Leave it for human review.
