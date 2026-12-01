"""Two-screen configuration correction. Plan by default; --apply first backs up and validates every changed row.

DB_PASSWORD must be supplied through the environment. Does not touch business documents or schema DDL.
"""
import argparse, datetime, json, os, pathlib, sys
import oracledb

sys.stdout.reconfigure(encoding='utf-8')
parser=argparse.ArgumentParser();parser.add_argument('--apply',action='store_true');parser.add_argument('--output',required=True)
args=parser.parse_args();out=pathlib.Path(args.output);out.mkdir(parents=True,exist_ok=True)
conn=oracledb.connect(user=os.environ.get('DB_USER','dtnn_business'),password=os.environ['DB_PASSWORD'],dsn=os.environ.get('DB_DSN','10.15.24.105:1521/orcl'),tcp_connect_timeout=10)
conn.call_timeout=30000;cur=conn.cursor();changes=[]
if not args.apply:cur.execute('SET TRANSACTION READ ONLY')
def rows(sql,bind=None):
 cur.execute(sql,bind or {});keys=[x[0] for x in cur.description];return [dict(zip(keys,r)) for r in cur.fetchall()]
def field(code,key,grid=None):
 rs=rows('SELECT f.* FROM DOC_TYPE_FIELD f JOIN DOC_TYPE t ON t.DOC_TYPE_ID=f.DOC_TYPE_ID WHERE t.DOC_TYPE_CODE=:code AND f.FIELD_KEY=:key AND '+('f.GRID_KEY IS NULL' if grid is None else 'f.GRID_KEY=:grid'),{'code':code,'key':key,**({'grid':grid} if grid else {})})
 if len(rs)!=1:raise RuntimeError(f'Expected exactly one {code}/{grid}/{key}, found {len(rs)}')
 return rs[0]
def update(table,pk,row,values):
 delta={k:v for k,v in values.items() if row.get(k)!=v}
 if delta:changes.append({'kind':'update','table':table,'pk':pk,'id':row[pk],'before':row,'values':delta})
def uf(code,key,values,grid=None):update('DOC_TYPE_FIELD','DOC_TYPE_FIELD_ID',field(code,key,grid),values)

# MD explicitly says the input decision, even for inspection before export.
decision=field('BBBGHSO','DECISION_NO')['SOURCE_REF'].replace("'QDNK','QDGNVDK'","'QDNK','QDGNVDK','LNK'")
uf('PKNCL','DECISION_NO',{'SOURCE_REF':decision,'PLACEHOLDER':'Nhập/tìm theo số quyết định nhập','DEPENDS_ON':None})
uf('PKNCL','GOODS_CATEGORY',{'VISIBLE_WHEN':"GOODS_GROUP = 'MUOI'",'LABEL':'Loại hàng'})
uf('PKNCL','RESULT',{'VISIBLE_WHEN':None,'SOURCE_REF':json.dumps([{'value':'0','label':'ĐẠT'},{'value':'1','label':'KHÔNG ĐẠT'}],ensure_ascii=False)})
result=field('PKNCL','CRITERIA_RESULT','CRITERIA')
uf('PKNCL','CRITERIA_RESULT',{'SOURCE_REF':result['SOURCE_REF'] if "NVL(i.RULE_TYPE,'ENUM')" in result['SOURCE_REF'] else result['SOURCE_REF'].replace('i.RULE_TYPE',"NVL(i.RULE_TYPE,'ENUM')")},'CRITERIA')
grid=rows("SELECT g.* FROM DOC_TYPE_GRID g JOIN DOC_TYPE t ON t.DOC_TYPE_ID=g.DOC_TYPE_ID WHERE t.DOC_TYPE_CODE='PKNCL' AND g.GRID_KEY='CRITERIA'")[0]
update('DOC_TYPE_GRID','DOC_TYPE_GRID_ID',grid,{'SOURCE_REF':grid['SOURCE_REF'] if "NVL(i.RULE_TYPE,'ENUM')" in grid['SOURCE_REF'] else grid['SOURCE_REF'].replace('i.RULE_TYPE',"NVL(i.RULE_TYPE,'ENUM')")})
# Grid SELECTABLE remains true at intermediate nodes: selecting them is allowed, saving requires all four ancestors.
for code in ['BBBGHSO','PKNCL']:
 uf(code,'QUALITY_LOCATION_ID',{'PLACEHOLDER':'-- Chọn điểm kho / nhà kho / ngăn-lô --'})
for grid in ['RECEIVER_REPS','WAREHOUSE_REPS','DELIVERER_REPS']:
 uf('BBBGHSO','IS_SIGNER',{'DEPENDS_ON':'MEMBER_NAME'},grid)
for grid in ['RECEIVER_REPS','WAREHOUSE_REPS']:
 f=field('BBBGHSO','MEMBER_NAME',grid)
 rs=rows("SELECT * FROM DOC_FIELD_RULE WHERE DOC_TYPE_FIELD_ID=:id AND RULE_KIND='SOURCE_MEMBER'",{'id':f['DOC_TYPE_FIELD_ID']})
 if rs:
  update('DOC_FIELD_RULE','DOC_FIELD_RULE_ID',rs[0],{'STATUS':1})
 else:
  changes.append({'kind':'insert_rule','table':'DOC_FIELD_RULE','values':{'DOC_TYPE_FIELD_ID':f['DOC_TYPE_FIELD_ID'],'RULE_KIND':'SOURCE_MEMBER','MSG_KEY':'validation.invalid','SEVERITY':'ERROR','SORT_ORDER':95,'STATUS':1}})
for code,key,grid,length in [('PKNCL','INSPECTION_TIMES',None,3),('BBBGHSO','MEMBER_ID_NO','DELIVERER_REPS',12)]:
 f=field(code,key,grid)
 rs=rows("SELECT * FROM DOC_FIELD_RULE WHERE DOC_TYPE_FIELD_ID=:id AND RULE_KIND='MAX_LEN'",{'id':f['DOC_TYPE_FIELD_ID']})
 if not rs:changes.append({'kind':'insert_rule','table':'DOC_FIELD_RULE','values':{'DOC_TYPE_FIELD_ID':f['DOC_TYPE_FIELD_ID'],'RULE_KIND':'MAX_LEN','RULE_PARAM':str(length),'MSG_KEY':' ','SEVERITY':'ERROR','SORT_ORDER':96,'STATUS':1}})

# Printed quantities in the handover minutes use two digits as required by the MD.
for row in rows("SELECT tf.* FROM DOC_TEMPLATE_FIELD tf JOIN DOC_TYPE t ON t.DOC_TYPE_ID=tf.DOC_TYPE_ID WHERE t.DOC_TYPE_CODE='BBBGHSO' AND tf.STATUS=1"):
 if row.get('FIELD_KEY')=='DOC_DATE':
  update('DOC_TEMPLATE_FIELD','DOC_TEMPLATE_FIELD_ID',row,{'FIELD_KEY':'PRINT_DOC_DATE','TRANSFORM':None})
 if row.get('FIELD_KEY','').endswith(('_QTY','_COPIES','_TOTAL','_SUM')) and row['GRID_KEY'] is None:
  update('DOC_TEMPLATE_FIELD','DOC_TEMPLATE_FIELD_ID',row,{'FORMAT_PATTERN':'00'})
# Explicitly keep the date representation of the M03-HD fields.
for row in rows("SELECT tf.* FROM DOC_TEMPLATE_FIELD tf JOIN DOC_TYPE t ON t.DOC_TYPE_ID=tf.DOC_TYPE_ID WHERE t.DOC_TYPE_CODE='PKNCL' AND tf.STATUS=1 AND tf.FIELD_KEY IN ('SAMPLING_DATE','LAB_TEST_DATE','LOT_FULL_DATE')"):
 update('DOC_TEMPLATE_FIELD','DOC_TEMPLATE_FIELD_ID',row,{'TRANSFORM':'DATE_VI'})
for row in rows("SELECT tf.* FROM DOC_TEMPLATE_FIELD tf JOIN DOC_TYPE t ON t.DOC_TYPE_ID=tf.DOC_TYPE_ID WHERE t.DOC_TYPE_CODE='PKNCL' AND tf.STATUS=1 AND tf.PLACEHOLDER='${STORED_QTY}'"):
 update('DOC_TEMPLATE_FIELD','DOC_TEMPLATE_FIELD_ID',row,{'FIELD_KEY':'PRINT_STORED_QTY','FORMAT_PATTERN':None})

required_rule_columns=[r['COLUMN_NAME'] for r in rows("SELECT COLUMN_NAME,DATA_DEFAULT FROM USER_TAB_COLUMNS WHERE TABLE_NAME='DOC_FIELD_RULE' AND NULLABLE='N'") if r['DATA_DEFAULT'] is None]
for change in changes:
 if change['kind']=='insert_rule':
  supplied={**change['values'],'DOC_FIELD_RULE_ID':1,'CREATED_BY':'quality-md-fix-261024','CREATED_AT':'SYSDATE'}
  missing=[k for k in required_rule_columns if supplied.get(k) is None or supplied.get(k)=='']
  if missing:raise RuntimeError('Missing required rule columns: '+','.join(missing))
 if change['kind']=='update' and 'SOURCE_REF' in change['values']:
  sql=change['values']['SOURCE_REF']
  if sql and sql.lstrip().upper().startswith(('SELECT','WITH')):cur.parse(sql)
stamp=datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=7))).strftime('%Y%m%d-%H%M%S')
plan={'at':stamp,'schema':'DTNN_BUSINESS','codes':['BBBGHSO','PKNCL'],'changes':changes}
planfile=out/(stamp+('-apply-backup.json' if args.apply else '-plan.json'))
def checkpoint(state):
 plan['state']=state
 temp=planfile.with_suffix('.tmp')
 temp.write_text(json.dumps(plan,ensure_ascii=False,indent=2,default=str),encoding='utf-8');temp.replace(planfile)
checkpoint('prepared')
print('Backup/plan:',planfile.resolve());print('Changed rows:',len(changes))
if args.apply:
 try:
  for change in changes:
   table=change['table'];values=change['values'];bind=dict(values)
   if change['kind']=='update':
    # Lock and compare the complete snapshot before modifying a shared configuration.
    current=rows(f'SELECT * FROM {table} WHERE {change["pk"]}=:id FOR UPDATE',{'id':change['id']})
    if len(current)!=1 or current[0]!=change['before']:raise RuntimeError(f'Concurrent configuration edit: {table}/{change["id"]}')
    sets=','.join(f'{k}=:{k}' for k in values)
    cur.execute(f'UPDATE {table} SET {sets},UPDATED_BY=:actor,UPDATED_AT=SYSDATE WHERE {change["pk"]}=:id',{**bind,'actor':'quality-md-fix-261024','id':change['id']})
    if cur.rowcount!=1:raise RuntimeError('Unexpected row count')
   else:
    cols=','.join(values);bs=','.join(':'+k for k in values)
    rule_id=cur.var(oracledb.NUMBER)
    cur.execute(f'INSERT INTO DOC_FIELD_RULE (DOC_FIELD_RULE_ID,{cols},CREATED_BY,CREATED_AT) VALUES (SEQ_DOC_FIELD_RULE.NEXTVAL,{bs},:actor,SYSDATE) RETURNING DOC_FIELD_RULE_ID INTO :new_id',{**bind,'actor':'quality-md-fix-261024','new_id':rule_id})
    change['id']=int(rule_id.getvalue()[0]);change['pk']='DOC_FIELD_RULE_ID'
  # Read after write, before commit. A failed assertion rolls back every change.
  for ch in changes:
   actual=rows(f'SELECT * FROM {ch["table"]} WHERE {ch["pk"]}=:id',{'id':ch['id']})[0]
   if any(actual[k]!=v for k,v in ch['values'].items()):raise RuntimeError('Post-write mismatch')
   ch['after']=actual
  checkpoint('verified_before_commit')
  conn.commit();checkpoint('committed');print('Committed and verified',len(changes),'configuration rows.')
 except Exception:
  conn.rollback();checkpoint('rolled_back');raise
else:conn.rollback();print('Read-only plan; no configuration changed.')
conn.close()
