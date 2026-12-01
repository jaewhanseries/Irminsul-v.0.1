function cvOf(artifact){
  const values=artifact?.flat?.reliquarySubstats||[];
  const rate=values.find(x=>x.appendPropId==='FIGHT_PROP_CRITICAL')?.statValue||0;
  const damage=values.find(x=>x.appendPropId==='FIGHT_PROP_CRITICAL_HURT')?.statValue||0;
  return Math.round((damage+2*rate)*10)/10;
}
export async function scanPublicShowcase(uid){
  const response=await fetch(`https://enka.network/api/uid/${encodeURIComponent(uid)}`);
  if(!response.ok)throw new Error(`Enka returned HTTP ${response.status}`);
  const data=await response.json(),avatars=data.avatarInfoList||[];
  if(!avatars.length)throw new Error('No public showcase characters were returned');
  return avatars.map(ch=>{
    const artifacts=(ch.equipList||[]).filter(x=>x.flat?.equipType).map(x=>({slot:x.flat.equipType,cv:cvOf(x)}));
    const name=ch.name||`Character ${ch.avatarId||''}`;
    return {uid,name,avatarId:ch.avatarId,level:ch.propMap?.['4001']?.val||ch.level||'?',
      constellation:ch.talentIdList?.length||0,element:'',artifacts,
      cv:Math.round(artifacts.reduce((sum,x)=>sum+x.cv,0)*10)/10,scannedAt:new Date().toISOString()};
  });
}
