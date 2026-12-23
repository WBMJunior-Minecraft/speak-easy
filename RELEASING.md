# Releasing

Releases are built and published by `.github/workflows/release.yml`, which calls the
shared release workflow in [WBMJunior-Minecraft/mod-workflows](https://github.com/WBMJunior-Minecraft/mod-workflows).

## Once: the Modrinth project and token

1. The Modrinth project `speak-easy` has to exist before the first release. The workflow
   uploads versions to it; it doesn't create the project or write its description. The
   description is kept in [MODRINTH.md](MODRINTH.md), and the icon is
   `common/src/main/resources/assets/speakeasy/icon.png`.
2. The `MODRINTH_TOKEN` secret is set once for the whole WBMJunior-Minecraft organization.
   Private repos on GitHub's free plan can't read organization secrets, so either make this
   repo public first or give it its own copy:

   ```
   gh secret set MODRINTH_TOKEN --repo WBMJunior-Minecraft/speak-easy
   ```

Without the token, releases still get built and attached to a GitHub release, and the
Modrinth step only does a dry run that lists what it would upload.

## Each release

1. Set `version=` in `gradle.properties` and add a `## <version>` section to `CHANGELOG.md`.
2. Merge to `main`, then tag that commit and push the tag:

   ```
   git tag v1.0.0
   git push origin v1.0.0
   ```

The workflow waits for the Build workflow on that commit to pass, takes its 8 jars (one per
Minecraft version and loader, for example `speakeasy-fabric-26.1.2-<version>.jar` and
`speakeasy-neoforge-26.4-<version>.jar`), makes the GitHub release, and uploads each jar to
Modrinth as its own version, for example `1.0.1+26.1-fabric`. Each one is tagged with every
release of its minor version that Modrinth lists, so the 26.4 jars also cover 26.4.1. Versions already on Modrinth are skipped, so a failed run can be re-run.

## The icon

`scripts/make_icon.py` makes the icon from `docs/icon-source.png`, a screenshot with the grin
emoji at the top left of chat and the picture button at the bottom right:

```
python3 scripts/make_icon.py docs/icon-source.png -o common/src/main/resources/assets/speakeasy/icon.png --size 384
```
