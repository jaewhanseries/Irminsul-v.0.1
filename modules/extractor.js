export function extractWishUrl(raw=''){
  const normalized=String(raw).replaceAll('\\/','/');
  const match=normalized.match(/https?:\/\/(?:public-operation-hk4e-sg\.hoyoverse\.com|webstatic-sea\.hoyoverse\.com)[^\s"'<>]+/i)?.[0];
  return match?.replace(/[),;\]}]+$/,'')||null;
}
const typeMap={'301':'Character','400':'Character','302':'Weapon','500':'Chronicled','200':'Standard'};
export async function fetchWishHistory(url){
  const parsed=new URL(url),baseType=typeMap[parsed.searchParams.get('gacha_type')]||'Character';
  let page=1,total=0,lastId='',items=[],seen=new Set();
  for(let n=0;n<100;n++){
    parsed.searchParams.set('page',String(page));parsed.searchParams.set('size','20');
    if(lastId)parsed.searchParams.set('end_id',lastId);
    const response=await fetch(parsed.toString());if(!response.ok)throw new Error(`HTTP ${response.status}`);
    const json=await response.json(),list=json?.data?.list||[];if(!list.length)break;
    for(const x of list){
      const id=String(x.id||x.uid||`${x.time}-${x.name}`);if(seen.has(id))continue;seen.add(id);
      const type=typeMap[String(x.gacha_type)]||baseType;
      items.push({id,name:x.name,rarity:Number(x.rank_type)||4,time:x.time,type,pity:null});
    }
    total+=list.length;lastId=String(list.at(-1)?.id||lastId);page++;
    if(list.length<20)break;
  }
  return {items,total};
}
