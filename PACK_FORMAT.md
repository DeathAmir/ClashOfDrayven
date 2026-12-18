# Dawn 12 packs

The server ships 26 WebP images and an editable rules.lua table. Preserve the sheet layout and filenames. See [server instructions](server/README.txt).

GET /content/v2/manifest returns the uncompressed byte count and SHA-256 for each asset. The client requests only missing revisions at /content/v2/pack/{name}/{hash}. Each response is a single zlib stream. The client validates the decoded length, digest and image dimensions, then commits the active set after all files pass. On failure it keeps the last set. The packaged rules.z and downloaded Lua cache remain compressed. The client uses its own bundled images when overrides disappear.

Game packets use an authenticated encrypted envelope over HTTP. See server/README.txt for automatic verification.

## 10
The 2×2 WebP sheets use row-major cells.
* town — palace, gold mine, elixir collector, gold storage
* military — elixir storage, barracks, camp, cannon
* defenses — archer tower, mortar, air defense, clan castle
* loot — supplies, guardian, royal chest, opened royal chest

The magic sheet uses four frames per row (violet, solar, ice, impact).
The full-screen barracks background keeps the troop list on the right.
The signed client embeds gameplay.lua. Operation 9 returns the projectile
style, flight time, splash radius and secondary damage multiplier.
Rules, shared scripts and WebP assets are delivered as separately hashed zlib streams.

world.atlas starts with IRX1 and a big-endian uint32 entry count. Index rows
contain a NUL-padded 20-byte ASCII identifier and a uint32 compressed length.
The payloads follow in order, one zlib stream per entry. scripts/atlas.py
builds the atlas from source assets. APK signing protects integrity. The
container is not DRM. Game transport uses AES-GCM with a new RSA-OAEP wrapped key per request.
Server gameplay.lua and content Lua extensions are distributed to clients. Never include secrets.
