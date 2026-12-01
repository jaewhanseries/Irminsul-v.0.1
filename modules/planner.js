export function ascensionRecipe(item,target='Lv. 90'){
  if(!item?.ascensionCosts)return [];
  const stages=String(target).includes('70')?4:String(target).includes('80')?5:6;
  const totals=new Map();
  for(let i=1;i<=stages;i++)for(const c of item.ascensionCosts[`ascend${i}`]||[])totals.set(c.name,(totals.get(c.name)||0)+Number(c.count||0));
  return [...totals].map(([name,count])=>({name,count}));
}
export function plannedResinSummary(resin){
  const value=Math.max(0,Number(resin)||0),mins=value*8;
  return {resin:value,days:Math.floor(mins/1440),hours:Math.round((mins%1440)/60),condensed:value/40};
}
