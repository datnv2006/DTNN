"""Restore this patch from its committed backup, provided none of its rows changed afterwards.

Default: read-only verification. --apply restores the prior values in one DML transaction.
"""
import argparse,datetime,json,os,pathlib,sys
import oracledb
sys.stdout.reconfigure(encoding='utf-8')
p=argparse.ArgumentParser();p.add_argument('backup');p.add_argument('--apply',action='store_true');args=p.parse_args()
backup=json.loads(pathlib.Path(args.backup).read_text(encoding='utf-8'))
if backup.get('state')!='committed':raise RuntimeError('Expected a committed backup')
allowed={'DOC_TYPE_FIELD':'DOC_TYPE_FIELD_ID','DOC_TYPE_GRID':'DOC_TYPE_GRID_ID','DOC_TEMPLATE_FIELD':'DOC_TEMPLATE_FIELD_ID','DOC_FIELD_RULE':'DOC_FIELD_RULE_ID'}
conn=oracledb.connect(user=os.environ.get('DB_USER','dtnn_business'),password=os.environ['DB_PASSWORD'],dsn=os.environ.get('DB_DSN','10.15.24.105:1521/orcl'),tcp_connect_timeout=10)
conn.call_timeout=30000;cur=conn.cursor()
if not args.apply:cur.execute('SET TRANSACTION READ ONLY')
def serial(row):return json.loads(json.dumps(row,default=str))
try:
 for change in reversed(backup['changes']):
  table=change['table'];pk=change['pk']
  if allowed.get(table)!=pk:raise RuntimeError('Unsupported table or key')
  cur.execute(f'SELECT * FROM {table} WHERE {pk}=:id'+(' FOR UPDATE' if args.apply else ''),{'id':change['id']})
  keys=[d[0] for d in cur.description];found=cur.fetchall()
  if len(found)!=1 or serial(dict(zip(keys,found[0])))!=change['after']:raise RuntimeError(f'Configuration changed since patch: {table}/{change["id"]}')
  if args.apply:
   if change['kind']=='insert_rule':cur.execute(f'DELETE FROM {table} WHERE {pk}=:id',{'id':change['id']})
   else:
    values={k:change['before'][k] for k in [*change['values'],'UPDATED_BY','UPDATED_AT']}
    if values['UPDATED_AT'] is not None:values['UPDATED_AT']=datetime.datetime.fromisoformat(values['UPDATED_AT'])
    sets=','.join(k+'=:'+k for k in values)
    cur.execute(f'UPDATE {table} SET {sets} WHERE {pk}=:id',{**values,'id':change['id']})
   if cur.rowcount!=1:raise RuntimeError('Unexpected row count')
 if args.apply:conn.commit();print('Restored',len(backup['changes']),'configuration rows.')
 else:conn.rollback();print('Read-only verification passed; backup can restore',len(backup['changes']),'rows.')
except Exception:
 conn.rollback();raise
finally:conn.close()
