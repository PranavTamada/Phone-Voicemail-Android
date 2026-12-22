import hmac, os, json, re, secrets, wave, io
from flask import Flask, request, abort, send_file, jsonify
import iris

app=Flask(__name__)
app.config["MAX_CONTENT_LENGTH"]=2*1024*1024
TOKEN=os.environ.get("IRIS_TOKEN","")
if not TOKEN:
    key=iris.ROOT/"pairing.key"
    if not key.exists():
        with key.open("x") as f:
            f.write(secrets.token_urlsafe(32))
        key.chmod(0o600)
    TOKEN=key.read_text().strip()
if len(TOKEN)<32 or not TOKEN.isascii():
    raise ValueError("Use a random ASCII pairing key of at least 32 characters")

@app.before_request
def auth():
    if not hmac.compare_digest(request.headers.get("Authorization","").encode(),("Bearer "+TOKEN).encode()):
        abort(401)

@app.after_request
def headers(r):
    r.headers["Cache-Control"]="no-store"
    return r

@app.get("/capabilities")
def capabilities():
    import answer
    return jsonify(greetingOnly=getattr(answer,"GREETING_ONLY",False))

@app.put("/rules")
def rules():
    try:
        data=iris.validate(request.get_json())
    except (ValueError,KeyError,TypeError,AttributeError):
        abort(400)
    if data.get("greetingOnly") and not (iris.ROOT/iris.voicefile("__iris_public_announcement__")).is_file():
        abort(400)
    iris.write(iris.ROOT/"rules.json",data)
    return jsonify(ok=True,greetingOnly=data.get("greetingOnly",False))

@app.post("/preview")
def preview():
    return jsonify(iris.resolve(iris.config(),request.get_json().get("caller","")))

@app.put("/voice/<digest>")
def voice(digest):
    if not re.fullmatch("[a-f0-9]{64}",digest):
        abort(400)
    path=iris.ROOT/("voice-"+digest+".wav")
    data=request.data
    if not data:
        path.unlink(missing_ok=True)
    else:
        try:
            with wave.open(io.BytesIO(data),"rb") as w:
                if (w.getnchannels(),w.getsampwidth(),w.getframerate())!=(1,2,8000) or not 2000<=w.getnframes()<=240000:
                    abort(400)
                frames=w.readframes(w.getnframes())
                if len(frames)!=2*w.getnframes():
                    abort(400)
        except (wave.Error,EOFError):
            abort(400)
        import tempfile
        with tempfile.NamedTemporaryFile(dir=iris.ROOT,delete=False) as f:
            f.write(data)
        os.replace(f.name,path)
    return jsonify(ok=True)

@app.get("/messages")
def messages():
    rows=[json.loads(p.read_text("utf8")) for p in iris.ROOT.glob("*.json")
          if re.fullmatch("[a-f0-9]{32}",p.stem)]
    return jsonify(sorted(rows,key=lambda r:-r["date"]))

@app.get("/audio/<mid>")
def audio(mid):
    if not re.fullmatch("[a-f0-9]{32}",mid):
        abort(404)
    path=iris.ROOT/(mid+".wav")
    if not path.is_file():
        abort(404)
    return send_file(path,mimetype="audio/wav")

@app.get("/live")
def live():
    """Tail only this owner's Asterisk 8 kHz mono PCM WAV. No caller audio uploads."""
    import time, base64, struct
    key=request.args.get("id","")
    offset=request.args.get("offset",0,type=int)
    if (key and not re.fullmatch("[0-9a-f]{32}",key)) or offset is None or offset<0 or offset%2 or offset>1920000:
        abort(400)
    candidates=[]
    for path in iris.ROOT.glob("live-*/mail.wav"):
        try:
            match=re.fullmatch(r"live-([0-9a-f]{32})-.+",path.parent.name)
            if match and (not key or key==match[1]) and time.time()-path.stat().st_mtime<8:
                candidates.append((path.stat().st_mtime,match[1],path))
        except FileNotFoundError:
            continue
    closed=False
    if candidates:
        _,key,path=max(candidates)
    elif key and (iris.ROOT/(key+".wav")).is_file():
        path=iris.ROOT/(key+".wav")
        closed=True
    else:
        return jsonify(state="ended" if key else "idle")
    try:
        with path.open("rb") as f:
            header=f.read(44)
            if len(header)<44:
                return jsonify(state="buffering")
            if header[:4]!=b"RIFF" or header[8:16]!=b"WAVEfmt " or header[36:40]!=b"data" or struct.unpack_from("<HHIIHH",header,20)!=(1,1,8000,16000,2,16):
                abort(415)
            end=min(1920000,(f.seek(0,2)-44)//2*2)
            if not offset and not closed:
                offset=max(0,end-12000)
            f.seek(44+offset)
            chunk=f.read(max(0,min(32000,end-offset)))
    except FileNotFoundError:
        return jsonify(state="buffering")
    offset+=len(chunk)
    return jsonify(state="ended" if closed and offset>=end else "receiving",id=key,
                   test=os.getenv("IRIS_TEST_AUDIO")=="1",offset=offset,pcm=base64.b64encode(chunk).decode("ascii"))

if __name__=="__main__":
    from waitress import serve
    serve(app,host="127.0.0.1",port=8787)

