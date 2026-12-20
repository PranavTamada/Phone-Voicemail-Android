"""Single-owner voicemail store and rule evaluator. All timestamps are epoch ms."""
import os, time, re, json, uuid, wave, tempfile
from datetime import datetime, timedelta
from pathlib import Path
from zoneinfo import ZoneInfo

ROOT = Path(os.environ.get("IRIS_DATA", str(Path.home()/".iris-mail"))).resolve()
ROOT.mkdir(mode=0o700, parents=True, exist_ok=True)
PRIVATE = "The recipient is unavailable. Please leave a message."
GROUPS = ("Family", "Friends", "Recruiters", "Other")
DEFAULT = {"owner":"Pranav","statuses":{"Available":{"text":PRIVATE}}, "schedule":{},
           "enabled":False,"manual":"","until":0,"people":{},"voice":"en","zone":"Asia/Kolkata"}

def number(value):
    n = re.sub(r"[ ()-]", "", value or "")
    if re.fullmatch("0?[6-9][0-9]{9}", n):
        return "+91"+n[-10:]
    if re.fullmatch("91[6-9][0-9]{9}", n):
        return "+"+n
    return n if re.fullmatch(r"\+[1-9][0-9]{7,14}", n) else "Private"

def check(condition):
    if not condition:
        raise ValueError("Invalid configuration")

def validate(c):
    check(isinstance(c,dict) and isinstance(c["statuses"],dict) and "Available" in c["statuses"])
    check(type(c.get("greetingOnly",False)) is bool)
    check(isinstance(c["owner"],str) and 0<len(c["owner"])<=80)
    check(c["voice"] in ("en","en+f3","en+m3"))
    check(c["manual"]=="" or c["manual"] in c["statuses"])
    check(type(c["until"]) is int and 0<=c["until"]<4102444800000 and type(c["enabled"]) is bool)
    check(isinstance(c["zone"],str) and re.fullmatch("[A-Za-z0-9_+/-]+",c["zone"]))
    ZoneInfo(c["zone"])
    for key in ("people","schedule"):
        check(isinstance(c[key],dict))
    for n,g in c["people"].items():
        check(n.startswith("+") and number(n)==n and g in GROUPS)
    for h,s in c["schedule"].items():
        check(re.fullmatch("([01][0-9]|2[0-3]):[0-5][0-9]",h) and s in c["statuses"])
    for status,r in c["statuses"].items():
        check(0<len(status)<=64 and isinstance(r,dict) and r["text"])
        for k,v in r.items():
            check(k=="text" or k in GROUPS or k in c["people"])
            check(isinstance(v,str) and 0<len(v)<=500)
    return c

def write(path,obj):
    with tempfile.NamedTemporaryFile(dir=ROOT,mode="w",encoding="utf8",delete=False) as f:
        json.dump(obj,f)
    os.replace(f.name,path)

def config():
    try:
        return json.loads((ROOT/"rules.json").read_text("utf8"))
    except FileNotFoundError:
        return DEFAULT

def resolve(c,caller,ms=None):
    if ms is None:
        ms=int(time.time()*1000)
    zone=ZoneInfo(c["zone"])
    now=datetime.fromtimestamp(ms/1000,zone)
    until=None
    status="Available"
    if c["manual"] and (not c["until"] or ms<c["until"]):
        status=c["manual"]
        if c["until"]:
            until=datetime.fromtimestamp(c["until"]/1000,zone)
    elif c["enabled"] and c["schedule"]:
        slots=sorted(c["schedule"])
        hm=now.strftime("%H:%M")
        last=max((s for s in slots if s<=hm), default=slots[-1])
        status=c["schedule"][last]
        nxt=next((s for s in slots if s>hm),slots[0])
        until=now.replace(hour=int(nxt[:2]),minute=int(nxt[3:]),second=0,microsecond=0)
        if nxt<=hm:
            until+=timedelta(days=1)
    n=number(caller)
    group=c["people"].get(n)
    rule=c["statuses"][status]
    text=rule.get(n,rule.get(group,rule["text"])) if group else PRIVATE
    end=until.strftime("%I:%M %p").lstrip("0") if until else "later"
    for k,v in (("{name}",c["owner"]),("{status}",status),("{until}",end)):
        text=text.replace(k,v)
    return {"status":status,"text":text,"until":end,"voice":c["voice"],
            "own":bool(group and n not in rule and group not in rule and (ROOT/voicefile(status)).exists())}

def voicefile(status):
    import hashlib
    return "voice-"+hashlib.sha256(status.encode()).hexdigest()+".wav"

def save_message(path,caller,status,key=None):
    with wave.open(str(path),"rb") as f:
        seconds=f.getnframes()/f.getframerate()
    if seconds<0.35:
        path.unlink(missing_ok=True)
        return
    key=key or uuid.uuid4().hex
    os.replace(path,ROOT/(key+".wav"))
    data=dict(id=key,caller=number(caller),status=status,seconds=max(1,round(seconds)),
              date=int(time.time()*1000),transcript="",summary="")
    write(ROOT/(key+".json"),data)
    return data

