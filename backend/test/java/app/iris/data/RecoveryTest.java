package app.iris.data;

import app.iris.domain.Catalog;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

/** An interrupted save, reopened after the process ended. Uses real files and a test key. */
public final class RecoveryTest {
    private static int checks;
    private static Path root;

    /** A key that can stop working, like a Keystore key that is briefly unavailable. */
    private static final class FlakyKey implements SecretKey {
        int usesLeft = Integer.MAX_VALUE;
        public String getAlgorithm() { return "AES"; }
        public String getFormat() { return "RAW"; }
        public byte[] getEncoded() {
            if (usesLeft-- <= 0) throw new java.security.ProviderException("Keystore busy");
            return new byte[32];
        }
    }

    private static class Library {
        final File dir = root.resolve(Catalog.id()).toFile();
        final FlakyKey key = new FlakyKey();
        final AtomicLong free = new AtomicLong(1L << 30);
        final Catalog.Message saved;
        Catalog.Message pending;

        Library() throws Exception {
            Vault vault = open();
            Catalog catalog = vault.load();
            saved = record(vault, 1);
            vault.publish(catalog, saved);
            pending = record(vault, 2);
            vault.checkpoint(pending);
            restart(pending);
        }

        Vault open() throws IOException {
            return new Vault(dir, key, free::get);
        }

        Path file(String name) {
            return dir.toPath().resolve(name);
        }

        Path held(String name) {
            return dir.toPath().resolve("quarantine").resolve(name);
        }

        void expectSetAside(boolean audioKept) throws Exception {
            for (int open = 0; open < 2; open++) {
                Vault vault = open();
                vault.recover();
                Catalog catalog = vault.load();
                vault.clean(catalog);
                check(catalog.messages.keySet().equals(java.util.Collections.singleton(saved.id)), "main library");
                check(vault.verify(saved.audio), "saved audio still plays");
                check(vault.quarantined() == 1, "one item set aside on open " + open);
                check(!Files.exists(file("ready.iris")), "no pending record");
                check(Files.exists(held(pending.audio + ".work")) == audioKept, "quarantined audio");
            }
            // The library must accept new messages afterwards.
            Vault vault = open();
            Catalog catalog = vault.load();
            Catalog.Message next = record(vault, 1);
            vault.publish(catalog, next);
            check(open().load().messages.containsKey(next.id), "next save");
        }
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
        checks++;
    }

    private static Catalog.Message record(Vault vault, int seconds) throws Exception {
        short[] samples = new short[16000];
        Arrays.fill(samples, (short) 900);
        Catalog.Message message = new Catalog.Message();
        try (PcmFile.Writer writer = vault.create(16000)) {
            for (int i = 0; i < seconds; i++) writer.append(samples, samples.length);
            PcmFile.Item item = writer.finish(writer.frames());
            message.audio = item.id;
            message.duration = item.millis;
        }
        return message;
    }

    /** The set of open recordings lives in memory and does not survive the process. */
    private static void restart(Catalog.Message message) {
        PcmFile.release(message.audio);
    }

    private static void flip(Path file, int offset) throws IOException {
        byte[] data = Files.readAllBytes(file);
        data[offset] ^= 1;
        Files.write(file, data);
    }

    private static void expectFailure(Library library, String what) throws Exception {
        try {
            library.open().recover();
        } catch (Exception expected) {
            check(Files.exists(library.file("ready.iris")), what + " keeps the record");
            // A commit that fails late has already renamed the audio.
            check(Files.exists(library.file(library.pending.audio + ".work"))
                || Files.exists(library.file(library.pending.audio + ".pcm")), what + " keeps the audio");
            check(library.open().quarantined() == 0, what + " is not damage");
            return;
        }
        throw new AssertionError(what + " should not open");
    }

    private static void expectRecovered(Library library) throws Exception {
        for (int open = 0; open < 2; open++) {
            Vault vault = library.open();
            vault.recover();
            Catalog catalog = vault.load();
            check(catalog.messages.size() == 2 && catalog.messages.containsKey(library.pending.id), "recovered once");
            check(vault.verify(library.pending.audio) && vault.quarantined() == 0, "recovered audio");
        }
    }

    private static void damage() throws Exception {
        Library block = new Library();
        flip(block.file(block.pending.audio + ".work"), 5000);
        block.expectSetAside(true);

        Library cut = new Library();
        Path audio = cut.file(cut.pending.audio + ".work");
        Files.write(audio, Arrays.copyOf(Files.readAllBytes(audio), 3000));
        cut.expectSetAside(true);

        Library missing = new Library();
        Files.delete(missing.file(missing.pending.audio + ".work"));
        missing.expectSetAside(false);

        Library record = new Library();
        flip(record.file("ready.iris"), 40);
        record.expectSetAside(true);

        Library empty = new Library();
        Files.write(empty.file("ready.iris"), new byte[0]);
        empty.expectSetAside(true);

        // The message was already saved, so only the leftover record is damaged.
        Library done = new Library();
        Vault vault = done.open();
        byte[] ready = Files.readAllBytes(done.file("ready.iris"));
        vault.recover();
        ready[40] ^= 1;
        Files.write(done.file("ready.iris"), ready);
        vault.recover();
        check(vault.load().messages.size() == 2 && vault.verify(done.pending.audio), "saved audio is never moved");
    }

    private static void temporary() throws Exception {
        Library wrongKey = new Library();
        Vault other = new Vault(wrongKey.dir, new SecretKeySpec(new byte[16], "AES"));
        try {
            other.recover();
            throw new AssertionError("wrong key");
        } catch (javax.crypto.AEADBadTagException expected) {
            check(Files.exists(wrongKey.file("ready.iris")) && other.quarantined() == 0, "wrong key moves nothing");
        }
        expectRecovered(wrongKey);

        Library full = new Library();
        full.free.set(1000);
        expectFailure(full, "low storage");
        full.free.set(1L << 30);
        expectRecovered(full);

        // Damage must not be assumed when the key fails between two reads.
        int failures = 0;
        for (int uses = 0; uses < 40; uses++) {
            Library busy = new Library();
            busy.key.usesLeft = uses;
            boolean failed = false;
            try {
                busy.open().recover();
            } catch (Exception unavailable) {
                failed = true;
            }
            busy.key.usesLeft = Integer.MAX_VALUE;
            check(busy.open().quarantined() == 0, "busy key after " + uses + " uses");
            if (!failed) break;
            failures++;
            expectRecovered(busy);
        }
        check(failures > 2, "the key failed at several points");

        Library damagedMain = new Library();
        flip(damagedMain.file("catalog.iris"), 40);
        flip(damagedMain.file("previous.iris"), 40);
        flip(damagedMain.file("ready.iris"), 40);
        expectFailure(damagedMain, "damaged main catalog");
    }

    private static void nextSave() throws Exception {
        // The earlier save failed inside this process and nothing reopened the library.
        Library library = new Library();
        Vault vault = library.open();
        Catalog stale = vault.load();
        Catalog.Message next = record(vault, 1);
        vault.publish(stale, next);
        Catalog now = library.open().load();
        check(now.messages.size() == 3 && now.messages.containsKey(library.pending.id), "both messages saved");
        check(vault.verify(library.pending.audio) && vault.verify(next.audio), "both recordings play");
        check(!Files.exists(library.file("ready.iris")), "checkpoint cleared");

        Library bad = new Library();
        flip(bad.file("ready.iris"), 40);
        vault = bad.open();
        next = record(vault, 1);
        vault.publish(vault.load(), next);
        now = vault.load();
        check(now.messages.size() == 2 && vault.verify(next.audio), "new message saved beside damage");
        check(vault.quarantined() == 1 && Files.exists(bad.held(bad.pending.audio + ".work")), "old audio kept");
        check(!Files.exists(bad.held(next.audio + ".work")), "new audio is not set aside");
    }

    /** The kill itself: the process is gone, and only the files are left. */
    private static final class Killed extends Library {
        final Catalog.Message draft = new Catalog.Message();
        PcmFile.Writer writer;

        Killed(int rate, double seconds, boolean spoken) throws Exception {
            Vault vault = open();
            vault.recover();
            writer = vault.create(rate);
            draft.audio = writer.id;
            draft.contact = "fixture";
            draft.label = "Voicemail · Incomplete";
            short[] frame = new short[rate / 50];
            Arrays.fill(frame, (short) 700);
            for (int i = 0; i < seconds * 50; i++) {
                if (spoken && i == 10) writer.keep(Vault.note(draft, rate));
                writer.append(frame, frame.length);
                if (spoken && i % 25 == 24) disk();
            }
            // The half second at the end is all that a kill may cost.
            disk();
            // What the kernel does to a killed process: threads stop and files close, with no clean-up code.
            ((java.util.concurrent.ExecutorService) hidden("io")).shutdownNow();
            ((java.io.Closeable) hidden("file")).close();
            restart(draft);
        }
        /** A real call gives the disk half a second for each half second of sound. This loop is far faster. */
        private void disk() throws Exception {
            java.util.concurrent.ExecutorService io = (java.util.concurrent.ExecutorService) hidden("io");
            try { io.submit(() -> {}).get(500, java.util.concurrent.TimeUnit.MILLISECONDS); }
            catch (java.util.concurrent.TimeoutException slow) { /* As on a phone: the older half second counts. */ }
        }
        private Object hidden(String field) throws Exception {
            java.lang.reflect.Field part = PcmFile.Writer.class.getDeclaredField(field);
            part.setAccessible(true);
            return part.get(writer);
        }
        int messages() throws Exception { return open().load().messages.size(); }
    }

    private static void killed() throws Exception {
        for (int rate : new int[] {8000, 16000, 48000}) for (double seconds : new double[] {0.8, 3, 11.3}) {
            Killed phone = new Killed(rate, seconds, true);
            for (int open = 0; open < 2; open++) {
                Vault vault = phone.open();
                java.util.List<Catalog.Message> found = vault.recover();
                check(found.size() == (open == 0 ? 1 : 0), "found once");
                Catalog catalog = vault.load();
                vault.clean(catalog);
                Catalog.Message kept = catalog.messages.get(phone.draft.id);
                check(kept != null && kept.contact.equals("fixture"), "the caller is known");
                check(kept.duration >= seconds * 1000 - 520 && kept.duration <= seconds * 1000, "kept " + kept.duration + " of " + seconds);
                check(vault.verify(kept.audio) && catalog.messages.size() == 3, "plays beside the others");
                check(vault.levels(kept.audio, 16)[0] > 0, "has a waveform");
                check(!Files.exists(phone.file(kept.audio + ".note")), "note removed");
            }
        }
        Killed silent = new Killed(16000, 3, false);
        check(silent.open().recover().isEmpty() && silent.messages() == 2, "nobody spoke");
        check(!Files.exists(silent.file(silent.draft.audio + ".work")), "nothing left behind");

        // A torn block ends the message there. What comes before it is kept.
        Killed torn = new Killed(16000, 9, true);
        flip(torn.file(torn.draft.audio + ".work"), (int) PcmFile.position(2) + 900);
        torn.open().recover();
        check(torn.open().load().messages.get(torn.draft.id).duration == 2L * PcmFile.BLOCK / 32, "kept up to the damage");

        Killed noted = new Killed(16000, 3, true);
        flip(noted.file(noted.draft.audio + ".note"), 30);
        check(noted.open().recover().isEmpty() && noted.messages() == 2, "unknown caller");
        check(Files.exists(noted.held(noted.draft.audio + ".work")) && noted.open().quarantined() == 1, "sound set aside");

        // Killed again at every step of the recovery.
        for (int uses = 0, failures = 0; ; uses++) {
            Killed twice = new Killed(16000, 1, true);
            twice.key.usesLeft = uses;
            boolean failed = false;
            try { twice.open().recover(); } catch (Exception again) { failed = true; }
            twice.key.usesLeft = Integer.MAX_VALUE;
            twice.open().recover();
            check(twice.messages() == 3 && twice.open().quarantined() == 0, "recovered after a second kill at " + uses);
            if (failed) failures++;
            else { check(failures > 5, "interrupted at several points"); break; }
        }
    }

    private static void catalogs() throws Exception {
        for (boolean missing : new boolean[] {true, false}) {
            Library library = new Library();
            library.open().recover();
            if (missing) Files.delete(library.file("catalog.iris"));
            else flip(library.file("catalog.iris"), 40);
            Vault vault = library.open();
            Catalog now = vault.load();
            vault.clean(now);
            check(now.messages.size() == 2 && now.messages.containsKey(library.saved.id), "the catalog before is used");
            for (Catalog.Message message : now.messages.values()) check(vault.verify(message.audio), "still plays");
            check(vault.quarantined() == (missing ? 0 : 1), "the damaged file is kept");
            check(library.open().load().messages.size() == 2, "stays repaired");
        }
        // A catalog from a newer Iris can be read but not understood. Going back would lose what it knows.
        Library newer = new Library();
        newer.open().recover();
        byte[] text = CatalogCodec.encode(newer.open().load());
        text[3] = 99;
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(Files.newOutputStream(newer.file("catalog.iris")))) {
            app.iris.core.security.Sealed.write(out, newer.key, "iris/1/catalog", text);
        }
        byte[] before = Files.readAllBytes(newer.file("catalog.iris"));
        try { newer.open().load(); throw new AssertionError("newer catalog"); }
        catch (IOException expected) { check(Arrays.equals(before, Files.readAllBytes(newer.file("catalog.iris"))), "a newer catalog is left alone"); }
    }

    private static void backups() throws Exception {
        Library library = new Library();
        library.open().recover();
        flip(library.file(library.saved.audio + ".pcm"), 5000);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        check(library.open().backup(out, "portable-secret".toCharArray()) == 1, "one damaged recording left out");
        Vault other = new Vault(root.resolve(Catalog.id()).toFile(), new SecretKeySpec(new byte[32], "AES"), () -> 1L << 30);
        Catalog restored = other.restore(new java.io.ByteArrayInputStream(out.toByteArray()), "portable-secret".toCharArray());
        check(restored.messages.size() == 1 && other.verify(library.pending.audio), "the rest is restored");
        check(library.open().load().messages.size() == 2, "the library itself is unchanged");
    }

    public static void main(String[] args) throws Exception {
        root = Files.createTempDirectory("iris-recovery");
        try {
            expectRecovered(new Library());
            damage();
            temporary();
            nextSave();
            killed();
            catalogs();
            backups();
        } finally {
            try (Stream<Path> files = Files.walk(root)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toArray(Path[]::new)) Files.deleteIfExists(path);
            }
        }
        System.out.println("PASS  " + checks + " interrupted and damaged save checks");
    }
}
