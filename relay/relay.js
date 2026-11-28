// TikTok LIVE -> local WebSocket relay for the Live Buddy mod.
//
// Setup (needs Node 18+):
//   npm install tiktok-live-connector@1 ws
//   node relay.js YOUR_TIKTOK_USERNAME        (no @, and start your LIVE first)
//
// The mod connects to ws://localhost:21213/ and receives {"event":"follow"|"gift","data":{...}}

const { WebcastPushConnection } = require('tiktok-live-connector');
const { WebSocketServer } = require('ws');

const user = process.argv[2];
if (!user) {
  console.error('Usage: node relay.js <tiktok-username>');
  process.exit(1);
}

const wss = new WebSocketServer({ port: 21213 });
const send = (event, data) => {
  const msg = JSON.stringify({ event, data });
  wss.clients.forEach((c) => c.readyState === 1 && c.send(msg));
};

const pick = (d) => ({
  uniqueId: d.uniqueId,
  nickname: d.nickname,
  profilePictureUrl: d.profilePictureUrl,
  giftName: d.giftName,
  diamondCount: d.diamondCount,
  repeatCount: d.repeatCount,
  giftType: d.giftType,
  repeatEnd: d.repeatEnd,
});

function connect() {
  const conn = new WebcastPushConnection(user);
  conn.connect()
    .then((s) => console.log(`Connected to @${user}'s LIVE (room ${s.roomId})`))
    .catch((e) => {
      console.error('Could not connect (are you live?):', e.message || e);
      setTimeout(connect, 10000);
    });
  conn.on('follow', (d) => { console.log('follow', d.uniqueId); send('follow', pick(d)); });
  conn.on('gift', (d) => { console.log('gift', d.uniqueId, d.giftName); send('gift', pick(d)); });
  conn.on('streamEnd', () => console.log('Stream ended'));
  conn.on('disconnected', () => { console.log('Disconnected, retrying...'); setTimeout(connect, 5000); });
}

connect();
console.log('Relay listening on ws://localhost:21213/');
