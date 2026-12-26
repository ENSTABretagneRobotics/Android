# General principles

Prefer minimal, targeted changes that fully satisfy the requested task.

Do not sacrifice correctness, robustness, or maintainability merely to
minimize the number of changed lines.

Changes should remain focused on the requested task objectives.

Avoid unrelated cleanup, modernization, or refactoring.

Preserve existing functionality, algorithms, interfaces, and package
organization wherever practical.

Prefer extending existing implementations over replacing them with
substantially different ones, unless replacement is explicitly requested
or necessary to accomplish the task correctly.

Avoid introducing duplicate functionality or alternative implementations
of functionality that already exists in the repository.

Preserve existing indentation, naming conventions, coding style, and
documentation style when modifying files. Avoid rewriting files for
stylistic reasons. This applies to source code, configuration files,
documentation, README files, etc.

You may modify any tracked file in the repository that is necessary
for the requested task.

You may install system packages and tools required to investigate,
build, and test the project.

# Repository-specific considerations

This repository contains several Android applications, some originally
developed for Android 4.1.2 using Eclipse ADT and subsequently updated
for newer Android versions.

The applications may have different Android version requirements,
dependencies, build configurations, and hardware interfaces.

Do not assume that all applications require the same changes or must
use the same build toolchain.

When updating an application for compatibility with newer Android
versions:
- Preserve its original functionality, behavior, user interface,
  algorithms, data formats, and communication interfaces wherever
  practical.
- Prefer compatibility fixes over architectural redesigns.
- Preserve existing Java and native implementations wherever practical.
- Modernize the build toolchain when necessary.
- Do not replace deprecated APIs merely because they are deprecated
  if they still provide the required functionality.
- Investigate whether existing APIs, permissions, and application
  lifecycle behavior remain usable before replacing them.
- Preserve compatibility with older Android versions wherever
  practical.
- Select compileSdkVersion, targetSdkVersion, and minSdkVersion
  according to the actual compatibility requirements.
- Do not unnecessarily increase the minimum or target Android API
  level.
- Avoid solving unrelated limitations or changing behavior that
  was already considered acceptable on older Android versions.
- Do not introduce additional dependencies, frameworks, services,
  or architectural layers unless justified by the task.
- Maintain consistency between applications in this repository
  whenever relevant.
- Before introducing a new architectural pattern or implementation,
  inspect how similar functionality is implemented in other
  applications in this repository.
- Prefer existing implementation patterns where they remain suitable,
  adapting them to newer Android requirements when necessary.
- Do not introduce common frameworks, shared abstractions, or
  modifications to other applications solely for consistency unless
  justified by the requested task.

When applicable, prefer conventional standalone APK files that can
be installed and used without an online application store, an online
account, or Internet access on the Android device.

Prefer automatic APK signing and reproducible builds that do not
require ordinary developers or users to manage signing credentials.

Do not commit private signing keys or other credentials.

# Efficiency and scope

Work efficiently and avoid unnecessary investigation, unrelated
refactoring, or repeated operations that do not provide new information.

If a task appears substantially more complex than anticipated, explain
the difficulties and prioritize a useful, working solution over extensive
speculative changes.

Unless explicitly requested, avoid spending several hours on a task
without meaningful progress.

Respect any task-specific priorities and time budgets.

Prioritize obtaining and preserving useful build outputs before
investing in extensive optional testing or infrastructure.

If the complete task cannot reasonably be accomplished, clearly
identify what has been completed, what remains, and why.

# Development and verification

Work iteratively.

When practical, establish a baseline by building the existing project
and running relevant tests before making changes.

Do not let difficulties in reconstructing an obsolete development
environment unnecessarily prevent progress on the requested task.

After each logical group of changes, run appropriate builds, tests,
or validation checks.

Prefer targeted checks during development when they are sufficient
to identify problems efficiently.

Before finishing, build and test the complete affected project or
workspace whenever practical.

Use automated tests, emulators, and GitHub-hosted runners when
appropriate.

Distinguish application failures from limitations of the testing
environment, emulator, or simulated hardware.

If a build or test fails:

1. Identify the first meaningful error.
2. Determine its underlying cause.
3. Correct the underlying problem.
4. Run the relevant build or test again.

Do not repeatedly rerun the same failing build or test without making
a relevant change or testing a specific new hypothesis.

Do not make builds or tests succeed by excluding packages, removing
targets, commenting out functionality, suppressing errors, weakening
tests, or otherwise bypassing functionality that should remain working
or should have been modified as part of the requested task.

Legitimate changes to build configurations, dependencies, or tests
are allowed when they are necessary to accomplish the task correctly.

# Completion and reporting

Before finishing, review the changes to ensure that they remain
focused on the requested task and do not introduce unrelated
modifications.

When requested, provide reproducible build instructions and make
generated binaries available as downloadable build artifacts.

Summarize:

- The changes made.
- The builds, tests, or validation checks performed and their results.
- The reasons for significant compatibility or architectural changes.
- Any remaining issues, limitations, or unverified functionality.

Do not claim that functionality has been tested or verified unless
the corresponding checks were actually performed.

Do not merge the resulting pull request automatically.

Leave it for human review.
