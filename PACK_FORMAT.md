# Dawn 9 packs

The server ships 13 WebP images and an editable rules.lua table. Preserve the sheet layout and filenames. See [server instructions](server/README.txt).

GET /content/v2/manifest returns the uncompressed byte count and SHA-256 for each asset. The client requests only missing revisions at /content/v2/pack/{name}/{hash}. Each response is a single zlib stream. The client validates the decoded length, digest and image dimensions, then commits the active set after all files pass. On failure it keeps the last set. The packaged rules.z and downloaded Lua cache remain compressed. The client uses its own bundled images when overrides disappear.

Only the numeric balance table is updated remotely. The server and native parser restrict keys, order, syntax, size and ranges. Trusted gameplay functions ship inside the signed native library. HTTP provides no confidentiality or server authentication. Use test credentials and a trusted network or VPN. The server still relies on client-reported battle results.

## 9.1
The 2×2 WebP sheets use row-major cells.
* town — palace, gold mine, elixir collector, gold storage
* military — elixir storage, barracks, camp, cannon
* defenses — archer tower, mortar, air defense, clan castle
* loot — supplies, guardian, royal chest, opened royal chest

The magic sheet uses four frames per row (violet, solar, ice, impact).
The full-screen barracks background keeps the troop list on the right.
The signed client embeds gameplay.lua. Operation 9 returns the projectile
style, flight time, splash radius and secondary damage multiplier.
Only validated numeric rules and art are hot-updated over HTTP.
