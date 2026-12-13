# Manual device transfer

Settings → Device transfer is optional. No account, backend, listening port, discovery service or scheduled network job is added.

1. Generate and save a pairing code on one device. Use a newly generated, unpredictable code. Write it down privately and keep it separate from the file. The app stores it in the existing Android Keystore-backed credential vault.
2. Enter the same 32 hexadecimal characters on the other device, without spaces. A code is a shared secret, not a short-lived login. Anyone with both the file and code can read or replace the snapshot.
3. Export an encrypted backup via the Android document picker. Transfer it privately, for example on USB. Import on the other device. Review the count, choose whether to apply preferences, then confirm. Repeat in the opposite direction for offline changes.
4. Unlink removes the local copy of the code. To exclude a former device, generate a new code and share it only with retained devices. Old files remain decryptable with the original code. There is no remote revocation or device registry.

AES-GCM authenticates each snapshot with a random IV and version-bound associated data. A generated 128-bit random key is used directly. There is no recovery service. The file limit is 8 MiB. Import checks authentication before parsing. The last successful import is local.

Watchlist additions merge by TVmaze ID without overwriting existing records. Deletions do not propagate. Playback position, completion and hidden status use SHA-256 of the stable stream URL as an identifier. Only matching local records can be updated. A strictly newer update timestamp wins, so keep device clocks accurate. No new playback sources are installed. Link hashes can still identify known public links. An import can be replayed. Explicitly selected preferences replace corresponding exported keys. Missing keys stay local. Room changes are transactional. DataStore updates are separate, so retry after a partial failure.

The allowlist includes compatible Home, theme, subtitle and playback keys, profile name and avatar preferences. A managed JPEG is included when available. Legacy document references and imported font binaries are excluded. API keys, signing keys, permissions, repositories, VPN and device controls, downloads and hardware recommendations stay local.

This is file exchange, not automatic live sync. A remote service, authentication model and retention policy would need separate approval. No paid infrastructure is required.
