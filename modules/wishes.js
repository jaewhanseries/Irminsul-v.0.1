export function normalizeWishType(value=''){
  const s=String(value).toLowerCase();
  if(s.includes('weapon')||s==='302')return 'Weapon';
  if(s.includes('chronicled')||s==='500')return 'Chronicled';
  if(s.includes('standard')||s==='200')return 'Standard';
  return 'Character';
}
export function pitySince(pulls=[],rarity=5){
  const ordered=[...pulls].sort((a,b)=>new Date(b.time||0)-new Date(a.time||0));let n=0;
  for(const pull of ordered){if(Number(pull.rarity)===rarity)return n;n++}return n;
}
export function annotatePity(descending=[]){let n=0;for(const pull of [...descending].reverse()){n++;pull.calculatedPity=n;if(Number(pull.rarity)===5)n=0}return descending}
