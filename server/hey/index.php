<?php
declare(strict_types=1);
header('Content-Type: application/json; charset=utf-8');
header('Cache-Control: no-store');
ini_set('display_errors','0');
umask(0077);
function failCall(int $code=400): never {
    http_response_code($code);
    exit('{}');
}
function validKey($v):bool {
    return is_string($v) && preg_match('/^[a-f0-9]{48}$/D',$v)===1;
}
function saveState(string $path,array $state):void {
    $data=json_encode($state,JSON_THROW_ON_ERROR);
    $tmp=$path.'.tmp';
    if(file_put_contents($tmp,$data)!==strlen($data)||!rename($tmp,$path))failCall(500);
}
function readState(string $path):array {
    if(!is_file($path))return [];
    return json_decode(file_get_contents($path),true,64,JSON_THROW_ON_ERROR);
}
set_exception_handler(static function(Throwable $e){failCall(500);});
$dir=sys_get_temp_dir().'/hey-v2-'.hash('sha256',__DIR__);
if(!is_dir($dir)&&!@mkdir($dir,0700)&&!is_dir($dir))failCall(500);
if(is_link($dir)||!is_writable($dir)||(fileperms($dir)&0077))failCall(500);
if($_SERVER['REQUEST_METHOD']==='GET')exit('{"service":"Hey","version":2,"ready":true}');
if($_SERVER['REQUEST_METHOD']!=='POST'||explode(';',$_SERVER['CONTENT_TYPE']??'')[0]!=='application/json')failCall();
$raw=file_get_contents('php://input',false,null,0,65537);
if(strlen($raw)>65536)failCall(413);
$p=json_decode($raw,true,16);
if(!is_array($p)||!validKey($p['id']??null))failCall();
$op=$p['op']??'';
if(!in_array($op,['create','join','poll','send','leave'],true))failCall();
$now=time();
$id=hash('sha256',$p['id']);
$room=$p['room']??'';
$code=$p['code']??'';
$opening=in_array($op,['create','join'],true);
if($op==='join'&&(!is_string($code)||!preg_match('/^[0-9]{4}$/D',$code)))failCall();
// Only short local file operations run under this lock. Concurrent joins are serialized.
$lock=fopen($dir.'/lock','c');
if(!$lock||!flock($lock,LOCK_EX))failCall(500);
if($opening){
    $limits=readState($dir.'/rates');
    $limits=array_filter($limits,fn($v)=>$v[0]>$now);
    $ip=hash('sha256',$_SERVER['REMOTE_ADDR']??'');
    foreach([$op.$ip=>($op==='join'?10:12),$op.'-total'=>($op==='join'?200:100)] as $key=>$max){
        $limits[$key]??=[$now+60,0];
        if(++$limits[$key][1]>$max){
            header('Retry-After: '.($limits[$key][0]-$now));
            failCall(429);
        }
    }
    saveState($dir.'/rates',$limits);
    $codes=readState($dir.'/codes');
    if($op==='create'){
        // Reserve used codes briefly so an old code cannot immediately reach a different room.
        foreach($codes as $k=>$entry){
            if($entry['until']<=$now)unset($codes[$k]);
        }
        foreach(glob($dir.'/room-*') as $path){
            $age=$now-filemtime($path);
            if($age>1800||($age>600&&count(readState($path)['users']??[])<2))@unlink($path);
        }
        if(count($codes)>=9000)failCall(429);
        $n=random_int(0,9999);
        do{
            $code=sprintf('%04d',$n);
            $n=($n+1)%10000;
        }while(isset($codes[$code]));
        $room=bin2hex(random_bytes(24));
    }else{
        $room=$codes[$code]['room']??'';
        if(!validKey($room))failCall(410);
    }
}
if(!validKey($room))failCall();
$file=$dir.'/room-'.$room;
if($op==='create'){
    $r=['users'=>[$id],'expires'=>$now+86400,'joinBy'=>$now+600,'seq'=>0,'queue'=>[[],[]],'seen'=>[$now]];
    $codes[$code]=['room'=>$room,'until'=>$now+3600];
    saveState($dir.'/codes',$codes);
}else{
    $r=readState($file);
    if(!$r)failCall(410);
    if($now>=$r['expires']||$now-max($r['seen'])>1800||(count($r['users'])===1&&$now>=$r['joinBy'])){
        unlink($file);
        failCall(410);
    }
    if($op==='join'){
        if(count($r['users'])!==1||$r['users'][0]===$id||$now-$r['seen'][0]>60)failCall(410);
        $r['users'][]=$id;
        unset($codes[$code]['room']);
        saveState($dir.'/codes',$codes);
    }
}
$i=array_search($id,$r['users'],true);
if($i===false)failCall(403);
if($op==='leave'){
    unlink($file);
    failCall(410);
}
$r['seen'][$i]=$now;
if($op==='poll'){
 $stats=['time'=>$now];
 foreach(['ping','rtt','up','down','loss','mic'] as $key){
  $v=$p['stats'][$key]??null;
  if(is_numeric($v)&&$v>=0&&$v<1000000)$stats[$key]=(float)$v;
 }
 $r['stats'][$i]=$stats;
}
$other=$r['stats'][1-$i]??null;
if($other)$other['age']=$now-$other['time'];
if($op==='send'){
 if(!is_array($p['msg']??null)||count($r['queue'][1-$i])>=80)failCall();
 $r['queue'][1-$i][]=[++$r['seq'],$p['msg']];
}
$ack=(int)($p['ack']??0);
$r['queue'][$i]=array_values(array_filter($r['queue'][$i],fn($m)=>$m[0]>$ack));
$data=json_encode($r);
if(strlen($data)>262144)failCall(413);
saveState($file,$r);
fclose($lock);
$turn=null;
if(in_array($op,['create','join'],true) && ($secret=getenv('HEY_TURN_SECRET')) && ($urls=getenv('HEY_TURN_URLS'))){
 $user=($now+86400).':'.substr($id,0,16);
 $turn=['urls'=>array_map('trim',explode(',',$urls)),'username'=>$user,
        'credential'=>base64_encode(hash_hmac('sha1',$user,$secret,true))];
}
echo json_encode(['room'=>$room,'code'=>$op==='create'?$code:null,'ttl'=>max(0,$r['joinBy']-$now),'peer'=>$other,'turn'=>$turn,'ready'=>count($r['users'])===2,'messages'=>$r['queue'][$i]]);
