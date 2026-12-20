# Contributing

## Tests

`./gradlew build` runs the unit tests. `README.md` describes the tests in
the real client, which need a graphics card and are run by hand.

## Releases

Releases are made by nine GitHub workflows, never by hand. The tools come
from [WorkToy](https://github.com/AsgerJon/WorkToy). To start one, open the
Actions tab on GitHub, pick the workflow and click "Run workflow". The
scripts call this pressing a button. No workflow runs on a push or on a
pull request.

The workflows are named level first and kind second:

| | development build | release candidate | release |
|---|---|---|---|
| 1.0.0 to 1.0.1 | `micro-dev` | `micro-rc` | `micro-lts` |
| 1.0.0 to 1.1.0 | `minor-dev` | `minor-rc` | `minor-lts` |
| 1.0.0 to 2.0.0 | `major-dev` | `major-rc` | `major-lts` |

A `dev` run opens a cycle of development builds, or publishes the next
build of the open one. The `rc` run of the same level closes that cycle
with a release candidate, and the `lts` run publishes the release, which
needs at least one release candidate before it. A run that makes no sense
in the present state is refused in its first job. The state is kept in
`bin/release_tooling/VERSION`, and `release_state.py` beside it decides.

The runs that change the kind of cycle need a safety: the one that opens a
cycle, the first release candidate, and the release. The safety is the file
`bin/release_tooling/<workflow>.safety`. Replace its one word `STOP` with
`ALLOW`, commit and push, and then start the workflow. Every run locks all
nine again.

A workflow builds the mod and runs the unit tests on every supported
version of Minecraft. It then stamps the version into `gradle.properties`
and the heading of `README.md`, and publishes a GitHub release with the
jar. Neither the version nor `VERSION` is edited by hand.

The workflows cannot run the tests in the real client. Run them before the
first release candidate:

    ./gradlew runClientGameTest -Pbackend=opengl
    ./gradlew runClientGameTest -Pbackend=vulkan -Psodium \
      -Pwindows=5760x1080

The workflows run on `main` alone, and there is one line of releases. The
tooling has tests of its own:

    cd bin/release_tooling
    python -B -m unittest discover -s tests -t .
