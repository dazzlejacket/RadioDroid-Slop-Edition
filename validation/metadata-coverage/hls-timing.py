import urllib.request,urllib.parse,json,pathlib,datetime
rows=[]
url='https://r90.letio.com/io/?gs=7000&type=master.m3u8'
for _ in range(2):
 row={'url':url,'checked_at':datetime.datetime.now(datetime.timezone.utc).isoformat()}
 try:
  with urllib.request.urlopen(urllib.request.Request(url,headers={'User-Agent':'RadioDroid2 timing validation'}),timeout=8) as r:
   row['status']=r.status;row['content_type']=r.headers.get_content_type()
   if row['content_type'] not in ('application/vnd.apple.mpegurl','application/x-mpegurl','audio/x-mpegurl','audio/mpegurl'):raise ValueError('not an HLS manifest')
   body=r.read(16385)
   if len(body)>16384:raise ValueError('oversized manifest')
   text=body.decode('utf-8-sig');row['manifest']=text
   row['has_standard_program_date_time']='#EXT-X-PROGRAM-DATE-TIME:' in text
   next_url=next((urllib.parse.urljoin(url,line.strip()) for line in text.splitlines() if line.strip() and not line.startswith('#') and urllib.parse.urlsplit(urllib.parse.urljoin(url,line.strip())).hostname=='r90.letio.com'),None)
  rows.append(row)
  if '#EXT-X-STREAM-INF' not in text or not next_url or urllib.parse.urlsplit(next_url).hostname!='r90.letio.com':break
  url=next_url
 except Exception as e:
  row['error']=str(e);rows.append(row);break
pathlib.Path(__file__).with_name('hls-timing.json').write_text(json.dumps(rows,indent=2),encoding='utf-8')
print(json.dumps(rows,indent=2))
