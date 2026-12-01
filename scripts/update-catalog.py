"""Build compact bundled English game data from theBowja/genshin-db main."""
import concurrent.futures, json, pathlib, urllib.request, datetime
ROOT='https://api.github.com/repos/theBowja/genshin-db/contents/src/data/English'
RAW='https://raw.githubusercontent.com/theBowja/genshin-db/main/src/data/English'
HEAD={'User-Agent':'Irminsul-catalog-builder/1.0','Accept':'application/vnd.github+json'}
def get_json(url):
    req=urllib.request.Request(url,headers=HEAD)
    with urllib.request.urlopen(req,timeout=30) as r:return json.loads(r.read())
def dir_files(group):
    return [x for x in get_json(f'{ROOT}/{group}?ref=main') if x.get('name','').endswith('.json')]
def fetch(item):
    req=urllib.request.Request(item['download_url'],headers={'User-Agent':'Irminsul-catalog-builder/1.0'})
    with urllib.request.urlopen(req,timeout=30) as r:return item['name'][:-5],json.loads(r.read())
def fetch_group(group):
    entries=dir_files(group)
    with concurrent.futures.ThreadPoolExecutor(max_workers=16) as pool:
        return dict(pool.map(fetch,entries))
def costs(x):
    return {k:[{'id':i.get('id'),'name':i.get('name'),'count':i.get('count')} for i in v]
            for k,v in (x.get('costs') or {}).items() if isinstance(v,list)}
def slim_char(k,x):
    return {'key':k,'id':x.get('id'),'name':x.get('name'),'rarity':x.get('rarity'),
            'element':x.get('elementText'),'weapon':x.get('weaponText'),'region':x.get('region'),
            'ascensionStat':x.get('substatText'),'ascensionCosts':costs(x)}
def slim_weapon(k,x):
    return {'key':k,'id':x.get('id'),'name':x.get('name'),'rarity':x.get('rarity'),
            'weapon':x.get('weaponText'),'baseAttack':x.get('baseAtkValue'),
            'secondaryStat':x.get('baseStatText'),'ascensionCosts':costs(x)}
def slim_art(k,x):
    return {'key':k,'name':x.get('name'),'rarities':x.get('rarityList'),
            'twoPiece':x.get('effect2Pc'),'fourPiece':x.get('effect4Pc')}
def slim_schedule(k,x,kind):
    return {'key':k,'name':x.get('name'),'days':x.get('day',[]),'location':x.get('location'),
            'region':x.get('region'),'domain':x.get('domainofmastery' if kind=='talent' else 'domainofforgery'),
            'tiers':[x.get(f'{i}starname') for i in range(2,6) if x.get(f'{i}starname')]}

def main():
    groups={g:fetch_group(g) for g in ['characters','weapons','artifacts','talentmaterialtypes','weaponmaterialtypes']}
    sha=get_json('https://api.github.com/repos/theBowja/genshin-db/commits/main')['sha']
    # Current server-local banner schedule, manually sourced and pinned rather than falsely implying a live feed.
    data={
      'schemaVersion':2,'gameVersion':'7.2','dataAsOf':'2026-12-01',
      'source':{'name':'genshin-db','repository':'https://github.com/theBowja/genshin-db','commit':sha,'license':'MIT'},
      'elements':['Pyro','Hydro','Anemo','Electro','Dendro','Cryo','Geo'],
      'weaponsTypes':['Sword','Claymore','Polearm','Bow','Catalyst'],
      'artifactSlots':['Flower','Plume','Sands','Goblet','Circlet'],
      'regions':[{'id':'Asia','utc':8},{'id':'America','utc':-5},{'id':'Europe','utc':1},{'id':'TW/HK/MO','utc':8}],
      'rarity':{'4':{'label':'★★★★','color':'#a77bce'},'5':{'label':'★★★★★','color':'#e9a64b'}},
      'characters':[slim_char(k,v) for k,v in sorted(groups['characters'].items(),key=lambda p:p[1].get('name','')) if v.get('name')],
      'weapons':[slim_weapon(k,v) for k,v in sorted(groups['weapons'].items(),key=lambda p:p[1].get('name','')) if v.get('name')],
      'artifacts':[slim_art(k,v) for k,v in sorted(groups['artifacts'].items(),key=lambda p:p[1].get('name','')) if v.get('name')],
      'talentSchedules':[slim_schedule(k,v,'talent') for k,v in sorted(groups['talentmaterialtypes'].items())],
      'weaponSchedules':[slim_schedule(k,v,'weapon') for k,v in sorted(groups['weaponmaterialtypes'].items())],
      'banners':[{'version':'7.2','phase':'Phase 2','title':'Lunar Reunion · Phase 2','characters':['Zibai','Linnea'],'fourStars':['Illuga','Aino','Ningguang'],'weapons':['Lightbearing Moonshard','Golden Frostbound Oath'],'endsServerLocal':'2026-12-15T14:59:00','serverLocalStart':'2026-11-24T18:00:00','region':'Asia','source':'https://gamemarket.gg/news/genshin-impact/who-is-on-the-current-genshin-banner-and-who-comes-next/'}],
      'notes':'Character/weapon ascension material tables are bundled; this catalog does not include character talent-level costs or exact Resin yields. Banner dates are a pinned server-local snapshot and must be refreshed in a future catalog update.'
    }
    path=pathlib.Path('public/assets/data/catalog.json');path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(json.dumps(data,ensure_ascii=False,separators=(',',':'))+'\n')
    print('Wrote',path, 'characters',len(data['characters']),'weapons',len(data['weapons']),'artifacts',len(data['artifacts']),'bytes',path.stat().st_size,'source commit',sha)
    license_req=urllib.request.Request('https://raw.githubusercontent.com/theBowja/genshin-db/main/LICENSE',headers={'User-Agent':'Irminsul-catalog-builder/1.0'})
    pathlib.Path('public/assets/data/GENSHIN-DB-LICENSE.txt').write_bytes(urllib.request.urlopen(license_req).read())
if __name__=='__main__':main()
