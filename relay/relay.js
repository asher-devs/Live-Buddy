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

// Pull the profile picture out of whatever shape the user object has.
function avatarOf(u) {
  if (!u) return '';
  const pp = u.profilePicture || u.avatarThumb || u.avatarMedium;
  return (
    u.profilePictureUrl ||
    (pp && ((pp.urls && pp.urls[0]) || (pp.url && pp.url[0]) || (pp.urlList && pp.urlList[0]))) ||
    ''
  );
}

function who(d) {
  const u = d.user || d;
  return {
    uniqueId: u.uniqueId || d.uniqueId || '',
    nickname: u.nickname || d.nickname || u.uniqueId || '',
    profilePictureUrl: avatarOf(u),
  };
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
    console.log('follow', w.uniqueId);
    send('follow', w);
  });

  conn.on(WebcastEvent.GIFT, (d) => {
    const w = who(d);
    const g = d.giftDetails || d.gift || {};
    const coins = Number(g.diamondCount ?? g.diamond_count ?? d.diamondCount ?? 1) || 1;
    const count = Number(d.repeatCount ?? 1) || 1;
    console.log('gift', w.uniqueId, g.giftName || d.giftName, coins, 'x', count);
    send('gift', {
      ...w,
      giftName: g.giftName || d.giftName || '',
      diamondCount: coins,
      repeatCount: count,
      giftType: Number(g.giftType ?? d.giftType ?? 0),
      repeatEnd: d.repeatEnd === true || d.repeatEnd === 1,
    });
  });

  conn.on('error', (e) => console.error('Error:', String((e && e.message) || e).split(';')[0]));
  conn.on('streamEnd', () => { console.log('Stream ended'); retry(10000); });
  conn.on('disconnected', () => { console.log('Disconnected, retrying...'); retry(5000); });
}

connect();
console.log('Relay listening on ws://localhost:21213/');
