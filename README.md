# mc-plugin-noskyspawn

A Paper plugin that restricts natural hostile mob spawning to locations
without direct sky access: a hostile mob can only spawn naturally if its
location has no sky light *and* there is a solid block somewhere above it.
Spawners, spawn eggs, commands and other non-natural spawn reasons are
unaffected. By default, pillager outposts, swamp huts, ocean monuments and the
End are exempt.

## Install

1. Build or download `NoSkySpawns-<version>-<paper target>.jar`.
2. Put it in `plugins/` and start the server.
3. Edit `plugins/NoSkySpawns/config.yml` if needed.

## Configuration

```yaml
ignored-worlds: []        # world names to exempt; empty means no world is exempted by name
restrict-the-end: false   # true also applies the rule in End worlds
exempt-mobs: []           # hostile mobs that may spawn naturally anywhere
# structures inside which the rule does not apply
exempt-structures: [pillager_outpost, swamp_hut, monument]
exposed-spawn-chance: 0.0 # chance (0 to 1) that a blocked spawn is let through
```

Run `/noskyspawns reload` after editing. It lists any entries that were ignored
because they are misspelled or invalid. World names are not checked, because a
world may load later. If the file is not valid YAML or a value has the wrong type,
the previous settings stay active; at startup the plugin does not start.

`exempt-structures` covers the structure's whole bounding box. The
defaults let pillagers, witches and guardians spawn at their own structures
without allowing them everywhere; use `[]` for none. Data pack structures need
their full name, such as `mypack:tower`.

`exposed-spawn-chance` thins out surface mobs instead of removing them. The
server keeps retrying until the mob cap is full, so `0.1` gives far more than a
tenth of the usual mobs. Start around `0.01` and adjust.

### What counts as a solid block

Full, light-blocking blocks, including double slabs. Glass, leaves, water,
stairs and single slabs do not count, so spots that are dark but only have
those overhead stay blocked.

### Side effects to know about

- **Phantoms** only spawn under open sky, so they never spawn. Add `PHANTOM`
  to `exempt-mobs` to allow them.
- **Water** does not count as cover, so drowned do not spawn in open water. Add
  `DROWNED` to `exempt-mobs` to allow them.
- **Mobs that spawn as a group** follow one mob. A zombie horse or spider
  decides for its rider, so exempting `ZOMBIE_HORSE` also allows the zombie on
  it. A husk decides for the camel husk and parched that spawn with it.

The Nether has no sky light and is not affected. The End does have sky light,
but is left alone by default so Endermen can spawn; set `restrict-the-end` to
`true` to apply the rule there too. It must be an unquoted `true` or `false`;
any other value is an error, as described above.

## Region tags

Two WorldCore region tags change how the rule applies.

- `noskyspawns:exempt` lets hostile mobs spawn naturally in the region, even
  where the rule would block them.
- `noskyspawns:force` applies the rule in the region even inside an
  `exempt-structures` structure.

Add a tag with `/wc region tag <region> add noskyspawns:exempt` (or
`noskyspawns:force`). A tag on an overlay is checked before the base region
under it. If a region has both tags, `force` wins.

The tags do not change `ignored-worlds`, The End (`restrict-the-end`) or
`exempt-mobs`. Those are checked first, as before.

`/noskyspawns check` also names the place (settlement and base region) and
says when a `force` tag applies.

WorldCore is required: without it the server refuses to load this plugin, and if
WorldCore fails to start this plugin disables itself. The build downloads
`worldcore-api` and `worldcore-testing` 1.0.0 for each Paper version from the
Forgejo package registry set in `gradle.properties`. Reading it needs no token.

## Commands and permissions

`/noskyspawns` (alias `/nss`) requires `noskyspawns.admin` (default: op).

- `/noskyspawns check` tells you whether spawns are blocked where you stand,
  and why.
- `/noskyspawns reload` re-reads `config.yml`.

## Building

```
make test        # run the test suite
make build       # test and build a jar for the default Paper target
make build-all   # test and build a jar for every supported Paper target into dist/<target>/
make clean       # remove all build output
```

`make build-all` builds the targets in parallel; limit how many run at once with
`make build-all JOBS=2`. The supported Paper targets and their Java releases are
listed in the `PAPER_TARGETS` variable in the `Makefile`.

`.forgejo/workflows/ci.yml` builds and tests every Paper version on each push to
`master`, pull request and `v*` tag. Pushes to `master` and pull requests that
change no source or Gradle files are skipped; the `paths` lists in the workflow
say which files count. When all of them pass, a push to `master` publishes
snapshots of the installable jar as `dev.example:noskyspawns`, such as
`1.0.1-26.1-SNAPSHOT`. A tag such as `v1.0.0` publishes `1.0.0-26.1` and so on,
then creates a release without attached files. Publishing needs the Actions
secret `PACKAGES_TOKEN`: an access token with the `write:package` scope.

A tag also uploads each jar to Modrinth as a release. This needs the Actions variable
`MODRINTH_PROJECT_ID` and the Actions secret `MODRINTH_TOKEN`: a Modrinth token
with the `CREATE_VERSION` scope. The Minecraft versions listed for each jar are
`game` in the workflow's `modrinth` job; update them when a new patch version is
supported. Without `MODRINTH_PROJECT_ID` the upload is skipped.
