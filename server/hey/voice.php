<?php
header('Content-Type: application/json');
header('Cache-Control: no-store');
ini_set('display_errors','0');
function failCall($code=400){http_response_code($code);exit('{}');}
if($_SERVER['REQUEST_METHOD']!=='POST'||explode(';',$_SERVER['CONTENT_TYPE']??'')[0]!=='application/json')failCall();
$p=json_decode(file_get_contents('php://input',false,null,0,65537),true);
if(!is_array($p)||strlen(json_encode($p))>65536)failCall();
foreach(['room','id'] as $key)if(!is_string($p[$key]??null)||!preg_match('/^[a-f0-9]{48}$/D',$p[$key]))failCall();
$dir=sys_get_temp_dir().'/hey-android-'.hash('sha256',__DIR__);
if(!is_dir($dir)&&!@mkdir($dir,0700)&&!is_dir($dir))failCall(500);
if(is_link($dir)||!is_writable($dir))failCall(500);
$op=$p['op']??'';
$file=$dir.'/'.hash('sha256',$p['room']);
$now=time();
if($op==='create'){
 $count=0;
 foreach(new DirectoryIterator($dir) as $entry){
 if(!$entry->isFile())continue;
 if($entry->getMTime()<$now-86400)@unlink($entry->getPathname());
 else $count++;
 }
 if($count>=500)failCall(429);
}
$f=@fopen($file,$op==='create'?'x+':'r+');
if(!$f)failCall($op==='create'?500:410);
if(!flock($f,LOCK_EX))failCall(500);
$id=hash('sha256',$p['id']);
$r=$op==='create'?['users'=>[$id],'expires'=>$now+86400,'seq'=>0,'queue'=>[[],[]],'seen'=>[$now,$now]]:json_decode(stream_get_contents($f),true);
if(!$r||$now>$r['expires']||$now-max($r['seen'])>1800)failCall(410);
if($op==='join'&&count($r['users'])===1&&$id!==$r['users'][0])$r['users'][]=$id;
$i=array_search($id,$r['users'],true);
if($i===false)failCall(403);
if($op==='leave'){
 unlink($file);failCall(410);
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
rewind($f);ftruncate($f,0);
if(fwrite($f,$data)!==strlen($data))failCall(500);
fclose($f);
$turn=null;
if(in_array($op,['create','join'],true) && ($secret=getenv('HEY_TURN_SECRET')) && ($urls=getenv('HEY_TURN_URLS'))){
 $user=($now+86400).':'.substr($id,0,16);
 $turn=['urls'=>array_map('trim',explode(',',$urls)),'username'=>$user,
        'credential'=>base64_encode(hash_hmac('sha1',$user,$secret,true))];
}
echo json_encode(['peer'=>$other,'turn'=>$turn,'ready'=>count($r['users'])===2,'messages'=>$r['queue'][$i]]);
