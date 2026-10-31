import urllib.request, concurrent.futures, json, pathlib
urls=['https://rouge-fm.ice.infomaniak.ch/rouge-fm-128.mp3','https://lfm.ice.infomaniak.ch/lfm-high.mp3','https://radioswisspop.ice.infomaniak.ch/radioswisspop-high.mp3','http://yayin.arabeskfm.biz:8042/stream','https://radio.sillylaird.ca/stream']
def get(u):
 r={'url':u}
 try:
  with urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':'RadioDroid2 coverage validation','Icy-MetaData':'1'}),timeout=6) as f:
   r['final_url']=f.url;r['headers']=dict(f.headers)
 except Exception as e:r['error']=str(e)
 return r
with concurrent.futures.ThreadPoolExecutor(max_workers=4) as p:rows=list(p.map(get,urls))
pathlib.Path(__file__).with_name('headers.json').write_text(json.dumps(rows,indent=2),encoding='utf-8')
print(json.dumps(rows,indent=2))
