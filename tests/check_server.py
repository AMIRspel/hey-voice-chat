import json, secrets, subprocess, time, urllib.error, urllib.request
from pathlib import Path
root = Path(__file__).resolve().parents[1]
server = subprocess.Popen(['php','-S','127.0.0.1:18991','-t',str(root/'server')],stderr=subprocess.DEVNULL)
room, host, friend, third = [secrets.token_hex(24) for _ in range(4)]
def api(person, op, status=200, **extra):
    body = dict(room=room, id=person, op=op, **extra)
    req = urllib.request.Request('http://127.0.0.1:18991/hey/voice.php',json.dumps(body).encode(),{'Content-Type':'application/json'})
    try:
        res = urllib.request.urlopen(req,timeout=3)
    except urllib.error.HTTPError as error:
        res = error
    assert res.code == status, res.code
    return json.load(res)
try:
    time.sleep(.4)
    assert not api(host,'create')['ready']
    assert api(friend,'join')['ready']
    api(third,'join',403)
    api(third,'leave',403)
    api(host,'send',msg={'sdp':'sample'})
    api(host,'send',msg={'ice':'candidate'})
    received = api(friend,'poll',stats={'up':24,'ping':88})['messages']
    assert received == [[1,{'sdp':'sample'}],[2,{'ice':'candidate'}]]
    assert not api(friend,'poll',ack=2,stats={'up':24})['messages']
    assert api(host,'poll')['peer']['up']==24
    api(host,'leave',410)
    api(friend,'poll',410)
    print('Room lifecycle, capacity, stats and message acknowledgments passed.')
finally:
    server.terminate()
    server.wait()
