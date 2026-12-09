import json, os, subprocess
from datetime import datetime, timezone
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'research'
REPO=os.environ.get('SOURCE_REPO','legend176/LegendOfMir2_VC')
COMMIT=os.environ.get('SOURCE_COMMIT','23a64e435468ccbb198eff9c31d6dfcbc0c236ad')
CACHE=ROOT/'.source-cache'
def run(*args,cwd=None): return subprocess.check_output(args,cwd=cwd,text=True).strip()
def main():
 OUT.mkdir(exist_ok=True)
 if not (CACHE/'.git').exists(): run('git','clone','--filter=blob:none','--no-checkout','https://github.com/'+REPO+'.git',str(CACHE))
 run('git','fetch','--depth=1','origin',COMMIT,cwd=CACHE)
 rows=run('git','ls-tree','-r','-l',COMMIT,cwd=CACHE).splitlines()
 files=[]
 for row in rows:
  meta,path=row.split('\t',1); mode,kind,sha,*size=meta.split()
  if kind=='blob': files.append({'path':path,'blob_sha':sha,'size_bytes':int(size[0]) if size and size[0].isdigit() else None,'status':'pending','read_ranges':[],'understood':False,'notes':''})
 files.sort(key=lambda x:x['path'].lower())
 audit=OUT/'MIR2-reading-audit.json'; old={}
 if audit.exists(): old={x['path']:x for x in json.loads(audit.read_text(encoding='utf-8')).get('files',[])}
 for item in files:
  prior=old.get(item['path'])
  if prior and prior.get('blob_sha')==item['blob_sha']:
   for key in ('status','read_ranges','understood','notes'): item[key]=prior.get(key,item[key])
 pending=[x for x in files if x['status']!='complete']; queue=[x['path'] for x in pending[:10]]
 now=datetime.now(timezone.utc).isoformat(); total=len(files)
 audit.write_text(json.dumps({'source_repository':REPO,'source_commit':COMMIT,'generated_at_utc':now,'file_count':total,'files':files},ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
 (OUT/'next-batch.json').write_text(json.dumps({'generated_at_utc':now,'batch_size':len(queue),'paths':queue},ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
 complete=sum(x['status']=='complete' for x in files); understood=sum(x['understood'] for x in files)
 report=['# MIR2 源码研究自动化状态','',f'- 来源仓库：{REPO}',f'- 固定提交：{COMMIT}',f'- 统计时间（UTC）：{now}',f'- 文件清点率：100%（{total}/{total}）',f'- 完整阅读率：{complete/total*100 if total else 0:.2f}%（{complete}/{total}）',f'- 理解率：{understood/total*100 if total else 0:.2f}%（{understood}/{total}）','- 独立复刻可执行度：0%（尚无 Android 运行验收证据）',f'- 下一批队列：{len(queue)} 个文件','','本工作流只清点文件、校验 Blob SHA、维护审计记录和生成队列；不会自动标记阅读/理解，也不执行无人值守 AI 分析。','']
 (OUT/'progress.md').write_text('\n'.join(report),encoding='utf-8')
 print('Files:',total,'complete:',complete,'understood:',understood,'next batch:',len(queue))
if __name__=='__main__': main()
