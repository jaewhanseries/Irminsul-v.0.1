export const REGION_OFFSETS={Asia:8,America:-5,Europe:1,'TW/HK/MO':8};
export function serverWallClock(region='Asia',now=new Date()){
  const offset=REGION_OFFSETS[region]??8;
  return new Date(now.getTime()+offset*3600000);
}
export function resetAdjustedWeekday(region='Asia',now=new Date()){
  const wall=serverWallClock(region,now);
  const day=new Date(Date.UTC(wall.getUTCFullYear(),wall.getUTCMonth(),wall.getUTCDate()));
  if(wall.getUTCHours()<4)day.setUTCDate(day.getUTCDate()-1);
  return day.getUTCDay();
}
export function scheduleForToday(catalog,region='Asia',now=new Date()){
  const day=resetAdjustedWeekday(region,now);
  const name=['Sunday','Monday','Tuesday','Wednesday','Thursday','Friday','Saturday'][day];
  const pick=list=>(list||[]).filter(x=>(x.days||[]).includes(name));
  return {name,talent:pick(catalog?.talentSchedules),weapons:pick(catalog?.weaponSchedules)};
}
export function localServerDateToUTC(value,region='Asia'){
  const m=String(value||'').match(/^(\d{4})-(\d\d)-(\d\d)T(\d\d):(\d\d)(?::(\d\d))?/);
  if(!m)return null;
  return new Date(Date.UTC(+m[1],+m[2]-1,+m[3],+m[4],+m[5],+(m[6]||0))-(REGION_OFFSETS[region]??8)*3600000);
}
export function remainingLabel(target,now=new Date()){
  if(!target)return '—';let seconds=Math.max(0,Math.floor((target-now)/1000));
  const d=Math.floor(seconds/86400),h=Math.floor(seconds%86400/3600),m=Math.floor(seconds%3600/60),s=seconds%60;
  return `${d}d ${String(h).padStart(2,'0')}:${String(m).padStart(2,'0')}:${String(s).padStart(2,'0')}`;
}
