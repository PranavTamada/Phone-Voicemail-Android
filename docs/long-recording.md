# Long-duration verification · Iris 0.31

## What changed

In 0.28, Reply.java lines 7–9 and 46 allocated 960,000 samples and stopped on that count. The old Device call budget also allowed only a minute for the reply. The fixed buffer, sample stop and total reply deadline have been removed. The pre-answer ring reservation and configurable initial speech wait still bound inactivity. Neither limits continuous caller speech.

The detector retains only rolling energy and speech state. Capture keeps one 50 ms scratch buffer, checks identity, authorization, consent, route and caller source around each read, and compares monotonic read times. A lack of input progress for 900 ms fails the session. The call permission watchdog renews for 30 seconds at most once per second of verified progress. No renewal creates or reopens authorization. Screen lock, route loss, takeover and permission loss cancel capture. Verified remote termination can save prior speech without the in-flight block.

A four-slot pool holds at most 256 KiB of raw writer buffers. Queue pressure beyond 300 ms or the storage reserve ends production. A healthy writer can then save verified speech. Fatal I/O, failed integrity checks or unsafe evidence prevent publication. Duration, frame positions and stream offsets are long values. One authenticated header carries a compact 256-bin waveform. Export uses a 44-byte RIFF header while sizes fit and 80-byte RF64 beyond that.

## Results from the host

Run test.ps1 with JDK 21. The LongAudio process runs separately with -Xmx32m and assertions enabled. Synthetic 20 ms PCM16 blocks feed the real detector and encrypted file writer. Each row measures used Java heap after requesting garbage collection with the writer still live. The suite rejects growth of 4 MiB or more above its short baseline. Values vary across JVM runs. They exclude native Android audio and Keystore memory and measure individual instants. Peak memory was not measured.

| Duration | PCM bytes at 16 kHz | Live Java heap bytes |
| --- | ---: | ---: |
| 10 seconds | 320,000 | 2,051,240 |
| 90 seconds | 2,880,000 | 1,647,976 |
| 2 minutes | 3,840,000 | 1,681,800 |
| 5 minutes | 9,600,000 | 1,652,624 |
| 15 minutes | 28,800,000 | 1,656,040 |
| 30 minutes | 57,600,000 | 1,732,912 |
| 60 minutes | 115,200,000 | 1,679,200 |

The one-hour stream was authenticated, checked at the far end and exported to a counting sink as 115,200,044 WAV bytes. The 30-minute item also exceeded the entire heap budget in PCM size. The test exported 57,600,044 bytes to a counting sink, sought to the last samples, checked the last waveform bin, restored a streamed encrypted backup and rejected a flipped ciphertext byte. A separate synthetic 48 kHz greeting reached 100 seconds and 9,600,000 bytes. The suite authenticated a trim from 88 to 89 seconds. All six candidate rates passed storage tests.

Other passing cases include an RF64 header with 2³² frames, safe 2-second partial finalization after injected low storage, recovery after a trusted checkpoint, an abandoned work file, and silence settings of 8, 13, 20 and disabled. The RF64 check is for header arithmetic. A multi-gigabyte recording and third-party RF64 playback remain untested.

RunnerTest exercised a synthetic 100-second encrypted greeting, one beep, then a 30-minute stream, clean end, encrypted publication, exact duration and first sample. A 120-second automatic-mode run passed independently. An earlier permit test kept live progress for 31 simulated minutes and verified release at inactivity expiry. These clocks advance synthetically. The tests cannot establish actual Bluetooth transfer, immediate speech after a physical beep, processor scheduling or OEM background behavior. Follow the [physical checklist](physical-checklist.md).
