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

## The 1.21.1 branch

This branch, `1.21.1`, builds Speak Easy for Minecraft 1.21.1 on Fabric and NeoForge. `main`
builds 26.x. The two are too far apart to build from the same code, so changes made on `main`
are brought here by hand or with `git cherry-pick`, and both keep the same `version=`.
Everything in `core/` is plain Java and is the same on both.

## Each release

1. Release the 26.x version from `main` first.
2. Here, set the same `version=` in `gradle.properties` and add its section to `CHANGELOG.md`.
3. Tag the newest commit of this branch with the version and `+1.21.1`:

   ```
   gh api repos/WBMJunior-Minecraft/speak-easy/git/refs -f ref=refs/tags/v1.0.1+1.21.1 -f sha=$(gh api repos/WBMJunior-Minecraft/speak-easy/commits/1.21.1 --jq .sha)
   ```

The workflow waits for the Build workflow on that commit to pass. Its 2 jars join the `v1.0.1`
GitHub release and go to Modrinth as `1.0.1+1.21.1-fabric` and `1.0.1+1.21.1-neoforge`, listed
for 1.21.1 only. Versions already on Modrinth are skipped, so a failed run can be re-run.

## The icon

`scripts/make_icon.py` makes the icon from `docs/icon-source.png`, a screenshot with the grin
emoji at the top left of chat and the picture button at the bottom right:

```
python3 scripts/make_icon.py docs/icon-source.png -o common/src/main/resources/assets/speakeasy/icon.png --size 384
```
