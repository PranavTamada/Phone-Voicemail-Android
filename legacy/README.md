# Legacy

`server` is the old telephony server. No current app talks to it and no build includes it. It stays for its history.

## Test

```powershell
uv run --python 3.12 --with-requirements legacy/server/requirements.txt legacy/server/test_iris.py -v
```

## Where to look when it breaks

`server/iris.py` and `server/api.py`. Nothing in Iris depends on either.
