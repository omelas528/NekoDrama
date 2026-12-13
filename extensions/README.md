# Declarative providers · API 1

The app supports installable, static HTTPS catalogues. It does not interpret
scripts, headers, cookies, local paths or authentication instructions. An
extension receives no callbacks into the host. Publishers see normal network
requests when users inspect a repository, run diagnostics or play media.

## Try the example

Choose Extensions → Browse open media example. Inspect the SHA-256 public key
fingerprint, approve the publisher and review the media host before installing.
The example is bundled in `app/src/main/assets/repository.json` and also
available on the android-app branch at
https://raw.githubusercontent.com/omelas528/NekoDrama/android-app/app/src/main/assets/repository.json

Open cinema uses the clear Tears of Steel UHD HEVC stream listed in the
[AndroidX Media3 demo](https://github.com/androidx/media/blob/release/demos/main/src/main/assets/media.exolist.json).
Film by Blender Foundation, [CC BY 3.0](https://mango.blender.org/).
The app packages no film files. The example key is separate from APK signing.

## Publish a repository

Use only media whose owner explicitly authorizes third-party playback. Keep
your private key outside the repository and keep it for future releases.

```sh
umask 077
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 -out ~/publisher.pem
openssl pkey -in ~/publisher.pem -pubout -outform DER | openssl dgst -sha256
python3 extensions/sign.py ~/publisher.pem extensions/catalog.json > repository.json
```

Distribute the fingerprint independently. Host repository.json as a direct
HTTPS download without redirects or query strings. Users must check that
fingerprint before approving the initial key. Signing proves origin and
integrity only. Key rotation requires removal and renewed approval.

The outer JSON contains standard Base64 DER SubjectPublicKeyInfo in key,
Base64 UTF-8 catalogue bytes in payload, their lowercase hexadecimal sha256
and Base64 RSA PKCS#1 v1.5 SHA-256 signature over the exact bytes in signature.
Use 2048–4096 bit RSA. The envelope limit is 256,000 bytes.

Use catalog.json as a template. Include 1–16 providers with distinct lowercase
IDs, a display name, positive integer version, up to eight exact hosts and
1–250 episodes per provider. Each episode has a show title, premiere year,
season, episode and distinct HTTPS url. Optional tvmaze is an integer show
ID. Optional subtitle is an HTTPS VTT or SRT URL. Use MP4, MKV, M3U8 or MPD
suffixes. Hosts must cover every segment, manifest and subtitle. Only HTTPS
on port 443 is permitted. Do not include credentials. Unknown fields fail
validation. Increment version when changing content. Users explicitly approve
each update and see any additional hosts.

The app validates stored packages against pinned keys, applies an independent
media host allowlist and disables HTTP redirects for extension playback.
Removing a package keeps progress entries for future reinstalls. Progress is
keyed by media URL, so preserve stable URLs across releases. Manual health
checks compare local and remote versions and sample the first media response.
They cannot prove every episode decodes.

### Episode continuity in 0.3

Keep stream URLs unique and stable across revisions. The URL identifies a
local resume point. Use the same TVmaze series ID, season and episode across
alternate sources. Conflicting IDs exclude a match. Without both IDs the app
requires an equal normalised title and premiere year. The next episode uses
the next number in the same season before considering episode one of the
next season. The current provider wins ties. Direct links have no episode
identity, so the app never guesses a sequel from a filename.

Health checks show version drift and newly requested hosts. Investigate
changed manifests at the same version and publish a higher signed version
for updates. The user must review and approve any update in Extensions.
