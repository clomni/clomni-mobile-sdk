# Clomni mobile messenger protocol (v1)

The contract between the server and the mobile SDKs (`Channel::AppSdk` inbox). The brief is
[docs/ui-reference.html](../docs/ui-reference.html), section 8 (§5 protocol, §6 Mobile API); the audit
is [docs/audit.md](../docs/audit.md) (§15 maps Clomni messages to these types).

| Schema | What |
|---|---|
| [schema/message.json](schema/message.json) | server → client message (REST and WebSocket) |
| [schema/client-message.json](schema/client-message.json) | client → server, `POST /v1/conversations/{id}/messages` |
| [schema/event.json](schema/event.json) | WebSocket frame `{event, data, ts}` |
| [schema/config.json](schema/config.json) | `GET /v1/mobile/config` |
| [schema/news.json](schema/news.json) | `GET /v1/news` |
| [schema/faq.json](schema/faq.json) | `GET /v1/faq` (SDK 1.0.7) |
| [schema/appearance.json](schema/appearance.json) | the document the panel edits; the config is built from its published version |
| [schema/push.json](schema/push.json) | Clomni keys of an FCM / APNs push |
| [openapi.yaml](openapi.yaml) | Mobile API v1 (REST), OpenAPI 3.1; the realtime socket is described in its `info` |
| [strings.json](strings.json) | the SDKs' UI texts in az, en and ru (see below) |

Rules that the schemas encode:
- Within v1 only additions: a new field, type or event. Removing a field, renaming it or changing its type is not allowed.
- An unknown `type` is valid: the client shows it with `fallback_text`. Unknown fields are allowed and skipped.
- Ids are prefixed strings (`msg_`, `conv_`, `flw_`, `frm_`, `upl_`, `usr_`); clients never parse them or sort by them; order is `seq`.
- Times are UTC ISO 8601.

The Mobile API's endpoints, auth and errors are in [openapi.yaml](openapi.yaml) (CM-050). It refers to the schemas
above for messages, client messages and config instead of repeating them.

## Validate

```bash
cd protocol
npm ci
npm run validate   # schemas, examples, fixtures
npm run lint       # openapi.yaml, including that every example matches its schema
```

CI (`.github/workflows/protocol.yml`) runs the same commands on every pull request that touches `protocol/`,
and on `main`.

`examples/brief/` holds every JSON example of the brief; `fixtures/` (CM-011) the cases both SDKs render.
Each folder's `index.json` names the schema a file must pass, or `"valid": false` for one that must fail.

## UI texts (`strings.json`)

Every text the SDKs show that does not come from a message: tabs, dates, statuses, form errors. Keys are the
same in az, en and ru; `%d` stands for a number and `%@` for a text (a time, for `away_until`).

- `GET /mobile/config` returns `strings` for one language: this file's set, with the inbox's own overrides
  (`appearance.strings.<lang>`, set in the panel) on top.
- Each SDK carries the same table built in, so a minimal config, or none yet, still reads well.
- A new text is added here first, in all three languages, then to both SDKs. `npm run validate` fails if a
  language misses a key, has an empty text, or its placeholders differ from az.

Text on the brand colour (`brand.on_primary_color`) is always sent. When the inbox does not set it, the
server picks white if white reaches a WCAG contrast of 4.5:1 on `primary_color`, otherwise black; the SDKs use
the same rule for a config that lacks it.

## Identity (`user_hash`)

`POST /v1/mobile/sessions` checks `user_hash` by the inbox's identity mode:

| Mode | No hash | Wrong hash |
|---|---|---|
| `off` | accepted, not verified | ignored |
| `recommended` | accepted, not verified; `403` for a user who has logged in verified before | `403`, for a new user too |
| `enforced` | `403` | `403` |

`403` is `identity_verification_failed`. A wrong hash is never accepted, so a mistake in `identity_secret` shows at
the first login instead of leaving users unverified.

## Replies

- The app sends `content.reply_to` (a message id) with a `text` or an `attachment`. The server keeps it where the
  panel keeps an operator's reply, so the panel shows the quote; one the user cannot see is `400 reply_to invalid`.
- Every message carries `reply_to`: null, or `{id, sender {type, name}, excerpt, kind}`. An operator replying in the
  panel produces the same. `excerpt` is plain text, at most 120 characters (a file's or an image's name when it has no
  caption); `kind` is `text`, `image` or `file`.
- A deleted message keeps its `sender` and has `excerpt: null`; one the user never saw (a private note) or that is gone
  also has `sender: null`. The SDK shows `strings.quote_deleted` for either. A quote is not re-sent when the quoted
  message is deleted later: the app applies the deletion's `message.updated` to quotes of that id itself.

## Deleting a message (SDK 1.0.7)

- `DELETE /conversations/{id}/messages/{message_id}` deletes the user's own message while the conversation is not
  `closed`: `204` (also when it was deleted already), `403 forbidden` for a message the user did not send, `404` for
  one that is not there, `409 conversation_closed` once the conversation is closed.
- A deleted message is the same whoever deleted it (the user in the app, an operator in the panel): `type` and
  `content.type` are `deleted`, `fallback_text` is `strings.message_deleted` in the message's language, `reply_to` is
  null and the files are gone; `id`, `sender`, `created_at` and `seq` stay. It comes as `message.updated` and so in
  `GET .../messages`. A deleted message offers no reply, copy or delete.

## Tab bar, news on Home and FAQ (SDK 1.0.7)

- `config.home.tab_bar` (absent: false) puts tabs under the list screens: Home, the conversations (with the unread
  count), News while there is a news item, FAQ while `config.faq.enabled` and there is a question. A conversation
  hides them.
- `config.home.news_on_home` (1–3, absent: 2) is how many news items Home's card shows; `see_all` under it only when
  there are more news than that.
- `GET /faq` gives the published questions (empty while FAQ is off); the `faq` card shows the first three, `see_all`
  only when there are more. Opening one is the app event `faq_opened {faq_id}`.

## One open conversation (SDK 1.0.7)

- `config.conversation.single` (absent: false) is the inbox's "lock to single conversation". `GET /conversations` then
  carries `resume_conversation_id`, the conversation `POST /conversations` would answer: every way of starting a new
  one opens it instead of an empty new one. null, or `single` false: a new conversation. The SDK goes by this id alone.

## Voice switch, rich text and GIF (SDK 1.0.8)

- `config.composer.voice` (absent: true) is the panel's «Səsli mesajlar» switch (appearance `composer.voice`,
  published like the rest of the look). false: no microphone button, and the send and attachment buttons keep the
  places they have while the field holds text; a recording in progress when such a config arrives is cancelled, not
  sent. The server refuses a voice message (an audio upload sent with `duration_ms` or `waveform`) with
  `400 validation_failed`, `fields: {"voice": "disabled"}`; the SDK shows `strings.voice_disabled`. An audio file
  without them is a file and goes through. The team can still send voice messages to the user.
- A news item's `body_markdown` and an FAQ `answer` are one block per line, each line read with its spaces trimmed:

  | Line | Block |
  |---|---|
  | `## text` | heading (bold, 18) |
  | `- text` | bullet item |
  | `1. text` (any number, a dot, a space) | numbered item, the number as written |
  | `![alt](https://…)` alone on its line | picture |
  | anything else | paragraph; an empty line is a gap |

  Inline, as before: `**bold**`, `*italic*`, `[text](url)` and bare addresses. Unknown syntax (`### text`, a table)
  is plain text. A picture is drawn at the content width, its height from its own ratio (at most 1.5 times the
  width), corners 12, with a soft placeholder while it loads; a tap opens the image viewer the chat has. A URL of
  `GET /images` gets `?w=1080`; any other `https://` picture is loaded as is; anything else is skipped. The FAQ
  search reads the plain text: no picture lines, no markers.
- The panel uploads such a picture with `POST /api/v1/accounts/{account_id}/inboxes/{inbox_id}/app_sdk/appearance/images`,
  `kind=content_image` (GIF, PNG, JPEG or WebP, up to 10 MB), and writes the answered `url` into the text. `GET /images`
  makes 360, 720 and 1080 wide copies of it.
- An SDK before 1.0.8 (by `X-Clomni-SDK`; a missing or unreadable version counts as before) gets from `GET /news`
  and `GET /faq` a text it can read: a picture line becomes `[Şəkil](url)` (`Picture` in en, `Фото` in ru, by the
  text's language) and `## text` becomes `**text**`; numbered lines stay as they are. Each variant has its own ETag.
  The React Native, Flutter and Unity packages send the native SDK's header, so its version decides.
- A GIF moves: an image message's `thumb_url` is the file itself for a GIF, and `GET /images` sends a GIF to its
  original file whatever `w` and `format` ask, since a resized copy keeps only the first frame.

## Location (SDK 1.0.8)

- `config.composer.location` (absent: false) is the panel's «Məkan göndərmə» switch (appearance `composer.location`), for
  a mobile channel only. While it is true, and the app declares the location permission, the attachment sheet's last row
  is `location_row`. The SDK reads the position only after a tap on it and sends it only after the user pressed
  `location_send` under the map.
- The client message is `type: location` with `lat`, `lng` and what the phone says about them (`accuracy_m`, `captured_at`,
  `simulated`). While the switch is off the server answers `400 validation_failed`, `fields: {"location": "disabled"}`.
- The same type comes back, and from an agent who sends a place (then `label` may name it). `fallback_text` is the word and
  a Google Maps link, which an SDK before 1.0.8 and the web SDK show. A quote of it has `kind: location`.
- The maps are Clomni's own pictures of OpenStreetMap, so the phone tells nobody else where it is: `GET /mobile/map?lat=&lng=`
  for the sheet, `content.map_url` (`GET /maps/{token}`) for the message. PNG 720x432, the point exactly in the middle,
  web Mercator zoom 17 at 2x, so one point or dp is 2 px and `156543.03392 * cos(lat) / 2^17` metres. No pin on it: the
  SDK draws the pin, the accuracy circle and "© OpenStreetMap", which must stay visible. 404: the plain placeholder with
  the pin. Sending never waits for a map.
- A flow takes a location the way it takes a file; the AI agent reads it as one line with the coordinates.
- `type: location_request` is the bot or the AI agent asking for it: `content.text` in a normal bubble and under it one
  button, `location_ask`, drawn as a quick reply with the pin. A tap opens the same sheet and sends nothing; the location
  goes out with `reply_to: null`. The button is on the newest message that asks, until the user sends anything after it,
  never in a closed conversation, and not where the app does not declare the permission or `composer.location` is off. The
  server sends the type only while the switch is on, and the same message as `text` otherwise. `fallback_text` is the same
  words for an SDK before 1.0.8 and the web SDK.
- A flow that asks this way waits with `awaiting: "text"`, so the composer stays and the user can also write. Words instead
  of a place are asked again once, then a person takes the conversation.

## Season (SDK 1.0.8)

- `config.season` and the web launcher's `season` are there only while Clomni itself has a seasonal look on; absent:
  ordinary days. `new_year`: the garland and the snow on Home, and the hat on the web launcher. The business has no
  switch. An unknown value means nothing.
- It comes with the next config or launcher an app asks for anyway: no `config.changed` is sent for it, and it ends by
  itself.

## Flow and the composer

- A conversation (REST) and every `conversation.updated` carry `flow {active, awaiting}`, plus `flow_id` and
  `node_id` while it runs. The SDK shows or hides its composer by this alone.
- `active: true`: a flow drives the conversation and the composer is hidden, except with `awaiting: "text"`.
  `awaiting` is `menu` (buttons, a language question too), `text`, `form`, or null while nothing is asked yet (a wait
  step).
- `active: false` once the flow ends (with an END step or without one), stops because a person replied, or hands
  over. Each of these sends `conversation.updated`; a new flow step sends it right after its message.

## Fixtures

`fixtures/` is what Android and iOS both render in their screenshot tests (CM-070, CM-080); a renderer
change that breaks one of them breaks both platforms the same way. `index.json` gives each file a `note`
saying what the screen must show.

| Files | Cases |
|---|---|
| `01`–`06` | text: bot, operator markdown, user with `client_id`, long, emoji only, unsafe link (`javascript:` is shown as plain text) |
| `07`–`08` | three-language greeting with language buttons, before and after the choice |
| `09`–`12`, `50` | Example flow, four levels: A → S (chips + back) → U → N (handoff / end) → END |
| `13`–`15` | button title over 80 characters, ten buttons, buttons without text |
| `16`–`18` | image with and without dimensions, PDF |
| `19`–`21` | forms: contact, every field type, submitted (same `seq`, read-only) |
| `22`–`25` | system: queue position, operator joined, closed, an event the client does not know |
| `26`–`28` | card, carousel, rating (phase 2: a 1.0 SDK shows `fallback_text`) |
| `29`–`32` | unknown type, unknown fields, operator without avatar, Russian |
| `33`–`41` | WebSocket frames, including one unknown event |
| `42`–`44` | config (full and minimal), push |
| `45`–`49`, `51`–`52` | client messages: text, button, back, form, attachment, end, rating |
| `66`–`70` | replies: the user to an operator, an operator (panel) to an image, to a deleted message, the client's `reply_to`, one that must fail |
| `71`–`74` | `conversation.flow`: waiting on buttons, on text, ended; one that must fail |
| `90`–`98` | must fail: they prove the schema refuses what it should |
| `107`–`108`, `114`–`115` | deleted messages (SDK 1.0.7): the user's own, an operator's over the socket; two that must fail |
| `109`–`113` | tab bar, news on Home and FAQ (SDK 1.0.7): the config, the questions, none; two that must fail |
| `116`–`117` | the conversation list with `resume_conversation_id` (SDK 1.0.7); one that must fail |
| `118`-`123` | SDK 1.0.8: the config with voice messages off (and one that must fail), FAQ answers with headings, numbered items and pictures, the same answers as an SDK before 1.0.8 gets them, a news text with every block, an operator's GIF |
| `124`-`129` | location (SDK 1.0.8): the config with it on, the client message, the user's own, one an agent sent as a reply to it; two that must fail |
| `145` to `146` | the bot asks for the location (SDK 1.0.8); one that must fail |
| `137` | season (SDK 1.0.8): a config in New Year |

Each file stands alone: the fixtures are cases, not one recorded conversation, so their `seq` and
`created_at` are not meant to be read in sequence.
