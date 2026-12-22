import json, re, secrets, subprocess, tempfile, time, urllib.error, urllib.request
from pathlib import Path
root = Path(__file__).resolve().parents[1]
tmp = tempfile.TemporaryDirectory()
server = subprocess.Popen(['php','-d','sys_temp_dir='+tmp.name,'-S','127.0.0.1:18991','-t',str(root/'server')],stderr=subprocess.DEVNULL)
host, friend, third = [secrets.token_hex(24) for _ in range(3)]
url='http://127.0.0.1:18991/hey/index.php'
def api(person, op, status=200, **extra):
    body = dict(id=person,op=op,**extra)
    req = urllib.request.Request(url,json.dumps(body).encode(),{'Content-Type':'application/json'})
    try:
        res = urllib.request.urlopen(req,timeout=3)
    except urllib.error.HTTPError as error:
        res = error
    assert res.code == status, (op,res.code,status)
    return json.load(res)
try:
    time.sleep(.4)
    assert json.load(urllib.request.urlopen(url))['version']==3
    first=api(host,'create')
    room,code=first['room'],first['code']
    assert re.fullmatch('[0-9]{4}',code) and not first['ready'] and first['ttl']==600
    second=api(host,'create')
    assert second['code']!=code
    api(friend,'join',400,code='123')
    api(friend,'join',400,code=1234)
    api(third,'poll',403,room=room)
    api(host,'join',410,code=code)
    guest=api(friend,'join',code=code)
    assert guest['ready'] and guest['room']==room
    api(third,'join',410,code=code)
    api(third,'leave',403,room=room)
    api(host,'send',room=room,msg={'sdp':'sample'})
    api(host,'send',room=room,msg={'ice':'candidate'})
    received=api(friend,'poll',room=room,stats={'up':24,'ping':88})['messages']
    assert received == [[1,{'sdp':'sample'}],[2,{'ice':'candidate'}]]
    assert not api(friend,'poll',room=room,ack=2,stats={'up':24})['messages']
    assert api(host,'poll',room=room)['peer']['up']==24
    batch=[{'seq':1,'msg':{'restart':True}},{'seq':2,'msg':{'ice':'retry'}}]
    for _ in range(2):
        assert api(host,'poll',room=room,batch=batch,stats={'concealed':2.4})['accepted']==2
    result=api(friend,'poll',room=room)
    assert len(result['messages'])==2 and result['peer']['concealed']==2.4
    api(host,'poll',400,room=room,batch=[{'seq':4,'msg':{}}])
    api(host,'leave',410,room=room)
    api(friend,'poll',410,room=room)
    api(friend,'join',410,code=code)
    folder=next(Path(tmp.name).glob('hey-v2-*'))
    f=folder/('room-'+second['room'])
    data=json.loads(f.read_text())
    data['joinBy']=int(time.time())-1
    f.write_text(json.dumps(data))
    api(friend,'join',410,code=second['code'])
    for _ in range(5):api(third,'join',410,code=code)
    api(third,'join',429,code=code)
    print('Codes, expiration, permissions, single use, signaling, cleanup and throttling passed.')
finally:
    server.terminate()
    server.wait()
    tmp.cleanup()
