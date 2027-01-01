// The icons of the made-up apps in the pictures: the two colors of the circle, and what is on it.
// None is the icon of a real app. The head of the robot in "direct" is modified from work created and
// shared by Google (https://creativecommons.org/licenses/by/3.0/).
const { chromium } = require('playwright');

const icons = {
  mail: ['#EA5B4F','#C93A3A','<path d="M24 34h60v40H24z" fill="#fff"/><path d="M24 34l30 24 30-24" fill="none" stroke="#C93A3A" stroke-width="5" stroke-linejoin="round"/>'],
  maps: ['#4FB46B','#2C8A4B','<path d="M54 24c-13 0-22 9.500-22 21.500C32 62 54 84 54 84s22-22 22-38.500C76 33.500 67 24 54 24z" fill="#fff"/><circle cx="54" cy="46" r="8.500" fill="#2C8A4B"/>'],
  music: ['#8B5CF6','#5B2FC4','<path d="M44 30l32-7v41" fill="none" stroke="#fff" stroke-width="6" stroke-linejoin="round"/><path d="M44 30v44" stroke="#fff" stroke-width="6"/><ellipse cx="36" cy="75" rx="11" ry="9" fill="#fff"/><ellipse cx="68" cy="66" rx="11" ry="9" fill="#fff"/>'],
  photos: ['#F5A524','#DB7A09','<rect x="24" y="30" width="60" height="48" rx="6" fill="#fff"/><circle cx="40" cy="45" r="6" fill="#F5A524"/><path d="M28 74l18-20 12 12 9-9 13 17z" fill="#DB7A09"/>'],
  weather: ['#4DA3F5','#1F6FCF','<circle cx="44" cy="44" r="13" fill="#FFD54A"/><path d="M38 76a13 13 0 0 1 1-26 18 18 0 0 1 34 5 11 11 0 0 1-1 21z" fill="#fff"/>'],
  puzzle: ['#EC4899','#B01E6B','<path d="M30 40h15c-4-14 18-14 14 0h15v14c14-4 14 18 0 14v14H30z" fill="#fff"/>'],
  browser: ['#34B3C6','#14798C','<circle cx="54" cy="54" r="28" fill="none" stroke="#fff" stroke-width="5"/><path d="M26 54h56M54 26c-18 18-18 38 0 56M54 26c18 18 18 38 0 56" fill="none" stroke="#fff" stroke-width="5"/>'],
  notes: ['#FACC3D','#E0A90B','<path d="M32 26h30l14 14v42H32z" fill="#fff"/><path d="M40 48h28M40 58h28M40 68h18" stroke="#E0A90B" stroke-width="4.500"/>'],
  camera: ['#64748B','#374151','<path d="M24 38h14l6-8h20l6 8h14v40H24z" fill="#fff"/><circle cx="54" cy="57" r="13" fill="#374151"/><circle cx="54" cy="57" r="6.500" fill="#94A3B8"/>'],
  chat: ['#22C38E','#0C8E63','<path d="M26 30h56v38H52L38 82V68H26z" fill="#fff"/><circle cx="42" cy="49" r="4" fill="#0C8E63"/><circle cx="54" cy="49" r="4" fill="#0C8E63"/><circle cx="66" cy="49" r="4" fill="#0C8E63"/>'],
  racing: ['#EF4444','#991B1B','<path d="M30 26v58" stroke="#fff" stroke-width="5"/><path d="M33 28h46v32H33z" fill="#fff"/><path d="M33 28h12v11H33zM57 28h11v11H57zM45 39h12v11H45zM68 39h11v11H68zM33 50h12v10H33zM57 50h11v10H57z" fill="#991B1B"/>'],
  torch: ['#1E293B','#0B1220','<path d="M36 26h36v12l-8 10v34H44V48l-8-10z" fill="#FFD54A"/><circle cx="54" cy="58" r="4.500" fill="#0B1220"/>'],
  calculator: ['#0EA5A0','#0B6E6B','<rect x="32" y="24" width="44" height="60" rx="6" fill="#fff"/><rect x="38" y="30" width="32" height="12" fill="#0B6E6B"/><g fill="#0EA5A0"><rect x="38" y="48" width="8" height="8"/><rect x="50" y="48" width="8" height="8"/><rect x="62" y="48" width="8" height="8"/><rect x="38" y="60" width="8" height="8"/><rect x="50" y="60" width="8" height="8"/><rect x="62" y="60" width="8" height="20"/><rect x="38" y="72" width="20" height="8"/></g>'],
  play: ['#3B82F6','#1D4ED8','<path d="M54 22l28 16v32L54 86 26 70V38z" fill="none" stroke="#fff" stroke-width="5" stroke-linejoin="round"/><path d="M46 42l20 12-20 12z" fill="#fff"/>'],
};
const direct = `<g fill="#fff"><path d="M23 70a31 31 0 0 1 62 0z"/><path d="M36 47l-7.500-12.500M72 47l7.500-12.500" stroke="#fff" stroke-width="4" stroke-linecap="round"/></g><circle cx="40" cy="57.500" r="3.400" fill="#2F9450"/><circle cx="68" cy="57.500" r="3.400" fill="#2F9450"/>`;

const svg = (from, to, drawing) => `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" width="432" height="432"><defs><linearGradient id="g" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${from}"/><stop offset="1" stop-color="${to}"/></linearGradient></defs><circle cx="54" cy="54" r="52" fill="url(#g)"/>${drawing}</svg>`;

(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 432, height: 432 } });
  const draw = async (name, image) => {
    await page.setContent(`<body style="margin:0;background:transparent">${image}</body>`);
    await page.screenshot({ path: `${process.argv[2]}/${name}.png`, omitBackground: true });
  };
  for (const [name, [from, to, drawing]] of Object.entries(icons))
    await draw(name, svg(from, to, `<g transform="translate(54 54) scale(.82) translate(-54 -54)">${drawing}</g>`));
  await draw('direct', svg('#4CB968', '#2B8A48', direct));
  await browser.close();
})();
