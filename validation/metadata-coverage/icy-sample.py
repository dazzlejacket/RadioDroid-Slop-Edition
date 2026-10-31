import urllib.request, json, datetime, pathlib, concurrent.futures
streams=[('LFM','https://lausannefm.ice.infomaniak.ch/lausannefm-high.mp3'),('One FM','https://onefm.ice.infomaniak.ch/onefm-high.mp3'),('Sillylaird Radio','https://radio.sillylaird.ca/stream')]
def sample(pair):
 name,url=pair;row={'station':name,'stream':url,'checked_at':datetime.datetime.now(datetime.timezone.utc).isoformat()}
 try:
  with urllib.request.urlopen(urllib.request.Request(url,headers={'User-Agent':'RadioDroid2 coverage validation','Icy-MetaData':'1'}),timeout=8) as r:
   row['type']=r.headers.get_content_type();interval=int(r.headers.get('icy-metaint','0'));row['icy_metaint']=interval
   if not 0<interval<=65536:raise ValueError('No bounded ICY interval')
   def read_exact(n):
    data=b''
    while len(data)<n:
     part=r.read(n-len(data))
     if not part:raise EOFError()
     data+=part
    return data
   for i in range(4):
    read_exact(interval); size=read_exact(1)[0]*16;raw=read_exact(size) if size else b''
    if raw:
     try:text=raw.decode('utf-8')
     except UnicodeDecodeError:text=raw.decode('latin1')
     row['raw_icy']=text.rstrip('\0');break
   row['has_title']='StreamTitle=' in row.get('raw_icy','')
 except Exception as e:row['error']=str(e)
 return row
with concurrent.futures.ThreadPoolExecutor(max_workers=3) as p:rows=list(p.map(sample,streams))
pathlib.Path(__file__).with_name('icy-samples.json').write_text(json.dumps(rows,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps(rows,ensure_ascii=True,indent=2))
