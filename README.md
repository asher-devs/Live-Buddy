# Live Buddy (NeoForge 1.21.1, client-side)

One companion follows you around. It shows a TikTok LIVE viewer's name and profile picture.
**Shift + right-click it** (or press B) to open a menu: Recent follower -> Recent gifter -> Top gifter.

## Add to your project
1. Start from the NeoForge 1.21.1 MDK (ModDevGradle) template and set `mod_id=livebuddy`.
2. Copy `src/` from this folder into it (replace the example mod class).
3. Run the client (`./gradlew runClient`) or build the jar (`./gradlew build`).

## Test without going live
In-game commands:
- `/buddy test follow Steve`
- `/buddy test gift Alex 500`
- `/buddy mode follower|gifter|top`
- `/buddy status`, `/buddy reset`

## Connect to TikTok
```
cd relay
npm install tiktok-live-connector@latest ws
node relay.js YOUR_TIKTOK_USERNAME YOUR_EULER_KEY
```
Start your LIVE, run the relay, then join a world (the mod auto-connects) or run `/buddy connect`.

Get a free key at eulerstream.com (sign up, copy your API key). TikTok's signing service often rejects anonymous connections ("Failed to sign request ... 403"), so a key is recommended.

The relay is unofficial (it uses TikTok's web protocol), so it can break when TikTok changes things.

## Notes
- The buddy is not a real entity, so nothing touches the server. Servers without the mod are fine.
- The buddy collides with blocks: it walks around walls, steps up stairs, jumps one-block ledges, floats in water, and pops back next to you if it gets stuck or lost.
- Gift reactions (any mode): it cheers, hops and throws particles. Bigger gifts get bigger shows: under 10 coins hearts, 10+ fireworks and a spin, 100+ totem bursts and a level-up sound, 1000+ a long finale. New followers get a small heart hop.
- Profile pictures are downloaded once and cached. Viewers with no picture get a plain face.
- Streakable gifts are counted when the streak ends. Gift amounts are shown in coins.

## Controls
- **Shift + right-click** the buddy (or press **B**) to open the menu: pick what he shows (recent follower / recent gifter / top gifter), toggle the nametag, nametag size, punching and gift reactions.
- **Left-click** the buddy to punch him away (can be turned off in the menu). Plain right-click is never intercepted, so building is unaffected.
- `/buddy avatar` and `/buddy status` show whether profile pictures are loading.

## Menu tabs
- **Buddy:** what he shows, nametag on/off and size, punching, gift reactions.
- **Stream:** auto-rotate modes (with interval) and a follower/coin goal bar (type, target, reset). Each can be toggled on/off.
- **Tools:** reconnect relay, clear stats, and fake follow/gift test buttons (can be hidden).
