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

    private static final class Library {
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

    public static void main(String[] args) throws Exception {
        root = Files.createTempDirectory("iris-recovery");
        try {
            expectRecovered(new Library());
            damage();
            temporary();
            nextSave();
        } finally {
            try (Stream<Path> files = Files.walk(root)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toArray(Path[]::new)) Files.deleteIfExists(path);
            }
        }
        System.out.println("PASS  " + checks + " interrupted and damaged save checks");
    }
}
