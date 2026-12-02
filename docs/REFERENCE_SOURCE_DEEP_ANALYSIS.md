# Reference Source Deep Analysis — Classic Login, Game Loop and Android Port

Date: 2026-12-02
Branch: porting/phase1-architecture-baseline

## Purpose and evidence boundary

This note records a second-pass source inspection of:
- `lzxsz/MIR2`, `GameOfMir/MirClient/IntroScn.pas`, `FState.pas`, and `PlayScn.pas`;
- `jootm2/jootm2`, including its browser entry, WebSocket client, login/character/notice scenes, Netty frame handler and GameService;
- the current Android prototype in `we309608566/mir2-debug`.

The Delphi source is the behavior reference for the classic client flow. jootm2 is an architectural reference for a unified client/server project. Neither source is assumed to be wire-compatible with the user's private server or with the ten-anniversary asset pack. This is source analysis, not a claim of device acceptance.

## 1. What the Delphi client actually does

### 1.1 Scene and login state are separate concerns

`IntroScn.pas` declares scene types including `stIntro`, `stLogin`, `stSelectCountry`, `stSelectChr`, `stNewChr`, `stLoading`, `stLoginNotice` and `stPlayGame`. Login/register/password-change are additionally represented by `TLoginState` (`lsLogin`, `lsNewid`, `lsNewidRetry`, `lsChgpw`, `lsCloseAll`). Do not collapse the account sub-states into separate network sessions or skip the country/server selection stage.

### 1.2 Login and account registration

- `TLoginScene.OpenScene` initializes a ten-frame opening counter, clears the login ID/password, places the two login edits, shows the login dialog and starts intro music.
- Enter in the ID field moves focus to password; Enter in password calls `FrmMain.SendLogin`, then hides and clears the fields while awaiting the server result.
- Registration validates more than a username/password pair. The legacy form contains account, password/confirmation, real name, identity number (language-dependent), birthday, two security questions/answers, phone, mobile and email. `CheckUserEntrys` validates required fields before `SendNewAccount`.
- A failed login restores the login inputs through `PassWdFail`; registration has a distinct `lsNewId` form state and returns to login after closing.

This means an Android registration form that sends only username/password is not yet a faithful reproduction of the Delphi registration contract. The exact server packet and which fields a particular private server requires must be mapped from the server source/protocol before implementation.

### 1.3 Login success and ten-frame stone-door opening

- `TLoginScene.OpenLoginDoor` sets the opening flag and start tick, hides the login box, and plays the rock-door sound.
- `TLoginScene.PlayScene` advances `m_nCurFrame` when more than 300 ms elapsed. `m_nMaxFrame` is initialized to 10, so the displayed door sequence is ten frames (indices 0 through 9).
- The image comes from the original client image library: `g_WChrSelImages.Images[103 + m_nCurFrame - 80]` in the normal build branch (or the corresponding `g_WMainImages` branch when `CUSTOMLIBFILE=1`).
- After the last frame, the original fade state completes and calls `DScreen.ChangeScene(stSelectChr)`.

The gate is not a decorative transition that can be replaced by an immediate scene switch. It is driven by elapsed time, original indexed frames, sound and fade state. On Android, preserve the ten-frame order and elapsed-time behavior with a monotonic clock; do not advance one frame per render callback.

### 1.4 Character selection and creation

- `TSelectChrScene` owns two character slots (`ChrArr[0..1]`), initializes both as frozen, and shows the selection dialog on entry.
- Selecting a valid slot triggers `FrmMain.SelectChr`, switches selected state, starts the unfreezing animation and plays the stone-melt sound.
- Start sends `FrmMain.SendSelChr(chrname)`; it does not directly load the map.
- Create-character opens a separate create mode in the first available slot. The client gathers name, job and sex (and chooses/sets hair according to the original logic), then calls `SendNewChr`.
- The selection rendering uses original background image index 65 and character-library frames, with job/sex-dependent offsets and separate freeze/unfreeze/idle animation states.

### 1.5 PlayScene timing and rendering facts

- `TPlayScene.PlayScene` advances movement simulation on a 100 ms cadence (`m_dwMoveTime`) and animation count on a 50 ms cadence (`m_dwAniTime`). It calls actor message processing, movement and actor animation separately from drawing.
- `DrawTileMap` renders ground tiles only on even/even map cells from `wBkImg`, then transparent middle tiles from `wMidImg`.
- The world pass uses foreground object index, area/library group, animation frame/tick, blend flag and door offset/index. Tall objects and actors are interleaved by map row (Y ordering), with special blend handling.
- The original movement/render loop is not a simple “draw all map bitmaps, then draw player” routine. Occlusion, object height, animation and actor ordering are essential.

The Android renderer must use the ten-anniversary resource files and the correct format/index mapping, but the draw pipeline should retain these original semantic layers and ordering. It must not perform disk reads or image decoding from `onDraw`.

## 2. What jootm2 actually contributes

### 2.1 Runtime and transport

- `frontend/main.mjs` awaits `loadResources()`, opens one persistent `Connection('/ws')`, creates a `SceneManager`, enters `LoginScene`, and starts a separate update/render loop.
- `Connection.mjs` sends JSON text frames shaped as `{type, ...payload}` and dispatches server frames by `type`.
- `NettyServer` multiplexes HTTP/static resources and WebSocket on one port; WebSocket upgrade is at `/ws`.
- `WebSocketFrameHandler` implements `PlayerSession`, owns the connection's account/player identity and forwards inbound text frames to `GameService.onMessage`. The business service therefore does not depend directly on Netty channel APIs.
- `GameService.onMessage` parses the message type and dispatches account, character, world and gameplay commands while synchronized on the world lock. It has a persistent session and asynchronous server-to-client events, not one TCP socket per request.

### 2.2 Business sequence and a significant difference

jootm2 supports `login`, `register`, `listCharacters`, `createCharacter`, `enterGame`, `noticeOk` and `move` messages. The selection flow sends `enterGame`; the server responds with a `notice` event; only `noticeOk` causes the server to create the in-world Player and send `enterGameResult` plus a map snapshot.

However:
- jootm2's current browser entry starts at LoginScene; this inspected path has no independent server/country selection scene;
- its login-success handler proceeds to character selection, not a ten-frame gate-opening scene;
- its `LoginScene` registration message carries username/password, whereas Delphi registration carries a much larger account-information record;
- its character scene and notice scene are useful lifecycle examples, but they do not reproduce the full Delphi sequence by themselves.

Therefore jootm2 is a useful reference for persistent transport, session abstraction, event dispatch, world locking, and the two-step enter-game/notice handshake. It is not the source of truth for the exact screen sequence or ten-anniversary asset indices.

## 3. Three incompatible contracts currently exist

| Layer | Current shape | Main gap |
|---|---|---|
| Delphi client/server | Legacy client message/packet methods such as `SendLogin`, `SendNewAccount`, `SendSelChr`, `SendNewChr` | Need the corresponding server packet definitions and state transitions before claiming compatibility |
| jootm2 | Persistent WebSocket `/ws`, JSON `{type,...}`, server-pushed typed events | Does not implement Delphi's server-selection and gate stages; registration fields differ |
| Android prototype | New TCP socket per request, line-delimited JSON `{action,data}`, loopback port 17666 | Not compatible with either contract without an explicit adapter/mapping |

Do not merely change the port or rename `action` to `type`. The next networking task is a message contract table with request fields, response/event fields, session ownership, legal scene state, timeout/reconnect behavior, and server authority for every phase.

## 4. Android architecture derived from the source comparison

### 4.1 Runtime boundaries

Use Kotlin/Java Android application code, with a platform-neutral Java/Kotlin game core. Keep these components separate:

1. **Bootstrap and permission gate** — request all-files access first; after returning, validate the fixed `/storage/emulated/0/mir2` root and report missing/corrupt resources.
2. **Scene coordinator** — enforce the exact sequence: server selection → login/register → login-success gate animation → character selection/create → notice board → loading → main city. Every transition must be caused by a validated server response, user action or completed resource load.
3. **Transport** — a persistent session interface with explicit connect/send/receive/disconnect semantics. Keep the current TCP implementation as a temporary test adapter; do not expose it to scenes.
4. **Account/character/world services** — pure business logic with a repository/database boundary. Server-authoritative state owns account authentication, character ownership, map position, collision and movement.
5. **Resource pipeline** — asynchronous file I/O and WIL/WIX/MAP decode workers; bounded CPU image cache; render-thread texture upload; cache eviction and memory budget.
6. **Renderer and input** — original-art scene renderer, fixed-step actor simulation, touch joystick/tap-to-move and walk/run intent. Render callbacks only consume prepared draw data.

### 4.2 Protocol/session strategy

First specify a versioned business event model independent of transport. Then implement:
- a `GameTransport` interface;
- a JSON codec with schema validation;
- a loopback WebSocket transport for the embedded server (if retaining jootm2's session semantics is chosen);
- a legacy-protocol adapter only if the target private server's actual packet format is available and verified.

For the first single-device prototype, the embedded server may run in the same Android process/service, but account, character, world and movement logic must remain separate from Activity and renderer lifecycle. LAN/remote play should be a transport/configuration choice, not a rewrite of game rules.

### 4.3 Timing and performance strategy

- Use a monotonic fixed-step simulation clock, not render-frame-driven movement. Delphi source shows 100 ms movement steps and 50 ms animation ticks; measure and validate against the exact client/server version before treating those values as final.
- Decouple network receive, world simulation, resource decode and rendering. The renderer consumes snapshots/draw lists.
- Decode only visible and near-visible resources. Never repeatedly decode the same WIL entry per frame.
- Use camera clamping and the original map-cell coordinate model. Preserve foreground depth/occlusion and door animation offsets.
- Measure frame time, decode latency, cache hit rate and memory on representative Android hardware before deciding whether Canvas or GLES is the correct final backend. Do not assume a graphics API alone solves performance.

## 5. Immediate implementation order

1. Correct the current startup path: permission gate first, then automatic root/resource validation; no player-facing debug form before validation.
2. Produce a real resource manifest from the user's local ten-anniversary pack (WIL/WIX pairs, MAPs, dimensions/index counts, zero-byte/LFS detection). Do not substitute jootm2's 1.80 asset catalogue.
3. Complete the Delphi packet mapping from the corresponding server source for login, account registration, server selection, character list/create/select and map entry.
4. Define one persistent session/event contract and test every state transition, including rejection of out-of-order messages.
5. Implement the missing original client scenes and the ten-frame gate using the real asset indices.
6. Only then connect the main-city renderer and continuous movement to the authoritative world state.
7. Run the complete sequence on a device containing the user's actual resources and retain screenshots/logs at every stage.

## 6. Verified current Android blockers

The latest emulator smoke artifact for commit `c72c596` confirms:
- all-files settings opened and permission was granted on resume;
- local TCP service listened on `127.0.0.1:17666`;
- ping, register, login, create-character, list-character and select-character requests were exercised;
- missing MAP was rejected, and movement without a valid loaded map was rejected;
- the captured screenshot is still the vertically scrolling diagnostic form, not a classic login scene.

Thus CI currently proves startup and a local test protocol only. It does not prove original-resource rendering, the login/gate/character/notice sequence, or playable movement.
