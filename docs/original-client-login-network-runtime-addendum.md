# Original Mir2 Client Research — Network/Login and Runtime Scheduling Addendum

Reference: `lzxsz/MIR2`, `GameOfMir/MirClient/ClMain.pas`, `IntroScn.pas`, `Grobal2.pas`  
Status: source-level trace. The original executable has not yet been launched.

## A. Startup and graphics-resource lifetime

`TfrmMain.FormCreate` first creates shared lists and `TDWinManager`, reads `Lmir.ini` (including server address/port, fullscreen and font settings), then calls `LoadWMImagesLib(nil)`. This creates the individual `TWMImages` objects but does not yet bind them to a DirectDraw device or load their WIL/WIX data. It also creates/initializes sound and configures the 800x600-style logical display.

The actual graphics-backed initialization is deferred to `DXDrawInitialize`, guarded by `g_boFirstTime`. It sets surface dimensions/font, calls `InitWMImagesLib(DxDraw)`, and assigns the DirectDraw device to the relevant libraries. This is an important two-stage lifetime:
1. construct library objects and lists during form creation;
2. initialize file/index/palette/cache state after the DirectDraw surface/device is ready.

Shutdown is explicit: stop timers, call `UnLoadWMImagesLib`, finalize the monster/effect and dynamically accumulated image libraries, finalize screen/play/login-notice scenes, free scene instances and managers/lists/map/sound objects. Any Android resource manager must preserve a similar ownership graph and deterministic teardown; a global singleton that outlives its graphics context is not automatically equivalent.

## B. Login and server-selection protocol state machine

The login flow is not a single socket request. It is a sequence of connection states represented by `g_ConnectionStep` and server responses.

1. **Connect to login server** (`cnsLogin`). On `CSocketConnect`, the client changes to `stLogin`. The login UI is activated only after the connection callback.
2. **Submit account/password**. `SendLogin(uid, passwd)` stores `LoginId/LoginPasswd`, creates a `CM_IDPASSWORD` default message, appends an encoded `uid/passwd` string, and sends it through `SendSocket`.
3. **Receive server list**. `SM_PASSOK_SELECTSERVER` dispatches to `ClientGetPasswordOK`. The response body is decoded into up to six server name/status pairs (count in `msg.Series`); quota/account time fields are also read from the message header. The login panel is hidden and the server-selection dialog shown.
4. **Choose server**. `SendSelectServer(serverName)` sends `CM_SELECTSERVER` plus the encoded server name.
5. **Move to character-selection server**. `SM_SELECTSERVER_OK` dispatches to `ClientGetPasswdSuccess`, which decodes the next server address, port and certification token. In normal (non-one-click) mode it closes the login-server socket, waits 500ms, changes state to `cnsSelChr`, and connects to the returned character server.
6. **Open stone gate and request character list**. When the character-server socket connects in `cnsSelChr`, `CSocketConnect` calls `LoginScene.OpenLoginDoor` and starts `SelChrWaitTimer`. The timer then calls `SendQueryChr`, sending `CM_QUERYCHR` with `LoginId/Certification`. This explains why the gate animation and character query are related to the character-server connection state, but the query is timer-triggered rather than embedded in the animation's frame code.
7. **Receive and select character**. `SM_QUERYCHR` calls `ClientGetReceiveChrs`, which decodes up to two records (name/job/hair/level/sex), applies the selected marker, and initializes each `ChrArr` slot. The select scene then renders the character previews and their freeze/unfreeze animation.
8. **Submit selected character**. `SelChrStartClick` calls `SendSelChr`, which sends `CM_SELCHR` with `LoginId/CharName`.
9. **Receive game-server endpoint**. `SM_STARTPLAY` calls `ClientGetStartPlay`; normal mode closes the character-server connection, waits 500ms, sets `cnsPlay`, and connects to the returned game-server address/port.
10. **Enter game**. On game-server connect, `CSocketConnect` clears bag/chat state, changes to `stLoginNotice`, and sends `SendRunLogin`. `SendRunLogin` sends the encoded `**LoginId/CharName/Certification/CLIENT_VERSION_NUMBER/RUNLOGINCODE` string.
11. **Server confirms player entry**. `SM_LOGON` decodes `TMessageBodyWL`, sends an `SM_LOGON` event into `PlayScene`, switches to `stPlayGame`, requests bag contents, applies group permission flags, and loads user configuration.

The one-click mode is a separate branch that keeps a connection and sends control strings such as `$S` and `$R`; it must not be confused with the normal multi-server connection flow.

## C. TCP framing and response processing

- `CSocketRead` receives arbitrary text chunks, handles a `*` keepalive marker by replying with `*`, then appends bytes/text to `SocStr`. It does not assume one read equals one message.
- `Timer1Timer` appends `SocStr` to `BufferStr`, clears `SocStr`, and repeatedly extracts complete `#...!` frames using `ArrestStringEx`. Incomplete data remains buffered for a later timer tick.
- Each complete frame is passed to `DecodeMessagePacket`. The decoder first handles short control responses beginning with `+` (GOOD/FAIL and combat feature toggles) and `=` (small control events), then decodes the fixed-size `TDefaultMessage` header and body.
- The `TDefaultMessage` header is a packed semantic command structure: `Recog` (32-bit), `Ident` (16-bit), `Param`, `Tag`, `Series` (16-bit each). Message meaning depends on both `Ident` and the fields/body encoding.
- This is a legacy text-framed protocol carrying encoded/binary-like payload strings. Replacing it with JSON or assuming line-delimited packets would not be wire-compatible.

## D. Main-loop and timer responsibilities

There are several timing mechanisms, not one global fixed-step loop:
- VCL `Application.OnIdle` drives `AppOnIdle` when DirectDraw can draw. It processes key/action messages, draws the current scene, paints custom windows, draws top scene/hints and overlays, then presents.
- `Timer1Timer` handles buffered socket frame extraction and response dispatch.
- `SelChrWaitTimer` delays character-list request after the character-server connection.
- `CmdTimer` performs reconnect/fast character-query commands.
- `MouseTimer` handles target attack repetition and automatic mining/pickup.
- In `TPlayScene.PlayScene`, movement steps are gated at 100ms and animation counters at 50ms; the scene loop processes actor messages, movement, action progression, deletion and effects as part of scene playback.

These timers and the idle loop interact through shared state and must be modeled as coordinated legacy scheduling, not collapsed into a single arbitrary Android frame callback without behavior tests.

## E. Mouse input semantics and movement intent

`_DXDrawMouseDown` first records pointer position, cancels item dragging on right-click, then gives `g_DWinMan.MouseDown` first refusal. Only if the click was not consumed by UI and the active scene is the play scene does world interaction continue.

In the world:
- right-click on a nearby empty tile turns the character; farther right-click sets a target and chooses run;
- left-click performs target selection/attack or sets a movement destination; tool/weapon states such as pickaxe mining alter the action;
- Shift/Ctrl modifiers alter attack/run behavior;
- actor hit testing is performed in map/world terms, not merely by checking a generic screen rectangle.

This reinforces the requirement for Android to separate UI hit-testing from world input and to convert touch coordinates to map coordinates using the same camera/map transform.

## F. Important porting implications

- Login must be represented as a state machine with explicit server endpoints and reconnect semantics, even if the first acceptance milestone uses a local mock data source.
- Scene changes are driven by network responses and connection callbacks; UI button clicks alone do not determine the next scene.
- The stone gate is started by successful character-server connection, while the character query is sent by a separate timer.
- Socket reads are chunked and framing is incremental.
- Main-loop rendering, socket processing and several VCL timers have separate schedules.
- The Android port may use a single-threaded deterministic event queue initially, but it must preserve event order, elapsed-time semantics, connection-state transitions and response-driven scene changes.

## G. Still unresolved

1. Find the exact form/dialog event handlers that invoke `SendLogin` and `SendSelectServer`, and trace all login UI controls to those methods.
2. Trace the complete `SendRunLogin` response and first map/actor creation sequence after `SM_LOGON`.
3. Read the server-side counterpart of these message IDs to confirm field encodings and state transitions.
4. Reconstruct the complete `TActor.LoadSurface` and equipment-layer drawing path, not only `DrawChr`.
5. Run the original client in a compatible Windows environment and capture packet/log/screenshot evidence. Static analysis cannot establish exact runtime behavior.
