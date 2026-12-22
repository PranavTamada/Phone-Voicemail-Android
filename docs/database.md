# Local data and recovery

The voicemail database is a versioned binary catalog under noBackupFilesDir/mail. It is separate from the historical Iris preferences. The single transaction executor loads the latest catalog, applies a change, writes immutable audio as needed and atomically replaces the authenticated index. Updates never edit an audio blob in place. The storage worker collects unreferenced blobs after a successful commit or authenticated reopen. File writes use private staging, flush, file sync and atomic rename. A missing index with existing recordings, invalid authentication or a missing key produces an unavailable library. No silent reset is attempted.

* Greeting records have UUIDs, labels, created and modified times, duration, blob reference, optional legacy status key, enabled, reply and disclosure flags. Duplicates share audio until edited.
* Rules have UUIDs and refer to greeting IDs. Priority and visible order are persisted. Group members and contact keys are local references. Account IDs are hashed.
* A message has a stable ID, optional contact, label, audio reference, date, duration, state flags, retention override and optional bin timestamp. Pin, favorite and protection are independent. Unlinking a message keeps the underlying file.
* Catalog v4 appends the silence timeout, voicemail enablement and reply enablement. Reading v1–v3 defaults these to eight seconds, enabled and enabled. The legacy full-mode flag is retained for decoding. V3 added the unsaved greeting and v2 added migration tokens. Existing catalogs change through an atomic commit. Preserve a backup before upgrading. Older binaries cannot decode v4.

Local encryption uses AES-256-GCM with fresh provider-generated IVs and associated data bound to each file name and purpose. The Android Keystore key stays on the device. Passphrase backups use a random salt, PBKDF2-HMAC-SHA256 with 600,000 iterations and independently authenticated records. The authenticated index defines the exact ordered blob set. A wrong password, corrupt file or interrupted restore cannot publish a partial index. Restore requires an empty library. Calendar access must be opted into again. Backups omit the device key, contact database, provider messages and settings outside the catalog.

Legacy migration recognizes compatible mono PCM WAVs in the same sandbox. It verifies the encrypted audio and committed catalog before removing the old source. Caller IDs must come from explicit metadata. An anonymous reply remains unassigned. Unconverted files and ambiguous interrupted migrations stay in place for review. They can remain unencrypted. Never assign them using filename or modification time.

The legacy reader also recognizes reply.wav and reply-UUID.wav from private files and no-backup roots. Only the old single-record path uses a bounded 8 MiB mono WAV and validates legacy replies at 16 kHz. New Iris reply imports stream canonical mono PCM16 WAV or RF64. They remain unassigned and use the import date.

MediaStore exports start pending and become visible only after the stream closes. A failed publish attempts to delete the pending row. The authenticated original stays unchanged. The export filename uses a timestamp and contains no caller name or number.

Messages and bin items are retained indefinitely by default. Retention is in elapsed 24-hour days, evaluated on library open, resume or policy change. Expired messages go to the bin. Only an explicit bin policy or permanent deletion purges them. Protected messages are skipped. Restore sets an individual keep-forever override. Low storage refuses writes and never changes the retention policy.

## Segmented audio

One logical item has a UUID, an encrypted header with frame count, rate and 256 coalesced waveform peaks, and independent 64 KiB AES-GCM records. Each block authenticates its object and position. Length and index checks detect truncation, substitution and reordering. The final block can be rewritten with a fresh IV to trim quiet samples. Playback reads only required blocks. Export writes RIFF or RF64 based on 64-bit length. IRS2 portable backups stream authenticated blocks with a distinct passphrase-derived key. IRS1 and single-record local .iris audio remain readable. Legacy authentication needs the original bounded record in memory.

A writer stages ciphertext under .work. After verified stop, audio release, file sync and final guard, the reply transaction writes ready.iris, promotes the immutable .pcm file and atomically commits the catalog. Recovery verifies the referenced audio and adds a missing message once. If the catalog already contains it, replay only clears the checkpoint. Unfinished or cancelled recordings without a trusted checkpoint are never inbox items. A hard kill during active capture can therefore lose the current reply. A failed integrity check prevents publication. Preserve the files for recovery.

## Damaged pending message

Since 0.32 one damaged checkpoint no longer locks the inbox. Vault first opens the main catalog, which proves the key works. Only then may it set a pending item aside, and only for damage that a retry cannot fix: failed authentication, truncated or inconsistent content, or missing audio. Low storage, disk errors and an unavailable key leave every file in place and the library closed, so the next open can try again.

The files move into the quarantine folder beside the library. Nothing in it is deleted, and it is outside backups. Audio moves before the ready record, so an interruption cannot expose the audio to the cleanup of abandoned .work files. When the ready record itself is unreadable it cannot name its audio, so every unreferenced recording is kept. This can include an abandoned partial recording. Voicemail shows a notice with an explanation until the owner hides it. There is no in-app way to play or delete these files yet.

A healthy checkpoint left by a failed save no longer blocks the next one. Publishing first completes the earlier message, then stores the new one.
