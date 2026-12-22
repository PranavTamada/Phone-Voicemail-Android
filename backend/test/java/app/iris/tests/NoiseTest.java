package app.iris.tests;

import app.iris.core.audio.Reply;
import java.util.Random;

/** Quiet callers, noisy lines and empty calls. Synthetic levels only, not a real phone line. */
public final class NoiseTest {
    private static final int RATE = 16000;
    private static final int FRAME = RATE / 50;
    private static int checks;
    private final Random random = new Random(7);
    private final Reply reply;

    private NoiseTest(int silenceSeconds) {
        reply = new Reply(RATE, 12, silenceSeconds);
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
        checks++;
    }

    private NoiseTest noise(double seconds, double rms) {
        short[] block = new short[FRAME];
        for (int n = 0; n < Math.round(seconds * 50); n++) {
            for (int i = 0; i < FRAME; i++) block[i] = (short) Math.round(random.nextGaussian() * rms);
            reply.feed(block, FRAME);
        }
        return this;
    }

    private NoiseTest steady(double seconds, int level) {
        short[] block = new short[FRAME];
        for (int i = 0; i < FRAME; i++) block[i] = (short) (i % 2 == 0 ? level : -level);
        for (int n = 0; n < Math.round(seconds * 50); n++) reply.feed(block, FRAME);
        return this;
    }

    /** Syllables of 160 ms with 80 ms dips, mixed into line noise. */
    private NoiseTest speech(double seconds, double rms, double noise) {
        short[] block = new short[FRAME];
        for (int n = 0; n < Math.round(seconds * 50); n++) {
            double level = n % 12 < 8 ? Math.hypot(rms, noise) : noise;
            for (int i = 0; i < FRAME; i++) block[i] = (short) Math.round(random.nextGaussian() * level);
            reply.feed(block, FRAME);
        }
        return this;
    }

    private double seconds() {
        return reply.samples() / (double) RATE;
    }

    private double kept(Reply.Stop cause) {
        return reply.finish(cause) / (double) RATE;
    }

    public static void main(String[] args) {
        // The two measured failures.
        for (int silence : new int[]{0, 8}) {
            NoiseTest quiet = new NoiseTest(silence).steady(20, 190);
            check(quiet.reply.reason() == Reply.Stop.RUNNING, "quiet steady caller still recording");
            check(quiet.kept(Reply.Stop.REMOTE) == 20, "quiet steady caller kept");
        }
        for (int level : new int[]{1500, 400}) {
            NoiseTest line = new NoiseTest(8).speech(5, level, 0).noise(600, 150);
            check(line.reply.reason() == Reply.Stop.SILENCE, "noise after speech ends the reply");
            check(Math.abs(line.seconds() - 13) < 0.3, "eight seconds after speech, was " + line.seconds());
            check(Math.abs(line.kept(Reply.Stop.SILENCE) - 5.5) < 0.3, "half a second of tail");
        }
        check(new NoiseTest(8).steady(5, 1000).steady(600, 150).seconds() == 13, "steady levels");

        // Nothing to save.
        for (int level : new int[]{0, 55, 150}) {
            check(new NoiseTest(0).noise(60, level).kept(Reply.Stop.REMOTE) == 0, "empty call at " + level);
            NoiseTest automatic = new NoiseTest(8).noise(60, level);
            check(automatic.reply.reason() == Reply.Stop.EMPTY && automatic.seconds() == 12, "initial wait at " + level);
        }
        NoiseTest click = new NoiseTest(8).steady(0.1, 9000).noise(20, 60);
        check(click.reply.reason() == Reply.Stop.EMPTY, "a click is not speech");

        // Speech must not be cut.
        NoiseTest pause = new NoiseTest(8).speech(5, 600, 150).noise(7, 150).speech(3, 600, 150);
        check(pause.reply.reason() == Reply.Stop.RUNNING, "seven second pause on a noisy line");
        check(pause.kept(Reply.Stop.REMOTE) > 14.8, "pause kept");
        NoiseTest softer = new NoiseTest(8).speech(5, 4000, 60).speech(60, 300, 60);
        check(softer.reply.reason() == Reply.Stop.RUNNING, "a quieter second speaker");
        NoiseTest talk = new NoiseTest(8).speech(1800, 500, 150);
        check(talk.reply.reason() == Reply.Stop.RUNNING && talk.kept(Reply.Stop.REMOTE) == 1800, "no length limit");
        check(new NoiseTest(8).steady(120, 200).reply.reason() == Reply.Stop.RUNNING, "long steady voice");

        // Lost packets arrive as zeros. They must neither restart nor defeat the silence timer.
        NoiseTest gaps = new NoiseTest(8).speech(5, 1500, 0);
        for (int i = 0; i < 100 && gaps.reply.reason() == Reply.Stop.RUNNING; i++) gaps.noise(0.4, 150).noise(0.04, 0);
        check(gaps.reply.reason() == Reply.Stop.SILENCE && gaps.seconds() < 13.5, "dropouts in noise");

        // Until disconnect keeps the noisy tail as well.
        NoiseTest open = new NoiseTest(0).speech(5, 1500, 0).noise(60, 150);
        check(open.reply.reason() == Reply.Stop.RUNNING && open.kept(Reply.Stop.REMOTE) == 65, "until disconnect");
        System.out.println("PASS  " + checks + " noise floor, quiet caller and empty call checks");
    }
}
