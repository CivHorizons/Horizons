## Contributing Code

Thank you for your interest in contributing to the project!

Please read through these guidelines in order to smoothly integrate your changes.

### Identifying Work
[GitHub Issues] are kept as up to date and accurate as possible.
If you are looking for a task to pick up, please ask SoundTech about any Issues with the [Help Wanted] tag.

### Branching and Pull Requests

Development is done following the Gitflow workflow, which involves creating feature branches from the `develop` branch and merging them back into `develop` after thorough testing and review.

- Fork the repository and clone it to your local machine.
- Create a new branch for your changes.
- Make your changes and ensure they pass all tests.
- Submit a pull request with a clear description of your changes.
- Be responsive to feedback and make necessary adjustments.

### Releasing

`pluginVersion` in `gradle.properties` is the only place to set the version. On `develop` it should be the next planned release with `-SNAPSHOT` appended.
Building automatically updates `manifest.json`, run `./gradlew shadowJar` after changing it and make sure to commit both files.

1. Branch `release/X.Y.Z` from `develop` and set the version to `X.Y.Z` (SEMVER).
2. Merge the release branch into `main`, tag the merge commit `vX.Y.Z`, and push `main` and the tag.
3. Merge the release branch back into `develop`, then set the next `-SNAPSHOT` version there.

For a hotfix, branch `hotfix/X.Y.Z` from `main` and follow the same steps.  Keep develop's version when merging back.

GitHub Actions publishes the jar to [GitHub Packages].

- Every push to `develop` publishes a build with it's commit hash, e.g. `0.1.0-SNAPSHOT-1a2b3c4`.
- Pushing a tag `v0.1.0` publishes the release `0.1.0`.

## Code Quality and Testing

To maintain high code quality, there are a few helpful tools put in place.
These run on every pull request, and must pass before it is merged. Run them all with `./gradlew check`.

- Detekt for Static Code Analysis: A tool that checks for code smells and potential issues in your code. Run it with `./gradlew detekt`.
- Unit tests: Tests of the rules and logic on their own. Run them with `./gradlew test`.
- Integration tests: Tests against a real Postgres database. Run them with `./gradlew integrationTest`. They need Docker running.

Scenarios play the game with fake players on a local server, and don't run on pull requests. Run them with `./gradlew runScenarios`.
They need the development database, and the [Books and Papers](https://www.curseforge.com/hytale/mods/books-and-papers) mod in `run/mods`.

[GitHub Packages]: https://github.com/CivHorizons/Horizons/packages
[Github Issues]: https://github.com/CivHorizons/Horizons/issues
[Help Wanted]: https://github.com/CivHorizons/Horizons/issues?q=is%3Aissue%20state%3Aopen%20label%3A%22Status%3A%20Help%20Wanted%22