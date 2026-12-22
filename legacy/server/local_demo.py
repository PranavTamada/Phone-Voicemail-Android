"""Run from the full source bundle for a local test with a synthetic recording."""
from pathlib import Path
import os,shutil
os.environ["IRIS_DATA"]=str(Path(__file__).resolve().parent/"demo-store")
import api,iris
from waitress import serve

if not any(iris.ROOT.glob("????????????????????????????????.json")):
    p=iris.ROOT/"sample.wav"
    shutil.copyfile(Path(__file__).resolve().parent/"demo.wav",p)
    sample=iris.save_message(p,"+12025550112","Studying")
    if sample:
        sample["test"]=True
        iris.write(iris.ROOT/(sample["id"]+".json"),sample)
print("Local test only. The private pairing key is in legacy/server/demo-store/pairing.key",flush=True)
serve(api.app,host="127.0.0.1",port=8787)


