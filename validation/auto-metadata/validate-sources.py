"""Manually validate bundled public sources, without audio requests or redirects.
Run from the product root: python validation/auto-metadata/validate-sources.py
"""
import datetime, json, pathlib, urllib.request
root=pathlib.Path(__file__).resolve().parents[2]
registry=json.loads((root/"app/src/main/assets/metadata_sources.json").read_text(encoding="utf-8"))
class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self,*args,**kwargs): return None
opener=urllib.request.build_opener(NoRedirect())
results=[]
for source in registry["sources"]:
    item={"id":source["id"],"kind":source["kind"],"checked_at":datetime.datetime.now(datetime.timezone.utc).isoformat()}
    try:
        request=urllib.request.Request(source["endpoint"],headers={"User-Agent":"RadioDroid2 metadata validation", "Accept":"application/json", "Cache-Control":"no-cache"})
        with opener.open(request,timeout=10) as response:
            item["http_status"]=response.status
            item["content_type"]=response.headers.get_content_type()
            if item["content_type"] != "application/json": raise ValueError("unexpected content type")
            body=response.read(262145)
            if len(body)>262144: raise ValueError("oversized body")
            payload=json.loads(body)
        now=datetime.datetime.now(datetime.timezone.utc).timestamp()
        if source["kind"]=="kexp":
            rows=payload["results"]
            if len(rows)!=1: raise ValueError("ambiguous result")
            row=rows[0]
            stamp=datetime.datetime.fromisoformat(row["airdate"].replace("Z","+00:00")).timestamp()
            item["identity_match"]=source["identity"]=="kexp"
        elif source["kind"]=="azuracast":
            item["identity_match"]=payload["station"]["shortcode"]==source["identity"]
            row=payload["now_playing"]
            stamp=row["played_at"]
            item["elapsed_consistent"]=abs(now-stamp-row["elapsed"])<=30
        elif source["kind"]=="instant-audio":
            if payload.get("success") is not True: raise ValueError("unsuccessful response")
            row=max(payload["result"],key=lambda r:r["track_played"])
            stamp=row["track_played"]
            item["identity_match"]=source["identity"]=="11/melodia"
        else: raise ValueError("validator does not support this source kind")
        item["source_timestamp"]=stamp
        item["age_seconds"]=round(now-stamp,3)
        item["fresh"]=bool(item["identity_match"] and -30<=now-stamp<=360 and item.get("elapsed_consistent",True))
        item["audio_timing_verified"]=False
    except Exception as error:
        item["error"]=type(error).__name__
        item["fresh"]=False
    results.append(item)
print(json.dumps({"registry_version":registry["version"],"results":results},indent=2))
