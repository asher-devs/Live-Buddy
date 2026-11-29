// TikTok LIVE -> local WebSocket relay for the Live Buddy mod.
//
// Setup (needs Node 18+):
//   npm install tiktok-live-connector@latest ws
//   node relay.js YOUR_TIKTOK_USERNAME [EULER_API_KEY]
//
// (no @ in the username; start your LIVE first)
// The API key is a free key from eulerstream.com (sign up, copy your key). TikTok's signing
// service often refuses anonymous connections now, so using a key is recommended.
// You can also set it once with:  set EULER_KEY=your_key   (Windows cmd)
//
// The mod connects to ws://localhost:21213/ and receives {"event":"follow"|"gift","data":{...}}

const { TikTokLiveConnection, WebcastEvent } = require('tiktok-live-connector');
const { WebSocketServer } = require('ws');

const user = (process.argv[2] || '').replace(/^@/, '');
const apiKey = process.argv[3] || process.env.EULER_KEY || '';
if (!user) {
  console.error('Usage: node relay.js <tiktok-username> [euler-api-key]');
  process.exit(1);
}

const wss = new WebSocketServer({ port: 21213 });
const send = (event, data) => {
  const msg = JSON.stringify({ event, data });
  wss.clients.forEach((c) => c.readyState === 1 && c.send(msg));
};

// ---- profile picture lookup -------------------------------------------------
// The user object has changed shape between library versions, so look in all the usual
// places, then fall back to scanning the whole object for any TikTok image link.
function imageUrlsOf(u) {
  const out = [];
  const grab = (img) => {
    if (!img) return;
    if (typeof img === 'string') { out.push(img); return; }
    for (const k of ['urlList', 'urls', 'url', 'url_list', 'urlListList']) {
      const v = img[k];
      if (Array.isArray(v)) out.push(...v.filter((s) => typeof s === 'string'));
      else if (typeof v === 'string') out.push(v);
    }
  };
  for (const k of ['profilePicture', 'avatarLarge', 'avatarMedium', 'avatarThumb', 'avatar', 'profilePictureUrl']) {
    grab(u[k]);
  }
  if (!out.length) {
    const seen = new Set();
    const walk = (o, depth) => {
      if (!o || depth > 4) return;
      if (typeof o === 'string') {
        if (/^https?:\/\//.test(o) && /(tiktokcdn|byteimg|muscdn|ibyteimg|tplv)/.test(o)) out.push(o);
        return;
      }
      if (typeof o !== 'object' || seen.has(o)) return;
      seen.add(o);
      for (const k of Object.keys(o)) walk(o[k], depth + 1);
    };
    walk(u, 0);
  }
  return out.filter((s) => /^https?:\/\//.test(s));
}

function avatarOf(u) {
  if (!u) return '';
  const urls = imageUrlsOf(u);
  if (!urls.length) return '';
  // prefer a format Minecraft can decode (jpeg/png) over webp/heic
  return urls.find((s) => /\.(jpe?g|png)(\?|$)/i.test(s)) || urls[0];
}

function who(d) {
  const u = d.user || d;
  return {
    uniqueId: u.uniqueId || d.uniqueId || '',
    nickname: u.nickname || d.nickname || u.uniqueId || '',
    profilePictureUrl: avatarOf(u),
    _user: u,
  };
}

function logWho(kind, w, extra) {
  const pic = w.profilePictureUrl;
  console.log(kind, w.uniqueId, extra || '', pic ? 'picture: ' + pic.slice(0, 70) + '...' : 'picture: NONE');
  if (!pic) console.log('   (no picture found; user fields: ' + Object.keys(w._user || {}).join(', ') + ')');
}

function connect() {
  const options = apiKey ? { signApiKey: apiKey } : {};
  const conn = new TikTokLiveConnection(user, options);
  let retried = false; // each connection only schedules one reconnect
  const retry = (ms) => {
    if (retried) return;
    retried = true;
    setTimeout(connect, ms);
  };

  conn.connect()
    .then((s) => console.log(`Connected to @${user}'s LIVE (room ${s.roomId})`))
    .catch((e) => {
      const msg = String((e && e.message) || e);
      console.error('Could not connect:', msg.split(';')[0]);
      if (/403|sign/i.test(msg) && !apiKey) {
        console.error('Tip: get a free key at eulerstream.com and run: node relay.js ' + user + ' YOUR_KEY');
      }
      retry(10000);
    });

  conn.on(WebcastEvent.FOLLOW, (d) => {
    const w = who(d);
    logWho('follow', w);
    const { _user, ...out } = w;
    send('follow', out);
  });

  // Gift streaks (e.g. 5 roses in a row) arrive as many updates with a rising count and one final
  // one. Only send each streak once, at its end (or 3.5s after the last update if no end arrives),
  // so coins aren't counted several times.
  const streaks = new Map();
  const flushStreak = (key) => {
    const s = streaks.get(key);
    if (!s) return;
    clearTimeout(s.timer);
    streaks.delete(key);
    send('gift', s.payload);
  };

  conn.on(WebcastEvent.GIFT, (d) => {
    const w = who(d);
    const g = d.giftDetails || d.gift || {};
    const coins = Number(g.diamondCount ?? g.diamond_count ?? d.diamondCount ?? 1) || 1;
    const count = Number(d.repeatCount ?? 1) || 1;
    const ended = !!d.repeatEnd;
    logWho('gift', w, `${g.giftName || d.giftName || ''} ${coins} x ${count}${ended ? '' : ' (streak...)'}`);
    const { _user, ...out } = w;
    const payload = {
      ...out,
      giftName: g.giftName || d.giftName || '',
      diamondCount: coins,
      repeatCount: count,
      giftType: 0,
      repeatEnd: true, // the relay already collapsed streaks, so the mod should count this one
    };
    const key = `${w.uniqueId}|${d.giftId ?? payload.giftName}`;
    const prev = streaks.get(key);
    if (prev) clearTimeout(prev.timer);
    if (ended) {
      streaks.delete(key);
      send('gift', payload);
    } else {
      streaks.set(key, { payload, timer: setTimeout(() => flushStreak(key), 3500) });
    }
  });

  conn.on('error', (e) => console.error('Error:', String((e && e.message) || e).split(';')[0]));
  conn.on('streamEnd', () => { console.log('Stream ended'); retry(10000); });
  conn.on('disconnected', () => { console.log('Disconnected, retrying...'); retry(5000); });
}

connect();
console.log('Relay listening on ws://localhost:21213/');
