# Dawn 8 content

The Android app includes nine PNGs from `android/app/src/main/assets/dawn`. The two server archives ship the same files in `content/`. Keep file names, layout, transparency and pixel dimensions when replacing artwork. Read [server instructions](server/README.txt) for deployment.

The game requests `GET /content/v1/manifest` during loading. The publisher checks the allowlist, detects replaced files, validates the PNG structure and chunk CRCs, and atomically caches a one-entry ZIP per image. The manifest maps names to SHA-256 digests of the raw images and byte lengths. The client downloads only missing versions from `/content/v1/pack/{name}/{hash}`. It checks the ZIP entry name, length, digest, image dimensions and decoding before switching the active set. Missing files use built-in artwork. On failure it retains the previous index. Only PNG content can be installed. New rules, Java code or extra unit types require a client release.

HTTP does not authenticate the manifest. Use an isolated network or VPN. Do not send sensitive credentials over this transport.
