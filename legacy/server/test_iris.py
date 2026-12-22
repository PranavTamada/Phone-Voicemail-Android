import unittest, tempfile, os, sys, json, io, wave, shutil
from datetime import datetime
from pathlib import Path
from unittest.mock import patch

tmp=tempfile.TemporaryDirectory()
os.environ["IRIS_DATA"]=tmp.name
os.environ["IRIS_TOKEN"]="test"*12
import iris, api, answer

class Tests(unittest.TestCase):
    def setUp(self):
        self.client=api.app.test_client()
        self.headers={"Authorization":"Bearer "+api.TOKEN}
        self.n="+919000000001"
        self.c={**iris.DEFAULT,"enabled":True,"schedule":{"06:00":"Available","23:00":"Sleeping"},
             "people":{self.n:"Family"},"statuses":{"Sleeping":{"text":"{name} is {status} until {until}","Family":"Call twice"},"Available":{"text":"hello"}}}
    def at(self,t,caller=None):
        ms=datetime.fromisoformat("2026-12-16T"+t+":00+05:30").timestamp()*1000
        return iris.resolve(self.c,caller or self.n,ms)
    def test_privacy(self):
        for n in ("unknown","hidden","+919000000011","",None):
            self.assertEqual(iris.resolve(self.c,n)["text"],iris.PRIVATE)
    def test_schedule(self):
        self.assertEqual(self.at("05:59")["text"],"Call twice")
        self.assertEqual(self.at("06:00")["text"],"hello")
        self.assertEqual(self.at("23:00")["status"],"Sleeping")
    def test_override(self):
        self.c["statuses"]["Sleeping"][self.n]="Custom"
        self.assertEqual(self.at("02:00","09000000001")["text"],"Custom")
    def test_expiration(self):
        self.c.update(manual="Sleeping",until=int(datetime.fromisoformat("2026-12-16T08:00:00+05:30").timestamp()*1000))
        self.c["people"][self.n]="Other"
        self.assertEqual(self.at("07:59")["text"],"Pranav is Sleeping until 8:00 AM")
        self.assertEqual(self.at("08:00")["text"],"hello")
    def test_auth_validation(self):
        self.assertEqual(self.client.get("/messages").status_code,401)
        self.assertEqual(self.client.put("/rules",json=self.c,headers=self.headers).status_code,200)
        self.c["schedule"]["25:00"]="Invisible"
        self.assertEqual(self.client.put("/rules",json=self.c,headers=self.headers).status_code,400)
        self.assertNotIn("25:00",iris.config()["schedule"])
    def test_recording(self):
        buf=io.BytesIO()
        with wave.open(buf,"wb") as w:
            w.setparams((1,2,8000,0,"NONE",""));w.writeframes(bytes(16000))
        url="/voice/"+iris.voicefile("Sleeping")[6:-4]
        self.assertEqual(self.client.put(url,headers=self.headers,data=buf.getvalue()).status_code,200)
        self.c["people"][self.n]="Other"
        self.assertTrue(self.at("01:00")["own"])
        self.assertFalse(self.at("01:00","private")["own"])
        self.client.put(url,headers=self.headers,data=b"")
    def test_announcement_sync(self):
        self.assertTrue(self.client.get("/capabilities",headers=self.headers).json["greetingOnly"])
        self.c["greetingOnly"]=True
        self.assertEqual(self.client.put("/rules",json=self.c,headers=self.headers).status_code,400)
        buf=io.BytesIO()
        with wave.open(buf,"wb") as w:
            w.setparams((1,2,8000,0,"NONE",""));w.writeframes(bytes(16000))
        name=iris.voicefile("__iris_public_announcement__")
        try:
            self.assertEqual(self.client.put("/voice/"+name[6:-4],headers=self.headers,data=buf.getvalue()).status_code,200)
            self.assertTrue(self.client.put("/rules",json=self.c,headers=self.headers).json["greetingOnly"])
            self.assertTrue(iris.config()["greetingOnly"])
        finally:
            (iris.ROOT/name).unlink(missing_ok=True)

    def test_announcement_missing_audio(self):
        with patch.object(sys,"stdin",io.StringIO("\n")),patch.object(iris,"config",return_value={"greetingOnly":True}),patch.object(answer,"command") as agi:
            answer.main()
            agi.assert_called_once_with("HANGUP")

    def test_announcement(self):
        wav=iris.ROOT/iris.voicefile("__iris_public_announcement__")
        shutil.copyfile(Path(__file__).with_name("demo.wav"),wav)
        try:
            with patch.object(sys,"stdin",io.StringIO("\n")),patch.object(iris,"config",return_value={"greetingOnly":True}),patch.object(answer,"command",return_value="200 result=0") as agi,patch.object(iris,"save_message") as save:
                answer.main()
                self.assertEqual([x.args[0].split()[0] for x in agi.call_args_list],["ANSWER","STREAM","HANGUP"])
                save.assert_not_called()
        finally:
            wav.unlink()

    def test_agi_hangup(self):
        lines=[]
        def simulate(line):
            lines.append(line)
            if line.startswith("RECORD FILE"):
                with wave.open(line.split('"')[1]+".wav","wb") as w:
                    w.setparams((1,2,8000,0,"NONE",""));w.writeframes(bytes(16000))
                self.assertEqual(self.client.get("/live").status_code,401)
                self.assertEqual(self.client.get("/live?id=bad",headers=self.headers).status_code,400)
                self.assertEqual(self.client.get("/live?offset=-2",headers=self.headers).status_code,400)
                self.part=self.client.get("/live",headers=self.headers).get_json()
                self.assertEqual(self.part["state"],"receiving")
                self.assertEqual(self.part["offset"],16000)
                import base64
                self.assertEqual(len(base64.b64decode(self.part["pcm"])),12000)
                return "200 result=-1 (hangup)"
            return "200 result=0"
        with patch.object(sys,"stdin",io.StringIO("agi_callerid: "+self.n+"\\n\\n".replace("\\n","\n"))),patch.object(answer,"speak"),patch.object(answer,"command",simulate),patch.dict(os.environ,IRIS_TRUST_CLI="no"):
            answer.main()
        self.assertEqual(len(lines),4)
        data=self.client.get("/messages",headers=self.headers).get_json()[0]
        self.assertEqual(data["caller"],"Private")
        self.assertEqual(self.part["id"],data["id"])
        last=self.client.get("/live?id="+data["id"]+"&offset=15000",headers=self.headers).get_json()
        self.assertEqual(last["state"],"ended")
        self.assertEqual(last["offset"],16000)
        self.assertEqual(self.client.get("/live",headers=self.headers).get_json()["state"],"idle")
        with self.client.get("/audio/"+data["id"],headers=self.headers) as response:
            self.assertEqual(response.data[:4],b"RIFF")

if __name__=="__main__":
    unittest.main()
