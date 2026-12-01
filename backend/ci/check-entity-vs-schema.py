#!/usr/bin/env python3
"""So entity JPA voi thiet ke DB that (schema-oracle.sql) — chay MOI LAN Document/database doi.

Vi sao can: doi/xoa bang hay cot ben Document/database KHONG lam compile do. Entity tro bang da
xoa KHONG chan service khoi dong: repo nay khong dat ddl-auto (Spring Boot mac dinh `none` voi
DB ngoai) nen Hibernate KHONG validate schema. No vo LAZILY - ORA-00904/ORA-00942 o query dau tien
cham vao cot/bang do, tuc la dung endpoint nao thi endpoint do 500, cac endpoint khac van chay.
Da dinh that 22/09: thiet ke doi 3 luot trong 4 tieng, 17 entity chet ma build van xanh.

    python3 ci/check-entity-vs-schema.py                 # bao cao + exit 1 neu co LOI
    python3 ci/check-entity-vs-schema.py --warn-thieu    # bao ca cot chua map (canh bao)
    python3 ci/check-entity-vs-schema.py --schema <path>

3 muc phat hien:
  LOI      entity tro BANG khong co trong schema
  LOI      entity map COT bang khong co
  CANH BAO cot cua bang ma entity chua map  (chi in khi --warn-thieu)

Bang thuoc schema KHAC (submodule common, engine Flowable...) khai o ci/entity-schema-ignore.txt.
"""
import argparse
import os
import re
import sys

GOC = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SCHEMA_MAC_DINH = os.path.normpath(os.path.join(GOC, '..', '..', 'Document', 'database', 'schema-oracle.sql'))
FILE_BO_QUA = os.path.join(GOC, 'ci', 'entity-schema-ignore.txt')

RE_TABLE = re.compile(r'CREATE\s+TABLE\s+([A-Z_0-9]+)\s*\(', re.I)
# Ten cot DAI (vd REPORT_PARAMETER_CONFIG_ID) chi con 1 space truoc kieu -> \s+ chu KHONG \s{2,},
# neu khong se bo sot cot va bao "entity map cot bang khong co" sai (dinh that 22/09).
RE_COT = re.compile(r'^\s{4}([A-Z][A-Z_0-9]*)\s+[A-Z]', re.M)
RE_ENTITY_TABLE = re.compile(r'@Table\s*\(\s*name\s*=\s*"([A-Z_0-9]+)"')
RE_SECONDARY = re.compile(r'@SecondaryTable\s*\(\s*name\s*=\s*"([A-Z_0-9]+)"')
RE_COT_ENTITY = re.compile(r'@(?:Column|JoinColumn|PrimaryKeyJoinColumn)\s*\([^)]*name\s*=\s*"([A-Z_0-9]+)"')


def doc_schema(path):
    """Tra ve {TEN_BANG: set(cot)} tu file DDL sinh ra."""
    s = open(path, encoding='utf-8', errors='replace').read()
    bang = {}
    for m in RE_TABLE.finditer(s):
        ten = m.group(1).upper()
        dau = m.end()
        cuoi = s.find(');', dau)
        khoi = s[dau:cuoi]
        cot = set()
        for dong in khoi.splitlines():
            if re.match(r'\s*CONSTRAINT\b', dong, re.I):
                continue
            mc = RE_COT.match(dong + '\n')
            if mc:
                cot.add(mc.group(1))
        bang[ten] = cot
    return bang


def doc_bo_qua():
    if not os.path.exists(FILE_BO_QUA):
        return set()
    ra = set()
    for dong in open(FILE_BO_QUA, encoding='utf-8'):
        dong = dong.split('#')[0].strip()
        if dong:
            ra.add(dong.upper())
    return ra


def quet_entity():
    """Tra ve list (module, ten_class, bang, set(cot), duong_dan)."""
    ra = []
    for module in sorted(os.listdir(GOC)):
        src = os.path.join(GOC, module, 'src', 'main', 'java')
        if not os.path.isdir(src):
            continue
        for root, _, files in os.walk(src):
            for f in files:
                if not f.endswith('.java'):
                    continue
                p = os.path.join(root, f)
                noi_dung = open(p, encoding='utf-8', errors='replace').read()
                if '@Entity' not in noi_dung:
                    continue
                mt = RE_ENTITY_TABLE.search(noi_dung)
                if not mt:
                    continue
                bang = mt.group(1)
                phu = {m.group(1) for m in RE_SECONDARY.finditer(noi_dung)}
                cot = {m.group(1) for m in RE_COT_ENTITY.finditer(noi_dung)}
                ra.append((module, f[:-5], bang, phu, cot, os.path.relpath(p, GOC)))
    return ra


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--schema', default=SCHEMA_MAC_DINH)
    ap.add_argument('--warn-thieu', action='store_true',
                    help='in ca cot cua bang ma entity chua map')
    args = ap.parse_args()

    if not os.path.exists(args.schema):
        print('KHONG THAY schema:', args.schema)
        return 2

    bang = doc_schema(args.schema)
    bo_qua = doc_bo_qua()
    entities = quet_entity()
    print('Schema: %s (%d bang)' % (args.schema, len(bang)))
    print('Entity quet duoc: %d' % len(entities))
    print('Bang bo qua (schema khac): %d' % len(bo_qua))
    print('-' * 78)

    loi_bang, loi_cot, canh_bao = [], [], []
    for module, ten, tb, phu, cot, path in entities:
        moi_bang = {tb} | phu
        if any(b in bo_qua for b in moi_bang):
            continue
        thieu_bang = [b for b in sorted(moi_bang) if b not in bang]
        if thieu_bang:
            loi_bang.append((module, ten, ', '.join(thieu_bang), path))
            continue
        cot_db = set()
        for b in moi_bang:
            cot_db |= bang[b]
        thua = sorted(cot - cot_db)
        if thua:
            loi_cot.append((module, ten, tb, thua, path))
        chua_map = sorted(cot_db - cot)
        if chua_map:
            canh_bao.append((module, ten, tb, chua_map, path))

    if loi_bang:
        print('LOI — entity tro BANG khong co trong schema (%d):' % len(loi_bang))
        for module, ten, tb, path in loi_bang:
            print('  %-18s %-28s -> %s' % (module, ten, tb))
            print('       %s' % path)
        print()
    if loi_cot:
        print('LOI — entity map COT bang khong co (%d entity):' % len(loi_cot))
        for module, ten, tb, thua, path in loi_cot:
            print('  %-18s %-28s [%s] thua: %s' % (module, ten, tb, ', '.join(thua)))
            print('       %s' % path)
        print()
    if args.warn_thieu and canh_bao:
        print('CANH BAO — cot cua bang ma entity CHUA map (%d entity):' % len(canh_bao))
        for module, ten, tb, chua, path in canh_bao:
            print('  %-18s %-28s [%s] thieu: %s' % (module, ten, tb, ', '.join(chua)))
        print()

    tong_loi = len(loi_bang) + len(loi_cot)
    if tong_loi == 0:
        print('OK — khong entity nao tro bang/cot da bi xoa.'
              + ('' if args.warn_thieu else ' (them --warn-thieu de soat cot chua map)'))
        return 0
    print('=> %d loi. Sua truoc khi deploy: service VAN KHOI DONG BINH THUONG (ddl-auto=none),'
          ' loi chi no ORA-00904/ORA-00942 o endpoint dau tien cham vao cot do.' % tong_loi)
    return 1


if __name__ == '__main__':
    sys.exit(main())
