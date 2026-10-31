import concurrent.futures, urllib.request, json, pathlib, datetime, sys
ROOT=pathlib.Path(__file__).parent
URLS=sys.argv[1:] or [
'https://ice1.somafm.com/status-json.xsl','https://radio.sillylaird.ca/status-json.xsl',
'https://noasrv.caster.fm:10182/status-json.xsl','http://yayin.arabeskfm.biz:8042/statistics?json=1',
'http://yayin.arabeskfm.biz:8042/statistics','https://radio.ponyvillefm.com/api/nowplaying',
'https://radio.freakquency.de/api/nowplaying','https://demo.azuracast.com/api/nowplaying',
'https://metadata.infomaniak.com/api/radio/1/metadata',
'https://de1.api.radio-browser.info/json/stations/search?url=infomaniak&limit=12&hidebroken=true']
def fetch(url):
 row={'url':url,'checked_at':datetime.datetime.now(datetime.timezone.utc).isoformat()}
 try:
  with urllib.request.urlopen(urllib.request.Request(url,headers={'User-Agent':'RadioDroid2 metadata coverage validation'}),timeout=8) as r:
   row.update(status=r.status,type=r.headers.get_content_type(),final_url=r.url)
   if row['type'].startswith('audio/') or row['type'].startswith('video/'): return row
   data=r.read(262145)
   if len(data)>262144: row['error']='oversize'; return row
   text=data.decode('utf-8',errors='replace')
   row['body']=json.loads(text) if 'json' in row['type'] else text[:30000]
 except Exception as e: row['error']=str(e)
 return row
with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
 results=list(pool.map(fetch,URLS))
(ROOT/('probes-%02d.json'%len(list(ROOT.glob('probes*.json'))))).write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding='utf-8')
for row in results:
 print(row['url'],row.get('status'),row.get('type'),row.get('error',''))
 body=row.get('body'); print(str(body)[:1800])
