// Puts the screens that the app drew (PicturesTest) in phones, for the README and for the store
const { chromium } = require('playwright'), fs = require('fs'), dir = process.argv[2];
const u=f=>'data:image/png;base64,'+fs.readFileSync(`${dir}/${f}`).toString('base64');
// The shield and its colors come from the icon of the app
const res=f=>fs.readFileSync(`${__dirname}/../../app/src/main/res/${f}.xml`,'utf8');
const color=n=>res('values/colors').match(`name="${n}">(#\\w+)`)[1];
const shield=`<svg viewBox="0 0 24 24" style="display:block;width:100%;height:100%">${[...res('drawable/ic_shield_on').matchAll(/fillColor="(?:@color\/)?([^"]+)"\s+android:pathData="([^"]+)"/g)].map(([,c,d])=>`<path fill="${c[0]==='#'?c:color(c)}" d="${d}"/>`).join('')}</svg>`;
const bar=(vpn)=>`<div class="bar"><span>10:00</span><span style="flex:1"></span>${vpn?`<svg viewBox="0 0 24 24" width="15" height="15"><path fill="#fff" d="M12.65 10A6 6 0 1 0 12.65 14H17v4h4v-4h2v-4zM7 14a2 2 0 1 1 0-4 2 2 0 0 1 0 4z"/></svg>`:''}<svg viewBox="0 0 24 24" width="14" height="14"><path fill="#fff" d="M12 21L.7 7.300C4 4.600 7.800 3.200 12 3.200s8 1.400 11.300 4.100z"/></svg><svg viewBox="0 0 24 24" width="14" height="14"><path fill="#fff" d="M2 22h20V2z"/></svg><svg viewBox="0 0 24 24" width="14" height="14"><path fill="#fff" d="M15.700 4H14V2h-4v2H8.300C7.600 4 7 4.600 7 5.300v15.400c0 .7.6 1.300 1.300 1.300h7.400c.7 0 1.300-.6 1.300-1.300V5.300c0-.7-.6-1.300-1.300-1.300z"/></svg></div>`;
const phone=(inner,o={})=>`<div class="phone" style="${o.style||''}"><div class="scr">${bar(o.vpn!==false)}${inner}<div class="nav"></div></div></div>`;
const app=(f)=>`<img class="app" src="${u(f)}">`;
const dlg=(f,d)=>`<img class="app" src="${u(f)}"><div class="dim"></div><img class="dlg" src="${u(d)}">`;
const wi=n=>`<img class="wg" src="${u('widget-'+n+'.png')}">`;
const ap=(n,t)=>`<div class="ap"><img src="${u(n+'.png')}"><span>${t}</span></div>`;
const home=`<div class="home"><div class="clock">10:00<small>Thu, Dec 24</small></div>
<div class="gridw">${wi('w1-on')}${wi('puzzle-on')}${wi('direct-off')}${wi('mail-on')}</div>
<div class="gridw low">${ap('photos','Photos')}${ap('music','Music')}${ap('maps','Maps')}${ap('weather','Weather')}</div><div class="dock">${['chat','browser','camera','notes'].map(n=>ap(n,'')).join('')}</div></div>`;
const css=`*{box-sizing:border-box}body{margin:0;font-family:Inter,Roboto,Arial,sans-serif;color:#fff;-webkit-font-smoothing:antialiased}
.phone{width:324px;background:#05080c;border-radius:44px;padding:9px;box-shadow:0 0 0 1.500px #4a5a6b,0 30px 70px rgba(0,0,0,.5);flex:none}
.scr{position:relative;width:306px;height:640px;border-radius:36px;overflow:hidden;background:#121212}
.bar{position:relative;z-index:3;height:32px;display:flex;align-items:center;gap:5px;padding:4px 20px 0;font:600 12.500px Inter}.app{position:absolute;top:28px;left:0;width:306px;display:block}
.nav{position:absolute;z-index:3;bottom:7px;left:50%;width:100px;height:4px;border-radius:3px;background:#fff;opacity:.85;transform:translateX(-50%)}
.dim{position:absolute;inset:0;background:rgba(0,0,0,.6)}.dlg{position:absolute;left:50%;top:50%;transform:translate(-50%,-50%);width:306px}
.home{position:absolute;inset:0;background:radial-gradient(120% 70% at 20% 10%,#2b7f95,transparent),radial-gradient(120% 80% at 90% 80%,#3b2a68,transparent),#0d1a2c}
.clock{text-align:center;font:300 58px/1 Inter;padding-top:70px}.clock small{display:block;font:500 14px Inter;margin-top:8px;opacity:.9}
.gridw{display:grid;grid-template-columns:repeat(4,1fr);padding:0 10px;margin-top:56px}.gridw.low{margin-top:150px}.ap{text-align:center;font:500 10.500px Inter}.ap>img{width:52px;height:52px;display:block;margin:auto}.wg{width:66px;display:block;margin:-2px auto 0}.ap span{display:block;margin-top:9px}
.dock{position:absolute;left:14px;right:14px;bottom:28px;padding:12px 0 3px;border-radius:26px;background:rgba(255,255,255,.14);display:grid;grid-template-columns:repeat(4,1fr)}
.bg{background:radial-gradient(90% 90% at 85% 0,#1c7d8e,transparent 70%),radial-gradient(80% 90% at 0 100%,#123a63,transparent 70%),#0a1f36}`;
(async()=>{const b=await chromium.launch();
const shot=async(html,w,h,out,dpr)=>{const p=await b.newPage({viewport:{width:w,height:h},deviceScaleFactor:dpr});await p.setContent(`<style>${css}</style>${html}`);await p.waitForTimeout(150);await p.screenshot({path:`${dir}/final/${out}.png`});await p.close();};
// docs/hero.jpg
await shot(`<div class="bg" style="width:1200px;height:630px;position:relative;overflow:hidden">
<div style="position:absolute;left:64px;top:150px;width:400px"><div style="display:flex;align-items:center;gap:18px"><div style="width:72px;height:72px;border-radius:20px;background:${color('brand_dark')};box-shadow:0 0 0 1px rgba(255,255,255,.16);display:grid;place-items:center"><div style="width:52px;height:52px">${shield}</div></div><div style="font:700 34px/1.1 Inter;letter-spacing:-.5px">Eclusa<br>Firewall</div></div>
<div style="font:600 40px/1.15 Inter;letter-spacing:-1px;margin-top:36px">Your phone.<br>You decide what goes online.</div><div style="font:400 18px/1.5 Inter;margin-top:20px;color:#c9dbe6">No root. No ads. No accounts.<br>And no Internet permission of its own.</div></div>
<div style="position:absolute;left:520px;top:52px;display:flex;gap:26px">${phone(app('main-on.png'))}${phone(home,{style:'margin-top:46px'})}</div></div>`,1200,630,'hero',2);
// docs/screens.jpg
const three=[[phone(app('main-on.png')),'Tap an app to block it'],[phone(dlg('main-on.png','new-apps.png')),'New apps start blocked'],[phone(home),'Widgets for the firewall<br>and for single apps']];
await shot(`<div class="bg" style="width:1200px;height:800px;display:flex;justify-content:center;gap:60px;padding-top:36px">${three.map(([p,t])=>`<div style="text-align:center">${p}<div style="font:600 19px/1.3 Inter;margin-top:20px">${t}</div></div>`).join('')}</div>`,1200,800,'screens',2);
// The store: metadata/en-US/images/phoneScreenshots
const store=[['Choose which apps<br>go online',phone(app('main-on.png'))],['New apps are blocked<br>until you allow them',phone(dlg('main-on.png','new-apps.png'))],['Widgets for the firewall<br>and for single apps',phone(home)],['Find an app<br>in a moment',phone(app('search.png'))],['One tap<br>turns it on or off',phone(dlg('main-off.png','enable.png'),{vpn:false})]];
for(let i=0;i<store.length;i++)await shot(`<div class="bg" style="width:540px;height:1080px;display:flex;flex-direction:column;align-items:center;overflow:hidden"><div style="font:700 36px/1.2 Inter;letter-spacing:-.8px;text-align:center;margin:62px 0 50px">${store[i][0]}</div><div style="transform:scale(1.32);transform-origin:top">${store[i][1]}</div></div>`,540,1080,`${i+1}`,2);
// docs/icons.png: every icon of the app, on a light and on a dark background
const icon=(n,s)=>`<img src="${u('icon-'+n+'.png')}" style="width:${s}px;height:${s}px;display:block">`;
const tint=(n,s,c)=>{const m=`url(${u('icon-'+n+'.png')}) center/100%`;return `<div style="width:${s}px;height:${s}px;background:${c};-webkit-mask:${m};mask:${m}"></div>`;};
const round=(inner,s,c)=>`<div style="width:${s}px;height:${s}px;border-radius:50%;background:${c};display:grid;place-items:center">${inner}</div>`;
const cell=(inner,t,w)=>`<div style="width:${w}px"><div style="height:104px;display:grid;place-items:center">${inner}</div><div style="font:400 12px/1.3 Inter;text-align:center">${t}</div></div>`;
const group=(t,cells)=>`<div><div style="font:600 13px Inter;opacity:.75;margin-bottom:4px">${t}</div><div style="display:flex">${cells.join('')}</div></div>`;
const row=(...groups)=>`<div style="display:flex;justify-content:space-between;margin-top:18px">${groups.join('')}</div>`;
const panel=(t,style,...rows)=>`<div style="padding:22px 28px 26px;${style}"><div style="font:600 18px Inter">${t}</div>${rows.join('')}</div>`;
const theme=(dark)=>{const w=(n,t)=>cell(`<img src="${u(`icon-${n}-${dark?'dark':'light'}.png`)}" style="width:80px;display:block">`,t,112);
const tile=on=>{const [bg,fg]=on?(dark?['#8fd3e6','#06323f']:['#176a80','#fff']):(dark?['#2a2f33','#e3e7ea']:['#dfe3e6','#24292d']);return `<div style="background:${bg};border-radius:22px;width:92px;height:60px;display:grid;place-items:center">${tint('ic_shield',26,fg)}</div>`;};
return panel(dark?'Tema escuro':'Tema claro',dark?'background:#141a2b;color:#e8edf1':'background:#edf3f7;color:#1c2226',
row(group('Widgets, com a firewall ligada',[w('firewall-on','ic_launcher'),w('allowed-on','App permitida'),w('blocked-on','App bloqueada')]),group('Widgets, com a firewall desligada',[w('firewall-off','widget_off'),w('allowed-off','App permitida'),w('blocked-off','App bloqueada')])),
row(group('Ícone com a cor do tema',[cell(round(tint('ic_shield',50,dark?'#c4e7f3':'#0b3341'),72,dark?'#1f4a59':'#c9dfe6'),'ic_shield',150)]),group('Notificações',[cell(round(tint('ic_shield',28,'#fff'),48,color('brand')),'ic_shield',100),cell(round(tint('ic_alert',28,'#fff'),48,color('brand')),'ic_alert',100)]),group('Mosaico rápido',[cell(tile(true),'ic_shield, ligada',130),cell(tile(false),'ic_shield, desligada',130)])));};
await shot(`<div style="width:840px">${theme(false)}${theme(true)}${panel('Dentro da app, sempre escura',`background:${color('background')};color:#e8edf1`,`<div style="display:flex;justify-content:space-between">${['ic_shield_on','ic_shield_off','ic_search','ic_clear','ic_more','state_allowed','state_blocked','ic_app','ic_apps'].map(n=>cell(icon(n,48),n,84)).join('')}</div>`)}</div>`,840,957,'icons',2);
await b.close()})()
