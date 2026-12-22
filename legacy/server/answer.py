#!/usr/bin/env python3
"""Asterisk local AGI. Attach only to the inbound DID used for voicemail."""
import sys, signal, os, subprocess, tempfile, shutil
from pathlib import Path
import iris, uuid
GREETING_ONLY=True

def command(line):
    print(line,flush=True)
    return sys.stdin.readline().strip()

def speak(text,voice,path):
    subprocess.run(["espeak-ng","-v",voice,"-s","150","-w",str(path.with_suffix(".tmp.wav")),"--stdin"],
                   input=text.encode(),check=True,timeout=8,stdout=subprocess.DEVNULL)
    subprocess.run(["sox",str(path.with_suffix(".tmp.wav")),"-r","8000","-c","1","-b","16",str(path)],
                   check=True,timeout=5,stdout=subprocess.DEVNULL)

def main():
    if hasattr(signal,"SIGHUP"):
        signal.signal(signal.SIGHUP,signal.SIG_IGN)
    env={}
    for line in sys.stdin:
        if not line.strip():
            break
        k,_,v=line.partition(":")
        env[k]=v.strip()
    # Caller-specific greetings require verified preservation of the original CLI.
    caller=env.get("agi_callerid","") if os.getenv("IRIS_TRUST_CLI")=="yes" else ""
    config=iris.config()
    if config.get("greetingOnly") is True:
        # Explicitly public announcement. No caller data, recording or live stream.
        path=iris.ROOT/iris.voicefile("__iris_public_announcement__")
        if path.is_file() and command("ANSWER").startswith("200 result=0"):
            command('STREAM FILE "' + str(path.with_suffix("")) + '" ""')
        command("HANGUP")
        return
    r=iris.resolve(config,caller)
    key=uuid.uuid4().hex
    with tempfile.TemporaryDirectory(prefix="live-"+key+"-",dir=iris.ROOT) as tmp:
        base=Path(tmp)
        greeting=base/"greeting.wav"
        if r["own"]:
            shutil.copyfile(iris.ROOT/iris.voicefile(r["status"]),greeting)
        else:
            speak(r["text"],r["voice"],greeting)
        speak("After the tone your message will be recorded and the recipient may listen live. Hang up now to skip.","en",base/"notice.wav")
        if not command("ANSWER").startswith("200 result=0"):
            return
        for name in ("greeting","notice"):
            if not command('STREAM FILE "' + str(base/name) + '" ""').startswith("200 result=0"):
                return
        try:
            command('RECORD FILE "' + str(base/"mail") + '" wav "#" 120000 0 BEEP s=5')
        finally:
            path=base/"mail.wav"
            if path.exists() and path.stat().st_size>44:
                iris.save_message(path,caller,r["status"],key)

if __name__=="__main__":
    main()


